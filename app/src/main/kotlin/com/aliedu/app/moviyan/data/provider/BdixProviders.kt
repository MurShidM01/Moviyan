package com.aliedu.app.moviyan.data.provider

import com.aliedu.app.moviyan.core.Net
import com.aliedu.app.moviyan.core.Text
import com.aliedu.app.moviyan.core.array
import com.aliedu.app.moviyan.core.genreList
import com.aliedu.app.moviyan.core.int
import com.aliedu.app.moviyan.core.obj
import com.aliedu.app.moviyan.core.runCatchingCancellable
import com.aliedu.app.moviyan.core.str
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.Episode
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.MediaId
import com.aliedu.app.moviyan.data.model.MediaType
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.Season
import com.aliedu.app.moviyan.data.model.SourceMirror
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Intranet hosts answer instantly when they are reachable and simply never
 * answer when the phone is off the BDIX network. The default 30s per request
 * would make a details page hang for minutes, so BDIX calls fail fast.
 */
private const val BDIX_TIMEOUT_MS = 8_000L

/**
 * CircleFTP: JSON API hosted on the BDIX intranet. Only reachable from a BDIX connection.
 */
class CircleFtpProvider : Provider {
    override val kind = ProviderKind.CIRCLEFT
    private val base = "http://new.circleftp.net:5000/api"
    private val uploads = "http://new.circleftp.net:5000/uploads/"

    override suspend fun search(query: String, page: Int): List<CatalogItem> {
        val url = "$base/posts?searchTerm=${URLEncoder.encode(query, "UTF-8")}&order=desc"
        val payload = Net.json.parseToJsonElement(Net.getText(url, timeoutMs = BDIX_TIMEOUT_MS))
        return payload.array("posts").mapNotNull(::postItem)
    }

    /**
     * CircleFTP has no recommendation endpoint, so "For You" offers the newest
     * uploads on the server. On an intranet source that is the only discovery
     * row there is.
     */
    override suspend fun recommendations(id: String, page: Int): List<CatalogItem> {
        val payload = Net.json.parseToJsonElement(
            Net.getText("$base/posts?order=desc", timeoutMs = BDIX_TIMEOUT_MS)
        )
        return payload.array("posts").mapNotNull(::postItem)
    }

    private fun postItem(post: JsonElement): CatalogItem? {
        val id = post.str("id") ?: post.int("id")?.toString() ?: return null
        val image = post.str("image") ?: post.str("imageSm")
        return CatalogItem(
            id = MediaId(kind, id),
            title = post.str("title") ?: post.str("name") ?: "Unknown",
            type = if (post.str("type") == "series") MediaType.SERIES else MediaType.MOVIE,
            year = post.str("year") ?: (post as? kotlinx.serialization.json.JsonObject)?.get("year")
                ?.let { runCatching { (it as JsonPrimitive).content }.getOrNull() },
            poster = image?.let { uploads + it.trimStart('/') },
            genres = post.genreList(),
        )
    }

    private suspend fun post(id: String): JsonElement =
        Net.json.parseToJsonElement(Net.getText("$base/posts/$id", timeoutMs = BDIX_TIMEOUT_MS))

    override suspend fun details(id: String): MediaDetails {
        val json = post(id)
        val type = if (json.str("type") == "series") MediaType.SERIES else MediaType.MOVIE
        val seasons = mutableListOf<Season>()
        if (type == MediaType.SERIES) {
            json.array("content").forEachIndexed { sIdx, s ->
                val episodes = s.array("episodes").mapIndexed { eIdx, e ->
                    Episode(sIdx + 1, eIdx + 1, e.str("title"))
                }
                seasons.add(Season(sIdx + 1, episodes))
            }
        }
        val image = json.str("image") ?: json.str("imageSm")
        return MediaDetails(
            id = MediaId(kind, id),
            title = json.str("title") ?: json.str("name") ?: "Unknown",
            type = type,
            year = json.str("year"),
            description = json.str("metaData"),
            poster = image?.let { uploads + it.trimStart('/') },
            duration = json.str("watchTime"),
            genres = json.genreList(),
            seasons = seasons,
        )
    }

    override suspend fun releases(id: String, season: Int, episode: Int): List<Release> {
        val json = post(id)
        val type = json.str("type").orEmpty()
        val quality = json.str("quality")?.let { Text.quality(it) ?: it }
        val title = json.str("title").orEmpty()
        val codec = Text.codec(title)
        val language = Text.language(title)

        fun release(link: String, s: Int?, e: Int?): Release {
            val decoded = link.split('/').lastOrNull().orEmpty().let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            }
            return Release(
                provider = kind,
                filename = decoded.ifBlank { "Video File" },
                quality = quality,
                codec = codec,
                language = language,
                season = s?.takeIf { it > 0 },
                episode = e?.takeIf { it > 0 },
                mirrors = listOf(SourceMirror("CircleFTP", link, direct = true)),
            )
        }

