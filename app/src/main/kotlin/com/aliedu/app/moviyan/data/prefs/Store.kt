package com.aliedu.app.moviyan.data.prefs

import android.content.Context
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

class Store(private val context: Context) {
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
    }

    val prefs: Flow<Prefs> = context.dataStore.data.map { p ->
        Prefs(
            theme = p[Keys.THEME] ?: "system",
            enabledProviders = p[Keys.PROVIDERS]?.split(',')?.filter { it.isNotBlank() }?.toSet()
                ?.let { stored ->
                    if (p[Keys.PROVIDERS_MIGRATED] == "1" || stored.isEmpty()) stored
                    else stored + ProviderKind.FILMYFLOW.name
                }
                ?: Prefs().enabledProviders,
            addons = decode(p[Keys.ADDONS], ListSerializer(AddonConfig.serializer()), DEFAULT_ADDONS),
            favorites = decode(p[Keys.FAVORITES], ListSerializer(CatalogItem.serializer()), emptyList()),
            history = decode(p[Keys.HISTORY], ListSerializer(HistoryEntry.serializer()), emptyList()),
            resume = decode(p[Keys.RESUME], ListSerializer(ResumeEntry.serializer()), emptyList()),
            autoplayNext = p[Keys.AUTOPLAY]?.toBooleanStrictOrNull() ?: true,
            subtitleScale = p[Keys.SUB_SCALE]?.toFloatOrNull() ?: 1f,
            preferredQuality = p[Keys.QUALITY] ?: "auto",
            recentSearches = p[Keys.RECENTS]
                ?.split('\n')
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?: emptyList(),
            familyMode = p[Keys.FAMILY]?.toBooleanStrictOrNull() ?: false,
        )
    }

    private fun <T> decode(raw: String?, serializer: kotlinx.serialization.KSerializer<T>, fallback: T): T =
        raw?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() } ?: fallback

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
        val current = prefs.first().recentSearches
        val next = (listOf(clean) + current.filterNot { it.equals(clean, true) }).take(8)
        edit { it[Keys.RECENTS] = next.joinToString("\n") }
    }

    suspend fun clearRecentSearches() = edit { it.remove(Keys.RECENTS) }

    suspend fun toggleFavorite(item: CatalogItem) {
        val current = prefs.first().favorites
        val next = if (current.any { it.id.key == item.id.key }) {
            current.filterNot { it.id.key == item.id.key }
        } else listOf(item) + current
        edit { it[Keys.FAVORITES] = json.encodeToString(ListSerializer(CatalogItem.serializer()), next) }
    }

    suspend fun recordHistory(entry: HistoryEntry) {
        val current = prefs.first().history.filterNot { it.details.id.key == entry.details.id.key }
        val next = (listOf(entry) + current).take(60)
        edit { it[Keys.HISTORY] = json.encodeToString(ListSerializer(HistoryEntry.serializer()), next) }
    }

    suspend fun clearHistory() = edit { it.remove(Keys.HISTORY); it.remove(Keys.RESUME) }

    /** Drops the preference copies now that Room owns favourites, history and resume. */
    suspend fun clearLegacy() = edit {
        it.remove(Keys.FAVORITES)
        it.remove(Keys.HISTORY)
        it.remove(Keys.RESUME)
    }

    suspend fun saveResume(entry: ResumeEntry) {
        val current = prefs.first().resume.filterNot { it.key == entry.key }
        val next = (listOf(entry) + current).take(120)
        edit { it[Keys.RESUME] = json.encodeToString(ListSerializer(ResumeEntry.serializer()), next) }
    }

    suspend fun resumeFor(key: String): ResumeEntry? = prefs.first().resume.firstOrNull { it.key == key }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }
}
