package com.calc3d.app.domain

import kotlinx.serialization.Serializable
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Como o custo do filamento é calculado. */
@Serializable
enum class FilamentMode { DEFAULT, AVERAGE, PER_COLOR }

@Serializable
enum class PrintMode { SINGLE, TRAY }

/**
 * Uso de uma cor numa peça/bandeja. grams é usado só no modo PER_COLOR.
 * colorId = grupo de cor (atual). filamentId = rolo, só em projetos salvos por versões antigas.
 */
@Serializable
data class FilamentUse(
    val filamentId: Long = 0,
    val colorId: Long = 0,
    val label: String,
    val colorHex: String,
    val pricePerKg: Double,
    val grams: Double = 0.0,
    /** true = cor informada à mão (editável); false = veio de 3MF/MakerWorld (travada). */
    val manual: Boolean = false,
    /** Cor original do projeto quando esta foi usada no lugar dela (0 = sem troca). */
    val originalColorId: Long = 0,
    val originalLabel: String = "",
) {
    /** Cor que identifica o uso no projeto: a original, mesmo quando trocada. */
    val projectColorId: Long get() = if (originalColorId > 0) originalColorId else colorId
}

@Serializable
data class AccessoryUse(val name: String, val cost: Double)

/** Parâmetros que mudam pouco (ficam discretos na tela). */
@Serializable
data class CostParams(
    val defaultPricePerKg: Double = 90.0,
    val failureRate: Double = 0.05,
    val printerWatts: Double = 220.0,
    val energyTariff: Double = 0.97,
    val laborPerHour: Double = 0.0,
    val amortizationPerHour: Double = 0.5,
    val otherFixedPerPrint: Double = 0.0,
    val margin: Double = 1.0,
    /** true = o "filamento padrão" é a média do estoque de PLA (Padrão, Matte e Lite juntos). */
    val useStockAverage: Boolean = true,
)

/** Preço usado quando não há valor de filamento padrão. */
const val FALLBACK_PRICE_PER_KG = 90.0

@Serializable
data class CalcInput(
    val mode: PrintMode = PrintMode.SINGLE,
    /** Peso total (peça única ou bandeja inteira), em gramas. */
    val grams: Double = 0.0,
    /** Tempo total (peça única ou bandeja inteira), em horas. */
    val hours: Double = 0.0,
    val piecesPerTray: Int = 1,
    /** Comparação: peça impressa sozinha (só modo bandeja). */
    val singleGrams: Double = 0.0,
    val singleHours: Double = 0.0,
    val filamentMode: FilamentMode = FilamentMode.DEFAULT,
    val filaments: List<FilamentUse> = emptyList(),
    val accessories: List<AccessoryUse> = emptyList(),
    val params: CostParams = CostParams(),
    /** Preço praticado por peça. Vazio = segue o preço sugerido. */
    val manualUnitPrice: Double? = null,
    /** R$/kg de cada cor (chave de estoque; 0 = filamento padrão) quando o preço praticado foi definido. */
    val priceBase: Map<Long, Double> = emptyMap(),
)

/** R$/kg em uso: por cor (chave de estoque) e do filamento padrão (chave 0). */
fun CalcInput.filamentPrices(): Map<Long, Double> =
    filaments.associate { it.stockKey() to it.pricePerKg } + (0L to params.defaultPricePerKg)

/** Define o preço praticado (vazio ou zero = volta a seguir o sugerido), lembrando os preços de filamento de agora. */
fun CalcInput.withPracticedPrice(price: Double?): CalcInput {
    val v = price?.takeIf { it > 0 }
    return copy(manualUnitPrice = v, priceBase = if (v == null) emptyMap() else filamentPrices())
}

/** O filamento encareceu e o preço praticado ficou abaixo do sugerido. */
data class PriceAlert(val practiced: Double, val suggestedBefore: Double, val suggested: Double)

data class Breakdown(
    val filament: Double,
    val energy: Double,
    val accessories: Double,
    val labor: Double,
    val amortization: Double,
    val other: Double,
) {
    val total: Double get() =filament + energy + accessories + labor + amortization + other
    fun div(n: Int) = if (n <= 0) this else Breakdown(
        filament / n, energy / n, accessories / n, labor / n, amortization / n, other / n
    )
}

data class TraySavings(
    val singleBreakdown: Breakdown,
    val singleUnitCost: Double,
    val singleUnitPrice: Double,
    val savingsPerPiece: Double,
    val reductionPct: Double,
    val totalSavings: Double,
    val hoursPerPiece: Double,
)

/** Parte do custo de filamento de uma cor (valores da impressão inteira). */
data class FilamentPart(val key: Long, val label: String, val colorHex: String, val grams: Double, val cost: Double)

