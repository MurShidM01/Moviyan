package com.aliedu.app.moviyan.data.db

import com.aliedu.app.moviyan.data.prefs.HistoryEntry
import com.aliedu.app.moviyan.data.prefs.Prefs
import com.aliedu.app.moviyan.data.prefs.ResumeEntry
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.MediaId
import com.aliedu.app.moviyan.data.model.MediaType
import com.aliedu.app.moviyan.data.model.ProviderKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

internal val DbJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/* ----------------------------- mappers ----------------------------- */

fun CatalogItem.toFavorite(addedAt: Long = System.currentTimeMillis()) = FavoriteEntity(
    key = id.key,
    provider = id.provider.name,
    value = id.value,
    title = title,
    type = type.name,
    year = year,
    poster = poster,
    backdrop = backdrop,
    rating = rating,
    addedAt = addedAt,
    genresJson = DbJson.encodeToString(ListSerializer(String.serializer()), genres),
)

fun FavoriteEntity.toCatalog(): CatalogItem {
    val kind = runCatching { ProviderKind.valueOf(provider) }.getOrDefault(ProviderKind.MOVIEBOX)
    val genres = runCatching {
        DbJson.decodeFromString(ListSerializer(String.serializer()), genresJson)
    }.getOrDefault(emptyList())
    return CatalogItem(
        id = MediaId(kind, value),
        title = title,
        type = runCatching { MediaType.valueOf(type) }.getOrDefault(MediaType.MOVIE),
        year = year,
        poster = poster,
        backdrop = backdrop,
        rating = rating,
        genres = genres,
    )
}

fun historyKey(mediaKey: String, season: Int, episode: Int): String =
    if (season > 0 || episode > 0) "$mediaKey:s${season}e${episode}" else mediaKey

fun HistoryEntry.toEntity() = HistoryEntity(
    key = historyKey(details.id.key, season, episode),
    detailsJson = DbJson.encodeToString(MediaDetails.serializer(), details),
    season = season,
    episode = episode,
    positionMs = positionMs,
    durationMs = durationMs,
    updatedAt = updatedAt,
)

fun HistoryEntity.toEntry(): HistoryEntry {
    val details = runCatching { DbJson.decodeFromString(MediaDetails.serializer(), detailsJson) }
        .getOrElse {
            MediaDetails(
                id = MediaId(ProviderKind.MOVIEBOX, key.substringAfter(':', key)),
                title = key.substringAfter(':', key),
                type = MediaType.MOVIE,
            )
        }
    return HistoryEntry(details, season, episode, positionMs, durationMs, updatedAt)
}

fun ResumeEntry.toEntity() = ResumeEntity(key, positionMs, durationMs, System.currentTimeMillis())

/**
 * The row only stores the position; the season and episode live in the key
 * (`<media key>:s<season>e<episode>`), so read them back instead of dropping
 * them to zero.
 */
fun ResumeEntity.toEntry(): ResumeEntry {
    val match = Regex(":s(\\d+)e(\\d+)$").find(key)
    val season = match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    val episode = match?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
    return ResumeEntry(key, season, episode, positionMs, durationMs)
}

/* --------------------------- repository ---------------------------- */

/**
 * Single source of truth for everything that belongs to the viewer:
 * saved titles, watch history and resume points.
 */
class LibraryRepository(private val db: MoviyanDatabase) {

    val favorites: Flow<List<CatalogItem>> =
        db.favorites().observe().map { rows -> rows.map { it.toCatalog() } }

    val history: Flow<List<HistoryEntry>> =
        db.history().observe().map { rows -> rows.map { it.toEntry() } }

    suspend fun isFavorite(key: String): Boolean = db.favorites().contains(key) > 0

    suspend fun toggleFavorite(item: CatalogItem) {
        if (db.favorites().contains(item.id.key) > 0) {
            db.favorites().delete(item.id.key)
        } else {
            db.favorites().upsert(item.toFavorite())
        }
    }

    suspend fun recordHistory(entry: HistoryEntry) {
        val entity = entry.toEntity()
        // Older rows were keyed by the series alone; drop that legacy row once
        // per-episode history is written so it cannot show up twice.
        if (entity.key != entry.details.id.key) db.history().delete(entry.details.id.key)
        db.history().upsert(entity)
        db.history().trim()
        db.resume().upsert(
            ResumeEntry(
                key = "${entry.details.id.key}:s${entry.season}e${entry.episode}",
                season = entry.season,
                episode = entry.episode,
                positionMs = entry.positionMs,
                durationMs = entry.durationMs,
            ).toEntity()
        )
    }

    suspend fun resumeFor(key: String): ResumeEntry? = db.resume().get(key)?.toEntry()

    suspend fun clearHistory() {
        db.history().clear()
        db.resume().clear()
    }

    /** Imports anything left behind by the old preferences store. */
    suspend fun importLegacy(legacy: Prefs) {
        if (db.favorites().count() == 0) {
            legacy.favorites.reversed().forEach { db.favorites().upsert(it.toFavorite()) }
        }
        if (db.history().count() == 0) {
            legacy.history.reversed().forEach { db.history().upsert(it.toEntity()) }
        }
        legacy.resume.forEach { entry ->
            db.resume().upsert(
                ResumeEntity(entry.key, entry.positionMs, entry.durationMs, System.currentTimeMillis())
            )
        }
    }
}
