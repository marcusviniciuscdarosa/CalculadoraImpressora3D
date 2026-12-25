package com.calc3d.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.calc3d.app.domain.AccessoryUse
import com.calc3d.app.domain.CalcInput
import com.calc3d.app.domain.CostEngine
import com.calc3d.app.domain.filamentPrices
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.io.File
import java.util.zip.ZipFile

@Serializable
data class BackupFile(
    val app: String = "calc3d",
    /** 2 = projetos guardam quem os pôs na coleção. */
    val version: Int = 2,
    val exportedAt: Long = System.currentTimeMillis(),
    val settings: AppSettings = AppSettings(),
    val filaments: List<Filament> = emptyList(),
    val colors: List<FilamentColor> = emptyList(),
    val brands: List<Brand> = emptyList(),
    val collections: List<ProjectCollection> = emptyList(),
    val printers: List<Printer> = emptyList(),
    val printJobs: List<PrintJob> = emptyList(),
    val accessories: List<Accessory> = emptyList(),
    val projects: List<Project> = emptyList(),
    val quotes: List<Quote> = emptyList(),
)

/** Quantos itens foram adicionados / ignorados (já existiam) numa mesclagem. */
data class MergeResult(
    val filaments: Int, val accessories: Int, val projects: Int, val quotes: Int, val skipped: Int,
) {
    fun summary(): String {
        val parts = listOfNotNull(
            "$filaments filamento(s)".takeIf { filaments > 0 },
            "$accessories acessório(s)".takeIf { accessories > 0 },
            "$projects projeto(s)".takeIf { projects > 0 },
            "$quotes orçamento(s)".takeIf { quotes > 0 },
        )
        val added = if (parts.isEmpty()) "Nada novo para adicionar" else "Adicionado: " + parts.joinToString(", ")
        return if (skipped > 0) "$added ($skipped já existiam)" else added
    }
}

@Serializable
data class HistoryRow(
    val id: Int, val date: String, val type: String, val name: String, val description: String,
    val qty: Int, val unitCost: Double, val unitPrice: Double,
)

class Repository(private val ctx: Context) {
    val db = AppDatabase.get(ctx)
    val settings = SettingsRepository(ctx)

    val filaments = db.filaments().observeAll()
    val colors = db.colors().observeAll()
    val brands = db.brands().observeAll()
    val collections = db.collections().observeAll()
    val printers = db.printers().observeAll()
    val printJobs = db.printJobs().observeAll()
    val accessories = db.accessories().observeAll()
    val projects = db.projects().observeAll()
    val quotes = db.quotes().observeAll()

    /** Primeira execução: acessórios da planilha. */
    suspend fun seedIfNeeded() {
        ensurePrinters()
        ensureColors()
        val s = settings.current()
        if (s.seeded) return
        if (db.accessories().all().isEmpty()) {
            db.accessories().insertAll(
                listOf(
                    Accessory(name = "Argola para chaveiro", cost = 0.27, description = "Argola metálica 25mm"),
                    Accessory(name = "Lixa / acabamento", cost = 0.50, description = "Lixa 220, 400 ou 600"),
                    Accessory(name = "Tinta / spray", cost = 1.50, description = "Custo rateado por peça"),
                    Accessory(name = "Embalagem / saquinho", cost = 0.80, description = "Saco zip ou caixa"),
                    Accessory(name = "Ímã de neodímio", cost = 0.40, description = "Para fechos, bases etc."),
                    Accessory(name = "Cola / epóxi", cost = 0.60, description = "Para montagem de peças"),
                    Accessory(name = "Parafuso / porca", cost = 0.20, description = "M3, M4, M5..."),
                )
            )
        }
        settings.update { it.copy(seeded = true) }
    }

    // ---------- Projetos ----------
    suspend fun saveProject(p: Project): Long = db.projects().upsert(p.copy(updatedAt = System.currentTimeMillis()))
    suspend fun deleteProject(p: Project) = db.projects().delete(p)

