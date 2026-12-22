package com.calc3d.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuoteMathTest {
    @Test fun orcamentoSemDescontoMesmoComDadosAntigos() {
        val items = listOf(QuoteItem(name = "Chaveiro", qty = 30, unitCost = 1.0, unitPrice = 2.5))
        // orçamento antigo com desconto gravado e desconto automático ligado: nada disso vale mais
        val q = Quote(clientName = "Joana", itemsJson = items.toJson(), discountPct = 0.2, autoQtyDiscount = true, shipping = 10.0)
        val t = QuoteMath.totals(q, AppSettings())
        assertEquals(75.0, t.subtotal, 1e-9)
        assertEquals(0.0, t.discount, 1e-9)
        assertEquals(85.0, t.total, 1e-9)
        assertEquals(45.0, t.profit, 1e-9)
    }

    @Test fun itemSemImagemUsaADoProjeto() {
        fun item(img: String, project: Long?) = QuoteItem(projectId = project, name = "x", imageUrl = img, unitCost = 1.0, unitPrice = 2.0)
        val out = listOf(item("a.jpg", 1), item("", 1), item("", 2), item("", null)).withImages(mapOf(1L to "p.jpg"))
        assertEquals(listOf("a.jpg", "p.jpg", "", ""), out.map { it.imageUrl })
    }

    @Test fun avisoDeEstoqueDeInsumo() {
        assertTrue(Accessory(name = "Argola", cost = 0.27, stockQty = 5.0, lowStock = 10.0).isLow)
        assertFalse(Accessory(name = "Argola", cost = 0.27, stockQty = 50.0, lowStock = 10.0).isLow)
        assertFalse(Accessory(name = "Argola", cost = 0.27, stockQty = null, lowStock = 10.0).isLow)   // não controlado
    }
}
