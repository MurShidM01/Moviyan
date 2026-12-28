package com.aliedu.app.moviyan.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.provider.AddonConfig
import com.aliedu.app.moviyan.data.provider.AddonRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore("moviyan_store")

@Serializable
data class HistoryEntry(
    val details: MediaDetails,
    val season: Int = 0,
    val episode: Int = 0,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val progress: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

@Serializable
data class ResumeEntry(
    val key: String,
    val season: Int,
    val episode: Int,
    val positionMs: Long,
    val durationMs: Long,
)

data class Prefs(
    val theme: String = "system",
    val enabledProviders: Set<String> = setOf(
        ProviderKind.MOVIEBOX.name,
        ProviderKind.FILMYFLOW.name,
        ProviderKind.FOURKHDHUB.name,
        ProviderKind.DRAMACHI.name,
        ProviderKind.CINEMETA.name,
        ProviderKind.ADDONS.name,
    ),
    val addons: List<AddonConfig> = DEFAULT_ADDONS,
    val favorites: List<CatalogItem> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val resume: List<ResumeEntry> = emptyList(),
    val autoplayNext: Boolean = true,
    val subtitleScale: Float = 1f,
    val preferredQuality: String = "auto",
    val recentSearches: List<String> = emptyList(),
    val familyMode: Boolean = false,
)

val DEFAULT_ADDONS = listOf(
    AddonConfig(
        manifestUrl = "https://v3-cinemeta.strem.io/manifest.json",
        name = "Cinemeta",
        providesMeta = true,
        providesCatalog = true,
    ),
)

class Store internal constructor(
    private val dataStore: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.dataStore)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val PROVIDERS = stringPreferencesKey("providers")
        val PROVIDERS_MIGRATED = stringPreferencesKey("providers_migrated")
        val ADDONS = stringPreferencesKey("addons")
        val FAVORITES = stringPreferencesKey("favorites")
        val HISTORY = stringPreferencesKey("history")
        val RESUME = stringPreferencesKey("resume")
        val AUTOPLAY = stringPreferencesKey("autoplay")
        val SUB_SCALE = stringPreferencesKey("subtitle_scale")
        val QUALITY = stringPreferencesKey("preferred_quality")
        val RECENTS = stringPreferencesKey("recent_searches")
        val FAMILY = stringPreferencesKey("family_mode")
        val FAVORITES_BACKUP = stringPreferencesKey("favorites_corrupt_backup")
        val HISTORY_BACKUP = stringPreferencesKey("history_corrupt_backup")
        val RESUME_BACKUP = stringPreferencesKey("resume_corrupt_backup")
    }

    val prefs: Flow<Prefs> = dataStore.data.map { p ->
        Prefs(
            theme = p[Keys.THEME] ?: "system",
            enabledProviders = p[Keys.PROVIDERS]?.split(',')?.filter { it.isNotBlank() }?.toSet()
                ?.let { stored ->
                    if (p[Keys.PROVIDERS_MIGRATED] == "1" || stored.isEmpty()) stored
                    else stored + ProviderKind.FILMYFLOW.name
                }
                ?: Prefs().enabledProviders,
            addons = PrefsJson.decode(p[Keys.ADDONS], ListSerializer(AddonConfig.serializer()), DEFAULT_ADDONS).value,
            favorites = PrefsJson.decode(p[Keys.FAVORITES], ListSerializer(CatalogItem.serializer()), emptyList()).value,
            history = PrefsJson.decode(p[Keys.HISTORY], ListSerializer(HistoryEntry.serializer()), emptyList()).value,
            resume = PrefsJson.decode(p[Keys.RESUME], ListSerializer(ResumeEntry.serializer()), emptyList()).value,
            autoplayNext = p[Keys.AUTOPLAY]?.toBooleanStrictOrNull() ?: true,
            subtitleScale = p[Keys.SUB_SCALE]?.toFloatOrNull() ?: 1f,
            preferredQuality = p[Keys.QUALITY] ?: "auto",
            recentSearches = parseRecentSearches(p[Keys.RECENTS]),
            familyMode = p[Keys.FAMILY]?.toBooleanStrictOrNull() ?: false,
        )
    }

    /**
     * Decodes inside an edit transaction and quarantines unparseable raw JSON
     * under its backup key before the mutator replaces it. A corrupt list
     * therefore cannot silently turn into a permanent empty wipe.
     */
    private fun <T> decodeForEdit(
        p: MutablePreferences,
        key: Preferences.Key<String>,
        backupKey: Preferences.Key<String>,
        serializer: KSerializer<T>,
        fallback: T,
    ): T {
        val decoded = PrefsJson.decode(p[key], serializer, fallback)
        decoded.corruptRaw?.let { p[backupKey] = it }
        return decoded.value
    }

    suspend fun setTheme(theme: String) = edit { it[Keys.THEME] = theme }

    /**
     * Flips one source inside DataStore's own edit transaction. Computing the
     * new set in the UI from a prefs snapshot lost a switch when two were
     * tapped quickly, because both wrote the same stale set.
     */
    suspend fun toggleProvider(name: String) = edit { p ->
        val stored = p[Keys.PROVIDERS]?.split(',')?.filter { it.isNotBlank() }?.toSet()
            ?: Prefs().enabledProviders
        val current = if (p[Keys.PROVIDERS_MIGRATED] == "1" || stored.isEmpty()) stored
        else stored + ProviderKind.FILMYFLOW.name
        p[Keys.PROVIDERS] =
            (if (name in current) current - name else current + name).joinToString(",")
        p[Keys.PROVIDERS_MIGRATED] = "1"
    }

    suspend fun setAddons(addons: List<AddonConfig>) {
        AddonRegistry.addons = addons
        edit { it[Keys.ADDONS] = json.encodeToString(ListSerializer(AddonConfig.serializer()), addons) }
    }

    suspend fun setAutoplay(enabled: Boolean) = edit { it[Keys.AUTOPLAY] = enabled.toString() }

    suspend fun setSubtitleScale(scale: Float) = edit { it[Keys.SUB_SCALE] = scale.toString() }

    suspend fun setPreferredQuality(quality: String) = edit { it[Keys.QUALITY] = quality }

    suspend fun setFamilyMode(enabled: Boolean) = edit { it[Keys.FAMILY] = enabled.toString() }

    suspend fun addRecentSearch(query: String) {
        val clean = query.replace('\n', ' ').trim()
        if (clean.length < 2) return
        edit { p ->
            val current = parseRecentSearches(p[Keys.RECENTS])
            p[Keys.RECENTS] = mergeRecentSearches(current, clean).joinToString("\n")
        }
    }

    suspend fun clearRecentSearches() = edit { it.remove(Keys.RECENTS) }

    suspend fun toggleFavorite(item: CatalogItem) {
        val serializer = ListSerializer(CatalogItem.serializer())
        edit { p ->
            val current = decodeForEdit(p, Keys.FAVORITES, Keys.FAVORITES_BACKUP, serializer, emptyList())
            val next = mergeFavorites(current, item)
            p[Keys.FAVORITES] = json.encodeToString(serializer, next)
        }
    }

    suspend fun recordHistory(entry: HistoryEntry) {
        val serializer = ListSerializer(HistoryEntry.serializer())
        edit { p ->
            val current = decodeForEdit(p, Keys.HISTORY, Keys.HISTORY_BACKUP, serializer, emptyList())
            val next = mergeHistoryEntries(current, entry)
            p[Keys.HISTORY] = json.encodeToString(serializer, next)
        }
    }

    suspend fun clearHistory() = edit {
        it.remove(Keys.HISTORY)
        it.remove(Keys.RESUME)
        it.remove(Keys.HISTORY_BACKUP)
        it.remove(Keys.RESUME_BACKUP)
    }

    /** Drops the preference copies now that Room owns favourites, history and resume. */
    suspend fun clearLegacy() = edit {
        it.remove(Keys.FAVORITES)
        it.remove(Keys.HISTORY)
        it.remove(Keys.RESUME)
    }

    suspend fun saveResume(entry: ResumeEntry) {
        val serializer = ListSerializer(ResumeEntry.serializer())
        edit { p ->
            val current = decodeForEdit(p, Keys.RESUME, Keys.RESUME_BACKUP, serializer, emptyList())
            val next = mergeResumeEntries(current, entry)
            p[Keys.RESUME] = json.encodeToString(serializer, next)
        }
    }

    suspend fun resumeFor(key: String): ResumeEntry? = prefs.first().resume.firstOrNull { it.key == key }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        dataStore.edit(block)
    }
}
