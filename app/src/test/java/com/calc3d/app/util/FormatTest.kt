package com.calc3d.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test fun moedaAoSairDoCampo() {
        assertEquals("12,00", formatMoneyText("12"))
        assertEquals("7,50", formatMoneyText("7.5"))
        assertEquals("1.234,50", formatMoneyText("1234,5"))
        assertEquals(1234.5, formatMoneyText("1234,5").toNum()!!, 1e-9)
        assertEquals("0,9741", formatMoneyText("0,9741")) // tarifa: não esconde o valor usado
        assertEquals("", formatMoneyText(""))
        assertEquals("abc", formatMoneyText("abc"))
    }

    @Test fun dataDoCalendarioNaoMudaComOFuso() {
        val before = java.util.TimeZone.getDefault()
        try {
            for (tz in listOf("America/Sao_Paulo", "Asia/Tokyo", "UTC")) {
                java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(tz))
                val picked = java.time.LocalDate.of(2027, 1, 10).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
                val local = picked.pickerToLocal()
                assertEquals(java.time.LocalDate.of(2027, 1, 10), java.time.Instant.ofEpochMilli(local).atZone(java.time.ZoneId.systemDefault()).toLocalDate())
                assertEquals(picked, local.localToPicker())
            }
        } finally { java.util.TimeZone.setDefault(before) }
    }

    @Test fun mascaraTelefone() {
        assertEquals("(51", formatPhoneBR("51"))
        assertEquals("(51) 9876", formatPhoneBR("519876"))
        assertEquals("(51) 3333-4444", formatPhoneBR("5133334444"))
        assertEquals("(51) 99876-5432", formatPhoneBR("51998765432"))
        assertEquals("(51) 99876-5432", formatPhoneBR("+55 51 99876-5432"))
        assertEquals("51998765432", phoneDigitsBR("(51) 99876-5432"))
    }

    @Test fun faixaDePrecoDasVersoes() {
        fun f(vararg v: Double) = priceRangeLabel(v.toList()).replace('\u00A0', ' ')
        assertEquals("De R$ 18,50 até R$ 51,48", f(30.0, 51.48, 18.5))
        assertEquals("R$ 20,00", f(20.0, 20.001))   // iguais em centavos
        assertEquals("R$ 20,00", f(0.0, 20.0))      // versão sem dados não vira "De R$ 0,00"
        assertEquals("R$ 0,00", f(0.0))
        assertEquals("De\u00A0R$\u00A01,00 até\u00A0R$\u00A02,00", priceRangeLabel(listOf(1.0, 2.0)))
    }
}
