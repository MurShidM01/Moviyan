package com.aliedu.app.moviyan.ui.state

import android.app.Application
import android.media.MediaCodecList
import android.os.Build
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aliedu.app.moviyan.BuildConfig
import com.aliedu.app.moviyan.MoviyanApplication
import com.aliedu.app.moviyan.core.AdultContent
import com.aliedu.app.moviyan.core.ErrorText
import com.aliedu.app.moviyan.core.PlaybackSelection
import com.aliedu.app.moviyan.core.UpdateInstaller
import com.aliedu.app.moviyan.core.Updates
import com.aliedu.app.moviyan.core.runCatchingCancellable
import com.aliedu.app.moviyan.data.prefs.HistoryEntry
import com.aliedu.app.moviyan.data.repository.MediaRepository
import com.aliedu.app.moviyan.data.prefs.Prefs
import com.aliedu.app.moviyan.data.prefs.ResumeEntry
import com.aliedu.app.moviyan.data.prefs.Store
import com.aliedu.app.moviyan.data.download.DownloadItem
import com.aliedu.app.moviyan.data.download.toDetails
import com.aliedu.app.moviyan.data.download.toPlaybackSource
import com.aliedu.app.moviyan.data.download.toRelease
import com.aliedu.app.moviyan.data.local.LocalVideo
import com.aliedu.app.moviyan.data.local.LocalVideos
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.HomeRow
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.MediaId
import com.aliedu.app.moviyan.data.model.MediaType
import com.aliedu.app.moviyan.data.model.PlaybackSource
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.ReleaseBundle
import com.aliedu.app.moviyan.data.model.SearchBundle
import com.aliedu.app.moviyan.data.model.isStreamOnly
import com.aliedu.app.moviyan.data.provider.AddonConfig
import com.aliedu.app.moviyan.data.provider.AddonRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

private const val FAMILY_BLOCKED = "Family mode is on — this title is hidden"

