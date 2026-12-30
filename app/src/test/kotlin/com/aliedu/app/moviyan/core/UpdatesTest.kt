package com.aliedu.app.moviyan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {

    @Test
    fun `unpadded date tags compare by calendar day`() {
        assertEquals(20261204, Updates.codeOf("v2026.12.4"))
        assertEquals(20261203, Updates.codeOf("v2026.12.03"))
        assertTrue(
            "December 4 must rank above December 3",
            Updates.codeOf("v2026.12.4") > Updates.codeOf("v2026.12.03"),
        )
    }

    @Test
    fun `plain numeric tags still parse`() {
        assertEquals(20261204, Updates.codeOf("20261204"))
    }
}
