package com.calc3d.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class GramsSplitTest {
    private val base = mapOf(1L to 46.05, 2L to 5.48)

    @Test fun mantemProporcaoESomaExata() {
        val r = GramsSplit.scale(base, 60.0)
        assertEquals(60.0, r.values.sum(), 1e-9)
        assertEquals(60 * 46.05 / 51.53, r.getValue(1L), 0.011)
        assertEquals(60 * 5.48 / 51.53, r.getValue(2L), 0.011)
    }

    @Test fun umaCorRecebeOTotal() = assertEquals(43.5, GramsSplit.scale(mapOf(7L to 51.0), 43.5).getValue(7L), 1e-9)

    @Test fun mesmoTotalNaoMudaNada() = assertEquals(base, GramsSplit.scale(base, 51.53))

    @Test fun totalZeroZeraAsCores() = assertEquals(0.0, GramsSplit.scale(base, 0.0).values.sum(), 0.0)
}
