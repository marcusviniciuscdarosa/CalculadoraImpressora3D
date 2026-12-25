package com.calc3d.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** Confere o motor contra os exemplos da planilha Calculadora_Custo_Impressao_3D.xlsm. */
class CostEngineTest {
    private val eps = 0.005

    @Test fun planilhaCalculadoraExemploPortaCuia() {
        // aba Calculadora: 6 g PLA R$90, falha 5%, A1 220 W, 0,5 h, R$0,97/kWh, amort. 0,5/h, argola 0,27, margem 100%
        val r = CostEngine.calculate(CalcInput(
            grams = 6.0, hours = 0.5, accessories = listOf(AccessoryUse("Argola", 0.27)),
            params = CostParams(90.0, 0.05, 220.0, 0.97, 0.0, 0.5, 0.0, 1.0),
        ))
        assertEquals(0.567, r.unit.filament, eps)
        assertEquals(0.1067, r.unit.energy, eps)
        assertEquals(1.1937, r.unitCost, eps)
        assertEquals(2.3874, r.unitPrice, eps)
    }

    @Test fun planilhaComoUsarExemplo() {
        // 50 g PLA R$90, falha 10%, 3 h A1 Mini 170 W, R$0,88, margem 100% → R$ 10,80
        val r = CostEngine.calculate(CalcInput(
            grams = 50.0, hours = 3.0,
            params = CostParams(90.0, 0.10, 170.0, 0.88, 0.0, 0.0, 0.0, 1.0),
        ))
        assertEquals(10.80, r.unitPrice, eps)
    }

    @Test fun planilhaBandeja() {
        // aba Bandeja: 3 peças, 70 g, 5 h, R$80/kg, amort 0,5, acessório 0,28; sozinha 6 g / 0,5 h
        val r = CostEngine.calculate(CalcInput(
            mode = PrintMode.TRAY, grams = 70.0, hours = 5.0, piecesPerTray = 3, singleGrams = 6.0, singleHours = 0.5,
            accessories = listOf(AccessoryUse("x", 0.28)),
            params = CostParams(80.0, 0.05, 220.0, 0.97, 0.0, 0.5, 0.0, 1.0),
        ))
        assertEquals(10.287, r.totalCost, eps)
        assertEquals(3.429, r.unitCost, eps)
        assertEquals(1.1407, r.tray!!.singleUnitCost, eps)
        assertEquals(1.1407 - 3.429, r.tray!!.savingsPerPiece, eps)
    }

    @Test fun porCorUsaPrecoDeCadaFilamento() {
        val r = CostEngine.calculate(CalcInput(
            filamentMode = FilamentMode.PER_COLOR,
            filaments = listOf(FilamentUse(colorId = 1, label = "Preto", colorHex = "#000", pricePerKg = 100.0, grams = 77.94),
                FilamentUse(colorId = 2, label = "Branco", colorHex = "#FFF", pricePerKg = 150.0, grams = 12.47)),
            params = CostParams(failureRate = 0.0, printerWatts = 0.0, amortizationPerHour = 0.0),
        ))
        assertEquals(0.07794 * 100 + 0.01247 * 150, r.unit.filament, eps)
        assertEquals(90.41, CostEngine.totalGrams(CalcInput(filamentMode = FilamentMode.PER_COLOR,
            filaments = listOf(FilamentUse(colorId = 1, label = "", colorHex = "", pricePerKg = 1.0, grams = 77.94),
                FilamentUse(colorId = 2, label = "", colorHex = "", pricePerKg = 1.0, grams = 12.47)))), eps)
    }

    @Test fun mediaDasCores() {
        val input = CalcInput(filamentMode = FilamentMode.AVERAGE,
            filaments = listOf(FilamentUse(colorId = 1, label = "", colorHex = "", pricePerKg = 100.0),
                FilamentUse(colorId = 2, label = "", colorHex = "", pricePerKg = 140.0)))
        assertEquals(120.0, CostEngine.effectivePricePerKg(input), 1e-9)
    }

    @Test fun shopeeFaixas() {
        // custo 10, lucro 25% → alvo 12,5; faixa 1: (12,5+4)/0,8 = 20,625
        val m = MarketplaceEngine.shopee(10.0, 0.25, ShopeeConfig())
        assertEquals(20.625, m.recommendedPrice, eps)
        assertEquals(2.5, m.profit, eps)
    }

