package com.aliedu.app.moviyan.data.provider.filmyflow

import com.aliedu.app.moviyan.core.MediaUrls
import com.aliedu.app.moviyan.core.Net
import com.aliedu.app.moviyan.core.Text
import com.aliedu.app.moviyan.core.array
import com.aliedu.app.moviyan.core.bool
import com.aliedu.app.moviyan.core.double
import com.aliedu.app.moviyan.core.genreList
import com.aliedu.app.moviyan.core.int
import com.aliedu.app.moviyan.core.long
import com.aliedu.app.moviyan.core.obj
import com.aliedu.app.moviyan.core.runCatchingCancellable
import com.aliedu.app.moviyan.core.str
import com.aliedu.app.moviyan.data.model.AudioTrack
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.Episode
import com.aliedu.app.moviyan.data.model.Header
import com.aliedu.app.moviyan.data.model.HomeRow
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.MediaId
import com.aliedu.app.moviyan.data.model.MediaType
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.Season
import com.aliedu.app.moviyan.data.model.SourceMirror
import com.aliedu.app.moviyan.data.model.Subtitle
import com.aliedu.app.moviyan.data.provider.moviebox.MovieBoxApi
import com.aliedu.app.moviyan.data.provider.moviebox.MovieBoxCrypto
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.net.URLEncoder
import java.util.Locale

/**
 * Client for the FilmyFlow API (a MovieBox-backed catalogue). The API is open
 * and needs no key: home, search, details, play and captions are plain GET
 * endpoints. Titles are addressed by both subjectId and detailPath, so ids are
 * stored as "subjectId::detailPath".
 */
class FilmyFlowApi {
    private val base = "https://filmy-flow-api.vercel.app"
    private val identity = MovieBoxCrypto.identity()
    private val movieBox = MovieBoxApi()

    val userAgent: String get() = identity.userAgent

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

    private suspend fun get(path: String): JsonElement {
        val parsed = Net.json.parseToJsonElement(Net.getText(base + path))
        val code = parsed.int("code")
        if (code != null && code != 0) {
            error(parsed.str("message") ?: "FilmyFlow error $code")
        }
        return parsed
    }

    private fun splitId(id: String): Pair<String, String> {
        val trimmed = id.trim()
        return trimmed.substringBefore("::").trim() to trimmed.substringAfter("::", "").trim()
    }

    private fun positiveRating(value: String?): String? =
        value?.takeIf { it.toDoubleOrNull()?.let { r -> r > 0 } == true }

    private fun parseSubject(s: JsonElement, backdrop: String? = null): CatalogItem? {
        val sid = s.str("subjectId") ?: s.str("id") ?: return null
        val stype = s.int("subjectType") ?: 1
        if (stype != 1 && stype != 2) return null
        val detailPath = s.str("detailPath") ?: return null
        val poster = s.str("cover") ?: s.obj("cover")?.str("url")
        val rating = positiveRating(s.str("imdbRatingValue"))
            ?: positiveRating(s.str("rating"))
            ?: s.double("rating")?.takeIf { it > 0 }?.let { String.format(Locale.US, "%.1f", it) }
        return CatalogItem(
            id = MediaId(ProviderKind.FILMYFLOW, "$sid::$detailPath"),
            title = s.str("title") ?: s.str("name") ?: "Unknown",
            type = if (stype == 2) MediaType.SERIES else MediaType.MOVIE,
            year = Text.year(s.str("releaseDate") ?: s.str("year")),
            poster = poster,
            backdrop = backdrop,
            seasonCount = s.int("season"),
            rating = rating,
            genres = s.genreList(),
        )
    }

    suspend fun search(query: String, page: Int = 1): List<CatalogItem> {
        if (query.isBlank()) return emptyList()
        val payload = get("/search?q=${enc(query.trim())}&page=${page.coerceAtLeast(1)}&perPage=20")
        return payload.array("items").mapNotNull { parseSubject(it) }
    }

