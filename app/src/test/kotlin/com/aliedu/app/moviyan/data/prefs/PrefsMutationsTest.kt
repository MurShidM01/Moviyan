package com.aliedu.app.moviyan.data.prefs

import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.MediaId
import com.aliedu.app.moviyan.data.model.MediaType
import com.aliedu.app.moviyan.data.model.ProviderKind
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrefsMutationsTest {

    private fun item(value: String) = CatalogItem(
        id = MediaId(ProviderKind.MOVIEBOX, value),
        title = "Title $value",
        type = MediaType.MOVIE,
    )

    private fun history(value: String) = HistoryEntry(
        details = MediaDetails(
            id = MediaId(ProviderKind.MOVIEBOX, value),
            title = "Title $value",
            type = MediaType.MOVIE,
        ),
    )

    private fun resume(key: String) = ResumeEntry(key, 1, 1, 20_000, 60_000)

    @Test
    fun recentSearchesDedupeCaseInsensitivelyAndCap() {
        var current = emptyList<String>()
        repeat(12) { current = mergeRecentSearches(current, "query $it") }
        assertEquals(8, current.size)
        current = mergeRecentSearches(current, "QUERY 11")
        assertEquals("QUERY 11", current.first())
        assertEquals(8, current.size)
        assertEquals(1, current.count { it.equals("query 11", ignoreCase = true) })
        assertEquals(current, mergeRecentSearches(current, "x"))
    }

    @Test
    fun favoritesToggleAndKeepNewestFirst() {
        var current = emptyList<CatalogItem>()
        current = mergeFavorites(current, item("a"))
        current = mergeFavorites(current, item("b"))
        assertEquals(listOf("b", "a"), current.map { it.id.value })
        current = mergeFavorites(current, item("a"))
        assertEquals(listOf("b"), current.map { it.id.value })
    }

    @Test
    fun historyAndResumeDedupeAndCap() {
        var entries = emptyList<HistoryEntry>()
        repeat(70) { entries = mergeHistoryEntries(entries, history("h$it")) }
        assertEquals(60, entries.size)
        assertEquals("h69", entries.first().details.id.value)
        entries = mergeHistoryEntries(entries, history("h69"))
        assertEquals(60, entries.size)
        assertEquals(1, entries.count { it.details.id.value == "h69" })

        var resumes = emptyList<ResumeEntry>()
        repeat(130) { resumes = mergeResumeEntries(resumes, resume("r$it")) }
        assertEquals(120, resumes.size)
        val updated = mergeResumeEntries(resumes, resume("r50").copy(positionMs = 42))
        assertEquals(120, updated.size)
        assertEquals(42, updated.first().positionMs)
        assertEquals(1, updated.count { it.key == "r50" })
    }

    @Test
    fun corruptJsonIsReturnedForQuarantineWithoutThrowing() {
        val serializer = ListSerializer(CatalogItem.serializer())
        val corrupt = "{not valid json"
        val decoded = PrefsJson.decode(corrupt, serializer, emptyList())
        assertTrue(decoded.value.isEmpty())
        assertEquals(corrupt, decoded.corruptRaw)
        val missing = PrefsJson.decode(null, serializer, emptyList())
        assertTrue(missing.value.isEmpty())
        assertNull(missing.corruptRaw)
        val validJson = PrefsJson.json.encodeToString(serializer, listOf(item("ok")))
        val valid = PrefsJson.decode(validJson, serializer, emptyList())
        assertEquals(listOf("ok"), valid.value.map { it.id.value })
        assertNull(valid.corruptRaw)
    }

    @Test
    fun recentSearchParsingIgnoresBlankLines() {
        assertEquals(listOf("one", "two"), parseRecentSearches("one\n\n  two  \n"))
        assertTrue(parseRecentSearches(null).isEmpty())
    }
}
