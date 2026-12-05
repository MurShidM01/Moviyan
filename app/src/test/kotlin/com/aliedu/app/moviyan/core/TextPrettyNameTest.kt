package com.aliedu.app.moviyan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextPrettyNameTest {

    @Test
    fun `scene tags and site suffixes are dropped`() {
        assertEquals(
            "DUAL Atmos",
            Text.prettyName("-DL.DUAL.DDP5.1.Atmos.H.265-4kHdHub.Com.mkv"),
        )
    }

    @Test
    fun `resolution and codec disappear because the badge shows them`() {
        assertEquals("The Mosquito Bowl", Text.prettyName("The Mosquito Bowl_2160P"))
        assertEquals("The Mosquito Bowl", Text.prettyName("The Mosquito Bowl_360P 1080p hevc"))
    }

    @Test
    fun `languages and audio flavours survive`() {
        assertEquals(
            "Hindi English Atmos",
            Text.prettyName(".1080p.NF.WEB-DL.Hindi.DDP5.1-English.DDP5.1.Atmos.H.265"),
        )
    }

    @Test
    fun `a name that is only technical still returns something`() {
        val name = Text.prettyName("1080p.WEB-DL.x264.mkv")
        assertTrue(name.isNotBlank())
    }
}
