package com.calc3d.app.domain

import org.w3c.dom.Element
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.xml.parsers.DocumentBuilderFactory

/** Item da nota. value = peso do item no rateio do total (não precisa somar o total da nota). */
data class DanfeItem(val description: String, val unit: String, val qty: Double, val value: Double)

data class Danfe(
    val number: String,
    val issuer: String,
    /** Textos do emitente onde a marca pode aparecer (razão social, fantasia, site). */
    val issuerText: String,
    /** 0 = data não encontrada */
    val issuedAt: Long,
    /** Valor total da nota: já com frete, seguro, impostos cobrados e desconto. */
    val total: Double,
    val items: List<DanfeItem>,
    /** Aviso quando a leitura pode estar incompleta. */
    val warning: String? = null,
)

/** Rolos sugeridos a partir de um item da nota (editáveis antes de salvar). */
data class RollDraft(
    val description: String,
    val value: Double,
    val include: Boolean,
    val rolls: Int,
    val spoolG: Double,
    val brand: String,
    val material: String,
    val finish: String,
    val colorName: String,
    val hex: String,
)

class DanfeException(message: String) : Exception(message)

/** Lê a nota de compra: XML da NF-e (exato) ou o texto do PDF da DANFE. */
object DanfeParser {

    // ---------- XML ----------

    fun parseXml(bytes: ByteArray): Danfe {
        // NF-e nunca usa DOCTYPE; recusar evita entidades externas
        if (String(bytes, Charsets.ISO_8859_1).contains("<!DOCTYPE", true)) throw DanfeException("Este XML não é de uma NF-e.")
        val doc = runCatching {
            DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(bytes.inputStream())
        }.getOrElse { throw DanfeException("O arquivo XML está incompleto ou danificado.") }
        val inf = doc.getElementsByTagNameNS("*", "infNFe").item(0) as? Element
            ?: throw DanfeException("Este XML não é de uma NF-e.")
        val ide = inf.child("ide")
        val emit = inf.child("emit")
        val tot = inf.child("total")?.child("ICMSTot")
        val items = inf.children("det").mapNotNull { det ->
            val p = det.child("prod") ?: return@mapNotNull null
            val imp = det.child("imposto")
            val icms = imp?.child("ICMS")?.children()?.firstOrNull()
            // indTot = 0: item não compõe o total da nota
            val value = (if (p.text("indTot") == "0") 0.0 else p.num("vProd")) - p.num("vDesc") + p.num("vFrete") +
                p.num("vSeg") + p.num("vOutro") + (icms?.num("vICMSST") ?: 0.0) + (icms?.num("vFCPST") ?: 0.0) +
                (imp?.child("IPI")?.child("IPITrib")?.num("vIPI") ?: 0.0) + (imp?.child("II")?.num("vII") ?: 0.0)
            DanfeItem(p.text("xProd"), p.text("uCom"), p.num("qCom"), value.coerceAtLeast(0.0))
        }
        if (items.isEmpty()) throw DanfeException("Não encontrei produtos nesta nota.")
        val name = emit?.text("xNome").orEmpty()
        val fant = emit?.text("xFant").orEmpty()
        return Danfe(
            number = ide?.text("nNF").orEmpty(), issuer = fant.ifBlank { name }, issuerText = "$fant\n$name",
            issuedAt = ide?.text("dhEmi")?.let { d -> runCatching { OffsetDateTime.parse(d).toInstant().toEpochMilli() }.getOrNull() } ?: 0L,
            total = tot?.num("vNF")?.takeIf { it > 0 } ?: items.sumOf { it.value }, items = items,
        )
    }