data class CalcResult(
    /** Total da impressão (peça ou bandeja inteira). */
    val total: Breakdown,
    /** Por peça. */
    val unit: Breakdown,
    val pieces: Int,
    val effectivePricePerKg: Double,
    val unitCost: Double,
    /** Custo + margem. */
    val suggestedPrice: Double,
    /** Preço praticado: o definido à mão ou, sem ele, o sugerido. */
    val unitPrice: Double,
    val unitProfit: Double,
    val totalCost: Double,
    val totalPrice: Double,
    val totalProfit: Double,
    val costPerGram: Double,
    val pricePerGram: Double,
    val costPerHour: Double,
    val energyPerHour: Double,
    val markup: Double,
    val marginOnPrice: Double,
    val profitPerMachineHour: Double,
    val tray: TraySavings?,
    /** Gramas consumidos por cor (colorId), para baixa de estoque (total da impressão). */
    val gramsByFilament: Map<Long, Double>,
    /** Custo de filamento detalhado por cor (impressão inteira). Vazio no modo padrão. */
    val filamentParts: List<FilamentPart> = emptyList(),
)

/** Chave de estoque: a cor; em projetos antigos sem cor, o rolo (número negativo para não colidir). */
fun FilamentUse.stockKey(): Long = if (colorId > 0) colorId else -filamentId

/** Gramas de uma cor numa impressão (chave de estoque), como o projeto prevê, sem a margem de falhas. */
data class ColorGrams(val key: Long, val label: String, val colorHex: String, val grams: Double)

/** O que a impressora gastou de verdade, no total das impressões registradas. */
data class PrintUsage(val gramsByColor: Map<Long, Double>, val grams: Double, val hours: Double)

object CostEngine {

    /** Gramas previstos por cor em uma impressão. Vazio se o projeto não tem cores. */
    fun expectedGrams(input: CalcInput): List<ColorGrams> {
        val known = input.filaments.sumOf { it.grams } > 0
        val share = if (input.filaments.isEmpty()) 0.0 else input.grams / input.filaments.size
        return input.filaments.groupBy { it.stockKey() }.map { (key, uses) ->
            ColorGrams(key, uses.first().label, uses.first().colorHex, uses.sumOf { if (known) it.grams else share })
        }
    }

    /** Custo do que foi gasto em [times] impressões. O gasto é medido, então a margem de falhas não entra. */
    fun actualCost(input: CalcInput, used: PrintUsage, times: Int): Double {
        val n = max(1, times)
        val expected = expectedGrams(input)
        val filaments = expected.map { e ->
            input.filaments.first { it.stockKey() == e.key }.copy(grams = (used.gramsByColor[e.key] ?: 0.0) / n)
        }
        return calculate(input.copy(filaments = filaments, grams = used.grams / n, hours = used.hours / n,
            params = input.params.copy(failureRate = 0.0))).totalCost * n
    }

    /** R$/kg efetivo do material conforme o modo de filamento. */
    fun effectivePricePerKg(input: CalcInput): Double {
        val p = input.params
        return when (input.filamentMode) {
            FilamentMode.DEFAULT -> p.defaultPricePerKg
            FilamentMode.AVERAGE ->
                if (input.filaments.isEmpty()) p.defaultPricePerKg
                else input.filaments.map { it.pricePerKg }.average()
            FilamentMode.PER_COLOR -> {
                val g = input.filaments.sumOf { it.grams }
                if (g <= 0) p.defaultPricePerKg
                else input.filaments.sumOf { it.grams * it.pricePerKg } / g
            }
        }
    }

    /** No modo por cor, o peso total é a soma das cores. */
    /** Com cores do projeto (gramas por cor), o peso é sempre a soma delas, em qualquer modo. */
    fun totalGrams(input: CalcInput): Double {
        val sum = input.filaments.sumOf { it.grams }
        return if (input.filaments.isNotEmpty() && sum > 0) sum else input.grams
    }

    private fun breakdown(
        grams: Double, hours: Double, pricePerKg: Double, accessoriesTotal: Double, p: CostParams
    ) = Breakdown(
        filament = grams / 1000.0 * pricePerKg * (1 + p.failureRate),
        energy = p.printerWatts / 1000.0 * hours * p.energyTariff,
        accessories = accessoriesTotal,
        labor = p.laborPerHour * hours,
        amortization = p.amortizationPerHour * hours,
        other = p.otherFixedPerPrint,
    )