    fun projectFromInput(
        base: Project?, name: String, description: String, url: String, imageUrl: String, input: CalcInput,
    ): Project {
        val r = CostEngine.calculate(input)
        return (base ?: Project(name = name)).copy(
            name = name, description = description, makerWorldUrl = url, imageUrl = imageUrl,
            inputJson = AppJson.encodeToString(input), isTray = r.pieces > 1 || input.mode.name == "TRAY",
            pieces = r.pieces, grams = CostEngine.totalGrams(input), hours = input.hours,
            unitCost = r.unitCost, unitPrice = r.unitPrice, imported = false,
        )
    }

    // ---------- Cores, rolos e marcas ----------

    /**
     * Garante que todo rolo pertence a um grupo de cor (material + acabamento + nome).
     * Converte dados antigos (v1, backups antigos) e cadastra as marcas usadas. Depois recalcula os projetos.
     */
    suspend fun ensureColors() {
        db.withTransaction {
            val colors = db.colors().all().toMutableList()
            val byKey = colors.associateBy { it.key() }.toMutableMap()
            db.filaments().all().filter { r -> r.colorId == 0L || colors.none { it.id == r.colorId } }.forEach { r ->
                val (mat, fin) = com.calc3d.app.domain.Materials.split(r.material)
                val key = colorKey(mat, fin, r.colorName)
                val color = byKey[key] ?: FilamentColor(material = mat, finish = fin, name = r.colorName.trim(),
                    hex = r.colorHex, lowStockG = r.lowStockG).let { c -> c.copy(id = db.colors().upsert(c)) }
                    .also { byKey[key] = it; colors += it }
                db.filaments().upsert(r.copy(colorId = color.id, material = color.materialLabel))
            }
            val known = db.brands().all().map { com.calc3d.app.domain.ColorNames.normalize(it.name) }.toMutableSet()
            db.filaments().all().map { it.brand.trim() }.filter { it.isNotBlank() }.distinct().forEach { b ->
                if (known.add(com.calc3d.app.domain.ColorNames.normalize(b))) db.brands().insert(Brand(name = b))
            }
        }
        recalcProjects()
    }

    suspend fun summaries(): List<ColorSummary> = ColorStock.summarize(db.colors().all(), db.filaments().all())

    /** Salva a marca na tabela de marcas se ainda não existir. */
    suspend fun rememberBrand(name: String) {
        val n = name.trim()
        if (n.isBlank()) return
        val norm = com.calc3d.app.domain.ColorNames.normalize(n)
        if (db.brands().all().none { com.calc3d.app.domain.ColorNames.normalize(it.name) == norm }) db.brands().insert(Brand(name = n))
    }

    /** Encontra ou cria o grupo de cor. */
    suspend fun colorFor(material: String, finish: String, name: String, hex: String): FilamentColor {
        val key = colorKey(material, finish, name)
        db.colors().all().firstOrNull { it.key() == key }?.let { existing ->
            return if (existing.archived) existing.copy(archived = false).also { db.colors().upsert(it) } else existing
        }
        val c = FilamentColor(material = material, finish = finish, name = name.trim(), hex = hex)
        return c.copy(id = db.colors().upsert(c))
    }

    /**
     * Salva um rolo dentro do grupo de cor (cria a cor e a marca se forem novas).
     * Na edição, trocar material, acabamento ou cor muda o rolo de grupo. Se ele era o único do grupo e o destino
     * ainda não existe, o próprio grupo é corrigido, e os projetos que usam a cor continuam ligados a ela.
     */
    suspend fun saveRoll(roll: Filament, material: String, finish: String, colorName: String, hex: String): Filament {
        val saved = db.withTransaction {
            val key = colorKey(material, finish, colorName)
            val target = db.colors().all().firstOrNull { it.key() == key }
            val old = if (roll.id != 0L) db.colors().get(roll.colorId) else null
            val alone = old != null && db.filaments().byColor(old.id).none { it.id != roll.id }
            val color = when {
                old != null && alone && (target == null || target.id == old.id) ->
                    old.copy(material = material, finish = finish, name = colorName.trim(), hex = hex).also { if (it != old) db.colors().upsert(it) }
                // outra cor já cadastrada mantém o tom salvo nela
                else -> colorFor(material, finish, colorName, hex)
            }
            // grupo antigo ficou sem rolos: arquiva (não apaga, pois projetos podem usar)
            if (old != null && alone && old.id != color.id) db.colors().upsert(old.copy(archived = true))
            rememberBrand(roll.brand)
            val r = roll.copy(colorId = color.id, material = color.materialLabel, colorName = color.name, colorHex = color.hex,
                purchasedAt = if (roll.purchasedAt == 0L && roll.id == 0L) System.currentTimeMillis() else roll.purchasedAt)
            val id = db.filaments().upsert(r)
            if (r.id == 0L) r.copy(id = id) else r
        }
        recalcProjects()
        return saved
    }

