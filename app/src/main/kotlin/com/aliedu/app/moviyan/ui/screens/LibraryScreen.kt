package com.aliedu.app.moviyan.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.aliedu.app.moviyan.data.local.LocalVideo
import com.aliedu.app.moviyan.core.AdultContent
import com.aliedu.app.moviyan.data.local.LocalVideos
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.formatSize
import com.aliedu.app.moviyan.data.prefs.HistoryEntry
import com.aliedu.app.moviyan.ui.components.ConfirmDialog
import com.aliedu.app.moviyan.ui.components.EmptyState
import com.aliedu.app.moviyan.ui.components.ErrorState
import com.aliedu.app.moviyan.ui.components.Eyebrow
import com.aliedu.app.moviyan.ui.components.PosterCard
import com.aliedu.app.moviyan.ui.components.Pressable
import com.aliedu.app.moviyan.ui.components.SectionHead
import com.aliedu.app.moviyan.ui.components.FamilyMask
import com.aliedu.app.moviyan.ui.components.LocalFamilyBlockedNotice
import com.aliedu.app.moviyan.ui.components.LocalFamilyMode
import com.aliedu.app.moviyan.ui.components.Segmented
import com.aliedu.app.moviyan.ui.state.Loadable
import com.aliedu.app.moviyan.ui.state.MainViewModel
import com.aliedu.app.moviyan.ui.theme.LocalMoviyanPalette
import com.aliedu.app.moviyan.ui.theme.border
import com.aliedu.app.moviyan.ui.theme.onAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    vm: MainViewModel,
    onOpen: (CatalogItem) -> Unit,
    onHistory: (HistoryEntry) -> Unit,
    onPlayLocal: (LocalVideo) -> Unit,
) {
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    val palette = LocalMoviyanPalette.current
    val context = LocalContext.current
    val swipeThreshold = with(LocalDensity.current) { 56.dp.toPx() }
    var swipeTotal by remember { mutableFloatStateOf(0f) }

    var hasVideoAccess by remember { mutableStateOf(LocalVideos.hasPermission(context)) }
    var askedOnce by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    var permissionPermanentlyDenied by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    val openAppSettings = {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        Unit
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val granted = LocalVideos.hasPermission(context)
        hasVideoAccess = granted
        permissionDenied = !granted
        if (granted) {
            permissionPermanentlyDenied = false
            vm.loadLocalVideos(force = true)
        } else if (!LocalVideos.canRequestPermission(context)) {
            permissionPermanentlyDenied = true
        }
    }

    LaunchedEffect(tab) {
        if (tab == 0) {
            val granted = LocalVideos.hasPermission(context)
            hasVideoAccess = granted
            if (granted) {
                vm.loadLocalVideos()
            } else if (!askedOnce) {
                askedOnce = true
                permissionLauncher.launch(LocalVideos.permissions())
            }
        }
    }

    // Returning from the system settings with access granted should fill the list.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = LocalVideos.hasPermission(context)
                hasVideoAccess = granted
                if (granted) {
                    permissionDenied = false
                    permissionPermanentlyDenied = false
                    if (vm.localVideos is Loadable.Ready) vm.loadLocalVideos(force = true)
                    else vm.loadLocalVideos()
                } else if (permissionDenied && !LocalVideos.canRequestPermission(context)) {
                    permissionPermanentlyDenied = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val localState = vm.localVideos
    val localCount = (localState as? Loadable.Ready)?.value?.size ?: 0
    val visibleFavorites = if (prefs.familyMode) {
        prefs.favorites.filterNot { AdultContent.isAdult(it) }
    } else prefs.favorites
    val visibleHistory = if (prefs.familyMode) {
        prefs.history.filterNot { AdultContent.isAdult(it.details) }
    } else prefs.history
    val historyItems = remember(visibleHistory) { groupHistory(visibleHistory) }
    var openHistorySeries by remember { mutableStateOf<String?>(null) }
    val openEpisodes = remember(visibleHistory, openHistorySeries) {
        val key = openHistorySeries ?: return@remember emptyList()
        visibleHistory.filter { it.details.id.key == key && (it.season > 0 || it.episode > 0 || it.details.isSeries) }
            .distinctBy { it.season to it.episode }
            .sortedWith(compareBy<HistoryEntry> { it.season }.thenBy { it.episode })
    }
    LaunchedEffect(openHistorySeries, openEpisodes.isEmpty()) {
        if (openHistorySeries != null && openEpisodes.isEmpty()) openHistorySeries = null
    }
    if (openHistorySeries != null && openEpisodes.isNotEmpty()) {
        BackHandler { openHistorySeries = null }
        HistorySeriesDetail(
            title = openEpisodes.first().details.title,
            poster = openEpisodes.first().details.poster,
            episodes = openEpisodes,
            onBack = { openHistorySeries = null },
            onHistory = onHistory,
        )
        return
    }

    val listContent: @Composable () -> Unit = {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .pointerInput(tab) {
                    detectHorizontalDragGestures(
                        onDragStart = { swipeTotal = 0f },
                        onDragCancel = { swipeTotal = 0f },
                        onDragEnd = {
                            when {
                                swipeTotal <= -swipeThreshold && tab < 2 -> tab += 1
                                swipeTotal >= swipeThreshold && tab > 0 -> tab -= 1
                            }
                            swipeTotal = 0f
                        },
                    ) { _, amount -> swipeTotal += amount }
                },
            contentPadding = PaddingValues(bottom = 140.dp),
        ) {
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(6.dp))
                    Eyebrow("Library", color = palette.accent)
                    Spacer(Modifier.height(8.dp))
                    Text("Your shelf.", style = MaterialTheme.typography.displaySmall)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        when {
                            tab != 0 -> "${prefs.favorites.size} saved · ${prefs.history.size} watched"
                            !hasVideoAccess -> "Allow access to play videos from this device"
                            localState is Loadable.Loading -> "Scanning this device…"
                            localCount > 0 -> "$localCount videos on this device"
                            else -> "No videos found on this device"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    Segmented(
                        options = listOf("Local", "Watchlist", "History"),
                        selected = tab,
                        onSelect = { tab = it },
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }

            when (tab) {
                0 -> localSection(
                    state = localState,
                    hasAccess = hasVideoAccess,
                    permanentDenied = permissionPermanentlyDenied,
                    onAllow = {
                        if (permissionPermanentlyDenied) {
                            openAppSettings()
                        } else {
                            permissionLauncher.launch(LocalVideos.permissions())
                        }
                    },
                    onRetry = { vm.loadLocalVideos(force = true) },
                    onPlay = onPlayLocal,
                )

                1 -> favoritesSection(visibleFavorites, onOpen)

                else -> historySection(
                    historyItems = historyItems,
                    onHistory = onHistory,
                    onOpenSeries = { openHistorySeries = it },
                    onClear = { confirmClear = true },
                )
            }
        }

    }

    if (tab == 0) {
        PullToRefreshBox(
            isRefreshing = vm.localRefreshing,
            onRefresh = { vm.rescanLocalVideos() },
            modifier = Modifier.fillMaxSize(),
        ) { listContent() }
    } else {
        Box(Modifier.fillMaxSize()) { listContent() }
    }

    if (confirmClear) {
        ConfirmDialog(
            title = "Clear watch history?",
            message = "This removes your progress and Continue watching for every title. Your watchlist stays.",
            confirmLabel = "Clear",
            onConfirm = { vm.clearHistory() },
            onDismiss = { confirmClear = false },
        )
    }
}