    private fun Element.children(name: String? = null): List<Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }.filter { name == null || it.localName == name }
    private fun Element.child(name: String) = children(name).firstOrNull()
    private fun Element.text(name: String) = child(name)?.textContent?.trim().orEmpty()
    private fun Element.num(name: String) = text(name).toDoubleOrNull() ?: 0.0

    // ---------- PDF ----------

    private const val N = "\\d[\\d.]*(?:,\\d+)?"
    /** [código] descrição | NCM | CST/CSOSN | CFOP | unidade | quantidade | valores... */
    private val row = Regex("^(.*?)\\s*\\b(\\d{8}|\\d{4}\\.\\d{2}\\.\\d{2})\\s+\\d(?:[\\s/]?\\d){1,3}\\s+(\\d\\.?\\d{3})\\s+([A-Za-z]\\S*)\\s+($N)((?:\\s+$N)+)")
    private val sectionEnd = Regex("DADOS ADICIONAIS|INFORMA[CÇ][OÕ]ES COMPLEMENTARES|C[AÁ]LCULO DO ISSQN|RESERVADO AO FISCO|RECEBEMOS DE|IDENTIFICA[CÇ][AÃ]O DO EMITENTE", RegexOption.IGNORE_CASE)
    private val noise = Regex("\\b(GTIN|EAN|CCLASSTRIB|BC IBS|IBS|CBS|CEST|FCI|PEDIDO|LOTE)\\b.*", RegexOption.IGNORE_CASE)
    private val date = Regex("\\b(\\d{2}/\\d{2}/\\d{4})\\b")

    private fun br(s: String): Double =
        (if (s.contains(',')) s.replace(".", "").replace(',', '.') else s).toDoubleOrNull() ?: 0.0

    /** text: linhas do PDF em ordem de leitura (de cima para baixo, da esquerda para a direita). */
    fun parsePdfText(text: String): Danfe {
        val lines = text.lines().map { it.replace('\u00A0', ' ').trim() }.filter { it.isNotBlank() }
        val flat = lines.joinToString("\n")
        if (lines.isEmpty()) throw DanfeException("Este PDF não tem texto (é uma imagem). Use o XML da nota.")
        val items = mutableListOf<DanfeItem>()
        var open = false
        for (l in lines) {
            val m = row.find(l)
            if (m != null) {
                val qty = br(m.groupValues[5])
                val nums = m.groupValues[6].trim().split(Regex("\\s+")).map(::br)
                // total do item = quantidade x unitário (algumas notas têm coluna de desconto no meio)
                val expected = qty * nums[0]
                val total = nums.drop(1).firstOrNull { Math.abs(it - expected) <= 0.02 } ?: nums.getOrNull(1) ?: expected
                val desc = m.groupValues[1].let { d -> d.substringAfter(' ', d) }
                items += DanfeItem(desc.trim(), m.groupValues[4], qty, total)
                open = true
            } else if (open) {
                if (sectionEnd.containsMatchIn(l)) { open = false; continue }
                // descrição quebrada em mais de uma linha
                val extra = l.replace(noise, "").trim()
                if (extra.any { it.isLetter() } && extra.length > 2) {
                    items[items.lastIndex] = items.last().let { it.copy(description = it.description + " " + extra) }
                }
            }
        }
        if (items.isEmpty()) throw DanfeException("Não consegui ler os produtos deste PDF. Use o XML da nota.")

        // chave de acesso: UF(2) AAMM(4) CNPJ(14) modelo(2) série(3) número(9)...
        val key = Regex("(?:\\d{4}\\s?){10}\\d{4}").find(flat)?.value?.filter(Char::isDigit)?.takeIf { it.length == 44 }
        val number = key?.substring(25, 34)?.trimStart('0')
            ?: Regex("N[ºo°.]*\\s*([\\d.]{3,})").find(flat)?.groupValues?.get(1)?.filter(Char::isDigit)?.trimStart('0').orEmpty()
        val issuer = Regex("RECEBEMOS DE\\s+(.+?)\\s+OS PRODUTOS", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(flat)?.groupValues?.get(1)?.replace('\n', ' ').orEmpty()
        val afterIssue = Regex("DATA (?:DA |DE )?EMISS", RegexOption.IGNORE_CASE).find(flat)?.let { flat.substring(it.range.last) }
        val issued = date.find(afterIssue ?: flat)?.groupValues?.get(1)?.let { d ->
            runCatching {
                LocalDate.parse(d, DateTimeFormatter.ofPattern("dd/MM/yyyy")).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }.getOrNull()
        } ?: 0L

        val sum = items.sumOf { it.value }
        val products = amountUnder(lines, "TOTAL DOS PRODUTOS")
        val total = amountUnder(lines, "TOTAL DA NOTA")
        val warning = when {
            total == null -> "Não encontrei o total da nota: informe o valor pago."
            products == null || Math.abs(products - sum) > 0.05 ->
                "Os itens lidos não fecham com o total dos produtos da nota. Confira a lista ou use o XML."
            else -> null
        }
        return Danfe(number, issuer, flat.substringBefore("DESTINAT"), issued, total ?: sum, items, warning)
    }

    /** Valor abaixo do rótulo que fica no fim da linha (último número da linha de valores). */
    private fun amountUnder(lines: List<String>, label: String): Double? {
        val i = lines.indexOfFirst { it.contains(label, true) }
        if (i < 0) return null
        val money = Regex("\\d[\\d.]*,\\d{2}(?!\\d)")
        return (listOf(lines[i].substring(lines[i].indexOf(label, ignoreCase = true))) + lines.drop(i + 1).take(2))
            .firstNotNullOfOrNull { money.findAll(it).lastOrNull() }?.value?.let(::br)
    }

    // ---------- rateio ----------

    /** Divide o total entre os itens, em proporção ao valor de cada um, fechando nos centavos. */
    fun allocate(total: Double, values: List<Double>): List<Double> {
        if (values.isEmpty()) return emptyList()
        val sum = values.sum()
        val cents = Math.round(total * 100)
        val exact = values.map { if (sum > 0) cents * it / sum else cents.toDouble() / values.size }
        val out = exact.map { Math.floor(it + 1e-6).toLong() }.toMutableList()
        val left = (cents - out.sum()).toInt()
        exact.indices.sortedByDescending { exact[it] - out[it] }.take(left.coerceAtLeast(0)).forEach { out[it] = out[it] + 1 }
        return out.map { it / 100.0 }
    }

    // ---------- itens -> rolos ----------

    private fun words(s: String) = ColorNames.normalize(s).split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

    /** Marca citada por palavras inteiras, ou grudada em uma só (site da loja). "F3D" é a Filamentos 3D Brasil. */
    private fun brandIn(text: String, brands: List<String>): String? {
        val w = words(text)
        val joined = " " + w.joinToString(" ") + " "
        val b = brands.filter { words(it).joinToString("").length >= 3 }.sortedByDescending { it.length }
            .firstOrNull { b -> joined.contains(" " + words(b).joinToString(" ") + " ") || words(b).joinToString("") in w }
        return if (b.equals("F3D", true)) "Filamentos 3D Brasil" else b
    }

    private val fillers = setOf("filamento", "filamentos", "filament", "premium", "basic", "plus", "pro", "impressora", "impressoras",
        "impressao", "3d", "para", "de", "cor", "rolo", "carretel")
    private val extraHex = mapOf("granito" to "#8A8A86", "nude" to "#E3BFA5")

    /** Tira do texto marca, material, acabamento, peso e palavras genéricas: o que sobra é a cor. */
    private fun colorWords(segment: String, brandWords: Set<String>): String =
        segment.replace(Regex("\\d+(?:[.,]\\d+)?\\s?(?:kg|g|mm)\\b", RegexOption.IGNORE_CASE), " ")
            .split(Regex("[\\s/|,()+-]+")).filter { t ->
                val n = ColorNames.normalize(t)
                n.isNotEmpty() && n !in fillers && n !in brandWords &&
                    Materials.detectMaterial(t) == null && Materials.detectFinish(t) == null
            }.joinToString(" ")

    private fun colorName(desc: String, brand: String?): String {
        val bw = (words(brand.orEmpty()) + words(brand.orEmpty()).joinToString("") + "f3d").toSet()
        val raw = desc.split(Regex("\\s+[-–|]\\s+"))
        val segs = raw.map { colorWords(it, bw) }.filter { it.isNotBlank() }
        val text = segs.lastOrNull { ColorNames.find(it) != null } ?: segs.lastOrNull()
            ?: raw.last().trim().takeIf { raw.size > 1 } ?: return ""
        // nome ou sinônimo exato da paleta ("Black" -> "Preto"); senão mantém o nome comercial
        val n = ColorNames.normalize(text)
        ColorNames.palette.firstOrNull { c -> ColorNames.normalize(c.name) == n || c.aliases.any { ColorNames.normalize(it) == n } }
            ?.let { return it.name }
        if (raw.size == 1 && text.split(' ').size > 3) ColorNames.find(text)?.let { return it.name }
        return text.lowercase().replaceFirstChar { it.uppercase() }
    }

    private fun hexFor(name: String): String = ColorNames.find(name)?.hex ?: extraHex[ColorNames.normalize(name)] ?: "#9E9E9E"

    fun drafts(d: Danfe, userBrands: List<String> = emptyList()): List<RollDraft> {
        val brands = (userBrands + BoxLabelParser.knownBrands).distinctBy { ColorNames.normalize(it) }
        val storeBrand = brandIn(d.issuerText, brands)
        return d.items.map { item ->
            val desc = item.description
            val material = Materials.detectMaterial(desc)
            val labelWeight = BoxLabelParser.parse(desc).weightG
            val weight = labelWeight ?: 1000.0
            val unit = ColorNames.normalize(item.unit)
            val byKg = unit.startsWith("kg") || unit.startsWith("quilo")
            val brand = brandIn(desc, brands) ?: storeBrand
            val color = colorName(desc, brand)
            RollDraft(
                description = desc, value = item.value,
                // bicos, peças etc. na mesma nota ficam desmarcados (e levam a parte deles dos custos)
                include = words(desc).any { it.startsWith("filament") } || (material != null && labelWeight != null),
                rolls = Math.round(if (byKg) item.qty * 1000 / weight else item.qty).toInt().coerceIn(1, 99),
                spoolG = weight, brand = brand ?: d.issuer, material = material ?: "PLA",
                finish = Materials.detectFinish(desc) ?: Materials.STANDARD, colorName = color, hex = hexFor(color),
            )
        }
    }
}
