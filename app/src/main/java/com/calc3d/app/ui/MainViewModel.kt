package com.calc3d.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.calc3d.app.data.Accessory
import com.calc3d.app.data.AppSettings
import com.calc3d.app.data.Brand
import com.calc3d.app.data.CollectionOrigin
import com.calc3d.app.data.CollectionSync
import com.calc3d.app.data.placedIn
import com.calc3d.app.data.ColorChange
import com.calc3d.app.data.clientNotes
import com.calc3d.app.data.colorChanges
import com.calc3d.app.data.customVersion
import com.calc3d.app.data.keepingLocal
import com.calc3d.app.data.versionsWithOriginal
import com.calc3d.app.data.withItem
import com.calc3d.app.data.ColorStock
import com.calc3d.app.data.ColorSummary
import com.calc3d.app.data.Filament
import com.calc3d.app.data.FilamentColor
import com.calc3d.app.data.AppJson
import com.calc3d.app.data.Project
import com.calc3d.app.data.Printer
import com.calc3d.app.data.PrintJob
import com.calc3d.app.data.PrinterStats
import com.calc3d.app.data.ProjectCollection
import com.calc3d.app.data.ProjectVersion
import com.calc3d.app.data.versionsToJson
import kotlinx.serialization.encodeToString
import com.calc3d.app.data.Quote
import com.calc3d.app.data.QuoteItem
import com.calc3d.app.data.QuoteStatus
import com.calc3d.app.data.Repository
import com.calc3d.app.data.toJson
import com.calc3d.app.data.use
import com.calc3d.app.domain.AccessoryUse
import com.calc3d.app.domain.CalcInput
import com.calc3d.app.domain.CalcResult
import com.calc3d.app.domain.CostEngine
import com.calc3d.app.domain.withPracticedPrice
import com.calc3d.app.domain.CostParams
import com.calc3d.app.domain.FilamentMode
import com.calc3d.app.domain.FilamentUse
import com.calc3d.app.domain.PrintMode
import com.calc3d.app.domain.BoxLabelParser
import com.calc3d.app.domain.Danfe
import com.calc3d.app.domain.DanfeException
import com.calc3d.app.domain.DanfeParser
import com.calc3d.app.domain.LabelGuess
import com.calc3d.app.domain.RollDraft
import com.calc3d.app.domain.Materials
import com.calc3d.app.domain.ColorNames
import com.calc3d.app.util.DanfeReader
import com.calc3d.app.util.LabelScanner
import com.calc3d.app.util.BackupWorker
import com.calc3d.app.util.ColorMatch
import com.calc3d.app.util.ThreeMfImporter
import com.calc3d.app.util.ThreeMfInfo
import com.calc3d.app.util.parseHours
import com.calc3d.app.ui.components.hmLabel
import com.calc3d.app.util.toNum
import com.calc3d.app.util.trimNum
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Estado editável da calculadora (textos como digitados). */
data class CalcState(
    val projectId: Long? = null,
    val name: String = "",
    val description: String = "",
    val url: String = "",
    val imageUrl: String = "",
    val mode: PrintMode = PrintMode.SINGLE,
    val grams: String = "",
    val hours: String = "",
    val pieces: String = "10",
    val singleGrams: String = "",
    val singleHours: String = "",
    val filamentMode: FilamentMode = FilamentMode.DEFAULT,
    /** ids das CORES escolhidas (grupos de cor) e gramas digitados por cor (modo por cor) */
    val selectedFilaments: List<Long> = emptyList(),
    val colorGrams: Map<Long, String> = emptyMap(),
    /** Cores trocadas: cor original do projeto -> cor do estoque usada no lugar. As listas acima guardam sempre a original. */
    val colorSwaps: Map<Long, ColorSwap> = emptyMap(),
    /** Trocas já gravadas na versão aberta (original -> nova), para saber se há troca por salvar. */
    val savedSwaps: Map<Long, Long> = emptyMap(),
    /** Cores gravadas no projeto aberto: só elas podem ser trocadas (as recém-adicionadas basta remover). */
    val projectColors: Set<Long> = emptySet(),
    /** Cores adicionadas à mão (gramas editáveis, podem ser removidas). */
    val manualColors: Set<Long> = emptySet(),
    val accessoryIds: Set<Long> = emptySet(),
    /** Itens avulsos (não cadastrados) deste cálculo: nome + valor por peça. */
    val extraAccessories: List<AccessoryUse> = emptyList(),
    /** null = usa os padrões das configurações */
    val params: CostParams? = null,
    /** Preço praticado por peça (vazio = sugerido) e os preços de filamento de quando ele foi definido. */
    val manualPrice: String = "",
    val priceBase: Map<Long, Double> = emptyMap(),
    /** Versões do projeto (Print Files) e a versão em edição. */
    val versions: List<ProjectVersion> = emptyList(),
    val selectedVersion: Long = 0,
    /** Coleção onde o projeto novo será salvo (0 = nenhuma). */
    val collectionId: Long = 0,
) {
    /** Projeto do portfólio com cores trocadas que ainda não foram salvas. */
    val hasUnsavedSwaps: Boolean get() = projectId != null && colorSwaps.mapValues { it.value.to } != savedSwaps

    /** Preenche as cores a partir de um cálculo salvo. */
    fun withColors(input: CalcInput): CalcState {
        val uses = input.filaments.filter { it.colorId > 0 }
        val swaps = uses.filter { it.originalColorId > 0 }.associate { it.originalColorId to ColorSwap(it.colorId, it.originalLabel) }
        return copy(
            selectedFilaments = uses.map { it.projectColorId }.distinct(),
            colorGrams = uses.groupBy { it.projectColorId }.mapValues { e -> e.value.sumOf { it.grams }.trimNum() },
            manualColors = uses.filter { it.manual }.map { it.projectColorId }.toSet(),
            colorSwaps = swaps, savedSwaps = swaps.mapValues { it.value.to },
            projectColors = uses.map { it.projectColorId }.toSet(),
        )
    }
}

/** Cor usada no lugar da original; o rótulo da original fica guardado para o caso de ela ser excluída. */
data class ColorSwap(val to: Long, val fromLabel: String)

sealed interface ScanState {
    data object Idle : ScanState
    data object Reading : ScanState
    data class Done(val guess: LabelGuess, val text: String) : ScanState
    data class Failed(val message: String) : ScanState
}

/** Leitura da nota de compra (XML ou PDF da DANFE). */
sealed interface DanfeState {
    data object Idle : DanfeState
    data object Reading : DanfeState
    /** duplicates: rolos já cadastrados com esta mesma nota */
    data class Done(val danfe: Danfe, val drafts: List<RollDraft>, val duplicates: Int) : DanfeState
    data class Failed(val message: String) : DanfeState
}

/** Leitura da tela "Slicing Result" do fatiador. */
sealed interface SlicerScan {
    data object Idle : SlicerScan
    data object Reading : SlicerScan
    /** colors: cor lida do quadradinho de cada filamento; suggested: cor cadastrada sugerida (id) */
    data class Done(val result: com.calc3d.app.domain.SlicerResult, val colors: List<String?>, val suggested: List<Long?>) : SlicerScan
    data class Failed(val message: String) : SlicerScan
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val repo = Repository(app)