    @Test fun mercadoLivre() {
        val cfg = MercadoLivreConfig()
        val m = MarketplaceEngine.mercadoLivre(30.0, 1.0, cfg)
        // (60 + 6,5) / 0,88 = 75,57 (< 79, paga custo fixo)
        assertEquals(75.568, m.recommendedPrice, 0.01)
        assertEquals(30.0, m.profit, 0.01)
        val big = MarketplaceEngine.mercadoLivre(60.0, 1.0, cfg)
        assertEquals(120.0 / 0.88, big.recommendedPrice, 0.01)
    }

    @Test fun arredondamento() {
        assertEquals(14.90, CostEngine.roundPrice(14.43, RoundingRule.CENTS_90), 1e-9)
        assertEquals(15.90, CostEngine.roundPrice(14.95, RoundingRule.CENTS_90), 1e-9)
        assertEquals(15.0, CostEngine.roundPrice(14.01, RoundingRule.INTEGER), 1e-9)
        assertEquals(14.5, CostEngine.roundPrice(14.2, RoundingRule.HALF), 1e-9)
    }

    @Test fun custoDoFilamentoPorCorSomaOTotal() {
        val r = CostEngine.calculate(CalcInput(
            mode = PrintMode.TRAY, piecesPerTray = 9, hours = 3.8, filamentMode = FilamentMode.PER_COLOR,
            filaments = listOf(FilamentUse(colorId = 1, label = "Preto", colorHex = "#000", pricePerKg = 83.75, grams = 77.94),
                FilamentUse(colorId = 2, label = "Branco", colorHex = "#FFF", pricePerKg = 91.48, grams = 12.47)),
        ))
        assertEquals(2, r.filamentParts.size)
        assertEquals(r.total.filament, r.filamentParts.sumOf { it.cost }, 1e-9)
        assertEquals(0.07794 * 83.75 * 1.05, r.filamentParts[0].cost, 1e-9)
        // modo média: partes iguais que somam o total
        val m = CostEngine.calculate(CalcInput(grams = 100.0, filamentMode = FilamentMode.AVERAGE,
            filaments = listOf(FilamentUse(colorId = 1, label = "", colorHex = "", pricePerKg = 80.0),
                FilamentUse(colorId = 2, label = "", colorHex = "", pricePerKg = 120.0))))
        assertEquals(m.total.filament, m.filamentParts.sumOf { it.cost }, 1e-9)
    }

    private fun peca(price: Double, default: Double = 100.0) = CalcInput(grams = 100.0, filamentMode = FilamentMode.PER_COLOR,
        params = CostParams(defaultPricePerKg = default, failureRate = 0.0, printerWatts = 0.0, amortizationPerHour = 0.0, margin = 1.0),
        filaments = listOf(FilamentUse(colorId = 1, label = "", colorHex = "", pricePerKg = price, grams = 100.0)))
    private fun CalcInput.filamentoA(price: Double) = copy(filaments = filaments.map { it.copy(pricePerKg = price) })

    @Test fun precoPraticadoVazioSegueOSugerido() {
        val r = CostEngine.calculate(peca(100.0).withPracticedPrice(null))
        assertEquals(20.0, r.suggestedPrice, 1e-9)
        assertEquals(20.0, r.unitPrice, 1e-9)
        val m = CostEngine.calculate(peca(100.0).withPracticedPrice(25.0))
        assertEquals(20.0, m.suggestedPrice, 1e-9)   // o sugerido não muda
        assertEquals(15.0, m.unitProfit, 1e-9)       // lucro sobre o praticado
        assertEquals(20.0, CostEngine.calculate(peca(100.0).withPracticedPrice(0.0)).unitPrice, 1e-9)
    }

