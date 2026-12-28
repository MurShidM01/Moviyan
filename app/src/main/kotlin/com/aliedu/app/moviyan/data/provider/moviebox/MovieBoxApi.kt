package com.aliedu.app.moviyan.data.provider.moviebox

import com.aliedu.app.moviyan.BuildConfig
import com.aliedu.app.moviyan.core.MediaUrls
import com.aliedu.app.moviyan.core.Net
import com.aliedu.app.moviyan.core.array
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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.util.Base64
import android.util.Log
import java.util.Locale

class MovieBoxApi {
    private val hosts = listOf(
        "https://api6.aoneroom.com",
        "https://api5.aoneroom.com",
        "https://api4.aoneroom.com",
        "https://api4sg.aoneroom.com",
        "https://api3.aoneroom.com",
        "https://api6sg.aoneroom.com",
        "https://api.inmoviebox.com",
    )
    private val retryCodes = setOf(403, 406, 407, 429, 500, 502, 503, 504)
    private val identity = MovieBoxCrypto.identity()

    // Seven mirrors at the default 30s each could stall a search for minutes.
    // Each attempt gets a short deadline and the whole rotation has a budget.
    private val hostTimeoutMs = 12_000L
    private val hostBudgetMs = 32_000L

    @Volatile private var token: String? = null
    @Volatile private var tokenExpiry: Long = 0
    @Volatile private var hostIndex = 0
    @Volatile private var serverTimeOffset: Long = 0  // server ms − local ms
    private val tokenLock = Mutex()

    val userAgent: String get() = identity.userAgent

    private fun parseJwtExp(jwt: String): Long {
        return runCatching {
            val payload = jwt.split('.').getOrNull(1) ?: return 0
            val padded = payload.padEnd((payload.length + 3) / 4 * 4, '=')
            val bytes = Base64.decode(padded, Base64.URL_SAFE or Base64.NO_WRAP)
            val obj = Net.json.parseToJsonElement(String(bytes)) as JsonObject
            obj.long("exp") ?: 0
        }.getOrDefault(0)
    }

    private suspend fun login(): String {
        val path = "/wefeed-mobile-bff/user-api/visitor-login"
        val body = "{}"
        val result = requestHosts("POST", path, body, null)
        val newToken = result.str("token") ?: error("MovieBox login failed")
        token = newToken
        tokenExpiry = parseJwtExp(newToken)
        return newToken
    }

    private suspend fun ensureToken(): String {
        // Read the volatile field once: another request may clear it between a
        // validity check and a `token!!`, which would crash instead of logging in.
        val cached = token
        if (cached != null && cached.isNotBlank() && fresh(cached)) {
            return cached
        }
        // Several pages (preview, details, a queued download) can ask for a
        // token at the same time; one login is enough for all of them.
        return tokenLock.withLock {
            val again = token
            if (again != null && again.isNotBlank() && fresh(again)) again else login()
        }
    }

    private fun fresh(jwt: String): Boolean =
        tokenExpiry == 0L || System.currentTimeMillis() / 1000 + 60 < tokenExpiry

    /** Local clock adjusted to match the server's view of time, in milliseconds. */
    private fun serverNow(): Long = System.currentTimeMillis() + serverTimeOffset

    /**
     * Parses the HTTP `Date` header and stores the offset between the server's
     * clock and the device's clock. The signature timestamp must match the
     * server's time or the API rejects it with code 407 "Signature invalid".
     */
    private fun syncServerTime(headers: Map<String, String>) {
        val dateStr = headers.entries
            .firstOrNull { it.key.equals("date", true) }
            ?.value
            ?: return
        runCatching {
            val serverMs = com.aliedu.app.moviyan.core.parseHttpDateMillis(dateStr) ?: return
            val localMs = System.currentTimeMillis()
            val newOffset = serverMs - localMs
            // Ignore tiny drift (< 2s) to avoid thrashing on every response.
            if (kotlin.math.abs(newOffset) > 2000) {
                serverTimeOffset = newOffset
                if (BuildConfig.DEBUG) Log.e("MoviyanNet", "MB clock skew corrected: ${newOffset / 1000}s")
            }
        }
    }

    private suspend fun request(method: String, path: String, body: String?): JsonElement {
        var auth = ensureToken()
        var result = runCatchingCancellable { requestHosts(method, path, body, auth) }
        if (result.isFailure || (result.getOrNull()?.let { it.str("error") } != null)) {
            // Only drop the token this call used: a parallel request may have
            // refreshed it while ours was in flight.
            if (token == auth) token = null
            auth = ensureToken()
            result = runCatchingCancellable { requestHosts(method, path, body, auth) }
        }
        return result.getOrElse { throw it }
    }

