package com.calc3d.app.data

import com.calc3d.app.domain.CalcInput
import com.calc3d.app.domain.CostEngine
import kotlinx.serialization.encodeToString

/** Cor original do projeto e a cor do estoque usada no lugar (rótulos "Nome · Material"). */
data class ColorChange(val from: String, val to: String)

private fun colorName(label: String) = label.substringBeforeLast(" · ")

fun CalcInput.colorChanges(): List<ColorChange> =
    filaments.filter { it.originalColorId > 0 && it.originalColorId != it.colorId }.map { ColorChange(it.originalLabel, it.label) }

/** Observações para o cliente, uma linha por cor trocada. O material só aparece quando os nomes das cores são iguais. */
fun List<ColorChange>.clientNotes(itemName: String): List<String> = map { c ->
    val same = colorName(c.from) == colorName(c.to)
    val from = if (same) c.from else colorName(c.from)
    val to = if (same) c.to else colorName(c.to)
    "$itemName: a cor original $from será substituída por $to."
}.distinct()

/** Acrescenta o item e, nas observações para o cliente, as cores trocadas dele (sem repetir linha). */
fun Quote.withItem(item: QuoteItem): Quote {
    val lines = notes.lines().map { it.trim() }
    val new = item.colorNotes.filter { it !in lines }
    return copy(itemsJson = (items() + item).toJson(),
        notes = if (new.isEmpty()) notes else (listOf(notes.trimEnd()).filter { it.isNotEmpty() } + new).joinToString("\n"))
}

/** Remove o item e as observações de cor que só valiam para ele. O que você escreveu ou editou fica. */
fun Quote.withoutItem(index: Int): Quote {
    val all = items()
    val removed = all.getOrNull(index) ?: return this
    val left = all.filterIndexed { i, _ -> i != index }
    val drop = removed.colorNotes.toSet() - left.flatMap { it.colorNotes }.toSet()
    return copy(itemsJson = left.toJson(),
        notes = if (drop.isEmpty()) notes else notes.lines().filter { it.trim() !in drop }.joinToString("\n"))
}

/**
 * Versões do projeto com o cálculo salvo guardado na versão em uso. Projeto sem versões ganha a versão "Original",
 * para poder conviver com as personalizadas. [localId]: id para a versão "Original" (negativo = criada no app).
 */
fun Project.versionsWithOriginal(localId: Long): List<ProjectVersion> {
    val list = versions()
    if (list.isEmpty()) return listOf(ProjectVersion(id = localId, title = "Original", imageUrl = imageUrl, grams = grams, hours = hours,
        inputJson = inputJson, unitCost = unitCost, unitPrice = unitPrice))
    return if (inputJson.isBlank()) list
    else list.map { if (it.id == selectedVersion) it.copy(inputJson = inputJson, unitCost = unitCost, unitPrice = unitPrice) else it }
}

fun customVersion(id: Long, title: String, imageUrl: String, input: CalcInput): ProjectVersion {
    val r = CostEngine.calculate(input)
    return ProjectVersion(id = id, title = title, imageUrl = imageUrl, grams = CostEngine.totalGrams(input), hours = input.hours,
        inputJson = AppJson.encodeToString(input), unitCost = r.unitCost, unitPrice = r.unitPrice, custom = true)
}

/** Versões vindas do MakerWorld não podem apagar as que só existem no app. */
fun List<ProjectVersion>.keepingLocal(previous: List<ProjectVersion>): List<ProjectVersion> =
    this + previous.filter { old -> old.isLocal && none { it.id == old.id } }
