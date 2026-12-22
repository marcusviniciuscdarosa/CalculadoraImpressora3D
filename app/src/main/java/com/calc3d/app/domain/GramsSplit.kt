package com.calc3d.app.domain

import kotlin.math.round

object GramsSplit {
    /**
     * Divide um novo total de plástico entre as cores, mantendo a proporção de [base].
     * Trabalha com 2 casas (as mesmas da tela); a sobra do arredondamento vai para a maior cor, para a soma bater.
     */
    fun scale(base: Map<Long, Double>, total: Double): Map<Long, Double> {
        val sum = base.values.sum()
        if (base.isEmpty() || sum <= 0) return base
        val cents = round(total.coerceAtLeast(0.0) * 100).toLong()
        val parts = base.mapValues { (_, g) -> (cents * (g / sum)).toLong() }.toMutableMap()
        val biggest = base.maxByOrNull { it.value }!!.key
        parts[biggest] = parts.getValue(biggest) + cents - parts.values.sum()
        return parts.mapValues { it.value / 100.0 }
    }
}
