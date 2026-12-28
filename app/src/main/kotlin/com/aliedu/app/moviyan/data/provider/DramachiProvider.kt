package com.aliedu.app.moviyan.data.provider

import com.aliedu.app.moviyan.core.MediaUrls
import com.aliedu.app.moviyan.core.Net
import com.aliedu.app.moviyan.core.Text
import com.aliedu.app.moviyan.core.isLocalOrPrivateHost
import com.aliedu.app.moviyan.core.array
import com.aliedu.app.moviyan.core.genreList
import com.aliedu.app.moviyan.core.int
import com.aliedu.app.moviyan.core.obj
import com.aliedu.app.moviyan.core.runCatchingCancellable
import com.aliedu.app.moviyan.core.str
import com.aliedu.app.moviyan.data.model.AudioTrack
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.Episode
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
import java.net.URLEncoder
import java.util.Locale

class DramachiProvider : Provider {
    override val kind = ProviderKind.DRAMACHI
    private val base = "https://api.nodeobjects.com/"
    private val imageBase = "https://static.nodeobjects.com/thumbnail/"

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

    override suspend fun search(query: String, page: Int): List<CatalogItem> {
        if (query.isBlank()) return emptyList()
        val url = "$base?interface=search&q=${enc(query.trim())}&filter=all&page=${page.coerceAtLeast(1)}"
        val payload = Net.json.parseToJsonElement(Net.getText(url))
        return payload.array("data").mapNotNull { item ->
            val id = item.str("id") ?: return@mapNotNull null
            val isMovie = item.str("content")?.let { it.equals("movies", true) || it.equals("movie", true) } == true
            CatalogItem(
                id = MediaId(kind, id),
                title = item.str("title") ?: "Unknown",
                type = if (isMovie) MediaType.MOVIE else MediaType.SERIES,
                year = item.str("year"),
                poster = item.str("thumb")?.takeIf { it.isNotBlank() }?.let { imageBase + it.trim() },
                genres = item.genreList(),
            )
        }
    }

    private suspend fun titleDetails(titleId: String): JsonElement =
        Net.json.parseToJsonElement(Net.getText("$base?interface=title_v2&id=${enc(titleId)}"))

    override suspend fun details(id: String): MediaDetails {
        val (titleId, targetRip) = if (id.contains("::")) {
            id.substringBefore("::").trim() to id.substringAfter("::").trim()
        } else id.trim() to null

        val data = titleDetails(titleId)
        val album = data.array("album").firstOrNull() ?: error("Dramachi title not found")
        val isMovie = album.str("content")?.let { it.equals("movies", true) || it.equals("movie", true) } == true
        val type = if (isMovie) MediaType.MOVIE else MediaType.SERIES

        val seasonsJson = data.obj("seasons")
        val seasonKeys = seasonsJson?.keys?.sortedBy { leadingSeason(it) ?: Int.MAX_VALUE }.orEmpty()

        val dubs = mutableListOf<AudioTrack>()
        seasonKeys.forEach { key ->
            seasonsJson?.obj(key)?.array("versions")?.forEach { v ->
                val rip = v.str("rip") ?: return@forEach
                val name = v.str("version_name") ?: "Original"
                val label = if (seasonKeys.size > 1) "$key: $name" else name
                dubs.add(AudioTrack("$titleId::$rip", name, label))
            }
        }
        val orderedDubs = dubs.sortedBy { priority(it.language) }.distinctBy { it.subjectId }

        val seasons = mutableListOf<Season>()
        if (type == MediaType.SERIES) {
            val fetched = coroutineScope {
                seasonKeys.map { key ->
                    async {
                        val rip = targetRip?.takeIf { r ->
                            seasonsJson?.obj(key)?.array("versions")?.any { it.str("rip") == r } == true
                        } ?: seasonsJson?.obj(key)?.array("versions")?.firstOrNull()?.str("rip") ?: key
                        val number = leadingSeason(key) ?: 1
                        val eps = runCatchingCancellable { fetchEpisodes(titleId, rip) }
                            .getOrDefault(emptyList())
                        val mapped = eps.mapIndexedNotNull { index, ep ->
                            val fTitle = ep.str("f_title").orEmpty()
                            val num = parseEpisodeNumber(fTitle) ?: (index + 1)
                            Episode(number, num, cleanEpisodeTitle(fTitle))
                        }.distinctBy { it.number }.sortedBy { it.number }
                        Season(number, mapped.ifEmpty { listOf(Episode(number, 1)) })
                    }
                }.awaitAll()
            }
            seasons.addAll(fetched)
        }

        val stars = data.array("cast").mapNotNull { it.str("name") }.filter { it.isNotBlank() }
        val primaryId = targetRip?.let { "$titleId::$it" } ?: titleId

        return MediaDetails(
            id = MediaId(kind, primaryId),
            title = album.str("title") ?: "Unknown",
            type = type,
            year = album.str("year"),
            description = album.str("storyline"),
            director = album.str("director"),
            stars = stars.takeIf { it.isNotEmpty() }?.joinToString(", "),
            poster = album.str("thumb")?.takeIf { it.isNotBlank() }?.let { imageBase + it.trim() },
            genres = album.genreList(),
            seasons = seasons,
            dubs = orderedDubs,
        )
    }

    private suspend fun fetchEpisodes(titleId: String, rip: String): List<JsonElement> {
        val url = "$base?interface=eplist&season=${enc(rip)}&id=${enc(titleId)}"
        val payload = Net.json.parseToJsonElement(Net.getText(url))
        return payload.array("episode_list")
    }

