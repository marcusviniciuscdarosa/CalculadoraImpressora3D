package com.calc3d.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/** Baseado na captura do Bambu Studio (Slicing Result): 2 filamentos, 46,05 g + 5,48 g = 51,53 g, 3h52m. */
class SlicerResultParserTest {
    private fun b(t: String, l: Int, top: Int, r: Int, bot: Int) = OcrBox(t, l, top, r, bot)

    private val common = listOf(
        b("Slicing Result", 15, 8, 100, 24),
        b("Filament", 15, 60, 70, 76), b("Model", 80, 60, 120, 76), b("Support", 160, 60, 210, 76),
        b("Purged", 237, 60, 280, 76), b("Tower", 315, 60, 355, 76), b("Total", 393, 60, 430, 76),
        b("■ 1", 15, 92, 40, 108), b("2", 30, 130, 40, 146), b("Total", 15, 166, 48, 182),
        b("Filament change times: 54", 15, 200, 180, 216),
        b("Prepare and timelapse time: 6m43s + 9m31s", 15, 268, 290, 284),
        b("Model printing time: 3h36m", 15, 290, 260, 306),
        b("Total time: 3h52m", 15, 312, 260, 328),
    )

    @Test fun celulasSeparadas() {
        val cells = listOf(
            b("4.98 m", 80, 84, 115, 98), b("15.81 g", 80, 101, 120, 115), b("1.56 g", 160, 101, 195, 115),
            b("20.18 g", 237, 101, 280, 115), b("8.50 g", 315, 101, 350, 115), b("46.05 g", 393, 101, 435, 115),
            b("0.19 g", 80, 139, 115, 153), b("0.00 g", 160, 139, 195, 153), b("3.56 g", 237, 139, 272, 153),
            b("1.72 g", 315, 139, 350, 153), b("5.48 g", 393, 139, 428, 153),
            b("16.00 g", 80, 175, 120, 189), b("1.56 g", 160, 175, 195, 189), b("23.74 g", 237, 175, 280, 189),
            b("10.22 g", 315, 175, 355, 189), b("51.53 g", 393, 175, 435, 189),
        )
        val r = SlicerResultParser.parse(common + cells)
        assertEquals(2, r.filaments.size)
        assertEquals(46.05, r.filaments[0].grams, 1e-9)
        assertEquals(5.48, r.filaments[1].grams, 1e-9)
        assertEquals(1, r.filaments[0].index); assertEquals(2, r.filaments[1].index)
        assertNotNull(r.filaments[0].label)
        assertEquals(51.53, r.totalGrams!!, 1e-9)
        assertEquals(3 + 52 / 60.0, r.hours!!, 1e-9)
    }

    @Test fun linhasJuntas() {
        val rows = listOf(
            b("15.81 g 1.56 g 20.18 g 8.50 g 46.05 g", 80, 101, 435, 115),
            b("0.19 g 0.00 g 3.56 g 1.72 g 5.48 g", 80, 139, 430, 153),
            b("16.00 g 1.56 g 23.74 g 10.22 g 51.53 g", 80, 175, 435, 189),
        )
        val r = SlicerResultParser.parse(common + rows)
        assertEquals(listOf(46.05, 5.48), r.filaments.map { it.grams })
        assertEquals(51.53, r.totalGrams!!, 1e-9)
    }

    @Test fun tempoEmPortugues() {
        assertEquals(1.5, SlicerResultParser.parseTime("Tempo total: 1h30m")!!, 1e-9)
    }
}
