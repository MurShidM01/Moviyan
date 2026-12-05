package com.aliedu.app.moviyan.data.provider

import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.Header
import com.aliedu.app.moviyan.data.model.HomeRow
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.MediaType
import com.aliedu.app.moviyan.data.model.PlaybackSource
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.Subtitle
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class AddonConfig(
    val manifestUrl: String,
    val name: String,
    val enabled: Boolean = true,
    val providesStream: Boolean = false,
    val providesMeta: Boolean = false,
    val providesCatalog: Boolean = false,
)

object AddonRegistry {
    @Volatile
    var addons: List<AddonConfig> = emptyList()
}

interface Provider {
    val kind: ProviderKind

    suspend fun search(query: String, page: Int = 1): List<CatalogItem>

    suspend fun details(id: String): MediaDetails

    suspend fun releases(id: String, season: Int, episode: Int): List<Release>

    /**
     * One page of home shelves. Providers that cannot paginate return an empty
     * list for [page] greater than one, which tells the home screen that it has
     * reached the end of their catalogue.
     */
    suspend fun home(page: Int = 1): List<HomeRow> = emptyList()

    /**
     * Titles the provider thinks belong next to [id]. Sources without a
     * recommendation feed simply return nothing.
     */
    suspend fun recommendations(id: String, page: Int = 1): List<CatalogItem> = emptyList()

    /**
     * Titles that share [genres], for detail pages whose own source has no
     * recommendation feed. Only the metadata catalogue implements it; every
     * other source keeps the default and lets [MediaRepository] bridge.
     */
    suspend fun genreRecommendations(
        genres: List<String>,
        type: MediaType,
    ): List<CatalogItem> = emptyList()

    suspend fun subtitles(details: MediaDetails, release: Release): List<Subtitle> = emptyList()

    suspend fun resolve(release: Release): PlaybackSource? {
        val mirror = release.mirrors.firstOrNull() ?: return null
        return PlaybackSource(
            url = mirror.url,
            headers = mirror.headers,
            subtitles = emptyList(),
            label = mirror.label,
        )
    }
}

fun headersOf(vararg pairs: Pair<String, String>): List<Header> =
    pairs.map { Header(it.first, it.second) }

fun JsonObject.headerMap(key: String): List<Header> {
    val value = this[key] ?: return emptyList()
    val obj = value as? JsonObject ?: return emptyList()
    val request = obj["request"] as? JsonObject ?: obj
    return request.entries.mapNotNull { (k, v) ->
        val text = runCatching { (v as kotlinx.serialization.json.JsonPrimitive).content }.getOrNull()
        if (text.isNullOrBlank()) null else Header(k, text)
    }
}