    fun calculate(input: CalcInput): CalcResult {
        val p = input.params
        val pieces = if (input.mode == PrintMode.TRAY) max(1, input.piecesPerTray) else 1
        val grams = totalGrams(input)
        val pricePerKg = effectivePricePerKg(input)
        val accPerPiece = input.accessories.sumOf { it.cost }

        val total = breakdown(grams, input.hours, pricePerKg, accPerPiece * pieces, p)
        val unit = total.div(pieces)
        val unitCost = unit.total
        val suggested = unitCost * (1 + p.margin)
        val unitPrice = input.manualUnitPrice?.takeIf { it > 0 } ?: suggested
        val unitProfit = unitPrice - unitCost
        val totalCost = total.total
        val totalPrice = unitPrice * pieces
        val totalProfit = totalPrice - totalCost

        val tray = if (input.mode == PrintMode.TRAY) {
            val sb = breakdown(input.singleGrams, input.singleHours, pricePerKg, accPerPiece, p)
            val sc = sb.total
            val save = sc - unitCost
            TraySavings(
                singleBreakdown = sb,
                singleUnitCost = sc,
                singleUnitPrice = sc * (1 + p.margin),
                savingsPerPiece = save,
                reductionPct = if (sc > 0) save / sc else 0.0,
                totalSavings = save * pieces,
                hoursPerPiece = input.hours / pieces,
            )
        } else null

        val byFil: Map<Long, Double> = when {
            input.filaments.isEmpty() -> emptyMap()
            input.filamentMode == FilamentMode.PER_COLOR || input.filaments.sumOf { it.grams } > 0 ->
                input.filaments.groupBy { it.stockKey() }.mapValues { e -> e.value.sumOf { it.grams } * (1 + p.failureRate) }
            else -> {
                val share = grams * (1 + p.failureRate) / input.filaments.size
                input.filaments.groupBy { it.stockKey() }.mapValues { e -> share * e.value.size }
            }
        }

        val parts: List<FilamentPart> = when {
            input.filaments.isEmpty() || input.filamentMode == FilamentMode.DEFAULT -> emptyList()
            input.filamentMode == FilamentMode.PER_COLOR -> input.filaments.map { u ->
                FilamentPart(u.stockKey(), u.label, u.colorHex, u.grams, u.grams / 1000.0 * u.pricePerKg * (1 + p.failureRate))
            }
            else -> {
                val share = grams / input.filaments.size
                input.filaments.map { u -> FilamentPart(u.stockKey(), u.label, u.colorHex, share, share / 1000.0 * pricePerKg * (1 + p.failureRate)) }
            }
        }

        return CalcResult(
            total = total,
            unit = unit,
            pieces = pieces,
            effectivePricePerKg = pricePerKg,
            unitCost = unitCost,
            suggestedPrice = suggested,
            unitPrice = unitPrice,
            unitProfit = unitProfit,
            totalCost = totalCost,
            totalPrice = totalPrice,
            totalProfit = totalProfit,
            costPerGram = if (grams > 0) totalCost / grams else 0.0,
            pricePerGram = if (grams > 0) totalPrice / grams else 0.0,
            costPerHour = if (input.hours > 0) totalCost / input.hours else 0.0,
            energyPerHour = p.printerWatts / 1000.0 * p.energyTariff,
            markup = if (unitCost > 0) unitPrice / unitCost else 0.0,
            marginOnPrice = if (unitPrice > 0) unitProfit / unitPrice else 0.0,
            profitPerMachineHour = if (input.hours > 0) totalProfit / input.hours else 0.0,
            tray = tray,
            gramsByFilament = byFil,
            filamentParts = parts,
        )
    }

    /**
     * Alerta quando o preço praticado está abaixo do sugerido e o sugerido subiu por causa do preço dos filamentos
     * desde que o praticado foi definido. Um preço baixo escolhido de propósito, sozinho, não gera alerta.
     */
    fun priceAlert(input: CalcInput): PriceAlert? {
        val practiced = input.manualUnitPrice?.takeIf { it > 0 } ?: return null
        val now = calculate(input).suggestedPrice
        if (practiced >= now - 0.005) return null
        val before = calculate(input.copy(
            params = input.params.copy(defaultPricePerKg = input.priceBase[0L] ?: input.params.defaultPricePerKg),
            filaments = input.filaments.map { it.copy(pricePerKg = input.priceBase[it.stockKey()] ?: it.pricePerKg) },
        )).suggestedPrice
        return if (now > before + 0.005) PriceAlert(practiced, before, now) else null
    }

    /** Arredondamento comercial do preço. */
    fun roundPrice(value: Double, rule: RoundingRule): Double = when (rule) {
        RoundingRule.NONE -> value
        RoundingRule.CENTS_90 -> {
            if (value <= 0) value else {
                val base = floor(value)
                if (value - base <= 0.90 + 1e-9) base + 0.90 else base + 1.90
            }
        }
        RoundingRule.INTEGER -> ceil(value - 1e-9)
        RoundingRule.HALF -> ceil(value * 2 - 1e-9) / 2.0
    }

    /** Desconto progressivo por quantidade a partir de uma tabela (qtd mínima -> %). */
    fun quantityDiscount(qty: Int, tiers: List<DiscountTier>): Double =
        tiers.filter { qty >= it.minQty }.maxByOrNull { it.minQty }?.percent ?: 0.0

    fun clamp01(v: Double) = min(1.0, max(0.0, v))
}

@Serializable
enum class RoundingRule { NONE, CENTS_90, INTEGER, HALF }

@Serializable
data class DiscountTier(val minQty: Int, val percent: Double)
