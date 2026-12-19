package com.calc3d.app.data

/** Resumo de um grupo de cor com seus rolos. */
data class ColorSummary(
    val color: FilamentColor,
    val rolls: List<Filament>,
) {
    val activeRolls: List<Filament> get() = rolls.filter { it.inStock }
    val stockG: Double get() = activeRolls.sumOf { it.remainingG }
    /** Preço médio ponderado pelo que resta de cada rolo; sem estoque, o da última compra. */
    val pricePerKg: Double? get() = ColorStock.weightedPrice(rolls)
    val lowStock: Boolean get() = stockG <= color.lowStockG
    val brands: List<String> get() = activeRolls.map { it.brand }.distinct()
}

object ColorStock {

    fun weightedPrice(rolls: List<Filament>): Double? {
        val active = rolls.filter { it.inStock }
        val g = active.sumOf { it.remainingG }
        if (g > 0) return active.sumOf { it.pricePerKg * it.remainingG } / g
        return latest(rolls)?.pricePerKg
    }

    fun latest(rolls: List<Filament>): Filament? = rolls.maxWithOrNull(compareBy<Filament>({ it.purchasedAt }, { it.id }))

    /** Ordem de uso: rolo já aberto (parcial) primeiro, depois o mais antigo. */
    fun usageOrder(rolls: List<Filament>): List<Filament> = rolls.filter { it.inStock }.sortedWith(
        compareBy<Filament>({ if (it.remainingG < it.spoolWeightG - 0.5) 0 else 1 }, { it.purchasedAt }, { it.id })
    )

    data class Consumption(val updated: List<Filament>, val consumedG: Double, val missingG: Double)

    /**
     * Desconta gramas da cor: sai do rolo em uso e, quando ele zera, passa para o próximo.
     * Rolo que zera é marcado como acabado (archived).
     */
    fun consume(rolls: List<Filament>, grams: Double): Consumption {
        var left = grams
        val changed = mutableListOf<Filament>()
        for (r in usageOrder(rolls)) {
            if (left <= 0) break
            val take = minOf(r.remainingG, left)
            val rem = r.remainingG - take
            changed += r.copy(remainingG = rem, archived = rem <= 0.5)
            left -= take
        }
        return Consumption(changed, grams - maxOf(0.0, left), maxOf(0.0, left))
    }

    /** Acabamentos de PLA tratados como o mesmo tipo para a média padrão. */
    val BASE_PLA_FINISHES = setOf("Padrão", "Matte", "Lite")

    /**
     * Média ponderada (pelas gramas restantes) de todos os rolos em estoque de PLA Padrão, Matte e Lite,
     * como se fossem um tipo só. null se não houver estoque desses tipos.
     */
    fun basePlaAverage(summaries: List<ColorSummary>): Double? {
        val rolls = summaries.filter { it.color.material == "PLA" && it.color.finish in BASE_PLA_FINISHES }.flatMap { it.activeRolls }
        val g = rolls.sumOf { it.remainingG }
        return if (g > 0) rolls.sumOf { it.pricePerKg * it.remainingG } / g else null
    }

    fun summarize(colors: List<FilamentColor>, rolls: List<Filament>): List<ColorSummary> {
        val byColor = rolls.groupBy { it.colorId }
        return colors.map { ColorSummary(it, byColor[it.id].orEmpty()) }
            // ordem alfabética pelo nome da cor; empate: material e acabamento
            .sortedWith(compareBy<ColorSummary>({ it.color.archived }, { com.calc3d.app.domain.ColorNames.normalize(it.color.name) },
                { it.color.material }, { it.color.finish != "Padrão" }, { com.calc3d.app.domain.ColorNames.normalize(it.color.finish) }))
    }
}


/** Contadores de uma impressora a partir das impressões registradas. */
data class PrinterStats(
    val printer: Printer,
    val jobs: List<PrintJob>,
) {
    val prints: Int get() = jobs.size
    val pieces: Int get() = jobs.sumOf { it.pieces }
    val hours: Double get() = jobs.sumOf { it.hours }
    val revenue: Double get() = jobs.sumOf { it.revenue }
    val cost: Double get() = jobs.sumOf { it.cost }
    val profit: Double get() = revenue - cost
    /** Quanto do valor pago o lucro já cobriu (1.0 = a impressora se pagou). */
    val payback: Double? get() = if (printer.pricePaid > 0) profit / printer.pricePaid else null

    companion object {
        fun of(printers: List<Printer>, jobs: List<PrintJob>): List<PrinterStats> {
            val by = jobs.groupBy { it.printerId }
            return printers.map { PrinterStats(it, by[it.id].orEmpty()) }
                .sortedWith(compareBy({ !it.printer.isDefault }, { com.calc3d.app.domain.ColorNames.normalize(it.printer.name) }))
        }
    }
}