    @Test fun alertaSoQuandoOFilamentoSobeEOPraticadoFicaAbaixo() {
        val p = peca(100.0).withPracticedPrice(22.0)
        assertEquals(null, CostEngine.priceAlert(p))
        assertEquals(null, CostEngine.priceAlert(p.filamentoA(105.0)))                    // sugerido 21, ainda cobre
        val a = CostEngine.priceAlert(p.filamentoA(120.0))!!
        assertEquals(20.0, a.suggestedBefore, 1e-9)
        assertEquals(24.0, a.suggested, 1e-9)
        // preço baixo de propósito: sem alerta até o filamento subir
        val low = peca(100.0).withPracticedPrice(15.0)
        assertEquals(null, CostEngine.priceAlert(low))
        assertEquals(null, CostEngine.priceAlert(low.filamentoA(90.0)))
        assertEquals(15.0, CostEngine.priceAlert(low.filamentoA(110.0))!!.practiced, 1e-9)
        // confirmar o preço de novo encerra o alerta; sem preço praticado nunca há alerta
        assertEquals(null, CostEngine.priceAlert(low.filamentoA(110.0).withPracticedPrice(15.0)))
        assertEquals(null, CostEngine.priceAlert(peca(100.0).filamentoA(200.0)))
        // outra causa (margem) não é filamento mais caro
        assertEquals(null, CostEngine.priceAlert(p.copy(params = p.params.copy(margin = 3.0))))
    }

    @Test fun alertaTambemValeParaOFilamentoPadrao() {
        val p = peca(100.0).copy(filamentMode = FilamentMode.DEFAULT).withPracticedPrice(20.0)
        assertEquals(24.0, CostEngine.priceAlert(p.copy(params = p.params.copy(defaultPricePerKg = 120.0)))!!.suggested, 1e-9)
    }

    @Test fun modoPadraoComCoresUsaSomaDasGramasEPrecoPadrao() {
        val r = CostEngine.calculate(CalcInput(grams = 0.0, filamentMode = FilamentMode.DEFAULT,
            params = CostParams(defaultPricePerKg = 100.0, failureRate = 0.0, printerWatts = 0.0, amortizationPerHour = 0.0),
            filaments = listOf(FilamentUse(colorId = 1, label = "", colorHex = "", pricePerKg = 300.0, grams = 30.0),
                FilamentUse(colorId = 2, label = "", colorHex = "", pricePerKg = 300.0, grams = 20.0))))
        assertEquals(5.0, r.unit.filament, 1e-9)          // 50 g x R$100/kg, ignora o preço das cores
        assertEquals(30.0, r.gramsByFilament[1L]!!, 1e-9) // estoque continua por cor
    }

    @Test fun gastoRealSubstituiOPrevisto() {
        val input = CalcInput(hours = 2.0, filamentMode = FilamentMode.PER_COLOR, params = CostParams(failureRate = 0.05),
            filaments = listOf(
                FilamentUse(colorId = 1, label = "Preto", colorHex = "#000000", pricePerKg = 100.0, grams = 60.0),
                FilamentUse(colorId = 1, label = "Preto", colorHex = "#000000", pricePerKg = 100.0, grams = 40.0),
                FilamentUse(colorId = 2, label = "Branco", colorHex = "#FFFFFF", pricePerKg = 200.0, grams = 50.0)))
        assertEquals(mapOf(1L to 100.0, 2L to 50.0), CostEngine.expectedGrams(input).associate { it.key to it.grams })
        val noFailure = CostEngine.calculate(input.copy(params = input.params.copy(failureRate = 0.0))).totalCost
        assertEquals(noFailure * 2, CostEngine.actualCost(input, PrintUsage(mapOf(1L to 200.0, 2L to 100.0), 300.0, 4.0), 2), 1e-9)
        // 10 g a mais de Preto a R$ 100/kg = R$ 1,00
        assertEquals(noFailure + 1, CostEngine.actualCost(input, PrintUsage(mapOf(1L to 110.0, 2L to 50.0), 160.0, 2.0), 1), 1e-9)
    }

    @Test fun previstoSemGramasPorCorDivideOTotal() {
        val uses = listOf(FilamentUse(colorId = 1, label = "A", colorHex = "", pricePerKg = 1.0), FilamentUse(colorId = 2, label = "B", colorHex = "", pricePerKg = 1.0))
        assertEquals(listOf(40.0, 40.0), CostEngine.expectedGrams(CalcInput(grams = 80.0, filaments = uses)).map { it.grams })
        assertEquals(emptyList<ColorGrams>(), CostEngine.expectedGrams(CalcInput(grams = 80.0)))
    }
}