    /** Cadastra vários rolos de uma vez (nota de compra). Cor já existente mantém o tom salvo. */
    suspend fun addRolls(rolls: List<Pair<com.calc3d.app.domain.RollDraft, Double>>, purchasedAt: Long, note: String) {
        db.withTransaction {
            rolls.forEach { (d, pricePerKg) ->
                val color = colorFor(d.material, d.finish, d.colorName, d.hex)
                rememberBrand(d.brand)
                repeat(d.rolls) {
                    db.filaments().upsert(Filament(brand = d.brand.trim(), material = color.materialLabel, colorName = color.name,
                        colorHex = color.hex, pricePerKg = pricePerKg, spoolWeightG = d.spoolG, remainingG = d.spoolG,
                        colorId = color.id, purchasedAt = purchasedAt, note = note))
                }
            }
        }
        recalcProjects()
    }

    suspend fun saveColor(c: FilamentColor) {
        db.withTransaction {
            db.colors().upsert(c)
            // mantém as cópias de exibição dos rolos em dia
            db.filaments().byColor(c.id).forEach { db.filaments().upsert(it.copy(material = c.materialLabel, colorName = c.name, colorHex = c.hex)) }
        }
        recalcProjects()
    }

    suspend fun deleteRoll(f: Filament) { db.filaments().delete(f); recalcProjects() }

    /** Preço médio ponderado atual de cada cor. */
    suspend fun colorPrices(): Map<Long, Double> =
        summaries().mapNotNull { s -> s.pricePerKg?.let { s.color.id to it } }.toMap()

    /** Liga usos antigos (por rolo) à cor e aplica o preço médio atual de cada cor. */
    fun resolveInput(
        input: CalcInput, rollsById: Map<Long, Filament>, prices: Map<Long, Double>, colorsById: Map<Long, FilamentColor>,
        stockAverage: Double? = null,
    ): CalcInput {
        val linked = input.copy(filaments = input.filaments.map { u ->
            val cid = if (u.colorId > 0) u.colorId else rollsById[u.filamentId]?.colorId ?: 0L
            val c = colorsById[cid]
            u.copy(colorId = cid, label = c?.label ?: u.label, colorHex = c?.hex ?: u.colorHex,
                originalLabel = colorsById[u.originalColorId]?.label ?: u.originalLabel)
        })
        return linked.copy(
            params = defaultPrice(input.params, stockAverage),
            filaments = linked.filaments.map { it.copy(pricePerKg = prices[it.colorId] ?: it.pricePerKg) },
            // preço definido antes de existir a referência: usa os preços de filamento salvos até aqui
            priceBase = if (input.manualUnitPrice != null && input.priceBase.isEmpty()) linked.filamentPrices() else input.priceBase,
        )
    }

    /** Filamento padrão: média PLA do estoque (se ligado e houver estoque) ou o valor do campo; sem valor, R$ 90. */
    fun defaultPrice(p: com.calc3d.app.domain.CostParams, stockAverage: Double?): com.calc3d.app.domain.CostParams = when {
        p.useStockAverage && stockAverage != null -> p.copy(defaultPricePerKg = stockAverage)
        p.defaultPricePerKg <= 0 -> p.copy(defaultPricePerKg = com.calc3d.app.domain.FALLBACK_PRICE_PER_KG)
        else -> p
    }

    suspend fun resolveInput(input: CalcInput): CalcInput =
        resolveInput(input, db.filaments().all().associateBy { it.id }, colorPrices(), db.colors().all().associateBy { it.id },
            ColorStock.basePlaAverage(summaries()))