/* ------------------------------- local ------------------------------- */

private fun LazyListScope.localSection(
    state: Loadable<List<LocalVideo>>,
    hasAccess: Boolean,
    permanentDenied: Boolean,
    onAllow: () -> Unit,
    onRetry: () -> Unit,
    onPlay: (LocalVideo) -> Unit,
) {
    if (!hasAccess) {
        item { PermissionCard(permanentDenied = permanentDenied, onAllow = onAllow) }
        return
    }
    when (state) {
        is Loadable.Ready -> {
            val videos = state.value
            if (videos.isEmpty()) {
                item {
                    EmptyState(
                        "No videos on this device",
                        "Videos saved in your phone's gallery will show up here, ready to play.",
                        Icons.Rounded.VideoLibrary,
                    )
                }
            } else {
                item {
                    SectionHead(
                        title = "On this device",
                        meta = "${videos.size} videos",
                    )
                }
                items(videos, key = { it.uri }) { video ->
                    Box(Modifier.padding(horizontal = 20.dp, vertical = 5.dp)) {
                        LocalVideoRow(video) { onPlay(video) }
                    }
                }
            }
        }

        is Loadable.Failed -> item {
            ErrorState(
                message = state.message,
                title = "Couldn't read your videos",
                onRetry = onRetry,
            )
        }

        else -> item {
            Box(
                Modifier.fillMaxWidth().padding(vertical = 64.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = LocalMoviyanPalette.current.accent,
                    strokeWidth = 2.dp,
                )
            }
        }
    }
}