    override suspend fun releases(id: String, season: Int, episode: Int): List<Release> {
        val titleId = id.substringBefore("::").trim()
        var rip = id.substringAfter("::", "").trim()

        if (rip.isEmpty()) {
            val data = titleDetails(titleId)
            val seasonsJson = data.obj("seasons")
            val resolved = if (season > 0) {
                val key = seasonsJson?.keys?.firstOrNull { leadingSeason(it) == season }
                key?.let { seasonsJson.obj(it)?.array("versions")?.firstOrNull()?.str("rip") }
            } else null
            rip = resolved
                ?: seasonsJson?.keys?.firstOrNull()
                    ?.let { seasonsJson.obj(it)?.array("versions")?.firstOrNull()?.str("rip") }
                ?: if (season > 0) String.format(Locale.US, "Season %02d", season) else "hd Rip"
        }

        val episodes = fetchEpisodes(titleId, rip)
        if (episodes.isEmpty()) return emptyList()

        val matched = matchEpisodes(episodes, season, episode)

        val candidates = matched.filter { !it.str("fid").isNullOrBlank() && !it.str("disk").isNullOrBlank() }
        val results = coroutineScope {
            candidates.map { ep ->
                async {
                    runCatchingCancellable {
                        val fid = ep.str("fid") ?: error("Missing fid")
                        val disk = ep.str("disk") ?: error("Missing disk")
                        val (url, filename) = fileStream(fid, disk)
                        Release(
                            provider = kind,
                            filename = filename,
                            quality = Text.quality(ep.str("quality") ?: filename),
                            sizeBytes = Text.parseSize(ep.str("size")),
                            season = season.takeIf { it > 0 },
                            episode = episode.takeIf { it > 0 },
                            mirrors = listOf(SourceMirror("Dramachi CDN", url, direct = true)),
                            resourceId = ep.str("fid"),
                        )
                    }
                }
            }.awaitAll()
        }
        val releases = results.mapNotNull { it.getOrNull() }.sortedByDescending { it.resolution }
        if (releases.isEmpty() && candidates.isNotEmpty()) {
            results.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { throw it }
        }
        return releases
    }

    private suspend fun fileStream(fid: String, disk: String): Pair<String, String> {
        val url = "$base?interface=getFile&fid=${enc(fid)}&findex=${enc(disk)}"
        val payload = Net.json.parseToJsonElement(Net.getText(url))
        val host = payload.obj("hostInfo")?.str("host")?.trim()?.trimEnd('/') ?: error("Missing host")
        val cleanHost = host.removePrefix("https://").removePrefix("http://").substringBefore('/')
        if (cleanHost.isBlank() || isLocalOrPrivateHost(cleanHost)) error("Invalid file host")
        val file = payload.array("fileInfo").firstOrNull() ?: error("Missing file info")
        val raw = file.str("url")?.trim() ?: error("Missing file url")
        val name = file.str("filename") ?: file.str("f_title") ?: "$fid.mkv"
        val streamUrl = when {
            raw.startsWith("http://") || raw.startsWith("https://") -> raw
            else -> "https://$cleanHost/cdn/${raw.trimStart('/')}"
        }
        return (MediaUrls.validHttp(streamUrl) ?: error("Invalid file url")) to name
    }

    private fun priority(language: String): Int {
        val l = language.lowercase()
        return when {
            l.contains("original") || l == "orig" -> 0
            l.contains("english") || l.contains("eng") -> 1
            l.contains("dub") -> 2
            else -> 3
        }
    }

    private fun leadingSeason(name: String): Int? {
        val lower = name.lowercase()
        if (!lower.startsWith("season")) return null
        return lower.removePrefix("season").trim().takeWhile { it.isDigit() }.toIntOrNull()
    }

    internal fun matchEpisodes(
        episodes: List<JsonElement>,
        season: Int,
        episode: Int,
    ): List<JsonElement> = when {
        season == 0 && episode == 0 -> episodes
        else -> {
            val exact = episodes.filter { ep ->
                val title = ep.str("f_title").orEmpty()
                val parsedSeason = Text.seasonEpisode(title)?.first
                val number = parseEpisodeNumber(title)
                (parsedSeason == null || parsedSeason == season) && number == episode
            }
            if (exact.isNotEmpty()) exact
            else if (episode in 1..episodes.size) listOf(episodes[episode - 1])
            else emptyList()
        }
    }

    internal fun parseEpisodeNumber(title: String): Int? {
        val cleaned = cleanEpisodeTitle(title)
        val upper = cleaned.uppercase()
        for (prefix in listOf("EPISODE", "EP.", "EP", "E")) {
            var from = 0
            while (true) {
                val pos = upper.indexOf(prefix, from)
                if (pos < 0) break
                val prev = upper.getOrNull(pos - 1)
                val boundary = prev == null || !prev.isLetter() || (prefix == "E" && prev.isDigit())
                val after = upper.substring(pos + prefix.length).trimStart(' ', '-', '.', '_')
                val num = after.takeWhile { it.isDigit() }.toIntOrNull()
                if (boundary && num != null) return num
                from = pos + prefix.length
            }
        }
        return cleaned.split(Regex("\\s+")).lastOrNull()?.toIntOrNull()
    }

    internal fun cleanEpisodeTitle(raw: String): String {
        var title = raw.trim()
        listOf(" 720p", " 1080p", " 540p", " 480p", " 360p", " ENG Subbed Full", " hi DUB", " DUB").forEach {
            if (title.endsWith(it)) title = title.removeSuffix(it)
        }
        return title
    }
}