    /** Recalcula custo e preço dos projetos salvos com o preço médio atual das cores. */
    suspend fun recalcProjects() {
        val rolls = db.filaments().all().associateBy { it.id }
        val prices = colorPrices()
        val colors = db.colors().all().associateBy { it.id }
        val avg = ColorStock.basePlaAverage(summaries())
        db.projects().all().forEach { p ->
            val input = p.input() ?: return@forEach
            val resolved = resolveInput(input, rolls, prices, colors, avg)
            val r = CostEngine.calculate(resolved)
            if (resolved != input || kotlin.math.abs(r.unitCost - p.unitCost) > 0.0001 || kotlin.math.abs(r.unitPrice - p.unitPrice) > 0.0001)
                db.projects().upsert(p.copy(inputJson = AppJson.encodeToString(resolved), unitCost = r.unitCost, unitPrice = r.unitPrice))
        }
    }

    /**
     * Baixa de insumos/acessórios: nome -> unidades. Só mexe nos que têm estoque informado.
     * Devolve os nomes que ficaram sem estoque suficiente.
     */
    suspend fun consumeAccessories(units: Map<String, Double>): List<String> {
        val short = mutableListOf<String>()
        db.withTransaction {
            val byName = db.accessories().all().associateBy { com.calc3d.app.domain.ColorNames.normalize(it.name) }
            units.forEach { (name, qty) ->
                val a = byName[com.calc3d.app.domain.ColorNames.normalize(name)] ?: return@forEach
                val stock = a.stockQty ?: return@forEach
                if (qty > stock) short += a.name
                db.accessories().upsert(a.copy(stockQty = maxOf(0.0, stock - qty)))
            }
        }
        return short
    }

    /** Desconta gramas por cor (chave = colorId; chave negativa = rolo de projeto antigo). */
    suspend fun consumeByColor(grams: Map<Long, Double>): Double {
        var missing = 0.0
        db.withTransaction {
            val all = db.filaments().all()
            val byId = all.associateBy { it.id }
            grams.forEach { (key, g) ->
                val cid = if (key > 0) key else byId[-key]?.colorId ?: return@forEach
                val res = ColorStock.consume(all.filter { it.colorId == cid }, g)
                res.updated.forEach { db.filaments().upsert(it) }
                missing += res.missingG
            }
        }
        recalcProjects()
        return missing
    }

    // ---------- Impressoras ----------

    /** Garante que existe ao menos uma impressora e exatamente uma padrão (a 1ª vem das configurações: Bambu Lab A1). */
    suspend fun ensurePrinters() {
        val list = db.printers().all()
        if (list.isEmpty()) {
            val s = settings.current()
            db.printers().upsert(Printer(name = s.printerName.ifBlank { "Bambu Lab A1" }, watts = s.params.printerWatts,
                pricePaid = s.printerPricePaid, isDefault = true))
        } else if (list.count { it.isDefault } != 1) {
            db.printers().clearDefault()
            db.printers().upsert((list.firstOrNull { it.isDefault } ?: list.first()).copy(isDefault = true))
        }
    }

    suspend fun defaultPrinter(): Printer? = db.printers().all().let { l -> l.firstOrNull { it.isDefault } ?: l.firstOrNull() }

    /** Salva a impressora; se for a padrão, a potência dela passa a ser usada nos cálculos. */
    suspend fun savePrinter(p: Printer): Long {
        val id = db.withTransaction {
            if (p.isDefault) db.printers().clearDefault()
            val id = db.printers().upsert(p)
            if (p.id == 0L) id else p.id
        }
        ensurePrinters()
        defaultPrinter()?.let { d ->
            settings.update { it.copy(printerName = d.name, printerPricePaid = d.pricePaid, params = it.params.copy(printerWatts = d.watts)) }
        }
        return id
    }

    /** Exclui a impressora; as impressões dela passam para a impressora padrão. */
    suspend fun deletePrinter(p: Printer) {
        db.withTransaction {
            db.printers().delete(p)
            ensurePrinters()
            defaultPrinter()?.let { db.printJobs().move(p.id, it.id) }
        }
        defaultPrinter()?.let { d -> settings.update { it.copy(printerName = d.name, params = it.params.copy(printerWatts = d.watts)) } }
    }

    suspend fun recordJob(j: PrintJob): Long {
        val printer = if (j.printerId > 0) j.printerId else defaultPrinter()?.id ?: 0
        return db.printJobs().insert(j.copy(printerId = printer))
    }

    suspend fun deleteJob(j: PrintJob) = db.printJobs().delete(j)