    private suspend fun requestHosts(
        method: String,
        path: String,
        body: String?,
        auth: String?,
    ): JsonElement {
        val start = hostIndex
        val deadline = System.currentTimeMillis() + hostBudgetMs
        var lastError: Throwable? = null
        var signatureRetried = false
        for (i in hosts.indices) {
            if (i > 0 && System.currentTimeMillis() >= deadline) break
            val idx = (start + i) % hosts.size
            val url = hosts[idx] + path
            val ts = serverNow()
            val headers = MovieBoxCrypto.headers(method, url, body, auth, identity, ts)
            try {
                val response = if (method == "POST") {
                    Net.postJson(url, body ?: "{}", headers, identity.userAgent, hostTimeoutMs)
                } else {
                    Net.get(url, headers, identity.userAgent, hostTimeoutMs)
                }
                if (BuildConfig.DEBUG) Log.e("MoviyanNet", "MB ${method} ${path.take(50)} -> ${response.code}")
                // Sync the server clock from every response so the next
                // request's signature uses the right timestamp.
                syncServerTime(response.headers)
                if (response.code in retryCodes || !response.isSuccessful) {
                    lastError = IllegalStateException("HTTP ${response.code}")
                    hostIndex = (idx + 1) % hosts.size
                    continue
                }
                val parsed = Net.json.parseToJsonElement(response.body)
                val data = parsed.obj("data")
                if (data != null) {
                    hostIndex = idx
                    return data
                }
                // Some failures arrive as HTTP 200 with a non-zero code, which
                // used to look like an empty catalogue instead of an error.
                val code = parsed.int("code")
                if (code != null && code != 0) {
                    // Code 407 means "Signature invalid" — the server's clock
                    // disagrees with ours. We already synced the time above;
                    // retry once on the same host with the corrected timestamp
                    // before rotating to the next one.
                    if (code == 407 && !signatureRetried && serverTimeOffset != 0L) {
                        signatureRetried = true
                        // Rebuild headers with the freshly-synced time and retry
                        // the same host without advancing the index.
                        val retryTs = serverNow()
                        val retryHeaders = MovieBoxCrypto.headers(method, url, body, auth, identity, retryTs)
                        val retryResponse = if (method == "POST") {
                            Net.postJson(url, body ?: "{}", retryHeaders, identity.userAgent, hostTimeoutMs)
                        } else {
                            Net.get(url, retryHeaders, identity.userAgent, hostTimeoutMs)
                        }
                        if (BuildConfig.DEBUG) Log.e("MoviyanNet", "MB retry ${method} ${path.take(50)} -> ${retryResponse.code}")
                        if (retryResponse.isSuccessful) {
                            val retryParsed = Net.json.parseToJsonElement(retryResponse.body)
                            val retryData = retryParsed.obj("data")
                            if (retryData != null) {
                                hostIndex = idx
                                return retryData
                            }
                            val retryCode = retryParsed.int("code")
                            if (retryCode == null || retryCode == 0) {
                                hostIndex = idx
                                return retryParsed
                            }
                        }
                    }
                    lastError = IllegalStateException(parsed.str("message") ?: "MovieBox error $code")
                    hostIndex = (idx + 1) % hosts.size
                    continue
                }
                hostIndex = idx
                return parsed
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                // Rotating to the next host after a cancellation would keep the
                // request alive after the caller abandoned it. A per-host
                // timeout, however, is exactly what the rotation is for.
                if (cancel !is kotlinx.coroutines.TimeoutCancellationException) throw cancel
                if (BuildConfig.DEBUG) Log.e("MoviyanNet", "MB host timeout: ${cancel.message}")
                lastError = cancel
                hostIndex = (idx + 1) % hosts.size
            } catch (t: Throwable) {
                if (BuildConfig.DEBUG) Log.e("MoviyanNet", "MB host fail: ${t.message}")
                lastError = t
                hostIndex = (idx + 1) % hosts.size
            }
        }
        throw lastError ?: IllegalStateException("MovieBox hosts exhausted")
    }

    suspend fun search(query: String, page: Int = 1): List<CatalogItem> {
        val body = buildJsonObject {
            put("keyword", query)
            put("page", page)
            put("perPage", 15)
            put("subjectType", 0)
        }.toString()
        val payload = request("POST", "/wefeed-mobile-bff/subject-api/search/v2", body)
        return parseSearch(payload)
    }