        if (type == "series") {
            val s = json.array("content").getOrNull(season - 1) ?: return emptyList()
            val ep = s.array("episodes").getOrNull(episode - 1) ?: return emptyList()
            val link = ep.str("link") ?: return emptyList()
            return listOf(release(link, season, episode))
        }
        val link = json.str("link") ?: json.str("url") ?: return emptyList()
        return listOf(release(link, 0, 0))
    }
}

/**
 * DhakaFlix: JSON directory index on BDIX servers (172.16.x.x). Only reachable on BDIX.
 */
class DhakaFlixProvider : Provider {
    override val kind = ProviderKind.DHAKAFLIX
    private val servers = listOf(
        "http://172.16.50.7" to "/DHAKA-FLIX-7/",
        "http://172.16.50.14" to "/DHAKA-FLIX-14/",
        "http://172.16.50.12" to "/DHAKA-FLIX-12/",
        "http://172.16.50.9" to "/DHAKA-FLIX-9/",
    )

    override suspend fun search(query: String, page: Int): List<CatalogItem> {
        var lastError: Throwable? = null
        for ((base, path) in servers) {
            val body = buildJsonObject {
                put("action", "get")
                putJsonObject("search") {
                    put("href", path)
                    put("pattern", query)
                    put("ignorecase", true)
                }
            }.toString()
            try {
                val resp = Net.postJson(base + path, body, timeoutMs = BDIX_TIMEOUT_MS)
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val payload = Net.json.parseToJsonElement(resp.body)
                val results = payload.array("search").mapNotNull { item ->
                    val href = item.str("href") ?: return@mapNotNull null
                    val isDir = href.endsWith("/")
                    val parts = href.split('/').filter { it.isNotEmpty() }.toMutableList()
                    if (!isDir && parts.size > 1) parts.removeAt(parts.lastIndex)
                    val folder = "/" + parts.joinToString("/") + "/"
                    val name = parts.lastOrNull()?.let { decode(it) } ?: return@mapNotNull null
                    val clean = cleanTitle(name)
                    CatalogItem(
                        id = MediaId(kind, "$base:$folder"),
                        title = clean.first,
                        type = MediaType.MOVIE,
                        year = clean.second,
                    )
                }.distinctBy { it.id.value }
                if (results.isNotEmpty()) return results
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                // A cancelled search must stop here instead of probing the
                // remaining mirrors after the caller has moved on. A timeout
                // of one mirror is a normal failure and moves to the next.
                if (cancel !is kotlinx.coroutines.TimeoutCancellationException) throw cancel
                lastError = cancel
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw lastError ?: IllegalStateException("DhakaFlix unreachable (BDIX required)")
    }

    override suspend fun details(id: String): MediaDetails {
        val (base, path) = splitId(id)
        val name = path.trimEnd('/').split('/').lastOrNull()?.let { decode(it) } ?: "Unknown"
        val clean = cleanTitle(name)
        // Look at the folder contents so a series directory gets a real
        // season/episode grid instead of being treated as one movie.
        val seasons = mutableListOf<Season>()
        runCatchingCancellable {
            val payload = fetchItems(base, path)
            val map = sortedMapOf<Int, MutableMap<Int, Episode>>()
            payload.array("items").forEach { item ->
                val href = item.str("href") ?: return@forEach
                val filename = decode(href.split('/').lastOrNull().orEmpty())
                if (!isVideo(filename)) return@forEach
                val (s, e) = Text.seasonEpisode(filename) ?: return@forEach
                map.getOrPut(s) { sortedMapOf() }.putIfAbsent(e, Episode(s, e))
            }
            map.forEach { (s, eps) -> seasons += Season(s, eps.values.toList()) }
        }
        val isSeries = seasons.isNotEmpty() || Regex(
            "(?i)\\bS\\d{1,2}(?:\\s*[-–]\\s*S?\\d{1,2})?\\b|season\\s*\\d|complete\\s+series",
        ).containsMatchIn(name)
        return MediaDetails(
            id = MediaId(kind, id),
            title = clean.first,
            type = if (isSeries) MediaType.SERIES else MediaType.MOVIE,
            year = clean.second,
            seasons = seasons,
        )
    }

    private suspend fun fetchItems(base: String, path: String): JsonElement {
        val apiHref = servers.firstOrNull { it.first == base }?.second ?: "/"
        val body = buildJsonObject {
            put("action", "get")
            putJsonObject("items") {
                put("href", path)
                put("what", 1)
            }
        }.toString()
        val resp = Net.postJson(base + apiHref, body, timeoutMs = BDIX_TIMEOUT_MS)
        if (!resp.isSuccessful) error("HTTP ${resp.code}")
        return Net.json.parseToJsonElement(resp.body)
    }

    private fun isVideo(filename: String): Boolean {
        val lower = filename.lowercase()
        return listOf(".mkv", ".mp4", ".avi", ".webm", ".m4v", ".mov", ".ts").any { lower.endsWith(it) }
    }

    /**
     * DhakaFlix is a plain directory tree, so "For You" lists the other title
     * folders sitting beside this one — usually the same language and year.
     */
    override suspend fun recommendations(id: String, page: Int): List<CatalogItem> {
        val (base, path) = splitId(id)
        val parent = path.trimEnd('/').substringBeforeLast('/', "")
        if (parent.isEmpty()) return emptyList()
        val apiHref = servers.firstOrNull { it.first == base }?.second ?: "/"
        val body = buildJsonObject {
            put("action", "get")
            putJsonObject("items") {
                put("href", "$parent/")
                put("what", 1)
            }
        }.toString()
        val resp = Net.postJson(base + apiHref, body, timeoutMs = BDIX_TIMEOUT_MS)
        if (!resp.isSuccessful) return emptyList()
        val payload = Net.json.parseToJsonElement(resp.body)
        return payload.array("items").mapNotNull { item ->
            val href = item.str("href") ?: return@mapNotNull null
            if (!href.endsWith("/")) return@mapNotNull null
            val name = decode(href.trimEnd('/').split('/').lastOrNull().orEmpty())
            val clean = cleanTitle(name)
            val folder = if (href.startsWith("/")) href else "/$href"
            CatalogItem(
                id = MediaId(kind, "$base:$folder"),
                title = clean.first,
                type = MediaType.MOVIE,
                year = clean.second,
            )
        }.filter { it.id.value != id }
    }

    private data class FolderEntry(
        val item: JsonElement,
        val href: String,
        val filename: String,
        val parsed: Pair<Int, Int>?,
    )

    override suspend fun releases(id: String, season: Int, episode: Int): List<Release> {
        val (base, path) = splitId(id)
        val payload = fetchItems(base, path)

        val entries = payload.array("items").mapNotNull { item ->
            val href = item.str("href") ?: return@mapNotNull null
            val filename = decode(href.split('/').lastOrNull().orEmpty())
            if (!isVideo(filename)) return@mapNotNull null
            FolderEntry(item, href, filename, Text.seasonEpisode(filename))
        }
        // Series folders carry a season/episode in each filename. Restrict the
        // list to the selected episode; movie folders have no SxxExx and keep
        // every file as before.
        val seriesEntries = entries.filter { it.parsed != null }
        val selected = if (seriesEntries.isNotEmpty() && (season > 0 || episode > 0)) {
            seriesEntries.filter { it.parsed == (season to episode) }
        } else entries
        return selected.map { entry ->
            val (s, e) = entry.parsed ?: (null to null)
            Release(
                provider = kind,
                filename = entry.filename,
                quality = Text.quality(entry.filename) ?: "HD",
                codec = Text.codec(entry.filename),
                language = Text.language(entry.filename),
                season = s,
                episode = e,
                sizeBytes = (entry.item as? kotlinx.serialization.json.JsonObject)?.get("size")
                    ?.let { runCatching { (it as JsonPrimitive).content.toLong() }.getOrNull() },
                mirrors = listOf(SourceMirror("DhakaFlix", base + entry.href, direct = true)),
            )
        }
    }

    private fun splitId(id: String): Pair<String, String> {
        val pos = id.lastIndexOf(":/")
        if (pos < 0) return servers.first().first to id
        return id.substring(0, pos) to id.substring(pos + 1)
    }

    private fun decode(value: String) = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    private fun cleanTitle(raw: String): Pair<String, String?> {
        var name = raw.substringBeforeLast('.')
        val year = Text.year(name)
        name = name.replace(Regex("[._]"), " ")
            .replace(Regex("\\b(2160p|1080p|720p|480p|4K|HEVC|x265|x264|WEB-DL|BluRay|Dual Audio|ESub|Hindi|Bengali)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return name to year
    }
}