    // ---------- Coleções ----------
    suspend fun saveCollection(c: ProjectCollection): Long = db.collections().upsert(c)
    suspend fun deleteCollection(c: ProjectCollection) = db.withTransaction {
        db.collections().detachProjects(c.id); db.collections().delete(c)
    }

    // ---------- Orçamentos ----------
    suspend fun saveQuote(q: Quote): Long = db.quotes().upsert(q.copy(updatedAt = System.currentTimeMillis()))
    suspend fun deleteQuote(q: Quote) = db.quotes().delete(q)

    /** Baixa de estoque quando o pedido é produzido. Retorna gramas descontados por filamento. */
    suspend fun deductStock(q: Quote): Map<Long, Double> {
        if (q.stockDeducted) return emptyMap()
        val totals = mutableMapOf<Long, Double>()
        q.items().forEach { item ->
            item.gramsPerPiece.forEach { (k, g) ->
                // itens antigos guardavam o id do rolo; positivo = cor
                val key = if (item.byColor) k else -k
                totals[key] = (totals[key] ?: 0.0) + g * item.qty
            }
        }
        consumeByColor(totals)
        db.quotes().upsert(q.copy(stockDeducted = true, updatedAt = System.currentTimeMillis()))
        return totals
    }

    // ---------- Backup ----------
    suspend fun buildBackup(): BackupFile = BackupFile(
        settings = settings.current(),
        filaments = db.filaments().all(),
        colors = db.colors().all(),
        brands = db.brands().all(),
        collections = db.collections().all(),
        printers = db.printers().all(),
        printJobs = db.printJobs().all(),
        accessories = db.accessories().all(),
        projects = db.projects().all(),
        quotes = db.quotes().all(),
    )

    suspend fun backupJson(): String = AppJson.encodeToString(buildBackup())

