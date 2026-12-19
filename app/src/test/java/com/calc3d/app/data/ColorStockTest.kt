package com.calc3d.app.data

import com.calc3d.app.domain.BoxLabelParser
import com.calc3d.app.domain.ColorNames
import com.calc3d.app.domain.Materials
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorStockTest {
    private fun roll(id: Long, price: Double, rem: Double, spool: Double = 1000.0, at: Long = id) =
        Filament(id = id, brand = "b$id", colorName = "Preto", pricePerKg = price, remainingG = rem, spoolWeightG = spool, colorId = 1, purchasedAt = at)

    @Test fun mediaPonderadaPeloQueResta() {
        // 1000 g a R$80 + 250 g a R$120 -> (80*1000 + 120*250)/1250 = 88
        assertEquals(88.0, ColorStock.weightedPrice(listOf(roll(1, 80.0, 1000.0), roll(2, 120.0, 250.0)))!!, 1e-9)
    }

    @Test fun semEstoqueUsaUltimaCompra() {
        val a = roll(1, 80.0, 0.0).copy(archived = true)
        val b = roll(2, 95.0, 0.0, at = 99).copy(archived = true)
        assertEquals(95.0, ColorStock.weightedPrice(listOf(a, b))!!, 1e-9)
        assertNull(ColorStock.weightedPrice(emptyList()))
    }

    @Test fun baixaSaiDoRoloAbertoEPassaParaOProximo() {
        val aberto = roll(2, 100.0, 300.0)   // parcial: em uso
        val cheio = roll(1, 80.0, 1000.0)    // mais antigo, mas cheio
        val r = ColorStock.consume(listOf(cheio, aberto), 500.0)
        val byId = r.updated.associateBy { it.id }
        assertEquals(0.0, byId[2]!!.remainingG, 1e-9)
        assertTrue(byId[2]!!.archived)              // acabou
        assertEquals(800.0, byId[1]!!.remainingG, 1e-9)
        assertEquals(0.0, r.missingG, 1e-9)
    }

    @Test fun baixaMaiorQueEstoqueAvisaFalta() {
        val r = ColorStock.consume(listOf(roll(1, 80.0, 100.0)), 150.0)
        assertEquals(50.0, r.missingG, 1e-9)
    }

    @Test fun separaMaterialEAcabamento() {
        assertEquals("PLA" to "Matte", Materials.split("PLA Matte"))
        assertEquals("PLA" to "Silk", Materials.split("Silk PLA+"))
        assertEquals("PETG" to "Padrão", Materials.split("PETG"))
        assertEquals("PLA" to "Lite", Materials.split("PLA Lite"))
        assertEquals("PLA" to "Velvet", Materials.split("PLA Velvet"))
        // PLA e PETG da mesma cor são grupos diferentes
        assertTrue(colorKey("PLA", "Padrão", "Azul") != colorKey("PETG", "Padrão", "Azul"))
        assertEquals(colorKey("PLA", "Padrão", "Preto"), colorKey("pla", "padrao", " preto "))
    }

    @Test fun sugestoesDeCorPorNome() {
        assertEquals("Prata", ColorNames.suggest("prat").first().name)
        assertEquals("Azul claro", ColorNames.find("Light Blue PLA")!!.name)
        assertEquals("Ciano", ColorNames.nearest("#00A9E0").name)
    }

    @Test fun etiquetaDaCaixaCreatorally() {
        val ocr = """
            Manufactured by / Fabriqué par / Fabricado por / Hergestellt von /
            Guangdong Yuke New Materials Technology Co., LTD.
            No. 87, Crown Avenue, Hecheng Town,Heshan City, Jiangmen City,
            Made in China
            creatorally.com
            service@creatorally.com
            Silk PLA+
            Silk Silver
            00160903H Ø1.75mm 1kg
            Print Temp:190-220℃ Bed temp:50-60℃
            Spool Temperature Resistance :<70℃
        """.trimIndent()
        val g = BoxLabelParser.parse(ocr)
        assertEquals("Creatorally", g.brand)
        assertEquals("PLA", g.material)
        assertEquals("Silk", g.finish)
        assertEquals("Prata", g.color!!.name)
        assertEquals(1000.0, g.weightG!!, 1e-9)
        assertEquals(1.75, g.diameterMm!!, 1e-9)
    }

    @Test fun marcaPeloSiteQuandoDesconhecida() {
        assertEquals("Fooplast", BoxLabelParser.detectBrand("visit fooplast.com for more"))
        assertEquals("Bambu Lab", BoxLabelParser.detectBrand("BAMBU LAB PLA Basic"))
    }

    @Test fun mediaPlaDoEstoqueJuntaPadraoMatteLite() {
        fun col(id: Long, mat: String, fin: String) = FilamentColor(id = id, material = mat, finish = fin, name = "c$id")
        fun r(id: Long, cid: Long, price: Double, g: Double) = Filament(id = id, brand = "b", colorName = "c", pricePerKg = price, remainingG = g, colorId = cid)
        val sums = ColorStock.summarize(
            listOf(col(1, "PLA", "Padrão"), col(2, "PLA", "Matte"), col(3, "PLA", "Lite"), col(4, "PLA", "Silk"), col(5, "PETG", "Padrão")),
            listOf(r(1, 1, 80.0, 1000.0), r(2, 2, 90.0, 500.0), r(3, 3, 140.0, 500.0), r(4, 4, 200.0, 1000.0), r(5, 5, 60.0, 1000.0)),
        )
        // (80*1000 + 90*500 + 140*500) / 2000 = 97,5  (Silk e PETG ficam de fora)
        assertEquals(97.5, ColorStock.basePlaAverage(sums)!!, 1e-9)
        assertNull(ColorStock.basePlaAverage(emptyList()))
    }

    @Test fun contadoresDaImpressora() {
        val a1 = Printer(id = 1, name = "Bambu Lab A1", watts = 220.0, pricePaid = 4000.0, isDefault = true)
        val p1s = Printer(id = 2, name = "Bambu Lab P1S", watts = 350.0)
        val jobs = listOf(
            PrintJob(printerId = 1, name = "Chaveiros", pieces = 9, hours = 3.8, cost = 11.25, revenue = 22.50),
            PrintJob(printerId = 1, name = "Pedido Joana", pieces = 1, hours = 2.0, cost = 10.0, revenue = 30.0),
            PrintJob(printerId = 2, name = "Vaso", pieces = 1, hours = 5.0, cost = 8.0, revenue = 20.0),
        )
        val st = PrinterStats.of(listOf(p1s, a1), jobs)
        assertEquals("Bambu Lab A1", st.first().printer.name)     // padrão primeiro
        val a = st.first()
        assertEquals(2, a.prints); assertEquals(10, a.pieces)
        assertEquals(5.8, a.hours, 1e-9)
        assertEquals(31.25, a.profit, 1e-9)
        assertEquals(31.25 / 4000.0, a.payback!!, 1e-9)
        assertNull(st[1].payback)                                  // sem valor pago
    }
}
