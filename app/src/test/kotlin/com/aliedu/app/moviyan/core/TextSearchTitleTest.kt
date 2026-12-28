package com.aliedu.app.moviyan.core

import org.junit.Assert.assertEquals
import org.junit.Test

class TextSearchTitleTest {

    @Test
    fun searchTitleDropsLanguageBracketsAndSeasonRanges() {
        assertEquals("Interstellar", Text.searchTitle("Interstellar [Hindi]"))
        assertEquals("MobLand", Text.searchTitle("MobLand S1-S2"))
        assertEquals("Breaking Bad", Text.searchTitle("Breaking Bad S5"))
        assertEquals("Avatar: The Way of Water", Text.searchTitle("Avatar: The Way of Water (2009)"))
        assertEquals("Dune: Part Two", Text.searchTitle("  Dune:   Part Two  "))
    }

    @Test
    fun baseTitleMatchesSameShowAcrossProviders() {
        assertEquals(Text.baseTitle("Interstellar [Hindi]"), Text.baseTitle("Interstellar"))
        assertEquals(Text.baseTitle("Breaking Bad S1-S5"), Text.baseTitle("Breaking Bad"))
        assertEquals("spidermannowayhome", Text.baseTitle("Spider-Man: No Way Home (2021)"))
        assertEquals("", Text.baseTitle(null))
        assertEquals("", Text.baseTitle("   "))
    }
}