    suspend fun writeBackup(uri: Uri) {
        val json = backupJson()
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray()) }
            ?: error("Não foi possível abrir o arquivo de backup")
    }

    /** Backup automático para o arquivo escolhido no Drive. */
    suspend fun autoBackupNow(): Result<Unit> {
        val s = settings.current()
        if (s.backupUri.isBlank()) return Result.failure(IllegalStateException("Nenhum arquivo de backup escolhido"))
        return runCatching { writeBackup(Uri.parse(s.backupUri)) }
            .onSuccess { settings.update { it.copy(lastBackupAt = System.currentTimeMillis(), lastBackupError = "") } }
            .onFailure { e -> settings.update { it.copy(lastBackupError = e.message ?: e.toString()) } }
    }

    /** Lê o backup: JSON puro ou um ZIP que contenha o JSON (ex.: baixado do Drive como .zip). */
    fun parseBackup(bytes: ByteArray, fileName: String): BackupFile {
        fun fromJson(text: String): BackupFile? = runCatching {
            AppJson.decodeFromString<BackupFile>(text.trimStart('\uFEFF', ' ', '\n', '\r', '\t'))
        }.getOrNull()?.takeIf { it.app == "calc3d" }

        val isZip = bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (!isZip) {
            return fromJson(bytes.decodeToString())
                ?: error("“$fileName” não é um backup da Calculadora 3D. Escolha o arquivo calc3d-backup.json.")
        }
        val tmp = File.createTempFile("restore", ".zip", ctx.cacheDir)
        try {
            tmp.writeBytes(bytes)
            ZipFile(tmp).use { zip ->
                zip.entries().asSequence().filter { !it.isDirectory && it.name.endsWith(".json", true) }.forEach { e ->
                    fromJson(zip.getInputStream(e).use { it.readBytes().decodeToString() })?.let { return it }
                }
            }
        } catch (e: java.util.zip.ZipException) {
            // não é um ZIP válido; cai na mensagem abaixo
        } finally {
            tmp.delete()
        }
        error("“$fileName” é um arquivo compactado (ZIP, 3MF ou planilha do Excel), não um backup. " +
            "Escolha o arquivo calc3d-backup.json.")
    }

    /** Backup de antes da versão 2: completa a origem dos projetos nas coleções. */
    private fun upgraded(b: BackupFile): BackupFile {
        if (b.version >= 2) return b
        val linked = b.collections.filter { it.sourceUrl.isNotBlank() }.map { it.id }.toSet()
        return b.copy(projects = b.projects.map { CollectionSync.withLegacyOrigin(it, linked) })
    }

    private fun readBackup(uri: Uri): BackupFile {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Não foi possível ler o arquivo")
        val name = runCatching { com.calc3d.app.util.ThreeMfImporter.displayName(ctx, uri) }.getOrDefault("arquivo")
        return upgraded(parseBackup(bytes, name))
    }

    /**
     * Adiciona os itens do arquivo ao que já existe, sem apagar nada e sem mexer nas configurações.
     * Itens iguais (mesma marca/material/cor, mesmo acessório, mesmo projeto) são ignorados.
     */
    suspend fun mergeBackup(uri: Uri): MergeResult {
        val b = readBackup(uri)
        var skipped = 0
        fun key(vararg v: String) = v.joinToString("|") { it.trim().lowercase() }
        return db.withTransaction {
            // cores do arquivo -> cores locais (mesmo material/acabamento/nome)
            val local = db.colors().all().associateBy { it.key() }.toMutableMap()
            val colorMap = b.colors.associate { c ->
                c.id to (local[c.key()]?.id ?: db.colors().upsert(c.copy(id = 0)).also { id -> local[c.key()] = c.copy(id = id) })
            }
            fun rollKey(f: Filament) = key(f.brand, f.material, f.colorName, f.pricePerKg.toString(), f.purchasedAt.toString())
            val fKeys = db.filaments().all().map { rollKey(it) }.toMutableSet()
            val newF = b.filaments.filter { fKeys.add(rollKey(it)) || run { skipped++; false } }
            newF.forEach { db.filaments().upsert(it.copy(id = 0, colorId = colorMap[it.colorId] ?: 0)) }
            val bKeys = db.brands().all().map { key(it.name) }.toMutableSet()
            b.brands.filter { bKeys.add(key(it.name)) }.forEach { db.brands().insert(it.copy(id = 0)) }

            val aKeys = db.accessories().all().map { key(it.name) }.toMutableSet()
            val newA = b.accessories.filter { aKeys.add(key(it.name)) || run { skipped++; false } }
            newA.forEach { db.accessories().upsert(it.copy(id = 0)) }

            val localCol = db.collections().all()
            val colMap = b.collections.associate { c ->
                c.id to (CollectionSync.matching(localCol, c)?.id ?: db.collections().upsert(c.copy(id = 0)))
            }
            val localPr = db.printers().all().associateBy { key(it.name) }.toMutableMap()
            val prMap = b.printers.associate { p ->
                p.id to (localPr[key(p.name)]?.id ?: db.printers().upsert(p.copy(id = 0, isDefault = false)).also { id -> localPr[key(p.name)] = p.copy(id = id) })
            }
            val jKeys = db.printJobs().all().map { key(it.name, it.createdAt.toString()) }.toMutableSet()
            b.printJobs.filter { jKeys.add(key(it.name, it.createdAt.toString())) }
                .forEach { db.printJobs().insert(it.copy(id = 0, printerId = prMap[it.printerId] ?: 0)) }
            val pKeys = db.projects().all().map { key(it.name, it.createdAt.toString()) }.toMutableSet()
            val newP = b.projects.filter { pKeys.add(key(it.name, it.createdAt.toString())) || run { skipped++; false } }
            newP.forEach { db.projects().upsert(it.copy(id = 0, collectionId = colMap[it.collectionId] ?: 0)) }

            val qKeys = db.quotes().all().map { key(it.clientName, it.createdAt.toString()) }.toMutableSet()
            val newQ = b.quotes.filter { qKeys.add(key(it.clientName, it.createdAt.toString())) || run { skipped++; false } }
            newQ.forEach { db.quotes().upsert(it.copy(id = 0)) }

            MergeResult(newF.size, newA.size, newP.size, newQ.size, skipped)
        }.also { ensureColors() }
    }

    suspend fun restoreBackup(uri: Uri) {
        val b = readBackup(uri)
        val keep = settings.current()
        db.withTransaction {
            db.filaments().clear(); db.colors().clear(); db.brands().clear(); db.collections().clear()
            db.printers().clear(); db.printJobs().clear()
            db.collections().insertAll(b.collections)
            db.printers().insertAll(b.printers)
            db.printJobs().insertAll(b.printJobs)
            db.accessories().clear(); db.projects().clear(); db.quotes().clear()
            db.colors().insertAll(b.colors)
            db.brands().insertAll(b.brands)
            db.filaments().insertAll(b.filaments)
            db.accessories().insertAll(b.accessories)
            db.projects().insertAll(b.projects)
            db.quotes().insertAll(b.quotes)
        }
        // mantém o arquivo de backup configurado neste aparelho
        settings.replace(b.settings.copy(backupUri = keep.backupUri, backupFileLabel = keep.backupFileLabel, seeded = true))
        ensurePrinters()
        ensureColors()
    }

    // ---------- CSV ----------
    private fun csv(v: Any?): String {
        val s = v?.toString() ?: ""
        return if (s.contains(';') || s.contains('"') || s.contains('\n')) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }
    private fun num(d: Double) = String.format(Locale("pt", "BR"), "%.2f", d)
    private val df = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR"))

    suspend fun projectsCsv(): String = buildString {
        appendLine("ID;Data;Tipo;Nome;Descrição;URL MakerWorld;Peças;Gramas;Horas;Custo unitário;Preço unitário;Lucro unitário")
        db.projects().all().sortedByDescending { it.updatedAt }.forEach { p ->
            appendLine(listOf(p.id, df.format(Date(p.updatedAt)), if (p.isTray) "Bandeja" else "Unitária", p.name,
                p.description, p.makerWorldUrl, p.pieces, num(p.grams), num(p.hours), num(p.unitCost),
                num(p.unitPrice), num(p.unitPrice - p.unitCost)).joinToString(";") { csv(it) })
        }
    }

    suspend fun quotesCsv(): String = buildString {
        appendLine("ID;Data;Cliente;Telefone;Status;Itens;Frete;Total")
        db.quotes().all().sortedByDescending { it.updatedAt }.forEach { q ->
            val t = QuoteMath.totals(q, settings.current())
            appendLine(listOf(q.id, df.format(Date(q.createdAt)), q.clientName, q.clientPhone, q.status.label,
                q.items().joinToString(" + ") { "${it.qty}x ${it.name}" },
                num(q.shipping), num(t.total)).joinToString(";") { csv(it) })
        }
    }

    // ---------- Histórico da planilha / Access ----------
    suspend fun importHistory(): Int {
        val text = ctx.assets.open("historico.json").use { it.readBytes().decodeToString() }
        val rows = AppJson.decodeFromString<List<HistoryRow>>(text)
        val existing = db.projects().all().filter { it.imported }.map { it.name + it.createdAt }.toSet()
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        val list = rows.mapNotNull { r ->
            val ts = runCatching { parser.parse(r.date)!!.time }.getOrDefault(System.currentTimeMillis())
            if ((r.name + ts) in existing) return@mapNotNull null
            val url = Regex("https?://\\S*makerworld\\S*").find(r.description)?.value ?: ""
            Project(
                name = r.name, description = if (url.isNotEmpty()) "" else r.description, makerWorldUrl = url,
                isTray = r.type.startsWith("Bandeja"), pieces = r.qty, unitCost = r.unitCost,
                unitPrice = r.unitPrice, imported = true, tags = "histórico", createdAt = ts, updatedAt = ts,
            )
        }
        db.projects().insertAll(list)
        return list.size
    }
}

data class QuoteTotals(
    val subtotal: Double, val cost: Double, val discountPct: Double, val discount: Double,
    val shipping: Double, val total: Double, val profit: Double, val pieces: Int,
)

object QuoteMath {
    fun totals(q: Quote, s: AppSettings): QuoteTotals {
        val items = q.items()
        val pieces = items.sumOf { it.qty }
        val subtotal = items.sumOf { it.unitPrice * it.qty }
        val cost = items.sumOf { it.unitCost * it.qty }
        // orçamentos não têm desconto
        val pct = 0.0
        val discount = 0.0
        val total = CostEngine.roundPrice(subtotal, s.rounding) + q.shipping
        return QuoteTotals(subtotal, cost, pct, discount, q.shipping, total, total - q.shipping - cost, pieces)
    }
}

/** Para quem usa AccessoryUse a partir do cadastro. */
fun Accessory.use() = AccessoryUse(name, cost)
