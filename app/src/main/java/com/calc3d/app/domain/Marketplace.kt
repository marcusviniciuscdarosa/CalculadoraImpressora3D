package com.calc3d.app.domain

import kotlinx.serialization.Serializable
import kotlin.math.min

@Serializable
data class ShopeeBand(val label: String, val from: Double, val to: Double, val commission: Double, val fixedFee: Double)

@Serializable
data class ShopeeConfig(
    val bands: List<ShopeeBand> = listOf(
        ShopeeBand("Até R$ 79,99", 0.0, 79.99, 0.20, 4.0),
        ShopeeBand("R$ 80 a R$ 99,99", 80.0, 99.99, 0.14, 16.0),
        ShopeeBand("R$ 100 a R$ 199,99", 100.0, 199.99, 0.14, 20.0),
        ShopeeBand("Acima de R$ 200", 200.0, 999_999_999.0, 0.14, 26.0),
    ),
    /** Taxa extra CPF alto volume (R$/item). */
    val highVolumeCpfExtra: Double = 3.0,
    val useHighVolumeCpf: Boolean = false,
)

@Serializable
data class MercadoLivreConfig(
    val classicCommission: Double = 0.12,
    val premiumCommission: Double = 0.17,
    val usePremium: Boolean = false,
    /** Limite abaixo do qual há custo fixo por unidade. */
    val fixedFeeThreshold: Double = 79.0,
    /** Custo fixo por unidade abaixo do limite (logística Flex / envio próprio). */
    val fixedFee: Double = 6.50,
    /** Se a logística usada cobra o custo fixo (Full/Coleta/Agência geralmente não cobram). */
    val logisticsChargesFixedFee: Boolean = true,
    /** Abaixo deste preço o custo fixo é limitado à metade do preço. */
    val halfPriceCapBelow: Double = 19.0,
    /** Parte do frete grátis paga pelo vendedor acima do limite (R$). */
    val freightAboveThreshold: Double = 0.0,
)

data class MarketplaceResult(
    val name: String,
    val detail: String,
    val recommendedPrice: Double,
    val consideredPrice: Double,
    val commissionPct: Double,
    val commission: Double,
    val fixedFees: Double,
    val netReceived: Double,
    val profit: Double,
    val marginOnCost: Double,
)

object MarketplaceEngine {

    fun shopee(cost: Double, desiredProfit: Double, cfg: ShopeeConfig, manualPrice: Double? = null): MarketplaceResult {
        val extra = if (cfg.useHighVolumeCpf) cfg.highVolumeCpfExtra else 0.0
        val target = cost * (1 + desiredProfit)
        val recommended = cfg.bands.firstNotNullOfOrNull { b ->
            val c = (target + b.fixedFee + extra) / (1 - b.commission)
            if (c >= b.from && c <= b.to + 0.005) c else null
        } ?: cfg.bands.last().let { (target + it.fixedFee + extra) / (1 - it.commission) }
        val price = manualPrice?.takeIf { it > 0 } ?: recommended
        val band = cfg.bands.lastOrNull { price >= it.from } ?: cfg.bands.first()
        val commission = price * band.commission
        val fixed = band.fixedFee + extra
        val net = price - commission - fixed
        val profit = net - cost
        return MarketplaceResult(
            name = "Shopee", detail = band.label, recommendedPrice = recommended, consideredPrice = price,
            commissionPct = band.commission, commission = commission, fixedFees = fixed,
            netReceived = net, profit = profit, marginOnCost = if (cost > 0) profit / cost else 0.0,
        )
    }

    private fun mlFixed(price: Double, cfg: MercadoLivreConfig): Double {
        if (price >= cfg.fixedFeeThreshold) return cfg.freightAboveThreshold
        if (!cfg.logisticsChargesFixedFee) return 0.0
        return if (price < cfg.halfPriceCapBelow) min(cfg.fixedFee, price / 2) else cfg.fixedFee
    }

    fun mercadoLivre(cost: Double, desiredProfit: Double, cfg: MercadoLivreConfig, manualPrice: Double? = null): MarketplaceResult {
        val comm = if (cfg.usePremium) cfg.premiumCommission else cfg.classicCommission
        val target = cost * (1 + desiredProfit)
        // Tenta faixa abaixo do limite; se não couber, acima do limite; se cair no vão, usa o limite.
        val below = if (cfg.logisticsChargesFixedFee) (target + cfg.fixedFee) / (1 - comm) else target / (1 - comm)
        val recommended = when {
            below < cfg.fixedFeeThreshold -> {
                // refina para o teto de metade do preço abaixo de R$19
                if (below < cfg.halfPriceCapBelow && cfg.logisticsChargesFixedFee) {
                    val alt = target / (1 - comm - 0.5)
                    if (alt > 0 && alt < cfg.halfPriceCapBelow && mlFixed(alt, cfg) < cfg.fixedFee) alt else below
                } else below
            }
            else -> {
                val above = (target + cfg.freightAboveThreshold) / (1 - comm)
                if (above >= cfg.fixedFeeThreshold) above else cfg.fixedFeeThreshold
            }
        }
        val price = manualPrice?.takeIf { it > 0 } ?: recommended
        val commission = price * comm
        val fixed = mlFixed(price, cfg)
        val net = price - commission - fixed
        val profit = net - cost
        return MarketplaceResult(
            name = "Mercado Livre", detail = if (cfg.usePremium) "Anúncio Premium" else "Anúncio Clássico",
            recommendedPrice = recommended, consideredPrice = price, commissionPct = comm,
            commission = commission, fixedFees = fixed, netReceived = net, profit = profit,
            marginOnCost = if (cost > 0) profit / cost else 0.0,
        )
    }
}
