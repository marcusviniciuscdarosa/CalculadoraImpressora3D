package com.calc3d.app.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

val PtBr: Locale = Locale("pt", "BR")
private val money = NumberFormat.getCurrencyInstance(PtBr)
private val dateFmt = SimpleDateFormat("dd/MM/yyyy", PtBr)
private val dateTimeFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", PtBr)

fun Double.brl(): String = money.format(this).replace('\u00A0', ' ')
/** "De R$ 10,00 até R$ 25,00" (quebra só antes do "até"). Um preço só, ou todos iguais: "R$ 10,00". Ignora preços zerados. */
fun priceRangeLabel(prices: List<Double>): String {
    val valid = prices.filter { it > 0 }
    val min = (valid.minOrNull() ?: 0.0).brl()
    val max = (valid.maxOrNull() ?: 0.0).brl()
    return if (min == max) min else "De $min".replace(' ', '\u00A0') + " " + "até $max".replace(' ', '\u00A0')
}
fun Double.pct(decimals: Int = 0): String = String.format(PtBr, "%.${decimals}f%%", this * 100)
fun Double.num(decimals: Int = 2): String = String.format(PtBr, "%.${decimals}f", this)
fun Double.trimNum(): String {
    if (this == 0.0) return ""
    val s = String.format(PtBr, "%.2f", this).trimEnd('0').trimEnd(',')
    return s
}
fun Long.date(): String = dateFmt.format(Date(this))
fun Long.dateTime(): String = dateTimeFmt.format(Date(this))

/**
 * Valor em reais para mostrar no campo fora da edição: "1234,5" vira "1.234,50".
 * Sempre 2 casas; tarifas digitadas com mais (0,9741) mantêm até 4, para a tela não esconder o valor usado.
 */
fun formatMoneyText(text: String): String {
    val n = text.toNum() ?: return text
    return java.text.DecimalFormat("#,##0.00##", java.text.DecimalFormatSymbols(PtBr)).format(n)
}

/** O calendário do Material trabalha em UTC; o app guarda o meio-dia local, para a data não mudar com o fuso. */
fun Long.pickerToLocal(): Long = java.time.Instant.ofEpochMilli(this).atZone(java.time.ZoneOffset.UTC).toLocalDate()
    .atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
fun Long.localToPicker(): Long = java.time.Instant.ofEpochMilli(this).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()

/** Converte texto digitado (vírgula ou ponto) em número. */
fun String.toNum(): Double? {
    val t = trim().replace(" ", "")
    if (t.isEmpty()) return null
    val norm = if (t.contains(',')) t.replace(".", "").replace(',', '.') else t
    return norm.toDoubleOrNull()
}

/**
 * Aceita "2,5", "2.5", "2:35", "2h35", "2h 35m", "35m", "155min" e devolve horas.
 */
fun parseHours(text: String): Double? {
    val t = text.trim().lowercase(PtBr).replace(" ", "")
    if (t.isEmpty()) return null
    Regex("^(\\d+):(\\d{1,2})$").find(t)?.let { m ->
        return m.groupValues[1].toDouble() + m.groupValues[2].toDouble() / 60
    }
    Regex("^(?:(\\d+)d)?(?:(\\d+)h)?(?:(\\d+)(?:m|min))?(?:(\\d+)s)?$").find(t)?.let { m ->
        val (d, h, mi, s) = m.destructured
        if (d.isNotEmpty() || h.isNotEmpty() || mi.isNotEmpty() || s.isNotEmpty()) {
            return (d.toDoubleOrNull() ?: 0.0) * 24 + (h.toDoubleOrNull() ?: 0.0) +
                (mi.toDoubleOrNull() ?: 0.0) / 60 + (s.toDoubleOrNull() ?: 0.0) / 3600
        }
    }
    Regex("^(\\d+)h(\\d{1,2})$").find(t)?.let { m ->
        return m.groupValues[1].toDouble() + m.groupValues[2].toDouble() / 60
    }
    return t.toNum()
}

fun Double.hoursLabel(): String {
    val totalMin = (this * 60).roundToInt()
    val h = totalMin / 60; val m = totalMin % 60
    return when {
        h == 0 -> "${m}min"
        m == 0 -> "${h}h"
        else -> "${h}h${m.toString().padStart(2, '0')}"
    }
}

fun extractUrl(text: String?): String? =
    text?.let { Regex("https?://[^\\s]+").find(it)?.value?.trimEnd('.', ',', ')') }

fun isMakerWorld(url: String) = url.contains("makerworld", ignoreCase = true)

/** Só os dígitos de um telefone brasileiro (DDD + número), sem o 55 do país. */
fun phoneDigitsBR(text: String): String {
    var d = text.filter(Char::isDigit)
    if (d.length > 11 && d.startsWith("55")) d = d.drop(2)
    return d.take(11)
}

/** Formata como (51) 99999-9999 ou (51) 3333-4444 enquanto digita. */
fun formatPhoneBR(text: String): String {
    val d = phoneDigitsBR(text)
    return when {
        d.isEmpty() -> ""
        d.length <= 2 -> "($d"
        d.length <= 6 -> "(${d.take(2)}) ${d.drop(2)}"
        d.length <= 10 -> "(${d.take(2)}) ${d.substring(2, 6)}-${d.drop(6)}"
        else -> "(${d.take(2)}) ${d.substring(2, 7)}-${d.drop(7)}"
    }
}
