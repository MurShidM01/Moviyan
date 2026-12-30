package com.aliedu.app.moviyan.data.provider

import com.aliedu.app.moviyan.core.MediaUrls
import com.aliedu.app.moviyan.core.Probe
import com.aliedu.app.moviyan.core.runCatchingCancellable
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

    /**
     * Resolution used before enqueuing a download. Providers can accept an
     * archive-wrapped file here that would not be safe to stream directly.
     */
    suspend fun resolveForDownload(release: Release): PlaybackSource? = resolve(release)
}

fun headersOf(vararg pairs: Pair<String, String>): List<Header> =
    pairs.map { Header(it.first, it.second) }

/**
 * Picks the first mirror that answers a header-only range probe so a dead
 * mirror does not stop playback when the same release has a working one.
 * The first syntactically valid mirror is kept as a fallback for cases where
 * the network stack cannot run a probe (for example a CDN blocking ranged
 * requests while still serving the media to ExoPlayer).
 */
internal suspend fun resolvePlayableMirrors(
    release: Release,
    prober: suspend (String, Map<String, String>) -> Probe?,
): PlaybackSource? {
    var fallback: PlaybackSource? = null
    for (mirror in release.mirrors) {
        val url = MediaUrls.validHttp(mirror.url) ?: continue
        val headers = mirror.headers
        val source = PlaybackSource(
            url = url,
            headers = headers,
            label = mirror.label,
            mimeHint = MediaUrls.mimeHint(url),
        )
        val headerMap = headers.associate { it.name to it.value }
        val probe = runCatchingCancellable { prober(url, headerMap) }.getOrNull()
        if (probe == null) {
            // Probe could not run at all (offline, blocked range request):
            // the first valid mirror is still worth handing to the player.
            if (fallback == null) fallback = source
            continue
        }
        if (probe.code !in 200..399) {
            // Transient server failures may still pass once the player retries;
            // a definitive 4xx (403 hotlink block, 404 gone) should not.
            if (probe.code >= 500 && fallback == null) fallback = source
            continue
        }
        val contentType = probe.header("Content-Type")
        if (!MediaUrls.looksPlayableContentType(contentType)) {
            // A 200 that explicitly says HTML/image/etc. is a landing page or
            // error page, never a playable fallback.
            continue
        }
        return source.copy(mimeHint = MediaUrls.mimeHint(url, contentType))
    }
    return fallback
}

fun JsonObject.headerMap(key: String): List<Header> {
    val value = this[key] ?: return emptyList()
    val obj = value as? JsonObject ?: return emptyList()
    val request = obj["request"] as? JsonObject ?: obj
    return request.entries.mapNotNull { (k, v) ->
        val text = runCatching { (v as kotlinx.serialization.json.JsonPrimitive).content }.getOrNull()
        if (text.isNullOrBlank()) null else Header(k, text)
    }
}