    suspend fun home(page: Int = 1): List<HomeRow> {
        val payload = request("GET", "/wefeed-mobile-bff/tab-operating?page=$page&tabId=2&version=", null)
        val groups = payload.array("items").ifEmpty { (payload as? JsonArray)?.toList() ?: emptyList() }
        val rows = mutableListOf<HomeRow>()
        val seen = mutableSetOf<String>()
        groups.forEachIndexed { index, group ->
            val subjects = mutableListOf<JsonElement>()
            val backdrops = mutableMapOf<String, String>()
            group.obj("banner")?.array("banners")?.forEach { b ->
                val subject = b.obj("subject")
                if (subject != null) {
                    val sid = subject.str("subjectId") ?: subject.str("id")
                    val art = b.obj("image")?.str("url")
                    if (sid != null && art != null) backdrops[sid] = art
                    subjects.add(subject)
                }
            }
            group.obj("customData")?.array("items")?.forEach { c ->
                c.obj("subject")?.let { subjects.add(it) }
            }
            group.array("subjects").forEach { subjects.add(it) }
            val items = subjects.mapNotNull { subject ->
                val sid = subject.str("subjectId") ?: subject.str("id")
                parseSubject(subject, backdrops[sid])
            }.filter { seen.add(it.id.key) }
            if (items.isNotEmpty()) {
                val rawTitle = group.str("title") ?: group.str("name")
                val title = if (group.str("type") == "BANNER" || rawTitle == null) {
                    "Featured"
                } else {
                    com.aliedu.app.moviyan.core.Text.clean(rawTitle)
                        .ifBlank { "More to Explore" }
                }
                rows.add(HomeRow(title, items))
            }
        }
        return rows
    }

    /**
     * The detail page's "For You" feed. The web BFF serves it without a token,
     * so it can be called directly and paginated 12 titles at a time.
     */
    suspend fun recommendations(id: String, page: Int = 1, perPage: Int = 12): List<CatalogItem> {
        val url = "$RECOMMEND_BASE/subject/detail-rec" +
            "?subjectId=$id&page=$page&perPage=$perPage"
        val payload = Net.json.parseToJsonElement(Net.getText(url))
        return payload.obj("data")?.array("items").orEmpty().mapNotNull { parseSubject(it) }
    }

    suspend fun details(id: String): MediaDetails {
        val payload = request("GET", "/wefeed-mobile-bff/subject-api/get?subjectId=$id", null)
        val subject = payload.obj("subject") ?: payload
        val stype = subject.int("subjectType") ?: subject.int("stype") ?: 1
        val seasons = mutableListOf<Season>()
        if (stype == 2) {
            runCatchingCancellable {
                val info = request("GET", "/wefeed-mobile-bff/subject-api/season-info?subjectId=$id", null)
                val list = info.array("seasons").ifEmpty { info.array("items") }
                list.forEach { s ->
                    val se = s.int("se") ?: s.int("season") ?: 1
                    val listed = s.str("allEp")
                        ?.split(',')
                        ?.mapNotNull { it.trim().toIntOrNull() }
                        ?.filter { it > 0 }
                        .orEmpty()
                    val eps = s.array("episodeNumbers").mapNotNull {
                        (it as? JsonPrimitive)?.content?.toIntOrNull()
                    }
                    val maxEp = s.int("maxEp") ?: 0
                    val numbers = when {
                        listed.isNotEmpty() -> listed
                        eps.isNotEmpty() -> eps
                        else -> (1..maxEp).toList()
                    }.distinct().sorted()
                    if (numbers.isNotEmpty()) seasons.add(Season(se, numbers.map { Episode(se, it) }))
                }
            }
        }
        return parseDetails(subject, seasons)
    }

    private data class SubjectAttempt(
        val releases: List<Release>,
        val details: JsonElement?,
        val error: Throwable?,
    )

