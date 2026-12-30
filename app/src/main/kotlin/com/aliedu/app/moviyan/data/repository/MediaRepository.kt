package com.aliedu.app.moviyan.data.repository

import com.aliedu.app.moviyan.BuildConfig
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.HomeRow
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.PlaybackSource
import com.aliedu.app.moviyan.data.model.ProviderFailure
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.ReleaseBundle
import com.aliedu.app.moviyan.data.model.SearchBundle
import com.aliedu.app.moviyan.data.model.Subtitle
import com.aliedu.app.moviyan.data.prefs.Store
import com.aliedu.app.moviyan.data.provider.CinemetaProvider
import com.aliedu.app.moviyan.data.provider.CircleFtpProvider
import com.aliedu.app.moviyan.data.provider.DhakaFlixProvider
import com.aliedu.app.moviyan.data.provider.DramachiProvider
import com.aliedu.app.moviyan.data.provider.FilmyFlowProvider
import com.aliedu.app.moviyan.data.provider.FourKHdHubProvider
import com.aliedu.app.moviyan.data.provider.MovieBoxProvider
import com.aliedu.app.moviyan.data.provider.Provider
import com.aliedu.app.moviyan.core.runCatchingCancellable
import com.aliedu.app.moviyan.data.provider.StremioProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Anything that is not a letter or a digit, compiled once instead of per title. */
private val NON_ALNUM = Regex("[^a-z0-9]")

class MediaRepository(private val store: Store) {
    private val all: List<Provider> = listOf(
        FilmyFlowProvider(),
        MovieBoxProvider(),
        FourKHdHubProvider(),
        DramachiProvider(),
        CinemetaProvider(),
        CircleFtpProvider(),
        DhakaFlixProvider(),
        StremioProvider(),
    )

    fun provider(kind: ProviderKind): Provider =
        all.firstOrNull { it.kind == kind }
            ?: error("No provider for ${kind.label}")

    fun providers(): List<Provider> = all

    suspend fun search(query: String, kinds: Set<ProviderKind>): SearchBundle = coroutineScope {
        val targets = all.filter { it.kind in kinds }
        val results = targets.map { provider ->
            async {
                runCatchingCancellable { provider.search(query, 1) }
                    .fold(
                        onSuccess = { provider.kind to it },
                        onFailure = { provider.kind to it },
                    )
            }
        }.awaitAll()

        // A provider can swallow cancellation internally; never publish a
        // cancelled search over the results of the query that replaced it.
        currentCoroutineContext().ensureActive()

        val items = mutableListOf<CatalogItem>()
        val failures = mutableListOf<ProviderFailure>()
        results.forEach { (kind, value) ->
            when (value) {
                is List<*> -> @Suppress("UNCHECKED_CAST") items += value as List<CatalogItem>
                else -> failures += ProviderFailure(kind, (value as Throwable).friendly())
            }
        }
        SearchBundle(dedupe(items), failures)
    }

    /**
     * Cinemeta and the default Cinemeta addon answer with the same catalogue,
     * and several sources carry the same film, so the same title would appear
     * two or three times. Keep the first copy, which comes from the provider
     * highest in [all].
     */
    private fun dedupe(items: List<CatalogItem>): List<CatalogItem> {
        val kept = mutableListOf<CatalogItem>()
        // Normalised titles of [kept], in the same order. Recomputing them for
        // every comparison meant an O(n²) pile of regex work on big result sets.
        val keys = mutableListOf<String>()
        items.forEach { item ->
            val title = normalise(item.title)
            val duplicate = title.isNotBlank() && kept.indices.any { i ->
                val existing = kept[i]
                existing.type == item.type &&
                    keys[i] == title &&
                    (existing.year == null || item.year == null || existing.year == item.year)
            }
            if (!duplicate) {
                kept += item
                keys += title
            }
        }
        return kept.sortedByDescending { it.year?.toIntOrNull() ?: 0 }
            // Title-based dedup can still leave two items with the same id.key
            // (same provider, same ID, slightly different title). The lazy grid
            // keys by id.key and crashes on duplicates during scrolling.
            .distinctBy { it.id.key }
    }

