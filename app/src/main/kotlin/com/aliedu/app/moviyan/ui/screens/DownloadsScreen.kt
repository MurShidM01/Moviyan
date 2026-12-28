package com.aliedu.app.moviyan.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.aliedu.app.moviyan.core.AdultContent
import com.aliedu.app.moviyan.data.download.DownloadItem
import com.aliedu.app.moviyan.ui.state.MainViewModel
import com.aliedu.app.moviyan.ui.components.EmptyState
import com.aliedu.app.moviyan.ui.components.Eyebrow
import com.aliedu.app.moviyan.ui.components.NoticeBanner
import com.aliedu.app.moviyan.ui.components.Pressable
import com.aliedu.app.moviyan.ui.components.Segmented
import com.aliedu.app.moviyan.ui.components.qualityLabel
import com.aliedu.app.moviyan.ui.theme.LocalMoviyanPalette
import com.aliedu.app.moviyan.ui.theme.border
import com.aliedu.app.moviyan.ui.theme.onAccent
import java.util.Locale

@Composable
fun DownloadsScreen(vm: MainViewModel) {
    val palette = LocalMoviyanPalette.current
    val allDownloads by vm.downloads.collectAsStateWithLifecycle()
    val storage by vm.downloadStorage.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val downloads = if (prefs.familyMode) {
        allDownloads.filterNot { AdultContent.isAdult(it.entity.title) }
    } else {
        allDownloads
    }
    var filter by remember { mutableIntStateOf(0) }
    val swipeThreshold = with(LocalDensity.current) { 56.dp.toPx() }
    var swipeTotal by remember { mutableFloatStateOf(0f) }

    val active = downloads.count { it.isActive || it.isPaused || it.isFailed }
    val running = downloads.count { it.isActive }
    val done = downloads.count { it.isComplete }

    val visible = when (filter) {
        1 -> downloads.filter { it.isActive || it.isPaused || it.isFailed }
        2 -> downloads.filter { it.isComplete }
        else -> downloads
    }
    val grouped = remember(visible) { groupDownloads(visible) }
    var openSeries by remember { mutableStateOf<String?>(null) }
    val openEpisodes = remember(visible, openSeries) {
        val key = openSeries ?: return@remember emptyList()
        visible.filter { it.isSeriesEpisode() && it.seriesKey() == key }
            .sortedWith(EpisodeOrder)
    }
    LaunchedEffect(openSeries, openEpisodes.isEmpty()) {
        if (openSeries != null && openEpisodes.isEmpty()) openSeries = null
    }
    val notice = vm.downloadNotice
    if (openSeries != null && openEpisodes.isNotEmpty()) {
        BackHandler { openSeries = null }
        Box(Modifier.fillMaxSize()) {
            DownloadsSeriesDetail(
                vm = vm,
                title = openEpisodes.first().entity.title,
                poster = openEpisodes.first().entity.poster,
                episodes = openEpisodes,
                onBack = { openSeries = null },
            )
            notice?.let {
                NoticeBanner(
                    notice = it,
                    onDismiss = { vm.dismissDownloadNotice() },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
        return
    }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .pointerInput(filter) {
                detectHorizontalDragGestures(
                    onDragStart = { swipeTotal = 0f },
                    onDragCancel = { swipeTotal = 0f },
                    onDragEnd = {
                        when {
                            swipeTotal <= -swipeThreshold && filter < 2 -> filter += 1
                            swipeTotal >= swipeThreshold && filter > 0 -> filter -= 1
                        }
                        swipeTotal = 0f
                    },
                ) { _, amount -> swipeTotal += amount }
            },
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 140.dp),
    ) {
        item {
            Eyebrow("Downloads", color = palette.accent)
            Spacer(Modifier.height(8.dp))
            Text("Saved for\noffline.", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(6.dp))
            Text(
                buildString {
                    append("Pause, resume and play without a connection.")
                    if (downloads.isNotEmpty()) {
                        append("\n")
                        append(formatBytes(storage))
                        append(" saved on this device")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
        }

        item {
            Segmented(
                options = listOf("All", "Active", "Done"),
                selected = filter,
                badges = listOf(
                    downloads.size.takeIf { it > 0 },
                    active.takeIf { it > 0 },
                    done.takeIf { it > 0 },
                ),
                onSelect = { filter = it },
            )
            val paused = downloads.count { it.isPaused || it.isFailed }
            if (running > 0 || paused > 0) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (running > 0) {
                        Text(
                            "Pause all",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(role = Role.Button) { vm.pauseAllDownloads() }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                    if (running > 0 && paused > 0) Spacer(Modifier.width(10.dp))
                    if (paused > 0) {
                        Text(
                            "Resume all",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(role = Role.Button) { vm.resumeAllDownloads() }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        if (visible.isEmpty()) {
            item {
                EmptyState(
                    if (downloads.isEmpty()) "Nothing downloaded yet" else "Nothing here",
                    if (downloads.isEmpty()) {
                        "Open a title, tap the download icon on any source and it lands here ready to watch offline."
                    } else {
                        "Try another filter to see your other downloads."
                    },
                    Icons.Rounded.Download,
                )
            }
        } else {
            items(
                grouped,
                key = { group ->
                    when (group) {
                        is DownloadListItem.Movie -> group.item.entity.id
                        is DownloadListItem.Series -> "series:${group.key}"
                    }
                },
            ) { group ->
                when (group) {
                    is DownloadListItem.Movie -> DownloadRow(
                        item = group.item,
                        onPause = { vm.pauseDownload(group.item.entity.id) },
                        onResume = { vm.resumeDownload(group.item.entity.id) },
                        onRetry = { vm.retryDownload(group.item.entity.id) },
                        onCancel = { vm.cancelDownload(group.item.entity.id) },
                        onDelete = { vm.deleteDownload(group.item.entity.id) },
                        onPlay = { vm.playDownloaded(group.item) },
                    )
                    is DownloadListItem.Series -> DownloadSeriesRow(group) {
                        openSeries = group.key
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
    notice?.let {
        NoticeBanner(
            notice = it,
            onDismiss = { vm.dismissDownloadNotice() },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        )
    }
    }
}

/* ------------------------------------------------------------------ */

@Composable
private fun DownloadRow(
    item: DownloadItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onPlay: () -> Unit,
    heading: String? = null,
    showEpisodeInMeta: Boolean = true,
) {
    val palette = LocalMoviyanPalette.current
    val e = item.entity
    val displayTitle = heading ?: e.title
    val shape = RoundedCornerShape(16.dp)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f))
            .border(1.dp, MaterialTheme.colorScheme.border, shape)
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier
                    .size(width = 48.dp, height = 68.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                if (!e.poster.isNullOrBlank()) {
                    AsyncImage(
                        model = e.poster,
                        contentDescription = e.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (item.isComplete) {
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .size(17.dp)
                            .clip(CircleShape)
                            .background(palette.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Check,
                            null,
                            tint = palette.onAccent,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    buildList {
                        if (showEpisodeInMeta && e.season > 0) add("S${e.season}E${e.episode}")
                        e.quality?.takeIf { it.isNotBlank() }?.let { add(qualityLabel(it)) }
                        // A queued row has no total yet; printing "0 MB" there
                        // read like a broken download.
                        val total = item.liveTotal.takeIf { it > 0 } ?: e.totalBytes
                        if (total > 0) add(formatBytes(total))
                    }.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(7.dp))

                when {
                    item.isActive -> {
                        ProgressBar(item.progress)
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${(item.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accent,
                            )
                            if (item.speed > 0) {
                                Text(
                                    " · ${formatSpeed(item.speed)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            item.etaSeconds?.let {
                                Text(
                                    " · ${formatEta(it)} left",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    item.isPaused -> {
                        ProgressBar(item.progress)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Paused · ${(item.progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    item.isFailed -> {
                        Text(
                            e.error ?: "Download failed",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    item.isComplete -> {
                        Text(
                            "Ready to play offline",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(9.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                item.isActive -> {
                    RowAction(Icons.Rounded.Pause, "Pause", Modifier.weight(1f), onPause)
                    RowAction(Icons.Rounded.Close, "Cancel", Modifier.weight(1f), onCancel, danger = true)
                }
                item.isPaused -> {
                    RowAction(Icons.Rounded.PlayArrow, "Resume", Modifier.weight(1f), onResume, accent = true)
                    RowAction(Icons.Rounded.Close, "Cancel", Modifier.weight(1f), onCancel, danger = true)
                }
                item.isFailed -> {
                    RowAction(Icons.Rounded.Refresh, "Retry", Modifier.weight(1f), onRetry, accent = true)
                    RowAction(Icons.Rounded.Close, "Remove", Modifier.weight(1f), onCancel, danger = true)
                }
                item.isComplete -> {
                    RowAction(Icons.Rounded.PlayArrow, "Play offline", Modifier.weight(1.5f), onPlay, accent = true)
                    RowAction(Icons.Rounded.DeleteOutline, "Delete", Modifier.weight(1f), onDelete, danger = true)
                }
            }
        }
    }
}

@Composable
private fun DownloadsSeriesDetail(
    vm: MainViewModel,
    title: String,
    poster: String?,
    episodes: List<DownloadItem>,
    onBack: () -> Unit,
) {
    val palette = LocalMoviyanPalette.current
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
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Eyebrow("Downloaded series", color = palette.accent)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        title,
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
        items(episodes, key = { it.entity.id }) { item ->
            DownloadRow(
                item = item,
                heading = episodeLabel(item),
                showEpisodeInMeta = false,
                onPause = { vm.pauseDownload(item.entity.id) },
                onResume = { vm.resumeDownload(item.entity.id) },
                onRetry = { vm.retryDownload(item.entity.id) },
                onCancel = { vm.cancelDownload(item.entity.id) },
                onDelete = { vm.deleteDownload(item.entity.id) },
                onPlay = { vm.playDownloaded(item) },
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun DownloadSeriesRow(group: DownloadListItem.Series, onClick: () -> Unit) {
    val palette = LocalMoviyanPalette.current
    val shape = RoundedCornerShape(16.dp)
    val episodes = group.episodes
    val totalBytes = episodes.sumOf { item ->
        item.liveTotal.takeIf { it > 0 } ?: item.entity.totalBytes
    }
    val ready = episodes.count { it.isComplete }
    val busy = episodes.count { it.isActive }
    val paused = episodes.count { it.isPaused || it.isFailed }
    val status = buildList {
        if (ready > 0) add("$ready ready offline")
        if (busy > 0) add("$busy downloading")
        if (paused > 0) add("$paused paused")
    }.joinToString(" · ").ifBlank { "${episodes.size} episodes" }
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f))
                .border(1.dp, MaterialTheme.colorScheme.border, shape)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(width = 56.dp, height = 80.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                if (!group.poster.isNullOrBlank()) {
                    AsyncImage(
                        model = group.poster,
                        contentDescription = group.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        "${episodes.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    group.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    buildList {
                        add("${episodes.size} episodes")
                        if (totalBytes > 0) add(formatBytes(totalBytes))
                    }.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    status,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (ready == episodes.size) palette.accent
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private sealed interface DownloadListItem {
    data class Movie(val item: DownloadItem) : DownloadListItem
    data class Series(
        val key: String,
        val title: String,
        val poster: String?,
        val episodes: List<DownloadItem>,
    ) : DownloadListItem
}

private val EpisodeOrder = compareBy<DownloadItem> { it.entity.season }
    .thenBy { it.entity.episode }
    .thenByDescending { it.entity.quality.orEmpty() }

private fun DownloadItem.isSeriesEpisode(): Boolean =
    entity.season > 0 || entity.episode > 0

private fun DownloadItem.seriesKey(): String =
    entity.mediaKey.ifBlank { "${entity.provider}:${entity.title}" }

private fun episodeLabel(item: DownloadItem): String {
    val e = item.entity
    return if (e.season > 0) "S${e.season}E${e.episode}" else e.title
}

private fun groupDownloads(items: List<DownloadItem>): List<DownloadListItem> {
    val seenSeries = mutableSetOf<String>()
    val out = mutableListOf<DownloadListItem>()
    items.forEach { item ->
        if (!item.isSeriesEpisode()) {
            out.add(DownloadListItem.Movie(item))
            return@forEach
        }
        val key = item.seriesKey()
        if (seenSeries.add(key)) {
            val episodes = items
                .filter { it.isSeriesEpisode() && it.seriesKey() == key }
                .sortedWith(EpisodeOrder)
            out.add(
                DownloadListItem.Series(
                    key = key,
                    title = item.entity.title,
                    poster = item.entity.poster,
                    episodes = episodes,
                )
            )
        }
    }
    return out
}

@Composable
private fun ProgressBar(progress: Float) {
    val palette = LocalMoviyanPalette.current
    val width by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(420),
        label = "downloadProgress",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f))
    ) {
        Box(
            Modifier
                .fillMaxWidth(width)
                .height(4.dp)
                .clip(CircleShape)
                .background(palette.accent)
        )
    }
}

@Composable
private fun RowAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    accent: Boolean = false,
    danger: Boolean = false,
) {
    val palette = LocalMoviyanPalette.current
    val tint = when {
        accent -> palette.onAccent
        danger -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Pressable(onClick = onClick, modifier = modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(
                    when {
                        accent -> palette.accent
                        danger -> MaterialTheme.colorScheme.error.copy(alpha = 0.07f)
                        else -> MaterialTheme.colorScheme.surface
                    }
                )
                .border(
                    1.dp,
                    if (accent) Color.Transparent else MaterialTheme.colorScheme.border,
                    RoundedCornerShape(10.dp),
                )
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
        }
    }
}

/* ------------------------------------------------------------------ */

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 MB"
    val gb = bytes / 1_073_741_824.0
    if (gb >= 1.0) return String.format(Locale.US, "%.2f GB", gb)
    val mb = bytes / 1_048_576.0
    if (mb >= 1.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.0f KB", bytes / 1024.0)
}

private fun formatSpeed(bytesPerSecond: Long): String {
    val mb = bytesPerSecond / 1_048_576.0
    return if (mb >= 1.0) String.format(Locale.US, "%.1f MB/s", mb)
    else String.format(Locale.US, "%.0f KB/s", bytesPerSecond / 1024.0)
}

private fun formatEta(seconds: Long): String {
    if (seconds <= 0) return "0s"
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return when {
        h > 0 -> "${h}h ${m}m"
        m > 0 -> "${m}m ${s}s"
        else -> "${s}s"
    }
}