    suspend fun releases(id: String, season: Int, episode: Int): List<Release> {
        val primary = releasesForSubject(id, season, episode)
        if (primary.releases.isNotEmpty()) return primary.releases

        val tried = mutableSetOf(id)
        var lastError = primary.error
        var anyResponded = primary.error == null
        val details = primary.details

        // A dubbed title is a separate subject id on MovieBox. The original
        // entry can answer with hasResource=false while a dub subject carries
        // the playable streams (for example "Interstellar" vs
        // "Interstellar [Hindi]").
        val dubIds = details?.let { payload ->
            val subject = payload.obj("subject") ?: payload
            subject.array("dubs").mapNotNull { dub ->
                val sid = dub.str("subjectId") ?: dub.str("id") ?: return@mapNotNull null
                // type 1 entries are subtitle tracks, not audio subjects.
                if (dub.int("type") == 1) return@mapNotNull null
                sid
            }
        }.orEmpty()

        for (altId in dubIds) {
            if (altId == id || !tried.add(altId)) continue
            val attempt = releasesForSubject(altId, season, episode)
            if (attempt.error == null) anyResponded = true
            attempt.error?.let { lastError = it }
            if (attempt.releases.isNotEmpty()) return attempt.releases
        }

        // Some bare catalogue entries have no dubs and no resources while a
        // language-tagged twin of the same title works. Search only when the
        // primary subject produced nothing, so normal lookups stay cheap.
        val title = details?.let { payload ->
            val subject = payload.obj("subject") ?: payload
            subject.str("title")
        }
        if (!title.isNullOrBlank()) {
            val want = com.aliedu.app.moviyan.core.Text.baseTitle(title)
            val wantType = details?.let { payload ->
                val subject = payload.obj("subject") ?: payload
                if ((subject.int("subjectType") ?: subject.int("stype")) == 2) MediaType.SERIES else MediaType.MOVIE
            }
            val hits = runCatchingCancellable { search(title, 1) }.getOrDefault(emptyList())
            val candidates = hits.filter { hit ->
                hit.id.value !in tried &&
                    (wantType == null || hit.type == wantType) &&
                    (want.isBlank() || com.aliedu.app.moviyan.core.Text.baseTitle(hit.title) == want)
            }.distinctBy { it.id.value }.take(5)

            for (candidate in candidates) {
                tried += candidate.id.value
                val attempt = releasesForSubject(candidate.id.value, season, episode)
                if (attempt.error == null) anyResponded = true
                attempt.error?.let { lastError = it }
                if (attempt.releases.isNotEmpty()) return attempt.releases
            }
        }

        // Surface a real network/API failure instead of pretending the title
        // simply has no sources when every request failed.
        if (!anyResponded && lastError != null) throw lastError
        return emptyList()
    }

    private suspend fun releasesForSubject(id: String, season: Int, episode: Int): SubjectAttempt {
        val out = mutableListOf<Release>()
        var runtime = 0L
        var language: String? = null
        var details: JsonElement? = null

        var sourceRequests = 0
        var failedSourceRequests = 0
        var lastError: Throwable? = null

        val detailsResult = runCatchingCancellable {
            request("GET", "/wefeed-mobile-bff/subject-api/get?subjectId=$id", null)
        }
        detailsResult.onSuccess { payload ->
            details = payload
            runtime = runtimeOf(payload)
            language = subjectLanguage(payload, id)
            out += parseDetectorReleases(payload, season, episode, language)
        }.onFailure { lastError = it }

        val playInfoPath = if (season == 0 && episode == 0) {
            "/wefeed-mobile-bff/subject-api/play-info/v2?subjectId=$id"
        } else {
            "/wefeed-mobile-bff/subject-api/play-info/v2?subjectId=$id&se=$season&ep=$episode"
        }
        sourceRequests++
        runCatchingCancellable {
            val playInfo = request("GET", playInfoPath, null)
            out += parsePlayInfo(playInfo, season, episode, runtime, language)
        }.onFailure {
            failedSourceRequests++
            lastError = it
        }

        // A title can answer one endpoint with empty links while the other one
        // still carries the direct mp4, so try both before giving up on a
        // downloadable source.
        val resourcePaths = if (season == 0 && episode == 0) {
            listOf(
                "/wefeed-mobile-bff/subject-api/resource?subjectId=$id&page=1&perPage=20",
                "/wefeed-mobile-bff/subject-api/resource/v2?subjectId=$id&page=1&perPage=20" +
                    "&all=0&startPosition=1&endPosition=1&pagerMode=2&resolution=0&se=0&epFrom=0&epTo=0&isVip=true",
            )
        } else {
            listOf(
                "/wefeed-mobile-bff/subject-api/resource/v2?subjectId=$id&page=1&perPage=20" +
                    "&all=0&startPosition=1&endPosition=1&pagerMode=2&resolution=0" +
                    "&se=$season&epFrom=$episode&epTo=$episode&isVip=true",
                "/wefeed-mobile-bff/subject-api/resource?subjectId=$id&page=1&perPage=20",
            )
        }
        for (resourcePath in resourcePaths) {
            var added = 0
            sourceRequests++
            runCatchingCancellable {
                val res = request("GET", resourcePath, null)
                res.array("list").forEach { item ->
                    val rel = parseResourceItem(item, language)
                    if ((season != 0 || episode != 0) && (rel.season != season || rel.episode != episode)) return@forEach
                    if (rel.mirrors.isEmpty()) return@forEach
                    out += rel
                    added++
                }
            }.onFailure {
                failedSourceRequests++
                lastError = it
            }
            if (added > 0) break
        }

        val unique = dedupeReleases(out)
        val error = if (unique.isEmpty() && sourceRequests > 0 && failedSourceRequests == sourceRequests) {
            lastError
        } else null
        return SubjectAttempt(unique, details, error)
    }