    suspend fun home(page: Int = 1): List<HomeRow> {
        if (page > 1) {
            val payload = get("/trending?page=$page")
            val items = payload.obj("data")?.array("subjectList").orEmpty()
                .mapNotNull { parseSubject(it) }
            return if (items.isEmpty()) emptyList() else listOf(HomeRow("Trending", items))
        }
        val payload = get("/home")
        val data = payload.obj("data") ?: return emptyList()
        val rows = mutableListOf<HomeRow>()
        val seen = mutableSetOf<String>()
        data.array("operatingList").forEach { group ->
            val subjects = mutableListOf<Pair<JsonElement, String?>>()
            val backdrops = mutableMapOf<String, String>()
            group.obj("banner")?.array("items")?.forEach { item ->
                val subject = item.obj("subject") ?: return@forEach
                val sid = subject.str("subjectId") ?: item.str("subjectId")
                val art = item.obj("image")?.str("url")
                if (sid != null && art != null) backdrops[sid] = art
                subjects.add(subject to art)
            }
            group.obj("customData")?.array("items")?.forEach { custom ->
                custom.obj("subject")?.let { subjects.add(it to null) }
            }
            group.array("subjects").forEach { subject ->
                subjects.add(subject to backdrops[subject.str("subjectId")])
            }
            val items = subjects.mapNotNull { (subject, art) -> parseSubject(subject, art) }
                .filter { seen.add(it.id.key) }
            if (items.isNotEmpty()) {
                val rawTitle = group.str("title") ?: group.str("name")
                val title = if (group.str("type") == "BANNER" || rawTitle == null) {
                    "Featured"
                } else {
                    Text.clean(rawTitle).ifBlank { "More to Explore" }
                }
                rows.add(HomeRow(title, items))
            }
        }
        return rows
    }

    suspend fun recommendations(id: String, page: Int = 1, perPage: Int = 12): List<CatalogItem> {
        val sid = id.substringBefore("::").trim()
        if (sid.isBlank()) return emptyList()
        val payload = get("/recs?subjectId=${enc(sid)}&page=${page.coerceAtLeast(1)}&perPage=$perPage")
        return payload.array("items").mapNotNull { parseSubject(it) }
    }

    suspend fun details(id: String): MediaDetails {
        val (sid, detailPath) = splitId(id)
        if (detailPath.isBlank()) error("FilmyFlow title not found")
        val payload = get("/detail?detailPath=${enc(detailPath)}")
        val subject = payload.obj("subject") ?: error("FilmyFlow title not found")
        val raw = payload.obj("raw")?.obj("data")
        val rawSubject = raw?.obj("subject") ?: subject
        val subjectId = subject.str("subjectId") ?: sid
        val stype = subject.int("subjectType") ?: rawSubject.int("subjectType") ?: 1
        val type = if (stype == 2) MediaType.SERIES else MediaType.MOVIE

        val rawDubs = payload.array("dubs")
        val audioDubs = rawDubs.filter { it.int("type") != 1 }.ifEmpty { rawDubs }
        val dubs = audioDubs.mapNotNull { d ->
            val dubId = d.str("subjectId") ?: return@mapNotNull null
            val dubPath = d.str("detailPath") ?: detailPath
            val lang = d.str("lanName") ?: d.str("lan") ?: "Unknown"
            val encoded = if (dubId == subjectId && dubPath == detailPath) id else "$dubId::$dubPath"
            AudioTrack(encoded, lang, lang)
        }

        val seasons = if (type == MediaType.SERIES) parseSeasons(raw) else emptyList()
        val duration = (subject.long("duration") ?: rawSubject.long("duration"))
            ?.takeIf { it > 0 }
            ?.let { "${it / 60}m" }
        val genres = subject.genreList().ifEmpty { rawSubject.genreList() }
        val cast = payload.array("cast").mapNotNull { it.str("name") }.take(8)
        val trailer = rawSubject.obj("trailer")?.let { trailer ->
            trailer.obj("videoAddress")?.str("url") ?: trailer.obj("VideoAddress")?.str("url")
        }?.takeIf { it.startsWith("http") }
        val rating = positiveRating(subject.str("rating"))
            ?: positiveRating(rawSubject.str("imdbRatingValue"))
            ?: rawSubject.double("rating")?.takeIf { it > 0 }?.let { String.format(Locale.US, "%.1f", it) }

        return MediaDetails(
            id = MediaId(ProviderKind.FILMYFLOW, "$subjectId::$detailPath"),
            title = subject.str("title") ?: rawSubject.str("title") ?: "Unknown",
            type = type,
            year = subject.str("year")
                ?: Text.year(rawSubject.str("releaseDate") ?: subject.str("releaseDate")),
            description = payload.str("description")
                ?: subject.str("description")
                ?: rawSubject.str("description"),
            rating = rating,
            stars = cast.takeIf { it.isNotEmpty() }?.joinToString(", "),
            poster = subject.str("cover") ?: rawSubject.obj("cover")?.str("url"),
            duration = duration,
            genres = genres,
            seasons = seasons,
            dubs = dubs,
            trailerUrl = trailer,
        )
    }

