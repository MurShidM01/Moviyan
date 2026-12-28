package com.aliedu.app.moviyan.data.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.MediaId
import com.aliedu.app.moviyan.data.model.MediaType
import com.aliedu.app.moviyan.data.model.ProviderKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StoreAtomicityTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val scopes = mutableListOf<CoroutineScope>()

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
    }

    private fun newStore(): Pair<Store, androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>> {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob()).also { scopes += it }
        val file = File(temp.root, "store-${System.nanoTime()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file },
        )
        return Store(dataStore) to dataStore
    }

    private fun item(value: String) = CatalogItem(
        id = MediaId(ProviderKind.MOVIEBOX, value),
        title = "Title $value",
        type = MediaType.MOVIE,
    )

    @Test
    fun concurrentFavoriteTogglesDoNotLoseUpdates() = runBlocking {
        val (store, _) = newStore()
        val count = 60
        (1..count).map { index ->
            launch(Dispatchers.Default) { store.toggleFavorite(item("f$index")) }
        }.joinAll()
        val favorites = store.prefs.first().favorites
        assertEquals(count, favorites.size)
        assertEquals((1..count).map { "f$it" }.toSet(), favorites.map { it.id.value }.toSet())
    }

    @Test
    fun concurrentHistoryAndResumeWritesKeepEveryEntry() = runBlocking {
        val (store, _) = newStore()
        val count = 30
        (1..count).map { index ->
            launch(Dispatchers.Default) {
                store.recordHistory(
                    HistoryEntry(
                        details = com.aliedu.app.moviyan.data.model.MediaDetails(
                            id = MediaId(ProviderKind.MOVIEBOX, "h$index"),
                            title = "History $index",
                            type = MediaType.MOVIE,
                        ),
                    ),
                )
                store.saveResume(ResumeEntry("r$index", 1, 1, index.toLong(), 100L))
            }
        }.joinAll()
        val prefs = store.prefs.first()
        assertEquals(count, prefs.history.size)
        assertEquals(count, prefs.resume.size)
        assertEquals((1..count).map { "h$it" }.toSet(), prefs.history.map { it.details.id.value }.toSet())
        assertEquals((1..count).map { "r$it" }.toSet(), prefs.resume.map { it.key }.toSet())
    }

    @Test
    fun corruptFavoritesAreBackedUpBeforeOverwrite() = runBlocking {
        val (store, dataStore) = newStore()
        val corrupt = "{this is not valid json"
        dataStore.edit { it[stringPreferencesKey("favorites")] = corrupt }

        // Reading is non-destructive and simply falls back to an empty list.
        assertTrue(store.prefs.first().favorites.isEmpty())

        store.toggleFavorite(item("fresh"))
        val prefs = store.prefs.first()
        assertEquals(listOf("fresh"), prefs.favorites.map { it.id.value })
        val backup = dataStore.data.first()[stringPreferencesKey("favorites_corrupt_backup")]
        assertEquals(corrupt, backup)
    }

    @Test
    fun concurrentRecentSearchesKeepAllEntries() = runBlocking {
        val (store, _) = newStore()
        val queries = listOf("alpha", "bravo", "charlie", "delta", "echo", "foxtrot")
        queries.map { query ->
            launch(Dispatchers.Default) { store.addRecentSearch(query) }
        }.joinAll()
        val recents = store.prefs.first().recentSearches
        assertEquals(queries.toSet(), recents.toSet())
        assertEquals(queries.size, recents.size)
    }
}