    private fun dedupeReleases(releases: List<Release>): List<Release> {
        val seen = mutableSetOf<String>()
        return releases.filter { rel ->
            val url = rel.directUrl ?: return@filter true
            seen.add("${rel.season ?: 0}:${rel.episode ?: 0}:${url.substringBefore('?')}")
        }.sortedWith(compareByDescending<Release> { it.resolution }.thenByDescending { it.sizeBytes })
    }

    suspend fun subtitles(id: String, resourceId: String): List<Subtitle> {
        return runCatchingCancellable {
            val payload = request(
                "GET",
                "/wefeed-mobile-bff/subject-api/get-ext-captions?subjectId=$id&resourceId=$resourceId",
                null,
            )
            parseCaptions(payload)
        }.getOrDefault(emptyList())
    }

    private fun parseSearch(payload: JsonElement): List<CatalogItem> {
        var subjects = payload.obj("data")?.array("results")?.firstOrNull()?.array("subjects").orEmpty()
        if (subjects.isEmpty()) {
            subjects = payload.array("results").firstOrNull()?.array("subjects").orEmpty()
        }
        if (subjects.isEmpty()) {
            subjects = payload.obj("data")?.array("list").orEmpty().ifEmpty { payload.array("list") }
        }
        return subjects.mapNotNull { parseSubject(it) }
    }

    private fun parseSubject(s: JsonElement, backdrop: String? = null): CatalogItem? {
        val id = s.str("subjectId") ?: s.str("id") ?: return null
        val stype = s.int("subjectType") ?: s.int("stype") ?: 1
        val poster = s.obj("cover")?.str("url") ?: s.str("coverUrl") ?: s.str("poster") ?: s.str("pic")
        return CatalogItem(
            id = MediaId(ProviderKind.MOVIEBOX, id),
            title = s.str("title") ?: s.str("name") ?: "Unknown",
            type = if (stype == 2) MediaType.SERIES else MediaType.MOVIE,
            year = com.aliedu.app.moviyan.core.Text.year(s.str("releaseDate") ?: s.str("year")),
            poster = poster,
            backdrop = backdrop,
            seasonCount = s.int("season"),
            rating = (s.str("imdbRatingValue") ?: s.str("imdbRate") ?: s.str("rate"))
                ?.takeIf { it.toDoubleOrNull()?.let { r -> r > 0 } == true }
                ?: s.double("rating")?.takeIf { it > 0 }
                    ?.let { String.format(Locale.US, "%.1f", it) },
            genres = s.genreList(),
        )
    }

    private fun parseDetails(subject: JsonElement, seasons: List<Season>): MediaDetails {
        val id = subject.str("subjectId") ?: subject.str("id") ?: error("Missing id")
        val stype = subject.int("subjectType") ?: subject.int("stype") ?: 1
        val dubs = subject.array("dubs").mapNotNull { d ->
            val sid = d.str("subjectId") ?: d.str("id") ?: return@mapNotNull null
            val lang = d.str("lanName") ?: d.str("language") ?: d.str("lang") ?: "Unknown"
            AudioTrack(sid, lang, d.str("title") ?: d.str("name") ?: lang)
        }
        return MediaDetails(
            id = MediaId(ProviderKind.MOVIEBOX, id),
            title = subject.str("title") ?: "Unknown",
            type = if (stype == 2) MediaType.SERIES else MediaType.MOVIE,
            year = com.aliedu.app.moviyan.core.Text.year(subject.str("releaseDate") ?: subject.str("year")),
            description = subject.str("description") ?: subject.str("intro"),
            tagline = subject.str("tagline"),
            rating = subject.str("imdbRatingValue")?.takeIf { it.toDoubleOrNull()?.let { r -> r > 0 } == true }
                ?: subject.double("rating")?.takeIf { it > 0 }
                    ?.let { String.format(Locale.US, "%.1f", it) },
            director = subject.str("director"),
            stars = subject.str("stars"),
            prints = subject.str("prints"),
            audios = subject.str("audios"),
            poster = subject.obj("cover")?.str("url") ?: subject.str("coverUrl"),
            duration = subject.long("duration")?.takeIf { it > 0 }?.let { "${it / 60}m" }
                ?: subject.str("duration")?.takeIf { it.isNotBlank() && it != "0" && it != "0m" },
            genres = subject.genreList(),
            seasons = seasons,
            dubs = dubs,
            trailerUrl = subject.obj("trailer")
                ?.obj("VideoAddress")
                ?.str("url")
                ?.takeIf { it.startsWith("http") },
        )
    }

