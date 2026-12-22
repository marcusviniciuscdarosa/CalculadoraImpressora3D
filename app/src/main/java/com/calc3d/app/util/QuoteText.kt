package com.calc3d.app.util

import com.calc3d.app.data.AppSettings
import com.calc3d.app.data.Quote
import com.calc3d.app.data.QuoteMath

/** Textos do orçamento, iguais no PDF e no WhatsApp. */
object QuoteText {
    /** Rodapé com a validade deste orçamento. Com data de entrega, tira o "a combinar" do texto padrão. */
    fun footer(q: Quote, s: AppSettings): String {
        val f = s.quoteFooter.replace("7 dias", "${q.validDays} dias")
        return if (q.deliveryAt > 0) f.replace("Prazo de produção a combinar.", "").trim() else f
    }

    /** Orçamento completo em texto (os *asteriscos* são negrito no WhatsApp). */
    fun whatsapp(q: Quote, s: AppSettings): String {
        val t = QuoteMath.totals(q, s)
        return buildString {
            appendLine("Olá ${q.clientName}! Segue o orçamento${if (s.businessName.isNotBlank()) " da ${s.businessName}" else ""}:")
            appendLine()
            q.items().forEach { i ->
                val each = if (i.qty > 1) " (${i.unitPrice.brl()} cada)" else ""
                appendLine("• ${i.qty}x ${i.name}: ${(i.qty * i.unitPrice).brl()}$each")
            }
            appendLine()
            if (t.shipping > 0.004) appendLine("Frete: ${t.shipping.brl()}")
            appendLine("*Total: ${t.total.brl()}*")
            if (q.deliveryAt > 0) appendLine("Expectativa de entrega: ${q.deliveryAt.date()}")
            if (q.notes.isNotBlank()) { appendLine(); appendLine(q.notes.trim()) }
            val footer = footer(q, s)
            if (footer.isNotBlank()) { appendLine(); appendLine(footer) }
        }.trim()
    }
}
