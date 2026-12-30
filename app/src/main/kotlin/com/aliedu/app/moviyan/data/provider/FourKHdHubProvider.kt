package com.aliedu.app.moviyan.data.provider

import android.util.Base64
import com.aliedu.app.moviyan.core.CronetNet
import com.aliedu.app.moviyan.core.MediaUrls
import com.aliedu.app.moviyan.core.Net
import com.aliedu.app.moviyan.core.Probe
import com.aliedu.app.moviyan.core.array
import com.aliedu.app.moviyan.core.isLocalOrPrivateHost
import com.aliedu.app.moviyan.core.str
import com.aliedu.app.moviyan.core.Text
import com.aliedu.app.moviyan.core.runCatchingCancellable
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.Episode
import com.aliedu.app.moviyan.data.model.Header
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.MediaId
import com.aliedu.app.moviyan.data.model.MediaType
import com.aliedu.app.moviyan.data.model.PlaybackSource
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.Season
import com.aliedu.app.moviyan.data.model.SourceMirror
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder

class FourKHdHubProvider(
    private val prober: suspend (String, Map<String, String>) -> Probe? = { url, headers ->
        CronetNet.probeResponse(url, headers)
    },
) : Provider {
    override val kind = ProviderKind.FOURKHDHUB
    private val base = "https://4khdhub.one"

    override suspend fun search(query: String, page: Int): List<CatalogItem> = withContext(Dispatchers.IO) {
        val url = "$base/?s=" + URLEncoder.encode(query.trim(), "UTF-8")
        val doc = fetch(url)
        doc.select("a.movie-card").mapNotNull { card ->
            val href = card.absUrl("href").ifBlank { card.attr("href") }
            if (href.isBlank()) return@mapNotNull null
            val title = card.selectFirst(".movie-card-title")?.text()?.trim()
                ?: card.selectFirst("img")?.attr("alt")?.trim()
                ?: return@mapNotNull null
            val meta = card.selectFirst(".movie-card-meta")?.text().orEmpty()
            val img = card.selectFirst("img")
            // Cards lazy-load through data-src, so an empty src must not stop
            // the fallback from being tried.
            val poster = img?.let {
                listOf(it.absUrl("src"), it.attr("src"), it.absUrl("data-src"), it.attr("data-src"))
                    .firstOrNull(String::isNotBlank)
            }
            CatalogItem(
                id = MediaId(kind, href),
                title = Text.cleanTitle(title),
                type = if (href.contains("-series-")) MediaType.SERIES else MediaType.MOVIE,
                year = Text.year(meta) ?: Text.year(title),
                poster = poster,
            )
        }
    }

    private suspend fun fetch(url: String): Document {
        val result = Net.get(url)
        val html = result.bodyOrThrow()
        // The .one domain redirects to .lol; parse against the final URL so
        // relative download links resolve to the live host.
        val finalUrl = result.finalUrl.ifBlank { url }
        return Jsoup.parse(html, finalUrl)
    }

    override suspend fun details(id: String): MediaDetails = withContext(Dispatchers.IO) {
        val doc = fetch(id)
        val rawTitle = doc.selectFirst("h1")?.text()?.trim()
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")
            ?: error("Title missing")
        val title = rawTitle.replace(Regex("\\s*\\((19|20)\\d{2}\\)\\s*$"), "").trim()
        val type = if (id.contains("-series-")) MediaType.SERIES else MediaType.MOVIE
        val description = doc.selectFirst(".content-section p.mt-4")?.text()
            ?: doc.selectFirst("meta[name=description]")?.attr("content")
        val genres = doc.select(".badge-outline a").map { it.text().trim() }
            .filter { it.isNotBlank() && !it.contains(Regex("\\d")) }
        val seasons = parseSeasons(doc)

        MediaDetails(
            id = MediaId(kind, id),
            title = title,
            type = type,
            year = Text.year(metadata(doc, "Release:")) ?: Text.year(rawTitle),
            description = description,
            tagline = doc.selectFirst(".movie-tagline")?.text(),
            rating = doc.selectFirst(".imdb-score")?.text()?.trim(),
            director = metadata(doc, "Director:"),
            stars = metadata(doc, "Stars:"),
            prints = metadata(doc, "Prints:") ?: metadata(doc, "Print:"),
            audios = metadata(doc, "Audios:"),
            poster = doc.selectFirst("meta[property=og:image]")?.attr("content"),
            genres = genres,
            seasons = seasons,
        )
    }

    internal fun parseSeasons(doc: Document): List<Season> {
        val map = sortedMapOf<Int, MutableMap<Int, Episode>>()
        doc.select("#episodes .episode-download-item").forEach { item ->
            val filename = item.selectFirst(".episode-file-title")?.text().orEmpty()
            val (s, e) = Text.seasonEpisode(filename) ?: return@forEach
            map.getOrPut(s) { sortedMapOf() }.putIfAbsent(e, Episode(s, e))
        }
        // Some series pages group downloads per season without per-file
        // titles. Fall back to the season header and its episode badge so the
        // episode picker still lists the season instead of showing nothing.
        if (map.isEmpty()) {
            doc.select("#episodes .episode-item").forEach { item ->
                val header = item.selectFirst(".episode-header, .episode-title")?.text().orEmpty()
                val season = Regex("S(\\d{1,2})", RegexOption.IGNORE_CASE)
                    .find(header)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return@forEach
                val listed = item.select(".episode-download-item .badge-psa")
                    .mapNotNull { badge ->
                        Regex("(\\d{1,3})").find(badge.text())?.groupValues?.getOrNull(1)?.toIntOrNull()
                    }
                    .distinct()
                val numbers = listed.ifEmpty { listOf(Text.episodeNumber(header) ?: 1) }
                numbers.forEach { episode ->
                    map.getOrPut(season) { sortedMapOf() }
                        .putIfAbsent(episode, Episode(season, episode))
                }
            }
        }
        return map.map { (number, eps) -> Season(number, eps.values.toList()) }
    }

    private fun metadata(doc: Document, label: String): String? {
        return doc.select(".metadata-item").firstNotNullOfOrNull { item ->
            val current = item.selectFirst(".metadata-label")?.text()?.trim()
            if (current == label) item.selectFirst(".metadata-value")?.text()?.trim() else null
        }
    }

    override suspend fun releases(id: String, season: Int, episode: Int): List<Release> =
        withContext(Dispatchers.IO) {
            parseReleases(fetch(id), season, episode)
        }

    internal fun parseReleases(doc: Document, season: Int, episode: Int): List<Release> {
            val itemSelector = if (season > 0) "#episodes .episode-download-item" else ".download-item"
            val titleSelector = if (season > 0) ".episode-file-title" else ".file-title"
            val pageLanguage = metadata(doc, "Audios:")?.let { Text.language(it) }
            val grouped = LinkedHashMap<String, Release>()

            doc.select(itemSelector).forEach { item ->
                val filename = item.selectFirst(titleSelector)?.text()?.trim().orEmpty()
                if (filename.isBlank() || isArchive(filename)) return@forEach
                val parsed = Text.seasonEpisode(filename)
                if (season > 0 && parsed != (season to episode)) return@forEach
                val mirrors = item.select("a[href]").mapNotNull { link ->
                    val href = link.absUrl("href").ifBlank { link.attr("href") }
                    val valid = MediaUrls.validHttp(href) ?: return@mapNotNull null
                    if (!valid.startsWith("https://") || valid.contains("logout")) return@mapNotNull null
                    val host = runCatching { java.net.URI(valid).host.orEmpty() }.getOrDefault("")
                    if (isLocalOrPrivateHost(host)) return@mapNotNull null
                    SourceMirror(
                        label = link.text().ifBlank { "Source" },
                        url = valid,
                        direct = !valid.contains("hubcloud.") && !valid.contains("hubdrive.") &&
                            !valid.contains("greenmotors.") && !valid.contains("greenmountmotors."),
                    )
                }
                if (mirrors.isEmpty()) return@forEach
                val sizeText = item.select(".badge-size, .badge").map { it.text() }
                    .firstOrNull { Text.parseSize(it) != null }
                val key = filename.lowercase().replace(Regex("[^a-z0-9]"), "")
                val existing = grouped.getOrPut(key) {
                    Release(
                        provider = kind,
                        filename = filename,
                        quality = Text.quality(filename),
                        codec = Text.codec(filename),
                        language = Text.language(filename) ?: pageLanguage,
                        sizeBytes = Text.parseSize(sizeText),
                        season = parsed?.first,
                        episode = parsed?.second,
                        mirrors = emptyList(),
                    )
                }
                val merged = existing.mirrors.toMutableList()
                mirrors.forEach { m -> if (merged.none { it.url == m.url }) merged += m }
                grouped[key] = existing.copy(mirrors = merged)
            }
        return grouped.values.sortedWith(
            compareByDescending<Release> { it.resolution }.thenByDescending { it.sizeBytes }
        )
    }

    private fun isArchive(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".zip") || lower.contains("complete season") || lower.contains("season pack")
    }

    override suspend fun resolve(release: Release): PlaybackSource? =
        resolveInternal(release, allowArchive = false)

    override suspend fun resolveForDownload(release: Release): PlaybackSource? =
        resolveInternal(release, allowArchive = true)

    private suspend fun resolveInternal(
        release: Release,
        allowArchive: Boolean,
    ): PlaybackSource? = withContext(Dispatchers.IO) {
        val referer = base
        for (mirror in release.mirrors) {
            val url = mirror.url
            val candidates = runCatchingCancellable {
                when {
                    url.contains("hubcloud.") -> resolveHubCloud(url)
                    url.contains("hubdrive.") -> resolveHubDrive(url)
                    url.contains("greenmotors.") || url.contains("greenmountmotors.") -> resolveGreenMotors(url)
                    else -> listOf(url to mirror.label)
                }
            }.getOrDefault(emptyList())

            for ((rawCandidate, label) in candidates.sortedBy { score(it.first) }) {
                // Every branch — including direct third-party links that did
                // not pass through a hub-* resolver — must clear the guard
                // before any network I/O.
                val candidate = validateUrl(rawCandidate) ?: continue
                val headers = mirror.headers.toMutableList()
                if (headers.none { it.name.equals("Referer", true) }) headers += Header("Referer", referer)
                if (headers.none { it.name.equals("User-Agent", true) }) headers += Header("User-Agent", Net.BROWSER_UA)
                val headerMap = headers.associate { it.name to it.value }
                // Never pull the body here: a ranged probe answers with headers
                // only, so resolving a 2 GB mirror no longer downloads the film.
                val probe = runCatchingCancellable { prober(candidate, headerMap) }.getOrNull()
                if (probe == null || probe.code !in 200..399) continue
                val contentType = probe.header("Content-Type")
                if (!isPlayableResponse(candidate, contentType, allowArchive)) continue
                return@withContext PlaybackSource(
                    url = candidate,
                    headers = headers,
                    label = label,
                    mimeHint = MediaUrls.mimeHint(candidate, contentType),
                )
            }
        }
        null
    }

    private suspend fun resolveHubDrive(url: String): List<Pair<String, String>> {
        val html = Net.getText(url)
        val hubcloud = Regex("https://[^\"'\\s<>\\\\]+hubcloud[^\"'\\s<>\\\\]*")
            .findAll(html)
            .map { it.value.trimEnd(')', ',', ';') }
            .firstOrNull { it.contains("/drive/") || it.contains("hubcloud.php") || it.contains("gamerxyt") }
            ?: Regex("https://[^\"'\\s<>\\\\]+hubcloud[^\"'\\s<>\\\\]*")
                .find(html)?.value?.trimEnd(')', ',', ';')
            ?: return emptyList()
        return resolveHubCloud(hubcloud)
    }

    private suspend fun resolveGreenMotors(url: String): List<Pair<String, String>> {
        val html = Net.getText(url)
        val target = unpackGreenMotors(html)
        if (target != null) {
            return when {
                target.contains("hubcloud.") -> resolveHubCloud(target)
                target.contains("hubdrive.") -> resolveHubDrive(target)
                else -> validateUrl(target)?.let { listOf(it to "Direct") } ?: emptyList()
            }
        }
        val fallback = Regex("https://[^\"'\\s]+").findAll(html)
            .map { it.value }
            .firstOrNull { it.contains("hubcloud.") || it.contains("hubdrive.") }
        return when {
            fallback == null -> emptyList()
            fallback.contains("hubcloud.") -> resolveHubCloud(fallback)
            else -> resolveHubDrive(fallback)
        }
    }

    private fun unpackGreenMotors(html: String): String? {
        val payload = extractGreenPayload(html) ?: return null
        return runCatching {
            val step1 = String(Base64.decode(payload, Base64.DEFAULT))
            val step2 = String(Base64.decode(step1, Base64.DEFAULT))
            val step3 = rot13(step2)
            val step4 = String(Base64.decode(step3, Base64.DEFAULT))
            val json = Net.json.parseToJsonElement(step4)
            val inner = (json as? kotlinx.serialization.json.JsonObject)?.get("o")
                ?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
                ?: return null
            String(Base64.decode(inner, Base64.DEFAULT))
        }.getOrNull()
    }

    private fun extractGreenPayload(html: String): String? {
        var from = 0
        while (true) {
            val pos = html.indexOf("s(", from)
            if (pos < 0) return null
            var rest = html.substring(pos + 2).trimStart()
            rest = when {
                rest.startsWith("'o'") -> rest.substring(3)
                rest.startsWith("\"o\"") -> rest.substring(3)
                else -> {
                    from = pos + 2
                    continue
                }
            }
            rest = rest.trimStart()
            if (!rest.startsWith(",")) {
                from = pos + 2
                continue
            }
            rest = rest.substring(1).trimStart()
            val quote = rest.firstOrNull()
            if (quote != '\'' && quote != '"') {
                from = pos + 2
                continue
            }
            val end = rest.indexOf(quote, 1)
            if (end > 0) return rest.substring(1, end)
            from = pos + 2
        }
    }

    private fun rot13(input: String): String = input.map { c ->
        when (c) {
            in 'a'..'m', in 'A'..'M' -> c + 13
            in 'n'..'z', in 'N'..'Z' -> c - 13
            else -> c
        }
    }.joinToString("")

    private suspend fun resolveHubCloud(driveUrl: String): List<Pair<String, String>> {
        val candidates = linkedSetOf<Pair<String, String>>()
        val visited = mutableSetOf<String>()
        var frontier = listOf(driveUrl)
        var depth = 0

        // Hub pages form a short chain of HTML pages:
        //   hubcloud /drive/<id>  -> gamerxyt hubcloud.php -> hubcloud /drive/zd/<token>
        // The final TBOX page embeds the real media link in inline JSON. Follow
        // the resolver links recursively; stopping at the first page that
        // merely contained an anchor used to miss TBOX entirely and leave only
        // a 403 CDN candidate.
        while (frontier.isNotEmpty() && depth < MAX_RESOLVER_DEPTH) {
            val next = linkedSetOf<String>()
            for (pageUrl in frontier) {
                if (!visited.add(pageUrl)) continue
                val result = runCatchingCancellable { Net.get(pageUrl) }.getOrNull() ?: continue
                val finalUrl = result.finalUrl.ifBlank { pageUrl }
                val html = runCatching { result.bodyOrThrow() }.getOrNull() ?: continue
                val doc = Jsoup.parse(html, finalUrl)

                parseTboxLinks(html).forEach { raw ->
                    validateUrl(raw)?.let { candidates += it to "TBOX" }
                }
                pixeldrainFromScript(html).forEach { candidates += it to "PixelDrain" }

                doc.select("a[href]").forEach { link ->
                    val raw = link.absUrl("href").ifBlank { link.attr("href") }
                    val href = MediaUrls.validHttp(raw) ?: return@forEach
                    if (isResolverPage(href)) {
                        if (href.startsWith("https://") && href !in visited && depth + 1 < MAX_RESOLVER_DEPTH) {
                            next += href
                        }
                        return@forEach
                    }
                    addCandidate(href, link.text().ifBlank { "Source" }, candidates)
                }
            }
            frontier = next.toList()
            depth++
        }
        return candidates.toList()
    }

    private fun addCandidate(
        rawHref: String,
        label: String,
        target: MutableSet<Pair<String, String>>,
    ) {
        unwrapWatchOnline(rawHref)?.let { unwrapped ->
            validateUrl(unwrapped)?.let { target += it to "Watch Online" }
            return
        }
        val valid = validateUrl(rawHref) ?: return
        val lower = valid.lowercase()
        val path = valid.toHttpUrlOrNull()?.encodedPath?.lowercase().orEmpty()
        val likelyDownload = label.contains("download", ignoreCase = true) ||
            lower.contains("pixeldrain.") ||
            lower.contains("workers.dev") ||
            lower.contains("r2.dev") ||
            lower.contains("cloudflarestorage") ||
            lower.contains("storage.googleapis") ||
            path.contains("/download/") ||
            path.contains("/api/file/") ||
            looksLikeMediaPath(valid)
        if (!likelyDownload) return
        target += (pixelDrainApi(valid) ?: valid) to label
    }

    private fun isTboxUrl(raw: String): Boolean {
        val parsed = raw.trim().toHttpUrlOrNull() ?: return false
        val path = parsed.encodedPath.lowercase()
        return path.contains("/drive/zd/") ||
            (parsed.host.lowercase().contains("hubcloud") && path.contains("/zd/"))
    }

    /** HTML resolver pages that must be followed instead of handed to the player. */
    private fun isResolverPage(raw: String): Boolean {
        val parsed = raw.trim().toHttpUrlOrNull() ?: return false
        val host = parsed.host.lowercase()
        val path = parsed.encodedPath.lowercase()
        if (isTboxUrl(raw)) return true
        if (path.contains("hubcloud.php")) return true
        if (host.contains("gamerxyt") && (path.contains("/hubcloud") || path.contains("/resolver"))) return true
        return false
    }

    /**
     * TBOX pages generate the download button from an inline object such as
     * `var T = "...", S = {"state":"ready","link":"...","links":[...]}` instead
     * of an anchor. The links may end in `.mkv.zip` even though the server
     * streams the Matroska file directly.
     */
    internal fun parseTboxLinks(html: String): List<String> {
        val payload = extractAssignedJson(html, "S") ?: return emptyList()
        val state = payload.str("state")
        if (!state.isNullOrBlank() && !state.equals("ready", ignoreCase = true)) {
            return emptyList()
        }
        val links = linkedSetOf<String>()
        payload.array("links").forEach { element ->
            element.stringContent()?.let { raw ->
                MediaUrls.validHttp(raw)?.let { links += it }
            }
        }
        payload.str("link")?.let { raw ->
            MediaUrls.validHttp(raw)?.let { links += it }
        }
        return links.toList()
    }

    private fun JsonElement.stringContent(): String? =
        runCatching { (this as? JsonPrimitive)?.takeIf { it.isString }?.content }.getOrNull()

    private fun extractAssignedJson(html: String, name: String): JsonObject? {
        val pattern = Regex("""\b${Regex.escape(name)}\s*=\s*\{""")
        var from = 0
        while (true) {
            val match = pattern.find(html, from) ?: return null
            val start = html.indexOf('{', match.range.first)
            if (start >= 0) {
                val end = matchingBrace(html, start)
                if (end != null) {
                    val parsed = runCatching {
                        Net.json.parseToJsonElement(html.substring(start, end + 1)) as? JsonObject
                    }.getOrNull()
                    if (parsed != null) return parsed
                }
            }
            from = match.range.last + 1
        }
    }

    private fun matchingBrace(text: String, start: Int): Int? {
        var depth = 0
        var inString = false
        var escaped = false
        for (index in start until text.length) {
            val ch = text[index]
            if (inString) {
                when {
                    escaped -> escaped = false
                    ch == '\\' -> escaped = true
                    ch == '"' -> inString = false
                }
            } else {
                when (ch) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) return index
                    }
                }
            }
        }
        return null
    }

    private fun unwrapWatchOnline(href: String): String? {
        if (!href.contains("hubcloud.") && !href.contains("watch")) return null
        return runCatching {
            val parsed = java.net.URI(href)
            parsed.rawQuery?.split('&')?.firstOrNull { it.startsWith("url=") }
                ?.substringAfter("url=")?.let { java.net.URLDecoder.decode(it, "UTF-8") }
        }.getOrNull()
    }

    private fun pixeldrainFromScript(html: String): List<String> {
        val ids = Regex("pixeldrain\\.(?:com|dev)/(?:u|api/file)/([A-Za-z0-9]+)")
            .findAll(html).map { it.groupValues[1] }.distinct().toList()
        return ids.map { "https://pixeldrain.com/api/file/$it?download" }
    }

    private fun pixelDrainApi(url: String): String? {
        val id = Regex("pixeldrain\\.(?:com|dev)/(?:u|api/file)/([A-Za-z0-9]+)").find(url)
            ?.groupValues?.get(1) ?: return null
        return "https://pixeldrain.com/api/file/$id?download"
    }

    internal fun validateUrl(raw: String): String? {
        val parsed = raw.trim().toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "https" && parsed.scheme != "http") return null
        if (isLocalOrPrivateHost(parsed.host)) return null
        val url = parsed.toString()
        val lower = url.lowercase()
        val host = parsed.host.lowercase()
        val path = parsed.encodedPath.lowercase()
        if (lower.contains(".rar") || lower.contains("login.php")) return null
        if (path.contains(".zip")) {
            // TBOX names a real single-file video `.mkv.zip`; keep rejecting
            // ordinary archives and let resolve() confirm the server serves
            // video before the URL reaches the player.
            if (MEDIA_ZIP_SUFFIXES.none { path.endsWith(it) }) return null
        }
        // Resolver pages (including gamerxyt's hubcloud.php path) are HTML
        // even when their path happens to contain "hubcloud.".
        if (isResolverPage(url)) return null
        if ((host.contains("hubcloud.") || host == "hubcloud.mov" || host == "hubcloud.fans") &&
            !path.contains("/download/")
        ) return null
        return url
    }

    private fun looksLikeMediaPath(url: String): Boolean {
        val path = url.toHttpUrlOrNull()?.encodedPath?.lowercase().orEmpty()
        return MEDIA_SUFFIXES.any { path.endsWith(it) } ||
            MEDIA_ZIP_SUFFIXES.any { path.endsWith(it) }
    }

    private fun isPlayableResponse(
        url: String,
        contentType: String?,
        allowArchive: Boolean = false,
    ): Boolean {
        val type = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        val isZipUrl = url.toHttpUrlOrNull()?.encodedPath?.lowercase()?.contains(".zip") == true
        if (type.isEmpty()) {
            return if (isZipUrl) allowArchive else looksLikeMediaPath(url)
        }
        if (isZipUrl) {
            // A TBOX link that streams raw Matroska (despite the `.zip` name)
            // is playable. A real ZIP archive is only acceptable for downloads,
            // where DownloadEngine unpacks the single video entry.
            if (type.startsWith("video/") || type == "application/x-matroska") return true
            return allowArchive && type in ZIP_CONTENT_TYPES
        }
        return MediaUrls.looksPlayableContentType(type)
    }

    private fun score(url: String): Int {
        val lower = url.lowercase()
        val path = lower.substringBefore('?').substringBefore('#')
        return when {
            lower.contains("pixeldrain") -> 0
            // TBOX's `.mkv.zip` URL streams raw Matroska for some titles, but
            // for others it serves a real ZIP archive. Probe it after the
            // direct mirrors so a playable PixelDrain/R2 source wins first.
            MEDIA_ZIP_SUFFIXES.any { path.endsWith(it) } -> 2
            lower.contains("r2.dev") || lower.contains("cloudflarestorage") -> 1
            lower.contains(".mkv") || lower.contains(".mp4") -> 1
            lower.contains("workers.dev") || lower.contains("storage.googleapis") -> 2
            else -> 5
        }
    }

    private companion object {
        const val MAX_RESOLVER_DEPTH = 4
        val MEDIA_SUFFIXES = listOf(".mp4", ".mkv", ".webm", ".avi", ".mov", ".m4v", ".ts", ".m3u8", ".mpd")
        val MEDIA_ZIP_SUFFIXES = listOf(".mkv.zip", ".mp4.zip", ".webm.zip", ".avi.zip", ".mov.zip")
        val ZIP_CONTENT_TYPES = setOf(
            "application/zip",
            "application/x-zip",
            "application/x-zip-compressed",
            "multipart/x-zip",
        )
    }
}
