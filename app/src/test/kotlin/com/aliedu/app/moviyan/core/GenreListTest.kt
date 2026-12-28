package com.aliedu.app.moviyan.core

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class GenreListTest {

    private fun genres(json: String): List<String> =
        Json.parseToJsonElement(json).genreList()

    @Test
    fun readsArrayGenresAndDedupes() {
        assertEquals(
            listOf("Drama", "Thriller"),
            genres("""{"genres":["Drama"," Thriller ","Drama",""]}"""),
        )
        assertEquals(
            listOf("Comedy"),
            genres("""{"genre":["Comedy"]}"""),
        )
    }

    @Test
    fun readsCommaSeparatedStrings() {
        assertEquals(
            listOf("Action", "Sci-Fi", "Adventure"),
            genres("""{"genre":"Action, Sci-Fi,Adventure"}"""),
        )
        assertEquals(
            listOf("Drama", "Romance"),
            genres("""{"genres":"Drama, Romance"}"""),
        )
    }

    @Test
    fun missingOrMalformedReturnsEmpty() {
        assertEquals(emptyList<String>(), genres("""{"title":"x"}"""))
        assertEquals(emptyList<String>(), genres("""{"genres":42}"""))
    }
}
