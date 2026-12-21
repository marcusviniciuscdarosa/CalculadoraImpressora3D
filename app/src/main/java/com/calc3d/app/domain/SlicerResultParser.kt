package com.calc3d.app.domain

import kotlin.math.abs

/** Uma linha de texto reconhecida, com a posição na imagem (pixels). */
data class OcrBox(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val cy: Double get() = (top + bottom) / 2.0
    val h: Int get() = bottom - top
}

data class SlicerFilament(
    val index: Int,
    /** Gramas totais do filamento (coluna Total: modelo + suporte + purga + torre). */
    val grams: Double,
    /** Caixa do número do filamento ("1", "2"...), usada para ler a cor do quadradinho ao lado. */
    val label: OcrBox?,
)

data class SlicerResult(val filaments: List<SlicerFilament>, val totalGrams: Double?, val hours: Double?) {
    val isEmpty: Boolean get() = filaments.isEmpty() && hours == null
}

/**
 * Lê a tabela "Slicing Result" do Bambu Studio / OrcaSlicer a partir do OCR:
 * cada filamento tem uma linha de gramas (Model, Support, Purged, Tower, Total); o total é o valor mais à direita.
 * A linha "Total" (soma de todos) é usada só para conferir. O tempo vem de "Total time" (ou "Tempo total").
 */
object SlicerResultParser {
    private val gramRe = Regex("(\\d+(?:[.,]\\d+)?)\\s*g\\b", RegexOption.IGNORE_CASE)

    private data class Token(val value: Double, val x: Double, val y: Double, val h: Int)

    fun parseTime(text: String): Double? {
        val m = Regex("(?:total time|tempo total)\\s*:?\\s*((?:\\d+\\s*[dhms]\\s*)+)", RegexOption.IGNORE_CASE).find(text)
            ?: Regex("(?:model printing time|tempo de impress[aã]o do modelo)\\s*:?\\s*((?:\\d+\\s*[dhms]\\s*)+)", RegexOption.IGNORE_CASE).find(text)
            ?: return null
        var hours = 0.0
        Regex("(\\d+)\\s*([dhms])", RegexOption.IGNORE_CASE).findAll(m.groupValues[1]).forEach { p ->
            val v = p.groupValues[1].toDouble()
            hours += when (p.groupValues[2].lowercase()) { "d" -> v * 24; "h" -> v; "m" -> v / 60; else -> v / 3600 }
        }
        return hours.takeIf { it > 0 }
    }

    fun parse(lines: List<OcrBox>): SlicerResult {
        val hours = parseTime(lines.joinToString("\n") { it.text })

        // valores em gramas com posição aproximada (várias células numa mesma linha: divide a largura)
        val tokens = lines.flatMap { b ->
            val ms = gramRe.findAll(b.text).toList()
            ms.map { m ->
                val frac = (m.range.first + m.range.last) / 2.0 / maxOf(1, b.text.length)
                Token(m.groupValues[1].replace(',', '.').toDouble(), b.left + frac * (b.right - b.left), b.cy, b.h)
            }
        }
        if (tokens.isEmpty()) return SlicerResult(emptyList(), null, hours)

        // agrupa por linha (mesma altura)
        val tol = tokens.map { it.h }.sorted()[tokens.size / 2] * 0.6
        val rows = mutableListOf<MutableList<Token>>()
        tokens.sortedBy { it.y }.forEach { t ->
            val row = rows.lastOrNull()
            if (row != null && abs(row.map { it.y }.average() - t.y) <= tol) row += t else rows += mutableListOf(t)
        }

        // linha "Total" (rótulo à esquerda, abaixo do cabeçalho): é a soma, não um filamento
        val firstX = tokens.minOf { it.x }
        val totalLabel = lines.filter { it.text.trim().equals("Total", true) && it.right <= firstX }.maxByOrNull { it.cy }
        val totalRow = totalLabel?.let { lab -> rows.minByOrNull { r -> abs(r.map { it.y }.average() - lab.cy) } }
            ?.takeIf { r -> abs(r.map { it.y }.average() - totalLabel.cy) <= totalLabel.h * 1.6 }

        val filamentRows = rows.filter { it !== totalRow }
            .filter { r -> totalRow == null || r.map { it.y }.average() < totalRow.map { it.y }.average() }
        val totals = filamentRows.map { r -> r.maxBy { it.x }.value }

        // números dos filamentos ("1", "2"...) à esquerda da tabela, na ordem de cima para baixo
        // (o quadradinho de cor às vezes vira um símbolo antes do número: "■ 1")
        val labelRe = Regex("^\\W*(\\d{1,2})$")
        val labels = lines.filter { labelRe.matches(it.text.trim()) && it.right <= firstX }.sortedBy { it.cy }

        val filaments = totals.mapIndexed { i, g ->
            val rowY = filamentRows[i].map { it.y }.average()
            val lab = labels.minByOrNull { abs(it.cy - rowY) }?.takeIf { abs(it.cy - rowY) <= it.h * 2.5 }
            SlicerFilament(lab?.let { labelRe.find(it.text.trim())?.groupValues?.get(1)?.toIntOrNull() } ?: (i + 1), g, lab)
        }
        return SlicerResult(filaments, totalRow?.maxBy { it.x }?.value, hours)
    }
}