    private fun parseSeasons(raw: JsonObject?): List<Season> {
        val list = raw?.obj("resource")?.array("seasons").orEmpty()
        return list.mapIndexedNotNull { index, season ->
            val number = season.int("se") ?: (index + 1)
            val maxEp = season.int("maxEp") ?: 0
            val listed = season.str("allEp")
                ?.split(',')
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?.filter { it > 0 }
                .orEmpty()
            val episodes = listed.ifEmpty { (1..maxEp).toList() }.distinct().sorted()
            if (episodes.isEmpty()) null else Season(number, episodes.map { Episode(number, it) })
        }.sortedBy { it.number }
    }

    private fun subjectLanguage(payload: JsonElement, subjectId: String): String? {
        val dubs = payload.array("dubs")
        val current = dubs.firstOrNull { it.str("subjectId") == subjectId } ?: return null
        val lan = current.str("lanName")
        if (!lan.isNullOrBlank() && !lan.equals("original audio", true)) {
            return lan.replace(Regex("\\s+dub$", RegexOption.IGNORE_CASE), "")
                .trim()
                .takeIf { it.isNotBlank() }
        }
        return current.str("lanCode")?.uppercase()?.takeIf { it.isNotBlank() }
    }

    private fun parseResolution(value: String?): Int? =
        value?.trim()?.removeSuffix("p")?.removeSuffix("P")?.toIntOrNull()?.takeIf { it > 0 }