    /** Home shelves from every enabled provider that can build one. */
    suspend fun home(kinds: Set<ProviderKind>, page: Int = 1): List<HomeRow> = coroutineScope {
        val targets = all.filter { it.kind in kinds }
        val shelves = targets.map { provider ->
            async { runCatchingCancellable { provider.home(page) }.getOrDefault(emptyList()) }
        }.awaitAll()

        currentCoroutineContext().ensureActive()

        val seen = mutableSetOf<String>()
        // Two sources that share a catalogue (FilmyFlow mirrors MovieBox) would
        // otherwise repeat every shelf and poster; keep the first copy.
        val seenTitles = mutableListOf<Pair<String, CatalogItem>>()
        val rows = mutableListOf<HomeRow>()
        shelves.forEach { list ->
            list.forEach { row ->
                val items = row.items.filter { item ->
                    if (!seen.add(item.id.key)) return@filter false
                    val title = normalise(item.title)
                    val duplicate = title.isNotBlank() && seenTitles.any { (existingTitle, existing) ->
                        existingTitle == title &&
                            existing.type == item.type &&
                            (existing.year == null || item.year == null || existing.year == item.year)
                    }
                    if (!duplicate) seenTitles += title to item
                    !duplicate
                }
                if (items.isNotEmpty()) rows += HomeRow(row.title, items)
            }
        }
        rows
    }

    suspend fun details(id: com.aliedu.app.moviyan.data.model.MediaId): MediaDetails =
        provider(id.provider).details(id.value)

    /**
     * "For You" titles for an opened detail page. The current title is removed
     * so the recommendation row never offers the film the viewer is on.
     *
     * Sources that only know their own catalogue get the genre rows from the
     * metadata catalogue instead, so every provider in the app has a row
     * rather than only the one that ships a recommendation endpoint.
     */
    suspend fun recommendations(details: MediaDetails, page: Int = 1): List<CatalogItem> {
        val provider = provider(details.id.provider)
        val native = runCatchingCancellable { provider.recommendations(details.id.value, page) }
            .getOrDefault(emptyList())
        val items = if (native.isNotEmpty()) native else genreRecommendations(details)
        return items
            .filter { it.id.key != details.id.key }
            .distinctBy { it.id.key }
            .take(RECOMMENDATION_LIMIT)
    }

    private suspend fun genreRecommendations(details: MediaDetails): List<CatalogItem> {
        if (details.genres.isEmpty()) return emptyList()
        val meta = all.firstOrNull { it.kind == ProviderKind.CINEMETA } ?: return emptyList()
        return runCatchingCancellable { meta.genreRecommendations(details.genres, details.type) }
            .getOrDefault(emptyList())
    }

    suspend fun releases(
        details: MediaDetails,
        season: Int,
        episode: Int,
        kinds: Set<ProviderKind>? = null,
    ): ReleaseBundle = coroutineScope {
        if (details.id.provider == ProviderKind.CINEMETA) {
            return@coroutineScope bridgedReleases(details, season, episode, kinds)
        }
        val provider = provider(details.id.provider)
        val s = if (details.isSeries) season else 0
        val e = if (details.isSeries) episode else 0
        val result = runCatchingCancellable { provider.releases(details.id.value, s, e) }
        currentCoroutineContext().ensureActive()
        val releases = result.getOrDefault(emptyList())
        val failures = result.exceptionOrNull()?.let {
            listOf(ProviderFailure(provider.kind, it.friendly()))
        } ?: emptyList()
        ReleaseBundle(releases, emptyList(), failures)
    }

