package com.calc3d.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Notas fictícias, no mesmo formato das reais. */
class DanfeParserTest {

    private fun det(desc: String, prod: Double, frete: Double, disc: Double, qty: Double = 1.0, unit: String = "un") =
        "<det><prod><xProd>$desc</xProd><uCom>$unit</uCom><qCom>$qty</qCom><vProd>$prod</vProd><vFrete>$frete</vFrete>" +
            "<vDesc>$disc</vDesc><indTot>1</indTot></prod></det>"

    private fun xml(total: Double, vararg det: String) = ("""<?xml version="1.0" encoding="UTF-8"?><nfeProc xmlns="http://www.portalfiscal.inf.br/nfe"><NFe><infNFe>
        <ide><nNF>139088</nNF><dhEmi>2026-12-21T09:11:31-03:00</dhEmi></ide>
        <emit><xNome>F3DBR COMERCIO LTDA</xNome><xFant>Filamentos 3D Brasil</xFant></emit>${det.joinToString("")}
        <total><ICMSTot><vNF>$total</vNF></ICMSTot></total></infNFe></NFe></nfeProc>""").toByteArray()

    private val pdf = """
        RECEBEMOS DE F3DBR COMERCIO LTDA OS PRODUTOS CONSTANTES DA NOTA FISCAL INDICADA AO LADO
        www.filamentos3dbrasil.com.br
        4326 1200 0000 0000 0000 5500 1000 1390 8810 0000 0000
        DESTINATÁRIO / REMETENTE
        NOME / RAZÃO SOCIAL CNPJ/CPF DATA EMISSÃO
        Fulano 000.000.000-00 21/12/2026
        BASE DE CÁLCULO DO ICMS VALOR DO ICMS VALOR TOTAL DOS PRODUTOS
        395,73 67,27 432,79
        VALOR DO FRETE VALOR DO SEGURO DESCONTO VALOR TOTAL DA NOTA
        15,22 0,00 52,28 395,73
        365 Filamento PLA Premium 1Kg F3D - Granito 39169010 000 5.102 un 1,0000 88,780000 88,78 81,18 13,80 0,00 17,00 0,00
        GTIN/EAN: 7908416900804 CCLASSTRIB 000001
        BC IBS/CBS 59,87 IBS UF 0,10% · 0,06 IBS MUN 0,00% · 0,00 CBS 0,90% · 0,54 IS
        22 Filamento PLA Premium 1Kg F3D - Vermelho 39169010 000 5.102 un 1,0000 88,780000 88,78 81,18 13,80 0,00 17,00 0,00
        4004 Filamento PETG 1Kg 39169010 000 5.102 un 1,0000 77,670000 77,67 71,02 12,07 0,00 17,00 0,00
        F3D - Preto
        241 Filamento PLA Premium 1Kg F3D - Nude 39169010 000 5.102 un 1,0000 88,780000 88,78 81,18 13,80 0,00 17,00 0,00
        58 Filamento PLA Premium 1Kg F3D - Cinza 39169010 000 5.102 un 1,0000 88,780000 88,78 81,17 13,80 0,00 17,00 0,00
        DADOS ADICIONAIS
        Texto que não é produto
    """.trimIndent()

    @Test fun xmlRateiaFreteEDesconto() {
        val nf = DanfeParser.parseXml(xml(152.20, det("Filamento PLA Premium 1Kg F3D - Granito", 88.78, 3.12, 10.72),
            det("Filamento PETG 1Kg F3D - Preto", 77.67, 2.73, 9.38)))
        assertEquals("139088", nf.number)
        assertEquals(listOf(81.18, 71.02), DanfeParser.allocate(nf.total, nf.items.map { it.value }))
        val d = DanfeParser.drafts(nf)
        assertEquals(listOf("Granito", "Preto"), d.map { it.colorName })
        assertEquals(listOf("PLA", "PETG"), d.map { it.material })
        assertTrue(d.all { it.brand == "Filamentos 3D Brasil" && it.spoolG == 1000.0 && it.rolls == 1 && it.include })
    }

    @Test fun pdfDaOMesmoResultado() {
        val nf = DanfeParser.parsePdfText(pdf)
        assertNull(nf.warning)
        assertEquals("139088", nf.number)
        assertEquals(395.73, nf.total, 0.001)
        assertTrue(nf.issuedAt > 0)
        val d = DanfeParser.drafts(nf)
        assertEquals(listOf("Granito", "Vermelho", "Preto", "Nude", "Cinza"), d.map { it.colorName })
        assertEquals("PETG", d[2].material)
        assertTrue(d.all { it.brand == "Filamentos 3D Brasil" })
        val costs = DanfeParser.allocate(nf.total, nf.items.map { it.value })
        assertEquals(71.02, costs[2], 0.001)
        assertEquals(395.73, costs.sum(), 0.001)
    }

    @Test fun pdfAvisaQuandoFaltaItem() {
        val semUm = pdf.lines().filterNot { it.contains("Nude") }.joinToString("\n")
        assertTrue(DanfeParser.parsePdfText(semUm).warning!!.contains("não fecham"))
    }

    @Test fun quantidadePesoEItensQueNaoSaoFilamento() {
        val d = DanfeParser.drafts(DanfeParser.parseXml(xml(500.0,
            det("FILAMENTO PLA SILK 500G VOOLT3D - AZUL MARINHO", 200.0, 0.0, 0.0, qty = 4.0),
            det("Filamento PETG Black 1kg 1.75mm Masterprint", 200.0, 0.0, 0.0, qty = 2.0, unit = "KG"),
            det("Bico hotend 0.4mm", 100.0, 0.0, 0.0))))
        assertEquals(listOf(4, 2, 1), d.map { it.rolls })
        assertEquals(500.0, d[0].spoolG, 0.0)
        assertEquals("Silk", d[0].finish)
        assertEquals("Voolt3D", d[0].brand)
        assertEquals("Azul marinho", d[0].colorName)
        assertEquals("Preto", d[1].colorName)
        assertEquals("Masterprint", d[1].brand)
        assertFalse(d[2].include)
    }

    @Test fun rateioFechaNosCentavos() {
        assertEquals(100.0, DanfeParser.allocate(100.0, listOf(1.0, 1.0, 1.0)).sum(), 0.0001)
        assertEquals(listOf(5.0, 5.0), DanfeParser.allocate(10.0, listOf(0.0, 0.0)))
    }

    @Test fun recusaArquivosErrados() {
        assertThrows(DanfeException::class.java) { DanfeParser.parseXml("<a/>".toByteArray()) }
        assertThrows(DanfeException::class.java) { DanfeParser.parsePdfText("um texto qualquer") }
        assertThrows(DanfeException::class.java) { DanfeParser.parsePdfText("") }
    }
}
