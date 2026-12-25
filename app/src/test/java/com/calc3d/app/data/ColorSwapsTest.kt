package com.calc3d.app.data

import com.calc3d.app.domain.CalcInput
import com.calc3d.app.domain.CostEngine
import com.calc3d.app.domain.FilamentMode
import com.calc3d.app.domain.FilamentUse
import com.calc3d.app.util.wrapText
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorSwapsTest {
    private val black = FilamentUse(colorId = 1, label = "Preto · PLA", colorHex = "#000000", pricePerKg = 80.0, grams = 100.0)
    private val white = FilamentUse(colorId = 2, label = "Branco · PLA", colorHex = "#FFFFFF", pricePerKg = 90.0, grams = 50.0)
    private val original = CalcInput(hours = 2.0, filamentMode = FilamentMode.PER_COLOR, filaments = listOf(black, white))
    private val swapped = original.copy(filaments = listOf(
        FilamentUse(colorId = 3, label = "Azul · PLA", colorHex = "#0000FF", pricePerKg = 200.0, grams = 100.0,
            originalColorId = 1, originalLabel = "Preto · PLA"), white))

    @Test fun custoEEstoqueUsamACorNova() {
        assertEquals(setOf(3L, 2L), CostEngine.calculate(swapped).gramsByFilament.keys)
        assertTrue(CostEngine.calculate(swapped).unitCost > CostEngine.calculate(original).unitCost)
    }

    @Test fun observacaoCitaSoAsCoresTrocadas() {
        assertEquals(listOf("Vaso: a cor original Preto será substituída por Azul."), swapped.colorChanges().clientNotes("Vaso"))
        assertEquals(listOf("Vaso: a cor original Preto · PLA será substituída por Preto · PLA Matte."),
            listOf(ColorChange("Preto · PLA", "Preto · PLA Matte")).clientNotes("Vaso"))
        assertTrue(original.colorChanges().isEmpty())
    }

    @Test fun orcamentoGanhaEPerdeAObservacaoComOItem() {
        val item = QuoteItem(name = "Vaso", unitCost = 1.0, unitPrice = 2.0, colorNotes = swapped.colorChanges().clientNotes("Vaso"))
        val one = Quote(clientName = "Joana", notes = "Entregar à tarde").withItem(item)
        assertEquals("Entregar à tarde\nVaso: a cor original Preto será substituída por Azul.", one.notes)
        val two = one.withItem(item)
        assertEquals(one.notes, two.notes)
        assertEquals(one.notes, two.withoutItem(0).notes)
        assertEquals("Entregar à tarde", two.withoutItem(0).withoutItem(0).notes)
    }

    @Test fun versaoPersonalizadaNaoMexeNaOriginal() {
        val p = Project(name = "Vaso", inputJson = AppJson.encodeToString(original), unitCost = 1.0, unitPrice = 2.0)
        val all = p.versionsWithOriginal(-1) + customVersion(-2, "Azul", "", swapped)
        val back = p.copy(versionsJson = all.versionsToJson()).versions()
        assertEquals(listOf("Original" to false, "Azul" to true), back.map { it.title to it.custom })
        assertEquals(original, back[0].input())
        assertEquals(swapped, back[1].input())
        // buscar versões no MakerWorld mantém as criadas no app
        assertEquals(listOf(10L, -1L, -2L), listOf(ProjectVersion(10, "0.2mm")).keepingLocal(back).map { it.id })
    }

    @Test fun observacaoLongaQuebraEntrePalavras() {
        val m = { s: String -> s.length.toFloat() }
        assertEquals(listOf("a cor original", "Preto"), wrapText("a cor original Preto", 14f, m))
        assertEquals(listOf("abcd", "ef g"), wrapText("abcdef g", 4f, m))
        assertEquals(listOf(""), wrapText("", 4f, m))
    }
}