    /**
     * Cinemeta knows the title but has no files, so search every enabled source
     * for the same name and collect whatever releases it can offer.
     */
    private suspend fun bridgedReleases(
        details: MediaDetails,
        season: Int,
        episode: Int,
        kinds: Set<ProviderKind>?,
    ): ReleaseBundle = coroutineScope {
        val allowed = kinds ?: all.map { it.kind }.toSet()
        // Every source the viewer switched on, including the BDIX mirrors:
        // leaving them out here made those switches half-effective, since a
        // Cinemeta title never reached them.
        val targets = all.filter { it.kind != ProviderKind.CINEMETA && it.kind in allowed }
        val s = if (details.isSeries) season else 0
        val e = if (details.isSeries) episode else 0

        val outcomes = targets.map { provider ->
            async {
                provider to runCatchingCancellable {
                    var hits = provider.search(details.title, 1)
                    var match = bestMatch(hits, details)
                    // Some catalogues miss punctuation/year-tagged searches;
                    // retry once with the bare title before giving up.
                    val plain = com.aliedu.app.moviyan.core.Text.searchTitle(details.title)
                    if (match == null && plain.isNotBlank() && plain != details.title) {
                        hits = provider.search(plain, 1)
                        match = bestMatch(hits, details)
                    }
                    val chosen = match ?: return@runCatchingCancellable emptyList()
                    provider.releases(chosen.id.value, s, e)
                }
            }
        }.awaitAll()

        currentCoroutineContext().ensureActive()

        val found = mutableListOf<Release>()
        val failures = mutableListOf<ProviderFailure>()
        outcomes.forEach { (provider, result) ->
            result.onSuccess { found += it }
                .onFailure { failures += ProviderFailure(provider.kind, it.friendly()) }
        }

        val releases = found
            .distinctBy { it.key }
            .sortedWith(compareByDescending<Release> { it.resolution }.thenByDescending { it.sizeBytes })

        ReleaseBundle(
            releases = releases,
            subtitles = emptyList(),
            failures = if (releases.isEmpty()) {
                failures.ifEmpty {
                    listOf(ProviderFailure(ProviderKind.CINEMETA, "No enabled source has this title"))
                }
            } else emptyList(),
        )
    }

    private fun bestMatch(hits: List<CatalogItem>, details: MediaDetails): CatalogItem? {
        if (hits.isEmpty()) return null
        val want = normalise(details.title)
        if (want.isBlank()) return null
        val year = details.year
        // A film and a series can share a name, so a hit of the same kind wins.
        // Sources that label everything as a film still fall back to the full
        // list rather than losing the match.
        val typed = hits.filter { it.type == details.type }.ifEmpty { hits }
        return typed.firstOrNull {
            normalise(it.title) == want && (year == null || it.year == null || it.year == year)
        } ?: typed.firstOrNull { normalise(it.title) == want }
        ?: typed.firstOrNull {
            val candidate = normalise(it.title)
            candidate.isNotBlank() && (candidate.contains(want) || want.contains(candidate))
        }
    }

    private fun normalise(value: String): String =
        value.lowercase().replace(NON_ALNUM, "")

    suspend fun resolve(release: Release, details: MediaDetails): PlaybackSource? =
        resolveWith(release, details, forDownload = false)

    suspend fun resolveForDownload(release: Release, details: MediaDetails): PlaybackSource? =
        resolveWith(release, details, forDownload = true)

    private suspend fun resolveWith(
        release: Release,
        details: MediaDetails,
        forDownload: Boolean,
    ): PlaybackSource? {
        val provider = provider(release.provider)
        val source = if (forDownload) provider.resolveForDownload(release) else provider.resolve(release)
        if (source == null) return null
        val subtitles = mutableListOf<Subtitle>()
        // Subtitles are keyed by the source provider's own id; skip them when the
        // title came from Cinemeta and the ids do not line up.
        if (details.id.provider == release.provider) {
            runCatchingCancellable { provider.subtitles(details, release) }
                .getOrDefault(emptyList())
                .let { subtitles += it }
        }
        if (!release.subtitle.isNullOrBlank()) {
            subtitles += Subtitle("Addon subtitle", release.subtitle, null)
        }
        return source.copy(subtitles = subtitles.distinctBy { it.url })
    }

    suspend fun resolveAny(release: Release, details: MediaDetails): PlaybackSource? =
        resolve(release, details)

    private companion object {
        /** The "For You" grid is four rows of three; more would bury the page. */
        const val RECOMMENDATION_LIMIT = 18
    }
}

private fun Throwable.friendly(): String {
    if (BuildConfig.DEBUG) {
        android.util.Log.e("MoviyanNet", "provider failure: ${javaClass.simpleName}: $message")
    }
    val message = message ?: javaClass.simpleName
    return when {
        message.contains("Unable to resolve host", true) ||
            message.contains("Failed to connect", true) ||
            message.contains("timeout", true) ||
            message.contains("timed out", true) -> "Network unreachable"
        message.startsWith("HTTP 4") -> "Blocked by provider ($message)"
        else -> message.take(90)
    }
}