    val settings: StateFlow<AppSettings> = repo.settings.flow.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val filaments: StateFlow<List<Filament>> = repo.filaments.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val colors: StateFlow<List<FilamentColor>> = repo.colors.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val brands: StateFlow<List<Brand>> = repo.brands.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val collections: StateFlow<List<ProjectCollection>> = repo.collections.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val printers: StateFlow<List<Printer>> = repo.printers.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val printJobs: StateFlow<List<PrintJob>> = repo.printJobs.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val printerStats: StateFlow<List<PrinterStats>> = combine(repo.printers, repo.printJobs) { p, j -> PrinterStats.of(p, j) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** Cores com seus rolos, estoque e preço médio ponderado. */
    val summaries: StateFlow<List<ColorSummary>> = combine(repo.colors, repo.filaments) { c, f -> ColorStock.summarize(c, f) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** Média do estoque de PLA (Padrão, Matte e Lite como um tipo só). */
    val stockAverage: StateFlow<Double?> = combine(repo.colors, repo.filaments) { c, f -> ColorStock.basePlaAverage(ColorStock.summarize(c, f)) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val accessories: StateFlow<List<Accessory>> = repo.accessories.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val projects: StateFlow<List<Project>> = repo.projects.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val quotes: StateFlow<List<Quote>> = repo.quotes.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _calc = MutableStateFlow(CalcState())
    val calc = _calc.asStateFlow()

    /** Mensagens curtas (snackbar). */
    private val _toast = MutableStateFlow<String?>(null)
    val toast = _toast.asStateFlow()
    fun toast(msg: String) { _toast.value = msg }
    fun toastShown() { _toast.value = null }

    /** URL do MakerWorld recebida via Compartilhar. */
    private val _sharedUrl = MutableStateFlow<String?>(null)
    val sharedUrl = _sharedUrl.asStateFlow()
    fun onSharedUrl(url: String?) { _sharedUrl.value = url }

    /** Arquivo 3MF lido, aguardando escolha da placa. */
    private val _pending3mf = MutableStateFlow<ThreeMfInfo?>(null)
    val pending3mf = _pending3mf.asStateFlow()
    fun dismiss3mf() { _pending3mf.value = null }

    init {
        viewModelScope.launch {
            repo.seedIfNeeded()
            BackupWorker.schedulePeriodic(app)
        }
    }

    // ---------- cálculo ----------
    /** Compara parâmetros ignorando o preço padrão quando ele vem da média do estoque. */
    private fun sameDefaults(a: CostParams, b: CostParams): Boolean {
        fun n(p: CostParams) = if (p.useStockAverage) p.copy(defaultPricePerKg = 0.0) else p
        return n(a) == n(b)
    }
    fun effectiveParams(s: CalcState = calc.value, st: AppSettings = settings.value) = s.params ?: st.params

    fun buildInput(s: CalcState = calc.value, st: AppSettings = settings.value, sums: List<ColorSummary> = summaries.value,
                   accs: List<Accessory> = accessories.value): CalcInput {
        val byId = sums.associateBy { it.color.id }
        val p = repo.defaultPrice(effectiveParams(s, st), ColorStock.basePlaAverage(sums))
        val uses = s.selectedFilaments.mapNotNull { id ->
            val swap = s.colorSwaps[id]?.takeIf { it.to in byId }
            byId[swap?.to ?: id]?.let { cs ->
                FilamentUse(colorId = cs.color.id, label = cs.color.label, colorHex = cs.color.hex,
                    pricePerKg = cs.pricePerKg ?: p.defaultPricePerKg, grams = s.colorGrams[id]?.toNum() ?: 0.0,
                    manual = id in s.manualColors, originalColorId = if (swap != null) id else 0,
                    originalLabel = swap?.let { byId[id]?.color?.label ?: it.fromLabel } ?: "")
            }
        }
        val input = CalcInput(
            mode = s.mode,
            grams = s.grams.toNum() ?: 0.0,
            hours = parseHours(s.hours) ?: 0.0,
            piecesPerTray = s.pieces.toNum()?.toInt() ?: 1,
            singleGrams = s.singleGrams.toNum() ?: 0.0,
            singleHours = parseHours(s.singleHours) ?: 0.0,
            filamentMode = if (uses.isEmpty()) FilamentMode.DEFAULT else s.filamentMode,
            filaments = uses,
            accessories = accs.filter { it.id in s.accessoryIds }.map { it.use() } + s.extraAccessories,
            params = p,
        ).withPracticedPrice(s.manualPrice.toNum())
        // mantém a referência de quando o preço foi definido; cor nova entra com o preço de agora
        return input.copy(priceBase = input.priceBase.mapValues { (k, v) -> s.priceBase[k] ?: v })
    }

    /** Calculadora: define o preço praticado. */
    fun setCalcPrice(text: String) = _calc.update {
        it.copy(manualPrice = text, priceBase = buildInput(it.copy(manualPrice = text, priceBase = emptyMap())).priceBase)
    }

    /** Preço sugerido de um projeto (sem detalhes de cálculo: custo + margem padrão). */
    fun suggestedPrice(p: Project): Double = p.input()?.let { CostEngine.calculate(it).suggestedPrice }
        ?: (p.unitCost * (1 + settings.value.params.margin))

    /** Preço praticado definido no projeto; null = segue o sugerido. */
    fun practicedPrice(p: Project): Double? {
        val input = p.input() ?: return p.unitPrice.takeIf { it > 0 && kotlin.math.abs(it - suggestedPrice(p)) > 0.005 }
        return input.manualUnitPrice?.takeIf { it > 0 }
    }

    /** Portfólio: define o preço praticado do projeto (da versão em uso). null = volta ao sugerido. */
    fun setPracticedPrice(id: Long, price: Double?) = viewModelScope.launch {
        val p = repo.db.projects().get(id) ?: return@launch
        val input = p.input()?.let { resolveNow(it).withPracticedPrice(price) }
        if (input == null) repo.saveProject(p.copy(unitPrice = price?.takeIf { it > 0 } ?: suggestedPrice(p)))
        else {
            val r = CostEngine.calculate(input)
            repo.saveProject(p.copy(inputJson = AppJson.encodeToString(input), unitCost = r.unitCost, unitPrice = r.unitPrice,
                versionsJson = withCurrentStored(p.versions(), p.selectedVersion, input).versionsToJson()))
        }
        // projeto aberto na calculadora: leva o preço sem perder o que foi editado lá
        _calc.update {
            if (it.projectId != id || it.selectedVersion != p.selectedVersion) it
            else it.copy(manualPrice = price?.takeIf { v -> v > 0 }?.trimNum() ?: "", priceBase = input?.priceBase ?: emptyMap())
        }
        changed()
    }

    val result: StateFlow<CalcResult> = combine(calc, settings, summaries, accessories) { s, st, f, a ->
        CostEngine.calculate(buildInput(s, st, f, a))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, CostEngine.calculate(CalcInput()))

    fun edit(transform: (CalcState) -> CalcState) = _calc.update(transform)

    fun editParams(transform: (CostParams) -> CostParams) =
        _calc.update { it.copy(params = transform(effectiveParams(it))) }

    fun resetParams() = _calc.update { it.copy(params = null) }

    /** Liga/desliga a média PLA do estoque como filamento padrão (preferência salva e cálculo atual). */
    fun setStockAverage(on: Boolean) = viewModelScope.launch {
        repo.settings.update { it.copy(params = it.params.copy(useStockAverage = on,
            defaultPricePerKg = it.params.defaultPricePerKg.takeIf { v -> v > 0 } ?: com.calc3d.app.domain.FALLBACK_PRICE_PER_KG)) }
        _calc.update { st -> st.params?.let { st.copy(params = it.copy(useStockAverage = on)) } ?: st }
        repo.recalcProjects(); changed()
    }

    /** Valor do campo Filamento padrão. Vazio = R$ 90,00 (preenchido automaticamente). */
    fun setDefaultPrice(v: Double?) = viewModelScope.launch {
        val price = v?.takeIf { it > 0 } ?: com.calc3d.app.domain.FALLBACK_PRICE_PER_KG
        repo.settings.update { it.copy(params = it.params.copy(defaultPricePerKg = price)) }
        _calc.update { st -> st.params?.let { st.copy(params = it.copy(defaultPricePerKg = price)) } ?: st }
        repo.recalcProjects(); changed()
    }

    fun saveParamsAsDefault() {
        val p = calc.value.params ?: return
        viewModelScope.launch {
            repo.settings.update { it.copy(params = p) }
            _calc.update { it.copy(params = null) }
            toast("Parâmetros salvos como padrão")
        }
    }

    /** Adiciona uma cor à mão (ou soma gramas se já estiver no projeto). */
    fun addManualColor(id: Long, grams: Double = 0.0) = _calc.update {
        val had = id in it.selectedFilaments
        val g = (it.colorGrams[id]?.toNum() ?: 0.0) + grams
        it.copy(selectedFilaments = if (had) it.selectedFilaments else it.selectedFilaments + id,
            colorGrams = it.colorGrams + (id to (if (g > 0) g.trimNum() else "")),
            manualColors = if (had) it.manualColors else it.manualColors + id,
            filamentMode = FilamentMode.PER_COLOR)
    }
    fun setManualGrams(id: Long, text: String) = _calc.update {
        if (id in it.manualColors) it.copy(colorGrams = it.colorGrams + (id to text)) else it
    }
    /** Grava de uma vez os gramas das cores manuais (edição do total de plástico). */
    fun setManualGrams(grams: Map<Long, String>) = _calc.update {
        it.copy(colorGrams = it.colorGrams + grams.filterKeys { id -> id in it.manualColors })
    }
    fun removeManualColor(id: Long) = _calc.update {
        if (id !in it.manualColors) it else it.copy(selectedFilaments = it.selectedFilaments - id,
            colorGrams = it.colorGrams - id, manualColors = it.manualColors - id,
            colorSwaps = it.colorSwaps - id, savedSwaps = it.savedSwaps - id)
    }

    /** Usa outra cor do estoque no lugar de uma cor do projeto. Escolher a própria original desfaz a troca. */
    fun swapColor(original: Long, to: Long) = _calc.update {
        val label = summaries.value.firstOrNull { c -> c.color.id == original }?.color?.label
            ?: it.colorSwaps[original]?.fromLabel ?: ""
        it.copy(colorSwaps = if (to == original) it.colorSwaps - original else it.colorSwaps + (original to ColorSwap(to, label)))
    }

    /** Aplica o resultado lido da tela do fatiador: tempo e gramas por cor (como cores manuais). */
    fun applySlicerResult(hours: Double?, grams: Map<Long, Double>) {
        if (hours != null && hours > 0) _calc.update { it.copy(hours = com.calc3d.app.ui.components.hoursToText(hours)) }
        grams.forEach { (id, g) -> addManualColor(id, g) }
        toast("Fatiador: " + listOfNotNull(hours?.let { "tempo ${it.hmLabel()}" },
            "${grams.size} cor(es), ${grams.values.sum().toInt()} g").joinToString(" • "))
    }

    fun toggleFilament(id: Long) = _calc.update {
        val sel = if (id in it.selectedFilaments) it.selectedFilaments - id else it.selectedFilaments + id
        it.copy(selectedFilaments = sel,
            filamentMode = if (sel.isEmpty()) FilamentMode.DEFAULT
            else if (it.filamentMode == FilamentMode.DEFAULT) FilamentMode.AVERAGE else it.filamentMode)
    }

    fun addExtraAccessory(name: String, cost: Double) = _calc.update {
        it.copy(extraAccessories = it.extraAccessories + AccessoryUse(name.trim().ifBlank { "Item avulso" }, cost))
    }
    fun removeExtraAccessory(index: Int) = _calc.update {
        it.copy(extraAccessories = it.extraAccessories.filterIndexed { i, _ -> i != index })
    }

    fun toggleAccessory(id: Long) = _calc.update {
        it.copy(accessoryIds = if (id in it.accessoryIds) it.accessoryIds - id else it.accessoryIds + id)
    }

    fun newCalc() { _calc.value = CalcState() }

    /** Liga usos antigos (por rolo) à cor e aplica o preço médio atual. */
    fun resolveNow(input: CalcInput): CalcInput = repo.resolveInput(
        input, filaments.value.associateBy { it.id },
        summaries.value.mapNotNull { s -> s.pricePerKg?.let { s.color.id to it } }.toMap(),
        colors.value.associateBy { it.id },
        stockAverage.value,
    )

    fun loadProject(p: Project, asCopy: Boolean = false) {
        loadProjectInner(p, asCopy)
        // a versão em uso entra com o cálculo salvo do projeto, para nada dele se perder ao trocar de versão
        val versions = if (p.versions().isEmpty()) emptyList() else p.versionsWithOriginal(0)
        _calc.update { it.copy(versions = versions, selectedVersion = p.selectedVersion, collectionId = p.collectionId) }
    }

    private fun loadProjectInner(p: Project, asCopy: Boolean) {
        val input = p.input()?.let { resolveNow(it) }
        _calc.value = if (input == null) CalcState(
            projectId = if (asCopy) null else p.id, name = p.name, description = p.description,
            url = p.makerWorldUrl, imageUrl = p.imageUrl,
            mode = if (p.isTray) PrintMode.TRAY else PrintMode.SINGLE, pieces = p.pieces.toString(),
            grams = p.grams.trimNum(), hours = p.hours.trimNum(),
            manualPrice = practicedPrice(p)?.trimNum() ?: "",
        ) else CalcState(
            projectId = if (asCopy) null else p.id,
            name = if (asCopy) p.name + " (cópia)" else p.name,
            description = p.description, url = p.makerWorldUrl, imageUrl = p.imageUrl,
            mode = input.mode, grams = input.grams.trimNum(), hours = input.hours.trimNum(),
            pieces = input.piecesPerTray.toString(), singleGrams = input.singleGrams.trimNum(),
            singleHours = input.singleHours.trimNum(), filamentMode = input.filamentMode,
            accessoryIds = accessories.value.filter { a -> input.accessories.any { it.name == a.name } }.map { it.id }.toSet(),
            extraAccessories = input.accessories.filter { u -> accessories.value.none { it.name == u.name } },
            params = input.params.takeIf { sameDefaults(it, settings.value.params).not() },
            manualPrice = input.manualUnitPrice?.trimNum() ?: "", priceBase = input.priceBase,
        ).withColors(input)
    }

    fun saveProject(onSaved: (Long) -> Unit = {}) {
        val s = calc.value
        if (s.name.isBlank()) { toast("Informe o nome da peça"); return }
        viewModelScope.launch {
            val base = s.projectId?.let { repo.db.projects().get(it) }
            val input = buildInput()
            val versions = withCurrentStored(s.versions, s.selectedVersion, input)
            val p = repo.projectFromInput(base, s.name.trim(), s.description.trim(), s.url.trim(), s.imageUrl, input)
                .copy(versionsJson = versions.versionsToJson(), selectedVersion = if (versions.isEmpty()) 0 else s.selectedVersion)
                .placedIn(s.collectionId)
            val id = repo.saveProject(p)
            _calc.update { it.copy(versions = versions) }
            val realId = if (s.projectId != null) s.projectId else id
            _calc.update { it.copy(projectId = realId, savedSwaps = s.colorSwaps.mapValues { e -> e.value.to },
                projectColors = s.selectedFilaments.toSet()) }
            changed()
            toast(if (base == null) "Salvo no portfólio" else "Projeto atualizado")
            onSaved(realId)
        }
    }

    /** Cores trocadas na calculadora em relação ao projeto original. */
    fun calcColorChanges(): List<ColorChange> = buildInput().colorChanges()

    /** Nome sugerido para a versão personalizada: a versão de origem e as cores novas. */
    fun suggestedVersionTitle(): String {
        val s = calc.value
        val from = s.versions.firstOrNull { it.id == s.selectedVersion }?.takeIf { !it.custom }?.title
        val names = calcColorChanges().map { it.to.substringBeforeLast(" · ") }.distinct().joinToString(", ")
        return listOfNotNull(from, names.ifBlank { "Personalizado" }).joinToString(" • ")
    }

    /**
     * Guarda o cálculo atual como uma versão nova (Personalizado) do projeto aberto. As versões salvas e a versão em uso
     * no portfólio não mudam; a calculadora passa a editar a versão nova.
     */
    fun saveAsCustomVersion(title: String) {
        val s = calc.value
        val input = buildInput()
        viewModelScope.launch {
            val base = s.projectId?.let { repo.db.projects().get(it) } ?: run { toast("O projeto não está mais no portfólio"); return@launch }
            val now = System.currentTimeMillis()
            val stored = base.versionsWithOriginal(-now - 1)
            val v = customVersion(-now, title.trim().ifBlank { "Personalizado" }, base.imageUrl, input)
            repo.saveProject(base.copy(versionsJson = (stored + v).versionsToJson(),
                selectedVersion = if (base.versions().isEmpty()) stored.first().id else base.selectedVersion))
            _calc.update {
                it.copy(versions = it.versions.ifEmpty { stored } + v, selectedVersion = v.id,
                    savedSwaps = s.colorSwaps.mapValues { e -> e.value.to }, projectColors = s.selectedFilaments.toSet())
            }
            changed()
            toast("Versão “${v.title}” criada no portfólio")
        }
    }

    /** Portfólio: exclui uma versão personalizada. Se ela estava em uso, volta para outra versão do projeto. */
    fun deleteCustomVersion(p: Project, id: Long) = viewModelScope.launch {
        val left = p.versions().filter { it.id != id }
        val next = left.firstOrNull { !it.custom } ?: left.firstOrNull()
        if (p.selectedVersion != id || next == null) {
            repo.saveProject(p.copy(versionsJson = left.versionsToJson(), selectedVersion = if (next == null) 0 else p.selectedVersion))
        } else {
            val input = versionInput(p.input()?.let { resolveNow(it) }, next)
            val r = CostEngine.calculate(input)
            repo.saveProject(p.copy(versionsJson = left.versionsToJson(), selectedVersion = next.id, inputJson = AppJson.encodeToString(input),
                grams = CostEngine.totalGrams(input), hours = input.hours, isTray = input.mode == PrintMode.TRAY, pieces = r.pieces,
                unitCost = r.unitCost, unitPrice = r.unitPrice))
        }
        // aberta na calculadora: recarrega se era ela; senão só tira da lista, sem perder o que está sendo editado
        val c = calc.value
        if (c.projectId == p.id) {
            if (c.selectedVersion == id) repo.db.projects().get(p.id)?.let { loadProject(it) }
            else _calc.update { it.copy(versions = it.versions.filter { v -> v.id != id }) }
        }
        changed(); toast("Versão excluída")
    }

    fun deleteProject(p: Project) = viewModelScope.launch {
        repo.deleteProject(p); changed()
        if (calc.value.projectId == p.id) _calc.update { it.copy(projectId = null) }
    }

    fun updateProject(p: Project) = viewModelScope.launch { repo.saveProject(p); changed() }

    /**
     * Registra impressão(ões) do projeto com o que a impressora gastou ([used], total das impressões): desconta esse
     * filamento do estoque e soma tempo, custo e lucro nos contadores da impressora. O projeto não muda.
     */
    fun registerPrint(p: Project, printerId: Long, times: Int, used: com.calc3d.app.domain.PrintUsage) = viewModelScope.launch {
        val input = p.input()?.let { resolveNow(it) } ?: run { toast("Projeto sem detalhes de cálculo"); return@launch }
        val r = CostEngine.calculate(input)
        val n = maxOf(1, times)
        var missing = 0.0
        val grams = used.gramsByColor.filterValues { it > 0 }
        if (grams.isNotEmpty()) missing = repo.consumeByColor(grams)
        repo.recordJob(PrintJob(printerId = printerId, name = p.name, projectId = p.id, pieces = r.pieces * n,
            hours = used.hours, cost = CostEngine.actualCost(input, used, n), revenue = r.totalPrice * n))
        // insumos/acessórios: 1 unidade de cada por peça
        val short = repo.consumeAccessories(input.accessories.groupBy { it.name }.mapValues { (r.pieces * n).toDouble() * it.value.size })
        changed()
        toast("Impressão registrada" + (if (grams.isNotEmpty()) " • estoque −${Math.round(grams.values.sum())} g" else "") +
            (if (missing > 1) " (faltaram ${missing.toInt()} g)" else "") +
            if (short.isNotEmpty()) " • faltou: ${short.joinToString()}" else "")
    }

    fun savePrinter(p: Printer) = viewModelScope.launch { repo.savePrinter(p); changed() }
    fun deletePrinter(p: Printer) = viewModelScope.launch { repo.deletePrinter(p); changed() }
    fun deleteJob(j: PrintJob) = viewModelScope.launch { repo.deleteJob(j); changed() }

    // ---------- 3MF ----------
    fun open3mf(uri: Uri) = viewModelScope.launch {
        runCatching { withContext(Dispatchers.IO) { ThreeMfImporter.read(getApplication(), uri) } }
            .onSuccess { info ->
                if (!info.sliced) {
                    _calc.update { it.copy(name = it.name.ifBlank { info.title },
                        imageUrl = info.thumbnails.values.firstOrNull() ?: it.imageUrl,
                        url = it.url.ifBlank { info.designerUrl ?: "" }) }
                    toast("Arquivo sem fatiamento: fatie no Bambu Studio e exporte o .gcode.3mf para ler peso e tempo. Usei nome e imagem.")
                } else if (info.plates.size == 1) apply3mf(info, 0) else _pending3mf.value = info
            }
            .onFailure { toast("Não consegui ler o 3MF: ${it.message}") }
    }

    fun apply3mf(info: ThreeMfInfo, plateIdx: Int, asTray: Boolean? = null) {
        val plate = info.plates[plateIdx]
        val fils = summaries.value.filter { !it.color.archived }
        val chosen = matchColors(plate.filaments.map { Triple(it.type, it.colorHex, it.grams) })
        val tray = asTray ?: (plate.objectCount > 1)
        _calc.update {
            it.copy(
                name = it.name.ifBlank { info.title },
                imageUrl = plate.thumbnailPath ?: info.thumbnails.values.firstOrNull() ?: it.imageUrl,
                url = it.url.ifBlank { info.designerUrl ?: "" },
                grams = plate.weightG.trimNum(),
                hours = plate.hours.trimNum(),
                mode = if (tray) PrintMode.TRAY else PrintMode.SINGLE,
                pieces = if (tray) plate.objectCount.toString() else it.pieces,
                filamentMode = if (chosen.isNotEmpty()) FilamentMode.PER_COLOR else it.filamentMode,
                selectedFilaments = if (chosen.isNotEmpty()) chosen.keys.toList() else it.selectedFilaments,
                colorGrams = if (chosen.isNotEmpty()) chosen.mapValues { e -> e.value.trimNum() } else it.colorGrams,
                colorSwaps = if (chosen.isNotEmpty()) emptyMap() else it.colorSwaps,
                savedSwaps = if (chosen.isNotEmpty()) emptyMap() else it.savedSwaps,
                projectColors = if (chosen.isNotEmpty()) chosen.keys.toSet() else it.projectColors,
            )
        }
        _pending3mf.value = null
        val unmatched = if (fils.isEmpty() && plate.filaments.isNotEmpty()) " Cadastre suas cores em Filamentos para o custo por cor." else ""
        toast("Placa ${plate.index}: ${plate.weightG.trimNum()} g, ${plate.filaments.size} cor(es).$unmatched")
    }

    /** Associa cores do fatiador/MakerWorld (tipo, hex, gramas) às cores cadastradas mais parecidas. */
    fun matchColors(used: List<Triple<String, String, Double>>): Map<Long, Double> {
        val fils = summaries.value.filter { !it.color.archived }
        val chosen = linkedMapOf<Long, Double>()
        used.forEach { (type, hex, grams) ->
            val mat = Materials.split(type).first
            val candidates = fils.filter { it.color.material.equals(mat, true) }.ifEmpty { fils }
            candidates.minByOrNull { ColorMatch.distance(it.color.hex, hex) + if (it.stockG > 0) 0.0 else 60.0 }?.let { c ->
                chosen[c.color.id] = (chosen[c.color.id] ?: 0.0) + grams
            }
        }
        return chosen
    }

    // ---------- versões (Print Files) ----------

    /** Cálculo de uma versão: o que foi salvo nela, ou montado com os dados do MakerWorld + parâmetros do item. */
    fun versionInput(base: CalcInput?, v: ProjectVersion): CalcInput {
        v.input()?.let { return resolveNow(it) }
        val b = base ?: CalcInput(params = settings.value.params)
        val match = matchColors(v.filaments.map { Triple(it.type, it.color, it.grams) })
        val byId = summaries.value.associateBy { it.color.id }
        val uses = match.mapNotNull { (cid, g) ->
            byId[cid]?.let { cs -> FilamentUse(colorId = cid, label = cs.color.label, colorHex = cs.color.hex,
                pricePerKg = cs.pricePerKg ?: b.params.defaultPricePerKg, grams = g) }
        }
        return b.copy(
            grams = v.grams, hours = v.hours, manualUnitPrice = null, priceBase = emptyMap(),
            filamentMode = if (uses.isEmpty()) FilamentMode.DEFAULT else FilamentMode.PER_COLOR,
            filaments = uses,
        )
    }

    /** Preço praticado de cada versão do projeto (sem versões: só o do projeto). */
    fun versionPrices(p: Project): List<Double> {
        val versions = p.versions()
        if (versions.size < 2) return listOf(p.unitPrice)
        val base = p.input()
        return versions.map { if (it.id == p.selectedVersion) p.unitPrice else versionResult(base, it).unitPrice }
    }

    fun versionResult(base: CalcInput?, v: ProjectVersion): CalcResult = CostEngine.calculate(versionInput(base, v))

    /** Guarda o cálculo atual dentro da versão em edição. */
    private fun withCurrentStored(versions: List<ProjectVersion>, selected: Long, input: CalcInput): List<ProjectVersion> {
        if (selected == 0L) return versions
        val r = CostEngine.calculate(input)
        return versions.map { if (it.id == selected) it.copy(inputJson = AppJson.encodeToString(input), unitCost = r.unitCost, unitPrice = r.unitPrice) else it }
    }

    private fun stateFromInput(st: CalcState, input: CalcInput) = st.copy(
        mode = input.mode, grams = input.grams.trimNum(), hours = input.hours.trimNum(),
        pieces = input.piecesPerTray.toString(), singleGrams = input.singleGrams.trimNum(),
        singleHours = input.singleHours.trimNum(), filamentMode = input.filamentMode,
        params = input.params.takeIf { sameDefaults(it, settings.value.params).not() },
        manualPrice = input.manualUnitPrice?.trimNum() ?: "", priceBase = input.priceBase,
    ).withColors(input)

    /**
     * Troca a versão em edição na calculadora (guarda o que foi feito na versão anterior, menos as cores trocadas e não
     * salvas: elas só entram no projeto pela pergunta do botão Atualizar).
     */
    fun selectVersionInCalc(id: Long) {
        val s = calc.value
        if (id == s.selectedVersion) return
        val kept = if (s.hasUnsavedSwaps) s.copy(colorSwaps = s.savedSwaps.mapValues { (from, to) ->
            s.colorSwaps[from]?.copy(to = to) ?: ColorSwap(to, colors.value.firstOrNull { it.id == from }?.label ?: "")
        }) else s
        val stored = withCurrentStored(s.versions, s.selectedVersion, buildInput(kept))
        val v = stored.firstOrNull { it.id == id } ?: return
        if (s.hasUnsavedSwaps) toast("As cores trocadas não foram salvas e saíram da versão anterior")
        _calc.value = stateFromInput(s.copy(versions = stored, selectedVersion = id), versionInput(buildInput(), v))
    }

    /** Define as versões escolhidas na calculadora e já carrega a principal. */
    fun setCalcVersions(chosen: List<ProjectVersion>, primary: Long?) {
        if (chosen.isEmpty()) { _calc.update { it.copy(versions = emptyList(), selectedVersion = 0) }; return }
        val keep = calc.value.versions.associateBy { it.id }
        val merged = chosen.map { keep[it.id]?.let { old -> it.copy(inputJson = old.inputJson, unitCost = old.unitCost, unitPrice = old.unitPrice) } ?: it }
            .keepingLocal(calc.value.versions)
        val first = merged.firstOrNull { it.id == primary } ?: merged.first()
        val base = buildInput()
        _calc.value = stateFromInput(calc.value.copy(versions = merged, selectedVersion = first.id), versionInput(base, first))
    }

    /** Ao salvar: associa versões ao cálculo atual (o cálculo atual vira a versão principal). */
    fun attachVersions(chosen: List<ProjectVersion>, primary: Long?) {
        if (chosen.isEmpty()) return
        val sel = chosen.firstOrNull { it.id == primary }?.id ?: chosen.first().id
        _calc.update {
            // versão criada no app continua sendo a do cálculo atual
            val local = it.versions.any { v -> v.id == it.selectedVersion && v.isLocal }
            it.copy(versions = chosen.keepingLocal(it.versions), selectedVersion = if (local) it.selectedVersion else sel)
        }
    }

    /** Portfólio: troca a versão em uso do item e recalcula o preço. price: preço praticado a manter (primeira versão do item). */
    fun selectVersion(p: Project, id: Long, price: Double? = null) = viewModelScope.launch {
        val versions = p.versions()
        val current = p.input()?.let { resolveNow(it) }
        val stored = if (current != null) withCurrentStored(versions, p.selectedVersion, current) else versions
        val v = stored.firstOrNull { it.id == id } ?: return@launch
        val input = versionInput(current, v).let { if (price != null) it.withPracticedPrice(price) else it }
        val r = CostEngine.calculate(input)
        repo.saveProject(p.copy(versionsJson = stored.versionsToJson(), selectedVersion = id, imageUrl = p.imageUrl.ifBlank { v.imageUrl },
            inputJson = AppJson.encodeToString(input), grams = CostEngine.totalGrams(input), hours = input.hours,
            isTray = input.mode == PrintMode.TRAY, pieces = r.pieces, unitCost = r.unitCost, unitPrice = r.unitPrice))
        if (calc.value.projectId == p.id) repo.db.projects().get(p.id)?.let { loadProject(it) }
        changed()
        toast("Versão: ${v.title}")
    }

    /** Portfólio: define quais versões o item mantém (vindas do MakerWorld). */
    fun setProjectVersions(p: Project, chosen: List<ProjectVersion>, primary: Long?, imageUrl: String = "") = viewModelScope.launch {
        // projeto sem imagem: usa a capa do MakerWorld
        val img = p.imageUrl.ifBlank { imageUrl.ifBlank { chosen.firstOrNull { it.id == primary }?.imageUrl ?: chosen.firstOrNull()?.imageUrl ?: "" } }
        val keep = p.versions().associateBy { it.id }
        val merged = chosen.map { keep[it.id]?.let { old -> it.copy(inputJson = old.inputJson, unitCost = old.unitCost, unitPrice = old.unitPrice) } ?: it }
            .keepingLocal(p.versions())
        if (merged.isEmpty()) {
            repo.saveProject(p.copy(versionsJson = "", selectedVersion = 0, imageUrl = img)); changed(); return@launch
        }
        val target = merged.firstOrNull { it.id == p.selectedVersion } ?: merged.firstOrNull { it.id == primary } ?: merged.first()
        val saved = p.copy(versionsJson = merged.versionsToJson(), imageUrl = img)
        repo.saveProject(saved)
        selectVersion(saved.copy(selectedVersion = if (keep.containsKey(target.id)) saved.selectedVersion else 0), target.id,
            price = if (keep.isEmpty()) practicedPrice(p) else null)
    }

    // ---------- coleções ----------
    fun createCollection(description: String, onCreated: (Long) -> Unit = {}) = viewModelScope.launch {
        val id = repo.saveCollection(ProjectCollection(description = description.trim())); changed(); onCreated(id)
    }
    fun renameCollection(c: ProjectCollection, description: String) = viewModelScope.launch {
        repo.saveCollection(c.copy(description = description.trim())); changed()
    }
    fun deleteCollection(c: ProjectCollection) = viewModelScope.launch { repo.deleteCollection(c); changed() }
    fun setProjectCollection(p: Project, collectionId: Long) = viewModelScope.launch {
        repo.saveProject(p.placedIn(collectionId)); changed()
        if (calc.value.projectId == p.id) _calc.update { it.copy(collectionId = collectionId) }
    }

    /** Resultado de importar/sincronizar uma coleção. */
    data class SyncResult(val collectionId: Long, val name: String, val created: Int, val linked: Int, val removed: Int,
                          val elsewhere: Int, val newCollection: Boolean) {
        val summary: String get() = listOfNotNull(
            "“$name”" + if (newCollection) " (nova)" else "",
            "$created novo(s)".takeIf { created > 0 },
            "$linked adicionado(s)".takeIf { linked > 0 },
            "$removed saiu(saíram) da coleção".takeIf { removed > 0 },
            "sem novidades".takeIf { created + linked + removed == 0 },
        ).joinToString(" • ")
    }

    /** Coleção só do app com o mesmo nome da coleção do MakerWorld; a tela pergunta se mescla ou mantém separadas. */
    suspend fun sameNameCollection(title: String, url: String): ProjectCollection? =
        CollectionSync.sameName(repo.db.collections().all(), url, title)

    /**
     * Importa ou sincroniza uma coleção do MakerWorld. [into]: coleção do app que recebe os modelos (a aberta no botão
     * Sincronizar, ou a de mesmo nome quando você escolheu mesclar); sem ela, usa a já vinculada ao link ou cria uma nova.
     * Cria projetos para modelos novos e, se removeMissing e a coleção carregou inteira, tira da coleção (sem apagar) os
     * que a própria sincronização tinha posto e saíram dela no MakerWorld. O que você pôs à mão nunca sai.
     */
    suspend fun syncMakerWorldCollection(
        c: com.calc3d.app.util.MwCollection, chosen: List<com.calc3d.app.util.MwCollectionItem>,
        sourceUrl: String, removeMissing: Boolean, into: Long? = null,
    ): SyncResult {
        val all = repo.db.collections().all()
        val existing = all.firstOrNull { it.id == into } ?: CollectionSync.linked(all, sourceUrl)
        val name = existing?.description ?: c.title.ifBlank { "Coleção MakerWorld" }
        val colId = if (existing != null) {
            repo.saveCollection(existing.copy(sourceUrl = sourceUrl.ifBlank { existing.sourceUrl }, lastSyncAt = System.currentTimeMillis()))
            existing.id
        } else repo.saveCollection(ProjectCollection(description = name, sourceUrl = sourceUrl, lastSyncAt = System.currentTimeMillis()))
        val projects = repo.db.projects().all()
        val byModel = projects.mapNotNull { p -> com.calc3d.app.util.makerWorldModelId(p.makerWorldUrl)?.let { it to p } }.toMap()
        var created = 0; var linked = 0; var elsewhere = 0; var removed = 0
        chosen.forEach { item ->
            val p = byModel[item.modelId]
            when {
                p == null -> { repo.saveProject(Project(name = item.title.ifBlank { "Modelo ${item.modelId}" }, imageUrl = item.cover,
                    makerWorldUrl = item.url, collectionId = colId, collectionOrigin = CollectionOrigin.SYNC, tags = "makerworld")); created++ }
                p.collectionId == colId -> {
                    val seen = p.copy(imageUrl = p.imageUrl.ifBlank { item.cover }, collectionOrigin =
                        if (p.collectionOrigin == CollectionOrigin.UNKNOWN) CollectionOrigin.SYNC else p.collectionOrigin)
                    if (seen != p) repo.saveProject(seen)
                }
                p.collectionId == 0L -> { repo.saveProject(p.copy(collectionId = colId, collectionOrigin = CollectionOrigin.SYNC, imageUrl = p.imageUrl.ifBlank { item.cover })); linked++ }
                else -> elsewhere++
            }
        }
        // removidos no MakerWorld: só com a coleção completa, para não tirar nada por engano
        if (removeMissing && c.items.isNotEmpty() && (c.total == 0 || c.items.size >= c.total)) {
            val ids = c.items.map { it.modelId }.toSet()
            CollectionSync.leaving(projects, colId, ids).forEach { repo.saveProject(it.placedIn(0)); removed++ }
        }
        changed()
        return SyncResult(colId, name, created, linked, removed, elsewhere, existing == null)
    }

    /** Importação manual (diálogo): só adiciona, não remove. */
    fun importMakerWorldCollection(c: com.calc3d.app.util.MwCollection, chosen: List<com.calc3d.app.util.MwCollectionItem>,
                                   sourceUrl: String = "", into: Long? = null, onDone: (Long) -> Unit = {}) = viewModelScope.launch {
        val r = syncMakerWorldCollection(c, chosen, sourceUrl, removeMissing = false, into = into)
        toast(r.summary); onDone(r.collectionId)
    }

    fun rememberMakerWorldProfile(url: String) = viewModelScope.launch {
        repo.settings.update { it.copy(makerWorldProfileUrl = url.substringBefore('?').substringBefore('#')) }
    }

    // ---------- filamentos / acessórios ----------
    fun saveRoll(roll: Filament, material: String, finish: String, colorName: String, hex: String) = viewModelScope.launch {
        repo.saveRoll(roll, material, finish, colorName, hex); changed()
        toast(if (roll.id == 0L) "Rolo adicionado em $colorName" else "Rolo atualizado")
    }
    fun deleteRoll(f: Filament) = viewModelScope.launch { repo.deleteRoll(f); changed() }
    fun saveColor(c: FilamentColor) = viewModelScope.launch { repo.saveColor(c); changed() }
    fun deleteColor(c: FilamentColor) = viewModelScope.launch {
        repo.db.filaments().byColor(c.id).forEach { repo.db.filaments().delete(it) }
        repo.db.colors().delete(c); repo.recalcProjects(); changed()
        _calc.update {
            val swaps = it.colorSwaps.filterValues { s -> s.to != c.id }
            it.copy(selectedFilaments = if (c.id in swaps) it.selectedFilaments else it.selectedFilaments - c.id, colorSwaps = swaps)
        }
    }
    fun addBrand(name: String) = viewModelScope.launch { repo.rememberBrand(name) }

    // ---------- nota de compra (DANFE) ----------
    private val _danfe = MutableStateFlow<DanfeState>(DanfeState.Idle)
    val danfe = _danfe.asStateFlow()
    private var danfeJob: kotlinx.coroutines.Job? = null
    fun clearDanfe() { danfeJob?.cancel(); _danfe.value = DanfeState.Idle }
    private fun danfeNote(nf: Danfe) = if (nf.number.isBlank()) "DANFE" else "NF-e ${nf.number}"
    fun readDanfe(uri: Uri) {
        danfeJob?.cancel()
        _danfe.value = DanfeState.Reading
        danfeJob = viewModelScope.launch {
            _danfe.value = try {
                val nf = withContext(Dispatchers.IO) { DanfeReader.read(getApplication(), uri) }
                val same = Regex(Regex.escape(danfeNote(nf)) + "(?!\\d)")
                val dup = if (nf.number.isBlank()) 0 else filaments.value.count { same.containsMatchIn(it.note) }
                DanfeState.Done(nf, DanfeParser.drafts(nf, brands.value.map { it.name }), dup)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: DanfeException) {
                DanfeState.Failed(e.message.orEmpty())
            } catch (e: Exception) {
                DanfeState.Failed("Não consegui ler a nota: ${e.message}")
            }
        }
    }
    /** rolls: itens escolhidos com o preço por kg já com todos os custos da nota. */
    fun importDanfe(nf: Danfe, rolls: List<Pair<RollDraft, Double>>) {
        _danfe.value = DanfeState.Idle // fecha já, para um segundo toque não duplicar
        viewModelScope.launch {
            repo.addRolls(rolls, nf.issuedAt.takeIf { it > 0 } ?: System.currentTimeMillis(), danfeNote(nf))
            changed()
            toast("${rolls.sumOf { it.first.rolls }} rolo(s) adicionado(s) da nota ${nf.number}".trim())
        }
    }

    // ---------- tela do fatiador ----------
    private val _slicer = MutableStateFlow<SlicerScan>(SlicerScan.Idle)
    val slicer = _slicer.asStateFlow()
    fun clearSlicer() { _slicer.value = SlicerScan.Idle }
    fun scanSlicer(uri: Uri) = viewModelScope.launch {
        _slicer.value = SlicerScan.Reading
        runCatching {
            withContext(Dispatchers.IO) {
                val lines = LabelScanner.readLines(getApplication(), uri)
                val res = com.calc3d.app.domain.SlicerResultParser.parse(lines)
                val bmp = LabelScanner.decode(getApplication(), uri)
                val hexes = res.filaments.map { f -> f.label?.let { l -> bmp?.let { LabelScanner.swatchColor(it, l) } } }
                bmp?.recycle()
                res to hexes
            }
        }.onSuccess { (res, hexes) ->
            if (res.filaments.isEmpty()) {
                _slicer.value = SlicerScan.Failed("Não encontrei a tabela de filamentos. Fotografe o painel “Slicing Result” inteiro, reto e nítido.")
                return@onSuccess
            }
            val cand = summaries.value.filter { !it.color.archived }
            val suggested = hexes.map { hex ->
                hex?.let { h -> cand.minByOrNull { ColorMatch.distance(it.color.hex, h) + if (it.stockG > 0) 0.0 else 60.0 }?.color?.id }
            }
            _slicer.value = SlicerScan.Done(res, hexes, suggested)
        }.onFailure { _slicer.value = SlicerScan.Failed("Não consegui ler a imagem: ${it.message}") }
    }

    // ---------- foto da caixa ----------
    private val _scan = MutableStateFlow<ScanState>(ScanState.Idle)
    val scan = _scan.asStateFlow()
    fun clearScan() { _scan.value = ScanState.Idle }
    fun scanLabel(uri: Uri) = viewModelScope.launch {
        _scan.value = ScanState.Reading
        runCatching { withContext(Dispatchers.IO) { LabelScanner.readText(getApplication(), uri) } }
            .onSuccess { text ->
                val guess = BoxLabelParser.parse(text, brands.value.map { it.name })
                _scan.value = if (guess.isEmpty) ScanState.Failed("Não encontrei marca, material nem cor na foto. Tente aproximar da etiqueta.")
                else ScanState.Done(guess, text)
            }
            .onFailure { _scan.value = ScanState.Failed("Não consegui ler a foto: ${it.message}") }
    }
    fun saveAccessory(a: Accessory) = viewModelScope.launch { repo.db.accessories().upsert(a); changed() }
    fun deleteAccessory(a: Accessory) = viewModelScope.launch { repo.db.accessories().delete(a); changed() }

    // ---------- orçamentos ----------
    fun currentAsQuoteItem(): QuoteItem? {
        val s = calc.value
        val r = result.value
        if (r.unitCost <= 0) return null
        val perPiece = r.gramsByFilament.filterKeys { it > 0 }.mapValues { it.value / r.pieces }
        return QuoteItem(projectId = s.projectId, name = s.name.ifBlank { "Peça" }, imageUrl = s.imageUrl,
            qty = if (s.mode == PrintMode.TRAY) r.pieces else 1, unitCost = r.unitCost, unitPrice = r.unitPrice,
            gramsPerPiece = perPiece, byColor = true, hoursPerPiece = (parseHours(s.hours) ?: 0.0) / maxOf(1, r.pieces),
            accessories = accessories.value.filter { it.id in s.accessoryIds }.map { it.name },
            colorNotes = calcColorChanges().clientNotes(s.name.ifBlank { "Peça" }))
    }

    fun projectAsQuoteItem(p: Project): QuoteItem {
        val input = p.input()?.let { resolveNow(it) }
        val r = input?.let { CostEngine.calculate(it) }
        return QuoteItem(projectId = p.id, name = p.name, imageUrl = p.imageUrl, qty = 1,
            unitCost = r?.unitCost ?: p.unitCost, unitPrice = r?.unitPrice ?: p.unitPrice,
            gramsPerPiece = r?.gramsByFilament?.filterKeys { it > 0 }?.mapValues { it.value / r.pieces } ?: emptyMap(),
            byColor = true, hoursPerPiece = if (r != null) (input?.hours ?: 0.0) / maxOf(1, r.pieces) else 0.0,
            accessories = input?.accessories?.map { it.name }.orEmpty(),
            colorNotes = input?.colorChanges()?.clientNotes(p.name).orEmpty())
    }

    fun saveQuote(q: Quote, onSaved: (Long) -> Unit = {}) = viewModelScope.launch {
        val id = repo.saveQuote(q); changed(); onSaved(if (q.id != 0L) q.id else id)
    }

    fun addItemToQuote(quoteId: Long?, clientName: String, item: QuoteItem, onDone: (Long) -> Unit) = viewModelScope.launch {
        val q = quoteId?.let { repo.db.quotes().get(it) } ?: Quote(clientName = clientName.ifBlank { "Cliente" })
        val id = repo.saveQuote(q.withItem(item))
        changed(); toast("Adicionado ao orçamento de ${q.clientName}")
        onDone(if (q.id != 0L) q.id else id)
    }

    fun setQuoteStatus(q: Quote, status: QuoteStatus) = viewModelScope.launch {
        var updated = q.copy(status = status)
        repo.saveQuote(updated)
        if (status == QuoteStatus.PRODUCED && !q.stockDeducted) {
            val g = repo.deductStock(updated)
            if (g.isNotEmpty()) toast("Estoque atualizado: −${g.values.sum().toInt()} g de filamento")
        }
        changed()
    }

    /**
     * Único jeito de gravar alterações de um orçamento aberto (botão Salvar).
     * A baixa de estoque só acontece aqui, quando o status salvo é "Produzido" e ainda não houve baixa.
     */
    fun commitQuote(q: Quote, onDone: () -> Unit = {}) = viewModelScope.launch {
        val stored = repo.db.quotes().get(q.id)
        val toSave = q.copy(stockDeducted = stored?.stockDeducted ?: q.stockDeducted, createdAt = stored?.createdAt ?: q.createdAt)
        repo.saveQuote(toSave)
        var msg = "Orçamento salvo"
        if (toSave.status == QuoteStatus.PRODUCED && !toSave.stockDeducted) {
            val g = repo.deductStock(toSave)
            if (g.isNotEmpty()) msg += " • estoque −${g.values.sum().toInt()} g de filamento"
            // conta o pedido na impressora que produziu
            val t = com.calc3d.app.data.QuoteMath.totals(toSave, settings.value)
            val hours = toSave.items().sumOf { it.qty * hoursOf(it) }
            repo.recordJob(PrintJob(printerId = toSave.printerId, name = "Pedido ${toSave.clientName}", quoteId = toSave.id,
                pieces = t.pieces, hours = hours, cost = t.cost, revenue = t.total - t.shipping))
            msg += " • impressão registrada"
            val units = mutableMapOf<String, Double>()
            toSave.items().forEach { item ->
                val names = item.accessories.ifEmpty {
                    item.projectId?.let { id -> projects.value.firstOrNull { it.id == id } }?.input()?.accessories?.map { it.name }.orEmpty()
                }
                names.forEach { n -> units[n] = (units[n] ?: 0.0) + item.qty }
            }
            val short = repo.consumeAccessories(units)
            if (units.isNotEmpty()) msg += " • insumos descontados"
            if (short.isNotEmpty()) msg += " • faltou: ${short.joinToString()}"
        }
        changed(); toast(msg); onDone()
    }

    /** Horas por peça de um item (itens antigos: busca no projeto). */
    private fun hoursOf(it: QuoteItem): Double = it.hoursPerPiece.takeIf { h -> h > 0 }
        ?: it.projectId?.let { id -> projects.value.firstOrNull { p -> p.id == id } }?.let { p -> if (p.pieces > 0) p.hours / p.pieces else p.hours } ?: 0.0

    fun deleteQuote(q: Quote) = viewModelScope.launch { repo.deleteQuote(q); changed() }

    // ---------- configurações / backup ----------
    fun updateSettings(transform: (AppSettings) -> AppSettings) = viewModelScope.launch {
        repo.settings.update(transform); changed()
    }

    fun setBackupFile(uri: Uri, label: String) = viewModelScope.launch {
        repo.settings.update { it.copy(backupUri = uri.toString(), backupFileLabel = label) }
        backupNow()
    }

    fun backupNow() = viewModelScope.launch {
        val r = withContext(Dispatchers.IO) { repo.autoBackupNow() }
        toast(if (r.isSuccess) "Backup salvo no Google Drive" else "Falha no backup: ${r.exceptionOrNull()?.message}")
    }

    fun exportBackupTo(uri: Uri) = viewModelScope.launch {
        runCatching { withContext(Dispatchers.IO) { repo.writeBackup(uri) } }
            .onSuccess { toast("Cópia do backup exportada") }
            .onFailure { toast("Falha ao exportar: ${it.message}") }
    }

    fun restore(uri: Uri) = viewModelScope.launch {
        runCatching { withContext(Dispatchers.IO) { repo.restoreBackup(uri) } }
            .onSuccess { newCalc(); toast("Backup restaurado") }
            .onFailure { toast("Falha ao restaurar: ${it.message}") }
    }

    fun mergeFrom(uri: Uri) = viewModelScope.launch {
        runCatching { withContext(Dispatchers.IO) { repo.mergeBackup(uri) } }
            .onSuccess { changed(); toast(it.summary()) }
            .onFailure { toast("Falha ao importar: ${it.message}") }
    }

    fun importHistory() = viewModelScope.launch {
        val n = runCatching { repo.importHistory() }.getOrElse { toast("Falha: ${it.message}"); return@launch }
        changed()
        toast(if (n == 0) "Histórico já importado" else "$n simulações importadas para o portfólio")
    }

    suspend fun projectsCsv() = repo.projectsCsv()
    suspend fun quotesCsv() = repo.quotesCsv()

    private fun changed() {
        // o backup automático roda uma vez por dia às 02:00 (BackupWorker); nada a fazer a cada alteração
    }
}