sealed interface Loadable<out T> {
    data object Idle : Loadable<Nothing>
    data object Loading : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
    data class Failed(val message: String) : Loadable<Nothing>
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MoviyanApplication).container
    val repo: MediaRepository = container.repo
    private val store: Store = container.store

    val prefs: StateFlow<Prefs> = combine(
        store.prefs,
        container.library.favorites,
        container.library.history,
    ) { p, favorites, history ->
        p.copy(favorites = favorites, history = history)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Prefs())

    val downloads: StateFlow<List<DownloadItem>> = container.downloads.items
    val downloadStorage: StateFlow<Long> = container.downloads.usedBytes

    /** Only changes when a download starts or stops, so the nav badge stays cheap. */
    val activeDownloadCount: StateFlow<Int> = container.downloads.items
        .map { list -> list.count { it.isActive } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    var home by mutableStateOf<Loadable<List<HomeRow>>>(Loadable.Idle)
        private set
    /** True while a pull-to-refresh runs over a home shelf that is already on screen. */
    var homeRefreshing by mutableStateOf(false)
        private set
    /** True while the next page of shelves is being appended at the bottom. */
    var homeLoadingMore by mutableStateOf(false)
        private set
    /** True once the providers have no further pages to offer. */
    var homeEndReached by mutableStateOf(false)
        private set
    /** True when the last extra page failed, so the footer can offer a retry. */
    var homeLoadMoreFailed by mutableStateOf(false)
        private set
    /**
     * Everything loaded after the curated first page, flattened for the single
     * "More movies" grid. Keeping it separate from [home] is what lets the
     * extra pages grow without repeating or numbering the shelf titles.
     */
    var homeMore by mutableStateOf<List<CatalogItem>>(emptyList())
        private set
    var updateState by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set
    var updateDownload by mutableStateOf<UpdateDownload>(UpdateDownload.Idle)
        private set
    private var updateJob: Job? = null
    private var lastUpdateCheck = 0L
    var searchQuery by mutableStateOf("")
        private set
    var recentSearches by mutableStateOf<List<String>>(emptyList())
        private set
    var search by mutableStateOf<Loadable<SearchBundle>>(Loadable.Idle)
        private set
    var details by mutableStateOf<Loadable<MediaDetails>>(Loadable.Idle)
        private set
    /** "For You" titles shown below the detail page. */
    var recommendations by mutableStateOf<Loadable<List<CatalogItem>>>(Loadable.Idle)
        private set

    /**
     * When Family mode blocks a title that already started loading (e.g. the
     * card-level filter missed an adult description), this holds the title so
     * the UI can show the family-mode dialog and pop back instead of leaving
     * the viewer on an error screen.
     */
    private val _familyBlockTitle = MutableStateFlow<String?>(null)
    val familyBlockTitle: StateFlow<String?> = _familyBlockTitle.asStateFlow()

    /** Clears a pending family-block dialog. */
    fun clearFamilyBlock() { _familyBlockTitle.value = null }
    var releases by mutableStateOf<Loadable<ReleaseBundle>>(Loadable.Idle)
        private set
    var selectedSeason by mutableIntStateOf(1)
        private set
    var selectedEpisode by mutableIntStateOf(1)
        private set
    var playback by mutableStateOf<Pair<MediaDetails, Release>?>(null)
        private set
    var playbackSource by mutableStateOf<PlaybackSource?>(null)
        private set
    /** Every release for the title being played, used by the in-player quality picker. */
    var playbackReleases by mutableStateOf<List<Release>>(emptyList())
        private set
    var localVideos by mutableStateOf<Loadable<List<LocalVideo>>>(Loadable.Idle)
        private set
    var localRefreshing by mutableStateOf(false)
        private set
    var resolvingRelease by mutableStateOf<Release?>(null)
        private set
    var resolveError by mutableStateOf<String?>(null)
        private set
    /** True when the last failed resolve can be retried with the same release. */
    var canRetryResolve by mutableStateOf(false)
        private set
    var downloadNotice by mutableStateOf<String?>(null)
        private set
    var downloadBusy by mutableStateOf(false)
        private set
    /** Where the selected episode stopped last time, so details can offer Resume. */
    var resumePoint by mutableStateOf<ResumeEntry?>(null)
        private set
    /**
     * A resolved stream for the inline player at the top of the details page.
     * Only used when the source ships no trailer, so the preview still plays
     * something on every provider instead of falling back to a poster.
     */
    var previewSource by mutableStateOf<PlaybackSource?>(null)
        private set
    /** Set when the viewer tapped Resume, so the player seeks without asking. */
    var startFromResume by mutableStateOf(false)
        private set
    var searchProviders by mutableStateOf(
        setOf(
            ProviderKind.MOVIEBOX,
            ProviderKind.FILMYFLOW,
            ProviderKind.FOURKHDHUB,
            ProviderKind.DRAMACHI,
            ProviderKind.CINEMETA,
            ProviderKind.ADDONS,
        )
    )
        private set

    private var searchJob: Job? = null
    private var homeJob: Job? = null
    private var homeLoadMoreJob: Job? = null
    private var detailsJob: Job? = null
    private var recommendationsJob: Job? = null
    private var releasesJob: Job? = null
    private var previewJob: Job? = null
    private var playJob: Job? = null
    private var resumeJob: Job? = null
    private var downloadBatchJob: Job? = null
    private var downloadBatchToken = 0
    private var noticeJob: Job? = null
    private var lastHomeAttempt = 0L
    private var homeRequest = 0
    /** Highest home page currently on screen; zero until the first load lands. */
    private var homePage = 0
    private var lastDetailsId: MediaId? = null
    private var autoPlayPending = false
    private var failedPlay: Triple<MediaDetails, Release, Boolean>? = null
    private val supportedVideoMimes: Set<String> by lazy {
        runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .asSequence()
                .filterNot { it.isEncoder }
                .flatMap { it.supportedTypes.asSequence() }
                .map { it.lowercase() }
                .toSet()
        }.getOrDefault(setOf(PlaybackSelection.VIDEO_H264))
    }

    init {
        viewModelScope.launch {
            prefs.collect { p ->
                AddonRegistry.addons = p.addons
            }
        }
        // Keep the search chips in step with the Sources switches in Settings.
        viewModelScope.launch {
            prefs.map { it.enabledProviders }
                .distinctUntilChanged()
                .collect { names ->
                    val kinds = names.mapNotNull { runCatching { ProviderKind.valueOf(it) }.getOrNull() }
                        .toSet()
                    // Mirror the switches exactly, including the empty set:
                    // otherwise turning every source off left the old chips
                    // selected and searches still queried them.
                    searchProviders = kinds
                }
        }
        viewModelScope.launch {
            prefs.map { it.recentSearches }
                .distinctUntilChanged()
                .collect { recentSearches = it }
        }
    }

    /** Providers the viewer has left switched on. */
    fun activeKinds(): Set<ProviderKind> =
        prefs.value.enabledProviders
            .mapNotNull { runCatching { ProviderKind.valueOf(it) }.getOrNull() }
            .toSet()

    fun loadHome(force: Boolean = false) {
        if (!force && home is Loadable.Ready) return
        if (!force && System.currentTimeMillis() - lastHomeAttempt < 30_000) return
        lastHomeAttempt = System.currentTimeMillis()
        // A provider switch replaces the shelves, so the previous fan-out has
        // to stop or its late result could overwrite the new one.
        homeJob?.cancel()
        // An extra page in flight belongs to the old list; drop it and let the
        // fresh first page decide where paging starts again.
        homeLoadMoreJob?.cancel()
        homeLoadingMore = false
        homeLoadMoreFailed = false
        homeEndReached = false
        val request = ++homeRequest
        homeJob = viewModelScope.launch {
            // A refresh keeps the shelves on screen; only a first load shows
            // the skeleton, so pull-to-refresh no longer blanks the page.
            val hadRows = (home as? Loadable.Ready)?.value?.isNotEmpty() == true
            if (hadRows) homeRefreshing = true else home = Loadable.Loading
            try {
                val kinds = activeKinds()
                if (kinds.isEmpty()) {
                    if (request == homeRequest) {
                        home = Loadable.Failed("No sources are switched on. Turn one on in Settings.")
                    }
                    return@launch
                }
                val rows = repo.home(kinds)
                currentCoroutineContext().ensureActive()
                if (request != homeRequest) return@launch
                homeMore = emptyList()
                home = if (rows.isEmpty()) {
                    homePage = 0
                    Loadable.Failed(ErrorText.EMPTY)
                } else {
                    homePage = 1
                    Loadable.Ready(filterFamilyRows(rows))
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (t: Throwable) {
                // A failed refresh must not wipe shelves that are already on
                // screen; only a cold load has nothing better to show.
                if (request == homeRequest && !hadRows) home = Loadable.Failed(ErrorText.of(t))
            } finally {
                // Only the newest request owns the indicator; an older one
                // finishing late must not hide the new one's spinner.
                if (request == homeRequest) homeRefreshing = false
            }
        }
    }

    /**
     * Appends the next page of titles when the viewer nears the bottom. The
     * curated first-page shelves stay untouched and the new titles collect in
     * one continuous grid, so nothing on screen shifts and no shelf header is
     * ever repeated.
     */
    fun loadMoreHome() {
        if (homeLoadingMore || homeEndReached || homeLoadMoreFailed) return
        // A first load or pull-to-refresh owns the list until it finishes.
        if (homeJob?.isActive == true) return
        val current = (home as? Loadable.Ready)?.value ?: return
        if (current.isEmpty()) return
        val kinds = activeKinds()
        if (kinds.isEmpty()) return
        val next = homePage + 1
        // A refresh that starts while this page is in flight bumps the counter
        // and its result wins; this page then throws its own items away.
        val request = homeRequest
        homeLoadingMore = true
        homeLoadMoreJob = viewModelScope.launch {
            try {
                val rows = repo.home(kinds, next)
                currentCoroutineContext().ensureActive()
                if (request != homeRequest) return@launch
                val seen = mutableSetOf<String>()
                (home as? Loadable.Ready)?.value.orEmpty().forEach { row ->
                    row.items.forEach { seen.add(it.id.key) }
                }
                homeMore.forEach { seen.add(it.id.key) }
                val fresh = filterFamily(rows.flatMap { it.items }.filter { seen.add(it.id.key) })
                if (fresh.isEmpty()) {
                    // Every provider answered with titles already on screen.
                    homeEndReached = true
                } else {
                    homePage = next
                    homeLoadMoreFailed = false
                    homeMore = homeMore + fresh
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (t: Throwable) {
                // Keep what is on screen; the footer offers a retry instead of
                // hammering a dead network on every scroll.
                if (request == homeRequest) homeLoadMoreFailed = true
            } finally {
                if (request == homeRequest) homeLoadingMore = false
            }
        }
    }

    /** Footer retry after the last extra page could not be fetched. */
    fun retryLoadMoreHome() {
        if (homeLoadingMore) return
        homeLoadMoreFailed = false
        loadMoreHome()
    }

    /** Applies the Preferred quality setting, falling back to the best available. */
    fun bestRelease(bundle: ReleaseBundle): Release? =
        PlaybackSelection.choose(
            releases = bundle.releases,
            preferredQuality = prefs.value.preferredQuality,
            supportedMimes = supportedVideoMimes,
        ) ?: bundle.releases.firstOrNull()

    /** Family mode refuses to open or play an adult title, wherever it was tapped. */
    private fun blocked(d: MediaDetails): Boolean =
        prefs.value.familyMode && AdultContent.isAdult(d)

    /**
     * Removes adult titles from a list when Family mode is on. Used by home
     * shelves, search results, and recommendations so adult content never
     * reaches the UI at all — not even as a blurred card.
     */
    private fun filterFamily(items: List<CatalogItem>): List<CatalogItem> {
        val filtered = if (prefs.value.familyMode) items.filterNot { AdultContent.isAdult(it) }
        else items
        // Guarantee unique keys for LazyGrid: two providers or a bridged
        // Cinemeta lookup can surface the same id.key twice, which crashes
        // the grid with "Key was already used" during scrolling.
        return filtered.distinctBy { it.id.key }
    }

    /** Same as [filterFamily] but for home rows: also drops shelves left empty. */
    private fun filterFamilyRows(rows: List<HomeRow>): List<HomeRow> =
        if (prefs.value.familyMode) {
            rows.mapNotNull { row ->
                val filtered = row.items.filterNot { AdultContent.isAdult(it) }
                if (filtered.isEmpty()) null else HomeRow(row.title, filtered)
            }
        } else rows

    fun setFamilyMode(enabled: Boolean) = viewModelScope.launch {
        store.setFamilyMode(enabled)
        if (!enabled) return@launch
        // Turning it on should take effect right away, not on the next visit.
        loadHome(force = true)
        if (searchQuery.trim().length >= 2) updateQuery(searchQuery, immediate = true)
        val d = (details as? Loadable.Ready)?.value
        if (d != null && AdultContent.isAdult(d)) details = Loadable.Failed(FAMILY_BLOCKED)
    }

    fun updateQuery(query: String, immediate: Boolean = false) {
        searchQuery = query
        searchJob?.cancel()
        if (query.trim().length < 2) {
            search = Loadable.Idle
            return
        }
        searchJob = viewModelScope.launch {
            if (!immediate) delay(420)
            search = Loadable.Loading
            val bundle = repo.search(query.trim(), searchProviders)
            currentCoroutineContext().ensureActive()
            val items = filterFamily(bundle.items)
            search = if (items.isEmpty()) {
                // When every provider fails we say why in plain words; a real
                // "no matches" keeps the query in the message.
                val failure = bundle.failures.firstOrNull()
                Loadable.Failed(
                    if (failure != null) ErrorText.of(failure.message) else "No results for \"$query\""
                )
            } else Loadable.Ready(bundle.copy(items = items))
        }
    }

    fun submitQuery() {
        recordSearch(searchQuery)
        updateQuery(searchQuery, immediate = true)
    }

    fun recordSearch(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        persist { store.addRecentSearch(clean) }
    }

    fun clearRecentSearches() {
        persist { store.clearRecentSearches() }
    }

    fun toggleSearchProvider(kind: ProviderKind) {
        searchProviders = if (kind in searchProviders) searchProviders - kind else searchProviders + kind
        if (searchQuery.trim().length >= 2) updateQuery(searchQuery, immediate = true)
    }

    /** True when [id] is already the title being shown or loaded. */
    fun isShowing(id: MediaId): Boolean = lastDetailsId?.key == id.key

    fun openDetails(id: MediaId, autoPlay: Boolean = false) {
        lastDetailsId = id
        autoPlayPending = autoPlay
        val current = (details as? Loadable.Ready)?.value
        if (current?.id?.key == id.key) {
            // Same title: keep the page as it is, but retry the "For You" row
            // if it never arrived the first time.
            if (recommendations !is Loadable.Ready) loadRecommendations(current)
            if (autoPlay) {
                val ready = (releases as? Loadable.Ready<ReleaseBundle>)?.value
                val best = ready?.let { bestRelease(it) }
                when {
                    best != null -> play(current, best, resume = resumePoint != null)
                    releases is Loadable.Failed ->
                        loadReleases(current, selectedSeason, selectedEpisode)
                }
            }
            return
        }
        detailsJob?.cancel()
        recommendationsJob?.cancel()
        previewJob?.cancel()
        releasesJob?.cancel()
        resolveError = null
        canRetryResolve = false
        failedPlay = null
        details = Loadable.Loading
        recommendations = Loadable.Idle
        releases = Loadable.Idle
        previewSource = null
        resumePoint = null
        detailsJob = viewModelScope.launch {
            runCatchingCancellable { repo.details(id) }
                .onSuccess { d ->
                    currentCoroutineContext().ensureActive()
                    if (blocked(d)) {
                        autoPlayPending = false
                        details = Loadable.Failed(FAMILY_BLOCKED)
                        _familyBlockTitle.value = d.title
                        return@onSuccess
                    }
                    details = Loadable.Ready(d)
                    loadRecommendations(d)
                    val season = d.seasons.firstOrNull()?.number ?: 1
                    val episode = d.seasons.firstOrNull()?.episodes?.firstOrNull()?.number ?: 1
                    selectedSeason = season
                    selectedEpisode = episode
                    loadReleases(d, season, episode)
                }
                .onFailure {
                    autoPlayPending = false
                    details = Loadable.Failed(ErrorText.of(it))
                }
        }
    }

    /** Re-opens the title that failed to load, for the retry button. */
    fun retryDetails() {
        lastDetailsId?.let { openDetails(it) }
    }

    fun selectEpisode(season: Int, episode: Int) {
        selectedSeason = season
        selectedEpisode = episode
        val d = (details as? Loadable.Ready)?.value ?: return
        loadReleases(d, season, episode)
    }

    /**
     * Loads the "For You" shelf. A source without a recommendation feed, or a
     * failed request, leaves the row hidden instead of showing an error on a
     * page that already has everything else.
     */
    private fun loadRecommendations(d: MediaDetails) {
        recommendationsJob?.cancel()
        recommendations = Loadable.Loading
        recommendationsJob = viewModelScope.launch {
            val items = filterFamily(
                runCatchingCancellable { repo.recommendations(d) }.getOrDefault(emptyList())
            )
            currentCoroutineContext().ensureActive()
            // A newer detail page may have opened while this one was loading.
            if ((details as? Loadable.Ready)?.value?.id?.key != d.id.key) return@launch
            recommendations = Loadable.Ready(items)
        }
    }

    fun loadReleases(d: MediaDetails, season: Int, episode: Int) {
        releasesJob?.cancel()
        releases = Loadable.Loading
        resumeJob?.cancel()
        resumeJob = viewModelScope.launch {
            resumePoint = runCatchingCancellable {
                container.library.resumeFor(resumeKey(d.id, season, episode))
            }.getOrNull()
        }
        releasesJob = viewModelScope.launch {
            val bundle = repo.releases(d, season, episode, activeKinds())
            currentCoroutineContext().ensureActive()
            releases = if (bundle.releases.isEmpty()) {
                Loadable.Failed(
                    bundle.failures.firstOrNull()?.let { ErrorText.of(it.message) } ?: ErrorText.NO_SOURCES
                )
            } else Loadable.Ready(bundle)
            loadPreview(d, bundle)
            if (autoPlayPending) {
                autoPlayPending = false
                val best = bestRelease(bundle)
                if (best != null && (details as? Loadable.Ready)?.value?.id?.key == d.id.key) {
                    play(d, best, resume = false)
                }
            }
        }
    }

    /**
     * Resolves a stream for the inline player at the top of the details page.
     * Sources that ship a trailer need nothing here; the rest pay for one
     * resolve so the preview plays the title itself, the way the reference app
     * does. A failure stays silent and leaves the poster in place.
     */
    private fun loadPreview(d: MediaDetails, bundle: ReleaseBundle) {
        previewJob?.cancel()
        previewSource = null
        if (!d.trailerUrl.isNullOrBlank()) return
        val release = previewRelease(bundle) ?: return
        previewJob = viewModelScope.launch {
            val source = runCatchingCancellable { repo.resolve(release, d) }.getOrNull()
            currentCoroutineContext().ensureActive()
            // A newer page may have opened while this one was resolving.
            if ((details as? Loadable.Ready)?.value?.id?.key != d.id.key) return@launch
            previewSource = source
        }
    }

    /**
     * The inline preview is muted and a few centimetres tall, so it takes the
     * lightest file that still looks sharp instead of the 4K remux the full
     * player would use. That keeps opening a page from pulling gigabytes.
     */
    private fun previewRelease(bundle: ReleaseBundle): Release? {
        val usable = bundle.releases.filter { it.resolution >= 480 }
        return PlaybackSelection.chooseLightest(
            usable.ifEmpty { bundle.releases },
            supportedVideoMimes,
        )
    }

    private fun resumeKey(id: MediaId, season: Int, episode: Int): String =
        "${id.key}:s${season}e${episode}"

    fun play(d: MediaDetails, release: Release, resume: Boolean = false) {
        autoPlayPending = false
        if (blocked(d)) {
            resolveError = FAMILY_BLOCKED
            canRetryResolve = false
            failedPlay = null
            return
        }
        val bundle = (releases as? Loadable.Ready)?.value?.releases.orEmpty()
        playbackReleases = bundle.ifEmpty { listOf(release) }
        startFromResume = resume
        playJob?.cancel()
        playJob = viewModelScope.launch {
            resolveError = null
            canRetryResolve = false
            failedPlay = null
            val resolved = resolveFirstPlayable(d, playbackCandidates(playbackReleases, release))
            if (resolved == null) {
                resolveError = "No playable source was found for this title. Try another quality or mirror."
                failedPlay = Triple(d, release, resume)
                canRetryResolve = true
                resolvingRelease = null
            } else {
                playbackSource = resolved.second
                playback = d to resolved.first
                resolvingRelease = null
            }
        }
    }

    /** Retries the release whose resolve failed, keeping its resume intent. */
    fun retryResolve() {
        val retry = failedPlay ?: return
        play(retry.first, retry.second, resume = retry.third)
    }

    fun playNextEpisode(details: MediaDetails, season: Int, episode: Int) {
        if (!details.isSeries) return
        val all = details.seasons.sortedBy { it.number }
        val seasonObj = all.firstOrNull { it.number == season } ?: return
        val next = seasonObj.episodes.firstOrNull { it.number > episode }
        val nextSeason = if (next == null) all.firstOrNull { it.number > season } else null
        val targetSeason = next?.season ?: nextSeason?.number ?: return
        val targetEpisode = next?.number ?: nextSeason?.episodes?.firstOrNull()?.number ?: return

        autoPlayPending = false
        playJob?.cancel()
        playJob = viewModelScope.launch {
            resolvingRelease = Release(provider = details.id.provider, filename = "next")
            startFromResume = false
            resolveError = null
            canRetryResolve = false
            failedPlay = null
            val bundle = repo.releases(details, targetSeason, targetEpisode, activeKinds())
            currentCoroutineContext().ensureActive()
            val loaded = if (bundle.releases.isEmpty()) {
                Loadable.Failed(
                    bundle.failures.firstOrNull()?.let { ErrorText.of(it.message) } ?: ErrorText.NO_SOURCES
                )
            } else Loadable.Ready(bundle)
            selectedSeason = targetSeason
            selectedEpisode = targetEpisode
            releases = loaded
            resumePoint = null
            loadPreview(details, bundle)
            val best = bestRelease(bundle)
            if (best == null) {
                resolveError = "No source for the next episode"
                resolvingRelease = null
                return@launch
            }
            playbackReleases = bundle.releases.ifEmpty { listOf(best) }
            val resolved = resolveFirstPlayable(
                details,
                playbackCandidates(playbackReleases, best),
            )
            if (resolved == null) {
                resolveError = "Could not resolve the next episode"
                resolvingRelease = null
            } else {
                playbackSource = resolved.second
                playback = details to resolved.first
                resolvingRelease = null
            }
        }
    }

    /**
     * The chosen release is always tried first, followed by up to two other
     * compatible releases. A 4KHDHub file can resolve to a mirror that only
     * offers an archive (not streamable); falling back keeps Play from hitting
     * a dead end when another quality works.
     */
    private fun playbackCandidates(available: List<Release>, selected: Release): List<Release> {
        val extras = if (available.size <= 1) emptyList() else {
            PlaybackSelection.ranked(available, prefs.value.preferredQuality, supportedVideoMimes)
                .filterNot { it.key == selected.key }
                .take(2)
        }
        return listOf(selected) + extras
    }

    private suspend fun resolveFirstPlayable(
        details: MediaDetails,
        candidates: List<Release>,
    ): Pair<Release, PlaybackSource>? {
        for (candidate in candidates) {
            resolvingRelease = candidate
            val source = runCatchingCancellable { repo.resolve(candidate, details) }.getOrNull()
            currentCoroutineContext().ensureActive()
            if (source != null) return candidate to source
        }
        return null
    }

    fun consumePlayback() {
        // A resolve that finishes after the viewer left would otherwise open
        // the player again on its own.
        playJob?.cancel()
        resolvingRelease = null
        playback = null
        playbackSource = null
        playbackReleases = emptyList()
        startFromResume = false
        // Coming back from the player, the title has new progress: refresh the
        // ring so the details screen offers Resume straight away.
        val d = (details as? Loadable.Ready)?.value ?: return
        resumeJob?.cancel()
        resumeJob = viewModelScope.launch {
            resumePoint = runCatchingCancellable {
                container.library.resumeFor(resumeKey(d.id, selectedSeason, selectedEpisode))
            }.getOrNull()
        }
    }

    /** The player calls this once it has honoured (or skipped) the resume jump. */
    fun clearResumeIntent() {
        startFromResume = false
    }

    /* ------------------------- local videos ------------------------- */

    fun loadLocalVideos(force: Boolean = false) {
        if (localVideos is Loadable.Loading) return
        if (!force && localVideos is Loadable.Ready) return
        // A rescan while a list is already on screen keeps that list (and the
        // viewer's scroll position) instead of blanking it to a spinner.
        if (force && localVideos is Loadable.Ready) {
            rescanLocalVideos()
            return
        }
        viewModelScope.launch {
            localVideos = Loadable.Loading
            localVideos = runCatchingCancellable { LocalVideos.query(getApplication()) }
                .fold(
                    onSuccess = { Loadable.Ready(it) },
                    onFailure = { Loadable.Failed(ErrorText.of(it)) },
                )
        }
    }

    /** Re-scans after the app returns to the foreground, if Local was opened before. */
    fun refreshLocalVideos() {
        if (localVideos is Loadable.Ready) rescanLocalVideos()
    }

    /** Pull-to-refresh: keeps the current list on screen while the scan runs. */
    fun rescanLocalVideos() {
        if (localRefreshing) return
        viewModelScope.launch {
            localRefreshing = true
            try {
                runCatchingCancellable { LocalVideos.query(getApplication()) }
                    .onSuccess { localVideos = Loadable.Ready(it) }
                    .onFailure {
                        // Keep the list that is already on screen; a failed
                        // rescan should not erase the viewer's library.
                        if (localVideos !is Loadable.Ready) {
                            localVideos = Loadable.Failed(ErrorText.of(it))
                        }
                    }
            } finally {
                localRefreshing = false
            }
        }
    }

    fun playLocal(video: LocalVideo) {
        val release = video.release()
        playbackReleases = listOf(release)
        playbackSource = video.source()
        playback = video.details() to release
    }

    /** Replays a local file straight from History without touching the providers. */
    fun playLocalFromHistory(entry: HistoryEntry) {
        val release = Release(
            provider = ProviderKind.LOCAL,
            filename = entry.details.title,
        )
        playbackReleases = listOf(release)
        playbackSource = PlaybackSource(url = entry.details.id.value, label = "On this device")
        playback = entry.details to release
    }

    fun dismissResolveError() {
        resolveError = null
        canRetryResolve = false
        failedPlay = null
    }

    fun addToHistory(d: MediaDetails, season: Int, episode: Int, position: Long, duration: Long) {
        persist { container.library.recordHistory(HistoryEntry(d, season, episode, position, duration)) }
    }

    suspend fun resumePosition(key: String): ResumeEntry? = container.library.resumeFor(key)

    fun toggleFavorite(item: CatalogItem) {
        persist { container.library.toggleFavorite(item) }
    }

    fun isFavorite(key: String): Boolean = prefs.value.favorites.any { it.id.key == key }

    /**
     * Quietly asks GitHub for the newest release while the splash is showing.
     * Never blocks the UI: a failure just leaves the About card with a retry.
     */
    fun checkForUpdates(force: Boolean = false) {
        if (updateState is UpdateState.Checking) return
        if (!force && System.currentTimeMillis() - lastUpdateCheck < 6 * 60 * 60 * 1000L) return
        viewModelScope.launch {
            updateState = UpdateState.Checking
            updateState = when (val check = Updates.latest()) {
                is Updates.Check.Found -> {
                    lastUpdateCheck = System.currentTimeMillis()
                    val release = check.release
                    if (Updates.codeOf(release.version) > BuildConfig.VERSION_CODE) {
                        UpdateState.Available(
                            version = release.version,
                            url = release.url,
                            apk = Updates.apkFor(release, Build.SUPPORTED_ABIS.toList()),
                            notes = release.body,
                            publishedAt = release.publishedAt,
                        )
                    } else {
                        UpdateState.Current(release.version)
                    }
                }
                Updates.Check.NoReleases -> UpdateState.NoReleases
                Updates.Check.Failed -> UpdateState.Unavailable
            }
        }
    }

    /** Downloads the matching release APK into the cache, reporting progress. */
    fun startUpdateDownload() {
        val available = updateState as? UpdateState.Available ?: return
        val asset = available.apk
        if (asset == null) {
            updateDownload = UpdateDownload.Failed(
                available.version,
                "No download is available for this device yet.",
            )
            return
        }
        if (updateDownload is UpdateDownload.Downloading) return
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            updateDownload = UpdateDownload.Downloading(available.version, 0f, 0L, asset.size)
            try {
                UpdateInstaller.download(getApplication(), available.version, asset).collect { progress ->
                    updateDownload = when (progress) {
                        is UpdateInstaller.Progress.Percent -> UpdateDownload.Downloading(
                            version = available.version,
                            fraction = progress.fraction,
                            received = progress.received,
                            total = progress.total,
                        )
                        is UpdateInstaller.Progress.Done ->
                            UpdateDownload.Ready(available.version, progress.file)
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (t: Throwable) {
                if (BuildConfig.DEBUG) Log.w("MoviyanUpdate", "Update download failed", t)
                val friendly = ErrorText.of(t).let {
                    if (it == ErrorText.GENERIC) "The update couldn't be downloaded. Try again." else it
                }
                updateDownload = UpdateDownload.Failed(available.version, friendly)
            }
        }
    }

    /** Opens the system installer for the APK that was just downloaded. */
    fun installUpdate() {
        val ready = updateDownload as? UpdateDownload.Ready ?: return
        val context = getApplication<Application>()
        if (!UpdateInstaller.canInstall(context)) {
            UpdateInstaller.requestInstallPermission(context)
            return
        }
        runCatching { UpdateInstaller.install(context, ready.file) }
            .onFailure {
                updateDownload = UpdateDownload.Failed(
                    ready.version,
                    "Couldn't open the installer. Try again.",
                )
            }
    }

    fun setTheme(theme: String) = persist { store.setTheme(theme) }
    fun setAutoplay(enabled: Boolean) = persist { store.setAutoplay(enabled) }
    fun setSubtitleScale(scale: Float) = persist { store.setSubtitleScale(scale) }
    fun setPreferredQuality(quality: String) = persist { store.setPreferredQuality(quality) }
    fun clearHistory() = persist {
        container.library.clearHistory()
        store.clearHistory()
    }

    fun toggleProvider(name: String) = viewModelScope.launch {
        runCatchingCancellable { store.toggleProvider(name) }
        // Home is built from the enabled sources. Invalidate the shelves and
        // let the next visit rebuild them; forcing a load here would race the
        // DataStore emission and read the previous set.
        homeLoadMoreJob?.cancel()
        home = Loadable.Idle
        homeMore = emptyList()
        homeLoadingMore = false
        homeLoadMoreFailed = false
        homeEndReached = false
        homePage = 0
        lastHomeAttempt = 0L
    }

    fun saveAddons(addons: List<AddonConfig>) = persist { store.setAddons(addons) }

    fun historyItems(): List<HistoryEntry> = prefs.value.history

    /* --------------------------- downloads --------------------------- */

    /**
     * Queues every chosen mirror for the current title. Each one is resolved
     * and probed first, so a dead link is skipped instead of failing later.
     */
    fun downloadReleases(d: MediaDetails, releases: List<Release>) {
        if (releases.isEmpty()) return
        if (blocked(d)) {
            downloadNotice = FAMILY_BLOCKED
            clearNoticeLater()
            return
        }
        val targets = releases.filterNot { it.isStreamOnly }.distinctBy { it.key }
        if (targets.isEmpty()) {
            downloadNotice = "This source can only be streamed"
            clearNoticeLater()
            return
        }
        val token = beginDownloadBatch()
        downloadBatchJob = viewModelScope.launch {
            try {
                val done = AtomicInteger(0)
                val added = AtomicInteger(0)
                val gate = Semaphore(3)
                val total = targets.size
                downloadNotice = "Adding 1 of $total…"
                coroutineScope {
                    targets.map { release ->
                        async {
                            gate.withPermit {
                                if (queueDownload(d, release)) added.incrementAndGet()
                                val count = done.incrementAndGet()
                                downloadNotice = "Adding $count of $total…"
                            }
                        }
                    }.awaitAll()
                }
                val count = added.get()
                downloadNotice = when {
                    count == 0 -> "None of these sources could be downloaded"
                    count == 1 -> "Download added"
                    else -> "$count downloads added"
                }
                clearNoticeLater()
            } finally {
                finishDownloadBatch(token)
            }
        }
    }

    /**
     * Queues one file per selected episode, picking the chosen qualities. Used
     * by the series sheet where a run of episodes is marked at once.
     */
    fun downloadEpisodes(
        d: MediaDetails,
        season: Int,
        episodes: List<Int>,
        qualities: Set<String>,
    ) {
        if (episodes.isEmpty()) return
        if (blocked(d)) {
            downloadNotice = FAMILY_BLOCKED
            clearNoticeLater()
            return
        }
        val ordered = episodes.distinct().sorted()
        val token = beginDownloadBatch()
        downloadBatchJob = viewModelScope.launch {
            try {
                val done = AtomicInteger(0)
                val added = AtomicInteger(0)
                val streamOnlyOnly = AtomicInteger(0)
                val gate = Semaphore(3)
                val total = ordered.size
                downloadNotice = "Adding 1 of $total…"
                coroutineScope {
                    ordered.map { episode ->
                        async {
                            gate.withPermit {
                                val bundle = runCatchingCancellable {
                                    repo.releases(d, season, episode, activeKinds())
                                }.getOrNull()
                                if (bundle != null) {
                                    val saveable = bundle.copy(
                                        releases = bundle.releases.filterNot { it.isStreamOnly }
                                    )
                                    if (saveable.releases.isEmpty() && bundle.releases.any { it.isStreamOnly }) {
                                        streamOnlyOnly.incrementAndGet()
                                    }
                                    val picks = if (qualities.isEmpty()) {
                                        listOfNotNull(bestRelease(saveable))
                                    } else {
                                        qualities.mapNotNull { wanted ->
                                            saveable.releases.firstOrNull {
                                                it.quality?.equals(wanted, true) == true
                                            }
                                        }.ifEmpty { listOfNotNull(bestRelease(saveable)) }
                                    }
                                    picks.forEach { release ->
                                        if (queueDownload(d, release)) added.incrementAndGet()
                                    }
                                }
                                val count = done.incrementAndGet()
                                downloadNotice = "Adding $count of $total…"
                            }
                        }
                    }.awaitAll()
                }
                val count = added.get()
                downloadNotice = when {
                    count == 0 && streamOnlyOnly.get() > 0 -> "This episode can only be streamed"
                    count == 0 -> "None of these sources could be downloaded"
                    count == 1 -> "Download added"
                    else -> "$count downloads added"
                }
                clearNoticeLater()
            } finally {
                finishDownloadBatch(token)
            }
        }
    }

    /** Cancels any previous batch and marks this one as the busy owner. */
    private fun beginDownloadBatch(): Int {
        val token = ++downloadBatchToken
        downloadBatchJob?.cancel()
        downloadBusy = true
        return token
    }

    private fun finishDownloadBatch(token: Int) {
        // A cancelled older batch must not clear the spinner of a newer one.
        if (token == downloadBatchToken) downloadBusy = false
    }

    private suspend fun queueDownload(d: MediaDetails, release: Release): Boolean {
        val source = runCatchingCancellable { repo.resolveForDownload(release, d) }.getOrNull()
            ?: return false
        if (!container.downloads.isDownloadable(source.url, source.headers)) return false
        return runCatchingCancellable { container.downloads.enqueue(d, release, source) }
            .getOrDefault(false)
    }

    fun pauseDownload(id: String) = container.downloads.pause(id)
    fun resumeDownload(id: String) = container.downloads.resume(id)

    fun cancelDownload(id: String) = container.downloads.cancel(id)

    fun deleteDownload(id: String) = container.downloads.removeCompleted(id)

    fun retryDownload(id: String) = container.downloads.retry(id)

    fun pauseAllDownloads() = container.downloads.pauseAll()

    fun resumeAllDownloads() = container.downloads.resumeAll()

    /** Drops completed rows whose file is no longer on disk. */
    fun verifyDownloads() {
        viewModelScope.launch { runCatchingCancellable { container.downloads.verifyFiles() } }
    }

    fun dismissDownloadNotice() {
        downloadNotice = null
    }

    fun playDownloaded(item: DownloadItem) {
        val entity = item.entity
        val path = entity.filePath
        if (path.isNullOrBlank() || !java.io.File(path).exists()) {
            // Moved or deleted behind our back: drop the stale row and say so
            // rather than handing ExoPlayer a dead file:// path.
            downloadNotice = "That file is no longer on this device"
            deleteDownload(entity.id)
            clearNoticeLater()
            return
        }
        val details = entity.toDetails()
        selectedSeason = entity.season
        selectedEpisode = entity.episode
        val release = entity.toRelease()
        playbackReleases = listOf(release)
        playbackSource = entity.toPlaybackSource()
        playback = details to release
    }

    private fun clearNoticeLater() {
        // Cancel the previous timer, otherwise an older notice's timer can
        // clear a newer message before the viewer has read it.
        noticeJob?.cancel()
        noticeJob = viewModelScope.launch {
            delay(4200)
            downloadNotice = null
        }
    }

    /**
     * Fire-and-forget write. A failed disk write (full storage, a corrupt
     * DataStore file) must not take the whole app down over a favourite tap.
     */
    private fun persist(block: suspend () -> Unit): Job = viewModelScope.launch {
        runCatchingCancellable { block() }
    }

    fun toCatalog(d: MediaDetails): CatalogItem = CatalogItem(
        id = d.id,
        title = d.title,
        type = if (d.isSeries) MediaType.SERIES else MediaType.MOVIE,
        year = d.year,
        poster = d.poster,
        rating = d.rating,
        genres = d.genres,
    )
}