    private fun parseResourceItem(item: JsonElement, defaultLanguage: String? = null): Release {
        val resourceId = item.str("resourceId") ?: item.str("id")
        val usable = listOfNotNull(
            item.str("resourceLink"),
            item.str("url"),
            item.str("downloadUrl"),
        ).firstNotNullOfOrNull { MediaUrls.directMedia(it) }
        val mirrors = if (usable != null) {
            listOf(
                SourceMirror(
                    label = item.str("uploadBy") ?: item.str("source") ?: "Direct",
                    url = usable,
                    headers = listOf(Header("User-Agent", userAgent)),
                    direct = true,
                )
            )
        } else emptyList()
        val quality = item.str("resolution")?.trim()?.takeIf { it.isNotEmpty() && it != "0" }
            ?: item.str("title")?.let { com.aliedu.app.moviyan.core.Text.resolutionFromLink(it) }
            ?: item.str("sourceUrl")?.let { com.aliedu.app.moviyan.core.Text.resolutionFromLink(it) }
        return Release(
            provider = ProviderKind.MOVIEBOX,
            filename = item.str("fileName") ?: item.str("title") ?: "Unknown Release",
            // The API mixes "1080" with "4K"; appending "p" blindly turned the
            // latter into "4Kp", which then ranked below a 1080p file.
            quality = quality?.let { clean ->
                when {
                    clean.endsWith("p", true) || !clean.all(Char::isDigit) -> clean
                    else -> "${clean}p"
                }
            },
            codec = item.str("codecName") ?: item.str("codec"),
            language = item.str("language") ?: item.str("lanName") ?: defaultLanguage,
            sizeBytes = item.long("size") ?: item.long("firstSize")
                ?: com.aliedu.app.moviyan.core.Text.parseSize(item.str("size")),
            season = item.int("se"),
            episode = item.int("ep"),
            mirrors = mirrors,
            resourceId = resourceId,
        )
    }

    private fun parseDetectorReleases(
        details: JsonElement,
        season: Int,
        episode: Int,
        defaultLanguage: String? = null,
    ): List<Release> {
        val payloadSubject = details.obj("subject") ?: details
        val detectors = payloadSubject.array("resourceDetectors").ifEmpty { details.array("resourceDetectors") }
        val title = payloadSubject.str("title") ?: details.str("title") ?: "MovieBox"
        val items = mutableListOf<JsonElement>()
        detectors.forEach { d ->
            val list = d.array("resolutionList")
            if (list.isNotEmpty()) {
                list.forEach { res ->
                    val link = detectorLink(res, d) ?: return@forEach
                    val map = mutableMapOf<String, JsonElement>()
                    map["title"] = JsonPrimitive(res.str("title") ?: d.str("title") ?: "$title ${res.int("resolution") ?: ""}p")
                    map["resourceLink"] = JsonPrimitive(link)
                    map["se"] = JsonPrimitive(res.int("se") ?: d.int("se") ?: 0)
                    map["ep"] = JsonPrimitive(res.int("ep") ?: d.int("ep") ?: 0)
                    copyDetectorFields(res, d, map)
                    com.aliedu.app.moviyan.core.Text.resolutionFromLink(link)
                        ?.takeIf { res.str("resolution").isNullOrBlank() }
                        ?.let { map["resolution"] = JsonPrimitive(it) }
                    res.str("resolution")?.takeIf { it != "0" }?.let { map["resolution"] = JsonPrimitive(it) }
                    items += JsonObject(map)
                }
                return@forEach
            }
            val link = detectorLink(d, null) ?: return@forEach
            val map = mutableMapOf<String, JsonElement>()
            map["title"] = JsonPrimitive(d.str("title") ?: title)
            map["resourceLink"] = JsonPrimitive(link)
            map["se"] = JsonPrimitive(d.int("se") ?: 0)
            map["ep"] = JsonPrimitive(d.int("ep") ?: 0)
            copyDetectorFields(d, null, map)
            com.aliedu.app.moviyan.core.Text.resolutionFromLink(d.str("resourceLink").orEmpty())
                ?.takeIf { d.str("resolution").isNullOrBlank() }
                ?.let { map["resolution"] = JsonPrimitive(it) }
            d.str("resolution")?.takeIf { it != "0" }?.let { map["resolution"] = JsonPrimitive(it) }
            items += JsonObject(map)
        }
        return items.map { parseResourceItem(it, defaultLanguage) }
            .filter { (it.season ?: 0) == season && (it.episode ?: 0) == episode }
            .filter { it.directUrl != null }
            .map { it.copy(mirrors = it.mirrors.map { m -> m.copy(direct = true, headers = listOf(Header("User-Agent", userAgent))) }) }
    }

