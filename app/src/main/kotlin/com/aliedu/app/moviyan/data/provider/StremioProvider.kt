package com.aliedu.app.moviyan.data.provider

import com.aliedu.app.moviyan.core.Net
import com.aliedu.app.moviyan.core.Text
import com.aliedu.app.moviyan.core.array
import com.aliedu.app.moviyan.core.genreList
import com.aliedu.app.moviyan.core.isLocalOrPrivateHost
import com.aliedu.app.moviyan.core.obj
import com.aliedu.app.moviyan.core.runCatchingCancellable
import com.aliedu.app.moviyan.core.str
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.Episode
import com.aliedu.app.moviyan.data.model.Header
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.MediaId
import com.aliedu.app.moviyan.data.model.MediaType
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.Season
import com.aliedu.app.moviyan.data.model.SourceMirror
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URLEncoder

/**
 * Stremio addon protocol client. Supports catalog search, metadata and stream resources,
 * including proxy headers and subtitles advertised by addons.
 */
class StremioProvider : Provider {
    override val kind = ProviderKind.ADDONS

    private fun baseUrl(manifestUrl: String): String {
        var url = manifestUrl.trim()
        if (url.startsWith("stremio://")) url = "https://" + url.removePrefix("stremio://")
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) url = "https://$url"
        url = url.substringBefore('?').substringBefore('#')
        if (!url.endsWith("/manifest.json")) url = url.trimEnd('/') + "/manifest.json"
        val parsed = url.toHttpUrlOrNull()?.takeIf { it.isHttps } ?: error("Invalid add-on URL")
        if (isLocalOrPrivateHost(parsed.host)) error("Local or private add-on hosts are blocked")
        return parsed.toString().removeSuffix("/manifest.json")
    }

    private fun addons() = AddonRegistry.addons.filter { it.enabled }

    override suspend fun search(query: String, page: Int): List<CatalogItem> {
        val catalogs = addons().filter { it.providesCatalog || it.providesMeta }
        if (catalogs.isEmpty()) error("No catalog addon enabled")
        val encoded = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
        val results = mutableListOf<CatalogItem>()
        for (addon in catalogs) {
            val base = baseUrl(addon.manifestUrl)
            val types = listOf("movie", "series")
            val fetched = coroutineScope {
                types.map { type ->
                    async {
                        runCatchingCancellable {
                            val raw = Net.getText("$base/catalog/$type/top/search=$encoded.json")
                            val payload = Net.json.parseToJsonElement(raw)
                            parseMetas(payload)
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll()
            }
            fetched.forEach { results += it }
            if (results.isNotEmpty()) break
        }
        return results.distinctBy { it.id.key }
    }

    override suspend fun details(id: String): MediaDetails {
        val (hint, cleanId) = if (id.substringBefore(':') in listOf("movie", "series", "tv", "anime", "other")) {
            id.substringBefore(':') to id.substringAfter(':')
        } else null to id

        val types = buildList {
            hint?.let { add(it) }
            addAll(listOf("series", "movie", "tv", "anime", "other").filter { it != hint })
        }

        for (addon in addons().filter { it.providesMeta || it.providesCatalog }) {
            val base = baseUrl(addon.manifestUrl)
            for (type in types) {
                val meta = runCatchingCancellable {
                    val raw = Net.getText("$base/meta/$type/$cleanId.json")
                    val payload = Net.json.parseToJsonElement(raw)
                    payload.obj("meta") ?: (payload as? JsonObject ?: error("bad meta"))
                }.getOrNull() ?: continue
                val metaId = meta.str("id") ?: continue
                val title = meta.str("name") ?: meta.str("title") ?: continue
                if (metaId != cleanId) continue
                return parseMeta(meta, type, id)
            }
        }
        error("No metadata found")
    }

    override suspend fun releases(id: String, season: Int, episode: Int): List<Release> {
        val clean = id.substringAfter(':').takeIf { id.substringBefore(':') in listOf("movie", "series", "tv", "anime", "other") } ?: id
        // A film still arrives with season/episode 1 from the details screen, so
        // the id prefix decides what this is, never the episode number.
        val isSeries = id.startsWith("series:") || id.startsWith("tv:") || id.startsWith("anime:")
        val type = if (isSeries) "series" else "movie"
        val streamId = if (isSeries && season > 0 && episode > 0) "$clean:$season:$episode" else clean

        val addons = addons().filter { it.providesStream }
        if (addons.isEmpty()) return emptyList()

        return coroutineScope {
            addons.map { addon ->
                async {
                    runCatchingCancellable {
                        val base = baseUrl(addon.manifestUrl)
                        val raw = Net.getText("$base/stream/$type/$streamId.json")
                        val payload = Net.json.parseToJsonElement(raw)
                        val streams = if (payload is kotlinx.serialization.json.JsonArray) payload else payload.array("streams")
                        streams.mapNotNull { stream ->
                            parseStream(addon.name, stream, season, episode, isSeries)
                        }
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }.sortedWith(compareByDescending<Release> { it.resolution }.thenByDescending { it.sizeBytes })
    }

    private fun parseMetas(payload: JsonElement): List<CatalogItem> {
        val metas = when {
            payload is kotlinx.serialization.json.JsonArray -> payload
            else -> {
                val m = payload.array("metas")
                if (m.isNotEmpty()) m else payload.array("items").ifEmpty { payload.array("results") }
            }
        }
        return metas.mapNotNull { meta ->
            val id = meta.str("id") ?: return@mapNotNull null
            val type = meta.str("type") ?: "movie"
            CatalogItem(
                id = MediaId(kind, "$type:$id"),
                title = meta.str("name") ?: meta.str("title") ?: return@mapNotNull null,
                type = if (type == "series" || type == "tv" || type == "anime") MediaType.SERIES else MediaType.MOVIE,
                year = Text.year(meta.str("releaseInfo") ?: meta.str("year")),
                poster = meta.str("poster") ?: meta.str("cover"),
                rating = meta.str("imdbRating"),
                genres = meta.genreList(),
            )
        }
    }

    private fun parseMeta(meta: JsonObject, type: String, requestedId: String): MediaDetails {
        val id = meta.str("id") ?: requestedId
        val mediaType = if (type == "series" || type == "tv" || type == "anime") MediaType.SERIES else MediaType.MOVIE
        val videos = meta.array("videos")
        val seasons = videos.mapNotNull { v ->
            val s = v.str("season")?.toIntOrNull()
            val e = v.str("episode")?.toIntOrNull() ?: v.str("number")?.toIntOrNull()
            if (s == null || e == null) null else Triple(s, e, v.str("name") ?: v.str("title"))
        }.groupBy { it.first }.toSortedMap().map { (s, eps) ->
            Season(s, eps.sortedBy { it.second }.map { Episode(s, it.second, it.third) })
        }
        val genres = meta.genreList()
        val runtime = meta.str("runtime")

        return MediaDetails(
            id = MediaId(kind, "$type:$id"),
            title = meta.str("name") ?: meta.str("title") ?: "Unknown",
            type = mediaType,
            year = Text.year(meta.str("releaseInfo") ?: meta.str("year")),
            description = meta.str("description"),
            tagline = meta.str("tagline"),
            rating = meta.str("imdbRating"),
            director = meta.array("director").mapNotNull { runCatching { (it as kotlinx.serialization.json.JsonPrimitive).content }.getOrNull() }.joinToString(", ").ifBlank { meta.str("director") },
            stars = meta.array("cast").mapNotNull { runCatching { (it as kotlinx.serialization.json.JsonPrimitive).content }.getOrNull() }.joinToString(", ").ifBlank { meta.str("cast") },
            poster = meta.str("poster") ?: meta.str("background"),
            duration = runtime,
            genres = genres,
            seasons = seasons,
        )
    }

    private fun parseStream(
        addonName: String,
        stream: JsonElement,
        season: Int,
        episode: Int,
        isSeries: Boolean,
    ): Release? {
        val parsedUrl = stream.str("url")?.trim()?.toHttpUrlOrNull()
            ?.takeIf { it.scheme == "https" || it.scheme == "http" }
            ?: return null
        if (isLocalOrPrivateHost(parsedUrl.host)) return null
        val url = parsedUrl.toString()
        val name = stream.str("name").orEmpty()
        val title = stream.str("title").orEmpty()
        val description = stream.str("description").orEmpty()
        val combined = "$name $title $description"

        if (isSeries && season > 0 && episode > 0) {
            Text.seasonEpisode(combined)?.let { (s, e) ->
                if (s != season || e != episode) return null
            }
        }

        val quality = Text.quality(combined)
        val codec = Text.codec(combined)
        val language = Text.language(combined)
        val hints = stream.obj("behaviorHints")
        val size = hints?.str("videoSize")?.toLongOrNull() ?: Text.parseSize(combined)
        val filename = Text.clean(title.lineSequence().firstOrNull() ?: name).ifBlank { "$addonName Stream" }
        val headers = mutableListOf<Header>()
        hints?.headerMap("proxyHeaders")?.let { headers += it }
        hints?.headerMap("headers")?.let { headers += it }
        val allowed = setOf("user-agent", "referer", "origin", "range", "accept", "accept-language")
        val filtered = headers.filter { it.name.lowercase() in allowed }.distinctBy { it.name.lowercase() }

        val label = name.ifBlank { addonName }.take(40)

        return Release(
            provider = kind,
            filename = filename,
            quality = quality,
            codec = codec,
            language = language,
            sizeBytes = size,
            season = season.takeIf { isSeries && it > 0 },
            episode = episode.takeIf { isSeries && it > 0 },
            mirrors = listOf(SourceMirror(label, url, filtered, direct = true)),
            subtitle = stream.array("subtitles").firstOrNull()?.str("url"),
        )
    }
}
