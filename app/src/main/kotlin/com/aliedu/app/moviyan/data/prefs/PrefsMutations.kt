package com.aliedu.app.moviyan.data.prefs

import com.aliedu.app.moviyan.data.model.CatalogItem
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/** Shared JSON codec so Store and its tests agree on corruption handling. */
internal object PrefsJson {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun <T> decode(raw: String?, serializer: KSerializer<T>, fallback: T): DecodedPrefs<T> {
        if (raw == null) return DecodedPrefs(fallback, null)
        return runCatching { DecodedPrefs(json.decodeFromString(serializer, raw), null) }
            .getOrElse { DecodedPrefs(fallback, raw) }
    }
}

/** [value] is what the UI can use; [corruptRaw] must be quarantined before overwrite. */
internal data class DecodedPrefs<T>(val value: T, val corruptRaw: String?)

/**
 * Pure read-modify-write transforms. Store executes them inside DataStore's
 * edit transaction so concurrent writes cannot lose each other's changes.
 */
internal fun parseRecentSearches(raw: String?): List<String> =
    raw?.split('\n')?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()

internal fun mergeRecentSearches(current: List<String>, query: String): List<String> {
    val clean = query.replace('\n', ' ').trim()
    if (clean.length < 2) return current
    return (listOf(clean) + current.filterNot { it.equals(clean, true) }).take(8)
}

internal fun mergeFavorites(current: List<CatalogItem>, item: CatalogItem): List<CatalogItem> =
    if (current.any { it.id.key == item.id.key }) {
        current.filterNot { it.id.key == item.id.key }
    } else {
        listOf(item) + current
    }

internal fun mergeHistoryEntries(current: List<HistoryEntry>, entry: HistoryEntry): List<HistoryEntry> =
    (listOf(entry) + current.filterNot { it.details.id.key == entry.details.id.key }).take(60)

internal fun mergeResumeEntries(current: List<ResumeEntry>, entry: ResumeEntry): List<ResumeEntry> =
    (listOf(entry) + current.filterNot { it.key == entry.key }).take(120)