    private fun copyDetectorFields(item: JsonElement, parent: JsonElement?, map: MutableMap<String, JsonElement>) {
        listOf(
            "firstSize" to "size",
            "size" to "size",
            "codecName" to "codecName",
            "codec" to "codec",
            "resourceId" to "resourceId",
            "uploadBy" to "uploadBy",
            "language" to "language",
            "lanName" to "lanName",
        ).forEach { (from, to) ->
            val value = (item as? JsonObject)?.get(from) ?: (parent as? JsonObject)?.get(from)
            if (value != null) map[to] = value
        }
    }

    /**
     * Resolution entries often leave `resourceLink` empty while still filling
     * `sourceUrl`/`downloadUrl`. Prefer the real resource, then fall back to a
     * direct-looking source URL and ignore malformed `https:///...` values.
     */
    private fun detectorLink(item: JsonElement, parent: JsonElement?): String? {
        val directCandidates = buildList {
            item.str("resourceLink")?.let { add(it) }
            item.str("downloadUrl")?.let { add(it) }
            if (parent != null) {
                parent.str("downloadUrl")?.let { add(it) }
                parent.str("resourceLink")?.let { add(it) }
            }
        }
        directCandidates.firstNotNullOfOrNull { MediaUrls.directMedia(it) }?.let { return it }
        val sourceCandidates = buildList {
            item.str("sourceUrl")?.let { add(it) }
            if (parent != null) parent.str("sourceUrl")?.let { add(it) }
        }
        return sourceCandidates.firstNotNullOfOrNull { MediaUrls.looksLikeMediaFile(it) }
    }

    private fun parsePlayInfo(
        payload: JsonElement,
        season: Int,
        episode: Int,
        runtimeSeconds: Long,
        defaultLanguage: String? = null,
    ): List<Release> {
        val data = payload.obj("data") ?: payload
        val title = data.str("title") ?: payload.str("title") ?: "MovieBox Stream"
        val out = mutableListOf<Release>()
        data.array("streams").forEach { stream ->
            val streamUrl = stream.str("url").orEmpty()
            val duration = stream.long("duration") ?: 0L
            // Newer titles answer with a 15-minute /preview/ manifest. Playing
            // or downloading that gives a clip instead of the film, so drop it
            // and let the full resource from the resource list take its place.
            if (MediaUrls.isPreviewClip(streamUrl, duration, runtimeSeconds)) return@forEach
            val signCookie = stream.str("signCookie").orEmpty()
            val manifest = resolveDash(signCookie)
                ?: streamUrl.takeIf { MediaUrls.directMedia(it) != null }
                ?: return@forEach
            val listed = (stream.str("resolutions") ?: payload.str("displayResolutions") ?: "1080,720,480")
                .split(',').mapNotNull { it.trim().toIntOrNull() }.sortedDescending().distinct()
            // Every resolution in the list shares one manifest, so the stream
            // is a single source, not one release per resolution. The label is
            // read from the URL because the list is only a display hint: a
            // "low/480p" manifest has just 480p even when it claims 1080,720,480.
            val res = streamResolution(manifest, listed)
            val codec = stream.str("codecName") ?: stream.str("codec") ?: stream.str("format") ?: "MP4"
            val size = stream.long("size")
            val headers = buildList {
                add(Header("Referer", "https://sportslive.wine"))
                add(Header("User-Agent", userAgent))
                if (signCookie.isNotBlank()) add(Header("Cookie", signCookie.trimEnd(';').split(';').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("; ")))
            }
            out.add(
                Release(
                    provider = ProviderKind.MOVIEBOX,
                    filename = if (season > 0 && episode > 0) {
                        String.format(Locale.US, "%s S%02dE%02d %dp %s", title, season, episode, res, codec)
                    } else {
                        "$title ${res}p $codec"
                    },
                    quality = "${res}p",
                    codec = codec,
                    // Carrying the language lets the details panel list the
                    // audio even when the title has no dub subjects.
                    language = stream.str("language") ?: stream.str("lanName")
                        ?: payload.str("language") ?: defaultLanguage,
                    sizeBytes = size,
                    season = season.takeIf { it > 0 },
                    episode = episode.takeIf { it > 0 },
                    mirrors = listOf(SourceMirror("${res}p $codec", manifest, headers, direct = true)),
                    resourceId = stream.str("id"),
                )
            )
        }
        return out
    }

