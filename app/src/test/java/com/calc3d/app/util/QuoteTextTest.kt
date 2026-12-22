package com.calc3d.app.util

import com.calc3d.app.data.AppSettings
import com.calc3d.app.data.Quote
import com.calc3d.app.data.QuoteItem
import com.calc3d.app.data.toJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuoteTextTest {
    private val items = listOf(
        QuoteItem(name = "Chaveiro", qty = 10, unitCost = 1.0, unitPrice = 7.5),
        QuoteItem(name = "Vaso", qty = 1, unitCost = 20.0, unitPrice = 60.0))
    private val day = 1_800_000_000_000L

    @Test fun textoCompleto() {
        val q = Quote(clientName = "Joana", itemsJson = items.toJson(), shipping = 12.0, validDays = 15, deliveryAt = day, notes = "Cor azul")
        assertEquals("""
            Olá Joana! Segue o orçamento:

            • 10x Chaveiro: R$ 75,00 (R$ 7,50 cada)
            • 1x Vaso: R$ 60,00

            Frete: R$ 12,00
            *Total: R$ 147,00*
            Expectativa de entrega: ${day.date()}

            Cor azul

            Orçamento válido por 15 dias.
        """.trimIndent(), QuoteText.whatsapp(q, AppSettings()))
    }

    @Test fun semDataMantemPrazoACombinar() {
        val text = QuoteText.whatsapp(Quote(clientName = "Joana", itemsJson = items.toJson()), AppSettings())
        assertTrue(text.endsWith("Orçamento válido por 7 dias. Prazo de produção a combinar."))
        assertTrue("entrega" !in text && "Frete" !in text)
    }
}
