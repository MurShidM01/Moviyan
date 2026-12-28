package com.aliedu.app.moviyan.data.provider

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DramachiProviderTest {

    private val provider = DramachiProvider()

    private fun titleOf(element: JsonElement): String = ((element as JsonObject)["f_title"]).toString().trim('"')

    private fun episode(title: String): JsonObject = buildJsonObject {
        put("f_title", title)
        put("fid", "1")
        put("disk", "1")
    }

    @Test
    fun parsesEpisodeNumbersFromLiveNamingStyles() {
        assertEquals(16, provider.parseEpisodeNumber("Breaking Bad S05E16"))
        assertEquals(16, provider.parseEpisodeNumber("Breaking Bad S05E16 1080p"))
        assertEquals(12, provider.parseEpisodeNumber("Episode 12 - The Test"))
        assertEquals(3, provider.parseEpisodeNumber("EP 3"))
        assertEquals(7, provider.parseEpisodeNumber("E07"))
        assertNull(provider.parseEpisodeNumber("Pilot"))
        assertNull(provider.parseEpisodeNumber("Chapter One"))
    }

    @Test
    fun cleansQualityAndLanguageSuffixesFromEpisodeTitles() {
        assertEquals("Breaking Bad S05E16", provider.cleanEpisodeTitle("Breaking Bad S05E16 1080p"))
        assertEquals("Breaking Bad S05E16", provider.cleanEpisodeTitle("Breaking Bad S05E16 hi DUB"))
        assertEquals("Breaking Bad S05E16", provider.cleanEpisodeTitle("Breaking Bad S05E16 ENG Subbed Full"))
        assertEquals("Pilot", provider.cleanEpisodeTitle("Pilot 720p"))
    }

    @Test
    fun matchesExactSeasonAndEpisodeThenFallsBackToPosition() {
        val listed = listOf(
            episode("Show S05E15"),
            episode("Show S05E16"),
            episode("Show S06E01"),
        )
        val exact = provider.matchEpisodes(listed, 5, 16)
        assertEquals(listOf("Show S05E16"), exact.map(::titleOf))

        // A season 6 entry must not be picked when the caller asked for S05E01.
        val mismatch = provider.matchEpisodes(listOf(episode("Show S06E01")), 5, 1)
        assertEquals(1, mismatch.size)
        assertEquals("Show S06E01", titleOf(mismatch.first()))

        // Unnumbered episodes fall back to their position in the list.
        val unnumbered = listOf(episode("Pilot"), episode("Second"))
        val second = provider.matchEpisodes(unnumbered, 1, 2)
        assertEquals(listOf("Second"), second.map(::titleOf))
        assertEquals(emptyList<JsonElement>(), provider.matchEpisodes(unnumbered, 1, 5))
    }

    @Test
    fun movieEpisodesReturnWholeList() {
        val listed = listOf(episode("Avatar 2009 hd Rip"))
        assertEquals(listed, provider.matchEpisodes(listed, 0, 0))
    }
}