private fun LazyListScope.favoritesSection(
    favorites: List<CatalogItem>,
    onOpen: (CatalogItem) -> Unit,
) {
    if (favorites.isEmpty()) {
        item {
            EmptyState(
                "Nothing saved yet",
                "Tap the bookmark on any title and it will wait for you here.",
                Icons.Rounded.Bookmark,
            )
        }
        return
    }
    items(favorites.chunked(3)) { row ->
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            row.forEach { item ->
                Box(Modifier.weight(1f)) {
                    PosterCard(item, onClick = { onOpen(item) }, fillWidth = true, compact = true)
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private fun LazyListScope.historySection(
    historyItems: List<HistoryListItem>,
    onHistory: (HistoryEntry) -> Unit,
    onOpenSeries: (String) -> Unit,
    onClear: () -> Unit,
) {
    if (historyItems.isEmpty()) {
        item {
            EmptyState(
                "No history",
                "Titles you start watching appear here with your progress.",
                Icons.Rounded.History,
            )
        }
        return
    }
    item {
        SectionHead(
            title = "Recently watched",
            meta = "${historyItems.size} titles",
            action = "Clear",
            onAction = onClear,
        )
    }
    items(
        historyItems,
        key = { item ->
            when (item) {
                is HistoryListItem.Movie -> "movie:${item.entry.details.id.key}"
                is HistoryListItem.Series -> "series:${item.key}"
            }
        },
    ) { item ->
        Box(Modifier.padding(horizontal = 20.dp, vertical = 5.dp)) {
            when (item) {
                is HistoryListItem.Movie -> HistoryRow(item.entry, onClick = { onHistory(item.entry) })
                is HistoryListItem.Series -> HistorySeriesCard(item) { onOpenSeries(item.key) }
            }
        }
    }
}

private sealed interface HistoryListItem {
    data class Movie(val entry: HistoryEntry) : HistoryListItem
    data class Series(
        val key: String,
        val title: String,
        val poster: String?,
        val episodes: List<HistoryEntry>,
    ) : HistoryListItem
}

private fun historyEpisodeLabel(entry: HistoryEntry): String =
    if (entry.season > 0) "S${entry.season}E${entry.episode}"
    else if (entry.episode > 0) "E${entry.episode}"
    else entry.details.title

private fun groupHistory(history: List<HistoryEntry>): List<HistoryListItem> {
    val seen = mutableSetOf<String>()
    val out = mutableListOf<HistoryListItem>()
    history.forEach { entry ->
        val series = entry.season > 0 || entry.episode > 0 || entry.details.isSeries
        if (!series) {
            if (seen.add("movie:${entry.details.id.key}")) out.add(HistoryListItem.Movie(entry))
        } else {
            val key = entry.details.id.key
            if (seen.add("series:$key")) {
                val episodes = history
                    .filter { it.details.id.key == key && (it.season > 0 || it.episode > 0 || it.details.isSeries) }
                    .distinctBy { it.season to it.episode }
                    .sortedWith(compareBy<HistoryEntry> { it.season }.thenBy { it.episode })
                out.add(HistoryListItem.Series(key, entry.details.title, entry.details.poster, episodes))
            }
        }
    }
    return out
}

@Composable
private fun HistorySeriesDetail(
    title: String,
    poster: String?,
    episodes: List<HistoryEntry>,
    onBack: () -> Unit,
    onHistory: (HistoryEntry) -> Unit,
) {
    val palette = LocalMoviyanPalette.current
    val blocked = LocalFamilyMode.current && AdultContent.isAdult(episodes.first().details)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 140.dp),
    ) {
        item {
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClick = onBack)
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.ArrowBack,
                    null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Back", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(width = 56.dp, height = 80.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (!poster.isNullOrBlank()) {
                        AsyncImage(
                            model = poster,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (blocked) Modifier.blur(18.dp) else Modifier),
                        )
                        if (blocked) FamilyMask()
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Eyebrow("Watched series", color = palette.accent)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (blocked) "Hidden by Family mode" else title,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${episodes.size} episodes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        items(episodes, key = { "${it.details.id.key}:${it.season}:${it.episode}" }) { entry ->
            Box(Modifier.padding(vertical = 5.dp)) {
                HistoryRow(
                    entry = entry,
                    onClick = { onHistory(entry) },
                    heading = historyEpisodeLabel(entry),
                    showEpisodeInMeta = false,
                )
            }
        }
    }
}

@Composable
private fun HistorySeriesCard(group: HistoryListItem.Series, onClick: () -> Unit) {
    val palette = LocalMoviyanPalette.current
    val shape = RoundedCornerShape(14.dp)
    val first = group.episodes.first()
    val blocked = LocalFamilyMode.current && AdultContent.isAdult(first.details)
    val notice = LocalFamilyBlockedNotice.current
    Pressable(onClick = { if (blocked) notice(group.title) else onClick() }) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .border(1.dp, MaterialTheme.colorScheme.border, shape)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(width = 50.dp, height = 70.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                if (!group.poster.isNullOrBlank()) {
                    AsyncImage(
                        model = group.poster,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (blocked) Modifier.blur(18.dp) else Modifier),
                    )
                    if (blocked) FamilyMask()
                } else {
                    Icon(
                        Icons.Rounded.Movie,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.align(Alignment.Center).size(18.dp),
                    )
                }
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        "${group.episodes.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (blocked) "Hidden by Family mode" else group.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        append("${group.episodes.size} episodes")
                        append(" · ")
                        append(historyEpisodeLabel(group.episodes.first()))
                        if (group.episodes.size > 1) {
                            append(" – ")
                            append(historyEpisodeLabel(group.episodes.last()))
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.ChevronRight,
                    null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(
    permanentDenied: Boolean,
    onAllow: () -> Unit,
) {
    val palette = LocalMoviyanPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(palette.accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.VideoLibrary,
                null,
                tint = palette.accent,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text("Play your own videos", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            if (permanentDenied) {
                "Video access is turned off in system settings. Open Moviyan's app settings and allow videos to see them here."
            } else {
                "Allow access to the videos on this device and they will show up here, ready to play in Moviyan."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Box(
            Modifier
                .clip(CircleShape)
                .background(palette.accent)
                .clickable(role = Role.Button, onClick = onAllow)
                .padding(horizontal = 22.dp, vertical = 11.dp)
        ) {
            Text(
                if (permanentDenied) "Open settings" else "Allow access",
                style = MaterialTheme.typography.labelLarge,
                color = palette.onAccent,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun LocalVideoRow(video: LocalVideo, onClick: () -> Unit) {
    val palette = LocalMoviyanPalette.current
    val shape = RoundedCornerShape(14.dp)
    Pressable(onClick = onClick) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .border(1.dp, MaterialTheme.colorScheme.border, shape)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(width = 112.dp, height = 63.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                VideoThumb(video.uri, Modifier.fillMaxSize())
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.42f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
                if (video.durationMs > 0) {
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.66f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            LocalVideo.clock(video.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    video.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        video.folder?.takeIf { it.isNotBlank() }?.let { append(it).append("  ·  ") }
                        append(formatSize(video.sizeBytes) ?: "Video")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun VideoThumb(uri: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    context.contentResolver.loadThumbnail(Uri.parse(uri), Size(320, 180), null)
                }.getOrNull()?.asImageBitmap()
            } else {
                null
            }
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val frame = bitmap
        if (frame != null) {
            Image(
                frame,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                Icons.Rounded.Movie,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/* ------------------------------- history ----------------------------- */

@Composable
private fun HistoryRow(
    entry: HistoryEntry,
    onClick: () -> Unit,
    heading: String? = null,
    showEpisodeInMeta: Boolean = true,
) {
    val palette = LocalMoviyanPalette.current
    val shape = RoundedCornerShape(14.dp)
    val blocked = LocalFamilyMode.current && AdultContent.isAdult(entry.details)
    val notice = LocalFamilyBlockedNotice.current
    Pressable(onClick = { if (blocked) notice(entry.details.title) else onClick() }) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .border(1.dp, MaterialTheme.colorScheme.border, shape)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(width = 50.dp, height = 70.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                if (!entry.details.poster.isNullOrBlank()) {
                    AsyncImage(
                        model = entry.details.poster,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (blocked) Modifier.blur(18.dp) else Modifier),
                    )
                    if (blocked) FamilyMask()
                } else {
                    Icon(
                        Icons.Rounded.Movie,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.align(Alignment.Center).size(18.dp),
                    )
                }
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(entry.progress.coerceIn(0f, 1f))
                            .height(2.dp)
                            .background(palette.accent)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (blocked) "Hidden by Family mode" else heading ?: entry.details.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showEpisodeInMeta && entry.season > 0) {
                        Text(
                            "S${entry.season} E${entry.episode}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.size(2.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        "${(entry.progress * 100).toInt()}% watched",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent,
                    )
                }
            }
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