    /** Audio language of the subject that is open, taken from its dub entry. */
    private fun subjectLanguage(details: JsonElement, id: String): String? {
        val subject = details.obj("subject") ?: details
        subject.array("dubs")
            .firstOrNull { it.str("subjectId") == id || it.str("id") == id }
            ?.let { it.str("lanName") ?: it.str("language") }
            ?.replace(Regex("\\s+dub$", RegexOption.IGNORE_CASE), "")
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("original audio", true) }
            ?.let { return it }
        return subject.str("language")?.substringBefore(',')?.trim()?.takeIf { it.isNotBlank() }
    }

    /** Runtime of the subject in seconds, from the detail payload. */
    private fun runtimeOf(details: JsonElement): Long {
        val subject = details.obj("subject") ?: details
        subject.long("durationSeconds")?.takeIf { it > 0 }?.let { return it }
        return MediaUrls.runtimeSeconds(subject.str("duration"))
    }

    private fun streamResolution(manifest: String, listed: List<Int>): Int {
        val path = manifest.substringBefore('?')
        LOW_RESOLUTION.find(path)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        DASH_RESOLUTION.find(path)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        return listed.firstOrNull() ?: 1080
    }

    private fun parseCaptions(payload: JsonElement): List<Subtitle> {
        val caps = payload.array("extCaptions").ifEmpty { payload.obj("data")?.array("extCaptions").orEmpty() }
        val seen = mutableSetOf<String>()
        return caps.mapNotNull { cap ->
            val url = cap.str("url") ?: return@mapNotNull null
            if (url.isBlank() || url.contains("aa348f2541d13ffe")) return@mapNotNull null
            val size = cap.long("size") ?: cap.str("size")?.toLongOrNull() ?: 0
            if (size in 1..50) return@mapNotNull null
            val name = cap.str("lanName") ?: cap.str("lan") ?: "Unknown"
            if (name.equals("in", true) && size <= 100) return@mapNotNull null
            if (!seen.add(url)) return@mapNotNull null
            Subtitle(name, url, name)
        }
    }

    private fun resolveDash(signCookie: String): String? {
        if (signCookie.isBlank()) return null
        signCookie.split(';').forEach { part ->
            val trimmed = part.trim()
            val idx = trimmed.indexOf("urlprefix=")
            if (idx >= 0) {
                val token = trimmed.substring(idx + 10).split(':').first().trim()
                val normalized = token.replace('-', '+').replace('_', '/')
                decodeB64(normalized)?.let { bytes ->
                    val url = String(bytes, Charsets.UTF_8)
                    dashMpd(url)?.let { return it }
                }
            }
            if (trimmed.startsWith("CloudFront-Policy=")) {
                val raw = trimmed.removePrefix("CloudFront-Policy=")
                val normalized = raw.replace('-', '+').replace('_', '=').replace('~', '/')
                decodeB64(normalized)?.let { bytes ->
                    runCatching {
                        val json = Net.json.parseToJsonElement(String(bytes)) as JsonObject
                        val resource = (json["Statement"] as? JsonArray)?.firstOrNull()
                            ?.obj("Resource")?.let { (it as? JsonPrimitive)?.content }
                        resource?.let { dashMpd(it) }
                    }.getOrNull()?.let { return it }
                }
            }
        }
        return null
    }

    private fun decodeB64(input: String): ByteArray? = runCatching {
        Base64.decode(input.padEnd((input.length + 3) / 4 * 4, '='), Base64.DEFAULT)
    }.getOrNull()

    private fun dashMpd(raw: String): String? {
        val base = raw.trimEnd('*').trimEnd('/')
        return if (base.startsWith("http") && base.contains("/dash/")) "$base/index.mpd" else null
    }

    private companion object {
        /** Public web BFF used by the detail page; no client signature needed. */
        const val RECOMMEND_BASE = "https://h5-api.aoneroom.com/wefeed-h5api-bff"

        val LOW_RESOLUTION = Regex("/low/(\\d{3,4})p/", RegexOption.IGNORE_CASE)
        val DASH_RESOLUTION = Regex("/dash/.*?_(\\d{3,4})_", RegexOption.IGNORE_CASE)
    }

}
