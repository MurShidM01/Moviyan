package com.aliedu.app.moviyan.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdultContentTest {
    @Test
    fun ordinaryTitlesPass() {
        assertFalse(AdultContent.isAdult("Inception"))
        assertFalse(AdultContent.isAdult("Adult Swim Nights"))
        assertFalse(AdultContent.isAdult("The Last of Us", listOf("Drama")))
    }

    @Test
    fun explicitTitlesAreCaught() {
        assertTrue(AdultContent.isAdult("XXX: Return of Xander Cage"))
        assertTrue(AdultContent.isAdult("Sex Education"))
        assertTrue(AdultContent.isAdult("Some NSFW Collection"))
        assertTrue(AdultContent.isAdult("18+ Desi Shorts"))
    }

    @Test
    fun adultGenreIsEnough() {
        assertTrue(AdultContent.isAdult("Untitled", listOf("Adult")))
        assertTrue(AdultContent.isAdult("Untitled", listOf("Erotica")))
    }

    @Test
    fun missingTitleIsNotAdult() {
        assertFalse(AdultContent.isAdult(null))
        assertFalse(AdultContent.isAdult("  "))
    }
}