    suspend fun releases(id: String, season: Int, episode: Int): List<Release> {
        val (sid, detailPath) = splitId(id)
        if (sid.isBlank() || detailPath.isBlank()) return emptyList()

        var title = "FilmyFlow Stream"
        var runtime = 0L
        var language: String? = null
        runCatchingCancellable {
            val detailPayload = get("/detail?detailPath=${enc(detailPath)}")
            val subject = detailPayload.obj("subject")
            val rawSubject = detailPayload.obj("raw")?.obj("data")?.obj("subject") ?: subject
            title = subject?.str("title") ?: rawSubject?.str("title") ?: title
            runtime = MediaUrls.runtimeSeconds(subject?.str("duration") ?: rawSubject?.str("duration"))
            language = subjectLanguage(detailPayload, sid)
        }

        val out = mutableListOf<Release>()
        var playResponseOk = false
        var playError: Throwable? = null
        runCatchingCancellable {
            val play = get("/play?subjectId=${enc(sid)}&detailPath=${enc(detailPath)}&se=$season&ep=$episode")
            playResponseOk = true
            play.array("streams").forEach { stream ->
                val format = stream.str("format") ?: "MP4"
                if (!format.equals("MP4", true)) return@forEach
                if (stream.bool("vipLocked") == true) return@forEach
                if (stream.bool("playable") == false) return@forEach
                val rawUrl = stream.str("url") ?: return@forEach
                val duration = stream.long("duration") ?: 0L
                // Newer entries answer with a ~20s preview clip on the shared
                // aoneroom CDN. It is not the film, so skip it and let the
                // MovieBox fallback find the real resource.
                if (MediaUrls.isPreviewClip(rawUrl, duration, runtime)) return@forEach
                val url = MediaUrls.directMedia(rawUrl) ?: return@forEach
                val res = parseResolution(stream.str("resolutions")?.substringBefore(','))
                    ?: parseResolution(Text.resolutionFromLink(url))
                    ?: parseResolution(Text.quality(url)?.removeSuffix("p"))
                    ?: 1080
                val codec = stream.str("codecName") ?: stream.str("codec") ?: "h264"
                val size = stream.str("size")?.toLongOrNull() ?: stream.long("size")
                val headers = listOf(
                    Header("Referer", "https://sportslive.wine"),
                    Header("User-Agent", userAgent),
                )
                val filename = if (season > 0 && episode > 0) {
                    String.format(Locale.US, "%s S%02dE%02d %dp %s", title, season, episode, res, codec)
                } else {
                    "$title ${res}p $codec"
                }
                out.add(
                    Release(
                        provider = ProviderKind.FILMYFLOW,
                        filename = filename,
                        quality = "${res}p",
                        codec = codec,
                        language = stream.str("language") ?: stream.str("lanName") ?: language,
                        sizeBytes = size,
                        season = season.takeIf { it > 0 },
                        episode = episode.takeIf { it > 0 },
                        mirrors = listOf(SourceMirror("${res}p $codec", url, headers, direct = true)),
                        resourceId = stream.str("id"),
                    )
                )
            }
        }.onFailure { playError = it }

        val seen = mutableSetOf<String>()
        val unique = out.filter { release ->
            val url = release.directUrl ?: return@filter true
            seen.add(url.substringBefore('?'))
        }.sortedWith(compareByDescending<Release> { it.resolution }.thenByDescending { it.sizeBytes })
        if (unique.isNotEmpty()) return unique

        // DASH-only titles: FilmyFlow signs its DASH cookie on the server, so
        // the CDN rejects it from the device. Resolve the same subject through
        // the direct MovieBox API, which signs the cookie for this device.
        val fallback = runCatchingCancellable { movieBox.releases(sid, season, episode) }
        val fromMovieBox = fallback.getOrDefault(emptyList())
            .map { it.copy(provider = ProviderKind.FILMYFLOW) }
        if (fromMovieBox.isNotEmpty()) return fromMovieBox

        // If FilmyFlow failed and its fallback failed too, surface the error
        // instead of an empty "no sources" result.
        if (!playResponseOk && playError != null && fallback.isFailure) throw playError!!
        return emptyList()
    }

    suspend fun subtitles(id: String, resourceId: String, isDash: Boolean): List<Subtitle> {
        val (sid, detailPath) = splitId(id)
        if (sid.isBlank() || detailPath.isBlank() || resourceId.isBlank()) return emptyList()
        val format = if (isDash) "DASH" else "MP4"
        val payload = runCatchingCancellable {
            get("/caption?id=${enc(resourceId)}&subjectId=${enc(sid)}&detailPath=${enc(detailPath)}&format=$format")
        }.getOrNull()
        val caps = payload?.obj("data")?.array("captions") ?: payload?.array("captions").orEmpty()
        val parsed = caps.mapNotNull { cap ->
            val url = cap.str("url") ?: return@mapNotNull null
            if (url.isBlank() || url.contains("aa348f2541d13ffe")) return@mapNotNull null
            val lang = cap.str("lan") ?: cap.str("lanName") ?: "Unknown"
            val name = cap.str("lanName") ?: lang
            Subtitle(name, url, lang)
        }.distinctBy { it.url }
        if (parsed.isNotEmpty()) return parsed
        return runCatchingCancellable { movieBox.subtitles(sid, resourceId) }
            .getOrDefault(emptyList())
    }
}
