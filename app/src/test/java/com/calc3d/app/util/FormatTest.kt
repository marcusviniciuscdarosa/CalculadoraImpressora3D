package com.calc3d.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test fun mascaraTelefone() {
        assertEquals("(51", formatPhoneBR("51"))
        assertEquals("(51) 9876", formatPhoneBR("519876"))
        assertEquals("(51) 3333-4444", formatPhoneBR("5133334444"))
        assertEquals("(51) 99876-5432", formatPhoneBR("51998765432"))
        assertEquals("(51) 99876-5432", formatPhoneBR("+55 51 99876-5432"))
        assertEquals("51998765432", phoneDigitsBR("(51) 99876-5432"))
    }
}
