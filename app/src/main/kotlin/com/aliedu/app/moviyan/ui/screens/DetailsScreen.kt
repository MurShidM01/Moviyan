package com.aliedu.app.moviyan.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aliedu.app.moviyan.core.ErrorText
import com.aliedu.app.moviyan.core.Text as TextKit
import com.aliedu.app.moviyan.data.model.AudioTrack
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.MediaId
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.ReleaseBundle
import com.aliedu.app.moviyan.data.model.formatSize
import com.aliedu.app.moviyan.data.model.isStreamOnly
import com.aliedu.app.moviyan.data.prefs.ResumeEntry
import com.aliedu.app.moviyan.ui.components.DownloadSheet
import com.aliedu.app.moviyan.ui.components.AccentDot
import com.aliedu.app.moviyan.ui.components.CircleAction
import com.aliedu.app.moviyan.ui.components.ErrorState
import com.aliedu.app.moviyan.ui.components.Eyebrow
import com.aliedu.app.moviyan.ui.components.Hairline
import com.aliedu.app.moviyan.ui.components.LabelValue
import com.aliedu.app.moviyan.ui.components.MiniPlayer
import com.aliedu.app.moviyan.ui.components.NoticeBanner
import com.aliedu.app.moviyan.ui.components.PosterCard
import com.aliedu.app.moviyan.ui.components.Pressable
import com.aliedu.app.moviyan.ui.components.SectionHead
import com.aliedu.app.moviyan.ui.components.SelectChip
import com.aliedu.app.moviyan.ui.components.SkeletonBox
import com.aliedu.app.moviyan.ui.components.qualityLabel
import com.aliedu.app.moviyan.ui.state.Loadable
import com.aliedu.app.moviyan.ui.state.MainViewModel
import com.aliedu.app.moviyan.ui.theme.FabShape
import com.aliedu.app.moviyan.ui.theme.LocalMoviyanPalette
import com.aliedu.app.moviyan.ui.theme.border
import com.aliedu.app.moviyan.ui.theme.onAccent
import java.util.Locale

@Composable
fun DetailsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpen: (CatalogItem) -> Unit,
    onSwitchAudio: (MediaId) -> Unit,
) {
    val state = vm.details
    val prefs by vm.prefs.collectAsStateWithLifecycle()

    when (state) {
        Loadable.Idle, Loadable.Loading -> DetailsSkeleton(onBack)
        is Loadable.Failed -> Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.padding(start = 8.dp, top = 4.dp)) {
                CircleAction(
                    icon = Icons.Rounded.ArrowBack,
                    onClick = onBack,
                    size = 42.dp,
                    iconSize = 19.dp,
                    contentDescription = "Back",
                )
            }
            Spacer(Modifier.weight(1f))
            ErrorState(state.message, onRetry = { vm.retryDetails() })
            Spacer(Modifier.weight(1f))
        }
        is Loadable.Ready -> {
            val d = state.value
            val favorite = prefs.favorites.any { it.id.key == d.id.key }
            var expanded by remember(d.id.key) { mutableStateOf(false) }
            var downloadSheet by remember(d.id.key) { mutableStateOf(false) }
            BackHandler(enabled = downloadSheet) { downloadSheet = false }
            var resourcesOpen by remember(d.id.key) { mutableStateOf(false) }
            var audioFilter by remember(d.id.key) { mutableStateOf<String?>(null) }

            val bundle = (vm.releases as? Loadable.Ready<ReleaseBundle>)?.value
            val resume = vm.resumePoint?.takeIf { it.durationMs > 0 && it.positionMs > 8_000 }
            val season = d.seasons.firstOrNull { it.number == vm.selectedSeason } ?: d.seasons.firstOrNull()
            val hasReleases = !bundle?.releases.isNullOrEmpty()
            val episodeSheet = d.isSeries && !season?.episodes.isNullOrEmpty()
            val downloadableReleases = bundle?.releases.orEmpty().filterNot { it.isStreamOnly }
            // A movie that only ships a DASH manifest cannot be saved, so the
            // Download action stays out of the way instead of opening an
            // unusable sheet.
            val canDownload = if (episodeSheet) hasReleases else downloadableReleases.isNotEmpty()
            val loadingSources = vm.releases is Loadable.Idle || vm.releases is Loadable.Loading
            val sourcesFailed = vm.releases is Loadable.Failed

            val watch: () -> Unit = {
                val best = bundle?.let { vm.bestRelease(it) }
                when {
                    best != null -> vm.play(d, best, resume = resume != null)
                    // With nothing to play the button becomes the retry.
                    sourcesFailed -> vm.loadReleases(d, vm.selectedSeason, vm.selectedEpisode)
                }
            }

            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 136.dp),
                ) {
                    item {
                        // Every source gets a moving picture here: the trailer
                        // when it has one, otherwise the title itself resolved
                        // in the background.
                        val trailer = d.trailerUrl?.takeIf { it.isNotBlank() }
                        val preview = vm.previewSource
                        MiniPlayer(
                            url = trailer ?: preview?.url,
                            headers = if (trailer == null) preview?.headers.orEmpty() else emptyList(),
                            badge = if (trailer == null) "PREVIEW" else "TRAILER",
                            startAt = if (trailer == null) resume?.positionMs ?: 0L else 0L,
                            poster = d.poster,
                            title = d.title,
                            favorite = favorite,
                            onBack = onBack,
                            onFavorite = { vm.toggleFavorite(vm.toCatalog(d)) },
                            onWatch = watch,
                        )
                    }

                    item { TitleBlock(d, resume) }

                    item {
                        ActionRow(
                            favorite = favorite,
                            busy = vm.resolvingRelease != null || loadingSources,
                            enabled = hasReleases || sourcesFailed,
                            label = if (sourcesFailed) "Try again" else "Watch now",
                            icon = if (sourcesFailed) Icons.Rounded.Refresh else Icons.Rounded.PlayArrow,
                            onWatch = watch,
                            onFavorite = { vm.toggleFavorite(vm.toCatalog(d)) },
                        )
                    }

                    if (!d.description.isNullOrBlank()) {
                        item {
                            OverviewBlock(d.description, expanded) { expanded = !expanded }
                        }
                    }

                    item { InfoBlock(d) }

                    if (d.isSeries && d.seasons.isNotEmpty()) {
                        item { EpisodeBlock(vm, d) }
                    }

                    item {
                        ResourcesBlock(
                            vm = vm,
                            d = d,
                            expanded = resourcesOpen,
                            onToggle = { resourcesOpen = !resourcesOpen },
                            onSwitchAudio = onSwitchAudio,
                            audioFilter = audioFilter,
                            onAudioFilter = { audioFilter = it },
                        )
                    }

                    item { ForYouBlock(vm, onOpen) }
                }

                Column(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    vm.resolveError?.let { message ->
                        ResolveErrorNotice(
                            message = message,
                            canRetry = vm.canRetryResolve,
                            onRetry = { vm.retryResolve() },
                            onDismiss = { vm.dismissResolveError() },
                        )
                    }
                    vm.downloadNotice?.let { notice ->
                        NoticeBanner(
                            notice = notice,
                            onDismiss = { vm.dismissDownloadNotice() },
                        )
                    }
                }

                if (hasReleases && canDownload) {
                    ExtendedFloatingActionButton(
                        onClick = { downloadSheet = true },
                        icon = {
                            Icon(
                                Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        text = {
                            Text(
                                "Download",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 20.dp),
                        shape = FabShape,
                        containerColor = LocalMoviyanPalette.current.accent,
                        contentColor = LocalMoviyanPalette.current.onAccent,
                    )
                }

                if (downloadSheet) {
                    DownloadSheet(
                        heading = d.title,
                        isSeries = episodeSheet,
                        season = vm.selectedSeason,
                        episodes = season?.episodes?.map { it.number }.orEmpty(),
                        currentEpisode = vm.selectedEpisode,
                        // Stream-only manifests are kept in the list and
                        // marked "Stream only" so a title that cannot be saved
                        // explains itself instead of showing an empty sheet.
                        releases = bundle?.releases.orEmpty(),
                        busy = vm.downloadBusy,
                        onDismiss = { downloadSheet = false },
                        onDownloadReleases = {
                            vm.downloadReleases(d, it)
                            downloadSheet = false
                        },
                        onDownloadEpisodes = { s, eps, qualities ->
                            vm.downloadEpisodes(d, s, eps, qualities)
                            downloadSheet = false
                        },
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */

@Composable
private fun TitleBlock(d: MediaDetails, resume: ResumeEntry?) {
    val palette = LocalMoviyanPalette.current
    Column(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccentDot(5.dp, palette.accent)
            Spacer(Modifier.width(6.dp))
            Text(
                if (d.isSeries) "SERIES" else "FILM",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            d.rating?.let { rating ->
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Rounded.Star, null, tint = palette.accent, modifier = Modifier.size(11.dp))
                Spacer(Modifier.width(3.dp))
                Text(
                    rating,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            d.title,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        val parts = buildList {
            d.year?.let { add(it) }
            d.duration?.let { add(it) }
            if (d.seasons.isNotEmpty()) {
                add(if (d.seasons.size == 1) "1 season" else "${d.seasons.size} seasons")
            }
            d.genres.take(3).forEach { add(it) }
        }
        if (parts.isNotEmpty()) {
            Text(
                parts.joinToString("  ·  "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (resume != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Resume from ${positionText(resume.positionMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent,
            )
        }
    }
}

@Composable
private fun OverviewBlock(description: String, expanded: Boolean, onToggle: () -> Unit) {
    var hasOverflow by remember(description) { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp)) {
        Eyebrow("Overview", color = LocalMoviyanPalette.current.accent)
        Spacer(Modifier.height(8.dp))
        Text(
            description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result ->
                if (!expanded) hasOverflow = result.hasVisualOverflow
            },
            modifier = Modifier.animateContentSize(),
        )
        if (hasOverflow || expanded) {
            Spacer(Modifier.height(2.dp))
            Text(
                if (expanded) "Show less" else "Read more",
                style = MaterialTheme.typography.labelMedium,
                color = LocalMoviyanPalette.current.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClick = onToggle)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun ActionRow(
    favorite: Boolean,
    busy: Boolean,
    enabled: Boolean,
    label: String,
    icon: ImageVector,
    onWatch: () -> Unit,
    onFavorite: () -> Unit,
) {
    val palette = LocalMoviyanPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier
                .weight(1f)
                .height(52.dp)
                .clip(FabShape)
                .background(if (enabled) palette.accent else palette.accent.copy(alpha = 0.35f))
                .clickable(enabled = enabled && !busy, role = Role.Button, onClick = onWatch)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = palette.onAccent,
                )
            } else {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = palette.onAccent,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.onAccent,
                )
            }
        }
        Row(
            Modifier
                .height(52.dp)
                .clip(FabShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                .clickable(role = Role.Button, onClick = onFavorite)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (favorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                contentDescription = null,
                tint = if (favorite) palette.accent else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                if (favorite) "In my list" else "My list",
                style = MaterialTheme.typography.labelLarge,
                color = if (favorite) palette.accent else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun InfoBlock(d: MediaDetails) {
    val entries = buildList {
        add("Type" to if (d.isSeries) "Series" else "Film")
        d.year?.let { add("Year" to it) }
        d.duration?.let { add("Runtime" to it) }
        if (d.genres.isNotEmpty()) add("Genres" to d.genres.joinToString(", "))
        d.director?.let { add("Director" to it) }
        d.stars?.let { add("Cast" to it) }
        d.audios?.let { add("Audio" to it) }
        if (d.audios == null && d.dubs.isNotEmpty()) {
            add("Audio" to d.dubs.joinToString(", ") { it.label.ifBlank { it.language } })
        }
        d.prints?.let { add("Print" to it) }
    }
    Column(Modifier.padding(horizontal = 20.dp)) {
        Hairline()
        Spacer(Modifier.height(12.dp))
        Eyebrow("Info", color = LocalMoviyanPalette.current.accent)
        Spacer(Modifier.height(4.dp))
        entries.forEach { (label, value) -> LabelValue(label, value) }
        Spacer(Modifier.height(6.dp))
        Hairline()
    }
}

/* ------------------------------------------------------------------ */

@Composable
private fun ResourcesBlock(
    vm: MainViewModel,
    d: MediaDetails,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSwitchAudio: (MediaId) -> Unit,
    audioFilter: String?,
    onAudioFilter: (String?) -> Unit,
) {
    val palette = LocalMoviyanPalette.current
    val state = vm.releases
    val releases = (state as? Loadable.Ready)?.value?.releases.orEmpty()
    // Every source names the language it ships, so the panel can offer the
    // same "Select audio" step even when the provider has no dub list of its
    // own. Picking one narrows the list to the sources that carry it.
    val languages = remember(releases) {
        releases.mapNotNull { it.language?.takeIf(String::isNotBlank) }.distinct()
    }
    // Switching to an episode whose sources no longer carry the chosen
    // language must not leave the list filtered with no chip to clear it.
    LaunchedEffect(languages) {
        if (audioFilter != null && audioFilter !in languages) onAudioFilter(null)
    }
    val visible = if (audioFilter == null) releases else releases.filter { it.language == audioFilter }

    val sourcesFailed = state is Loadable.Failed
    val summary = when (state) {
        Loadable.Idle -> "Checking for sources"
        Loadable.Loading -> "Finding sources"
        is Loadable.Failed -> "Tap to retry"
        is Loadable.Ready -> when {
            releases.isEmpty() -> "No sources yet"
            audioFilter != null -> "${visible.size} of ${releases.size} sources"
            releases.size == 1 -> "1 source available"
            else -> "${releases.size} sources available"
        }
    }

    Column(Modifier.padding(vertical = 6.dp)) {
        Row(
            Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .clickable(role = Role.Button) {
                    if (sourcesFailed) {
                        vm.loadReleases(d, vm.selectedSeason, vm.selectedEpisode)
                        if (!expanded) onToggle()
                    } else {
                        onToggle()
                    }
                }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Layers,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text("Resources", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(2.dp))
                Text(
                    summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Hide sources" else "Show sources",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Column(
                Modifier.padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Dubbed subjects are separate entries on MovieBox, so the
                // picker simply re-opens the same title with the chosen audio.
                when {
                    d.dubs.size > 1 -> AudioPicker(
                        dubs = d.dubs,
                        currentId = d.id.value,
                        onSelect = { dub ->
                            if (dub.subjectId != d.id.value) {
                                onSwitchAudio(MediaId(d.id.provider, dub.subjectId))
                            }
                        },
                    )

                    languages.size > 1 -> AudioFilter(
                        languages = languages,
                        selected = audioFilter,
                        onSelect = onAudioFilter,
                    )

                    // A single language still gets a label, so the panel never
                    // looks like it failed to read the audio.
                    languages.size == 1 -> AudioSummary(languages.first())

                    // Sources that cannot switch audio still list the languages
                    // they ship, so the panel looks the same everywhere.
                    else -> d.audios?.takeIf { it.isNotBlank() }?.let { AudioSummary(it) }
                }
                when (state) {
                    Loadable.Idle, Loadable.Loading -> Row(
                        Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = palette.accent,
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            "Finding sources",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    is Loadable.Failed -> ErrorState(state.message) {
                        vm.loadReleases(d, vm.selectedSeason, vm.selectedEpisode)
                    }
                    is Loadable.Ready -> Column(
                        Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (releases.isEmpty()) {
                            Text(
                                "No playable sources for this title yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 6.dp),
                            )
                        } else if (visible.isEmpty()) {
                            Text(
                                "No source carries ${audioFilter.orEmpty()} audio.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 6.dp),
                            )
                        }
                        visible.take(24).forEach { release ->
                            SourceRow(
                                release = release,
                                resolving = vm.resolvingRelease?.let {
                                    it.key == release.key
                                } == true,
                                onPlay = { vm.play(d, release) },
                            )
                        }
                        if (state.value.failures.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            state.value.failures.take(3).forEach { failure ->
                                Text(
                                    "${failure.provider.short} · ${ErrorText.short(failure.message)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioPicker(
    dubs: List<AudioTrack>,
    currentId: String,
    onSelect: (AudioTrack) -> Unit,
) {
    val palette = LocalMoviyanPalette.current
    Column(Modifier.padding(horizontal = 20.dp)) {
        Eyebrow("Select audio", color = palette.accent)
        Spacer(Modifier.height(10.dp))
        dubs.chunked(2).forEachIndexed { rowIndex, row ->
            if (rowIndex > 0) Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { dub ->
                    val selected = dub.subjectId == currentId
                    Box(
                        Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) palette.accent.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                            .selectable(
                                selected = selected,
                                enabled = !selected,
                                role = Role.RadioButton,
                                onClick = { onSelect(dub) },
                            )
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            dub.language,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) palette.accent
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AudioFilter(
    languages: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    val palette = LocalMoviyanPalette.current
    Column(Modifier.padding(horizontal = 20.dp)) {
        Eyebrow("Select audio", color = palette.accent)
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AudioChip("All", selected == null) { onSelect(null) }
            languages.forEach { language ->
                AudioChip(language, selected == language) { onSelect(language) }
            }
        }
    }
}

@Composable
private fun AudioChip(
    text: String,
    selected: Boolean,
    onClick: (() -> Unit)? = null,
) {
    val palette = LocalMoviyanPalette.current
    Box(
        Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) palette.accent
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            )
            .then(
                if (onClick == null) Modifier
                else Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) palette.onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AudioSummary(audios: String) {
    val palette = LocalMoviyanPalette.current
    val names = audios.split(',', '/', '+', '&')
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
    if (names.isEmpty()) return

    Column(Modifier.padding(horizontal = 20.dp)) {
        Eyebrow("Audio", color = palette.accent)
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            names.forEach { name -> AudioChip(name, selected = false) }
        }
    }
}

@Composable
private fun ResolveErrorNotice(
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f))
            .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.32f), shape)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Text(
            message,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canRetry) {
                Box(
                    Modifier
                        .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onRetry),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Retry",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Box(
                Modifier
                    .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Dismiss",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ForYouBlock(vm: MainViewModel, onOpen: (CatalogItem) -> Unit) {
    val items = (vm.recommendations as? Loadable.Ready)?.value.orEmpty()
    if (items.isEmpty()) return

    Column(Modifier.padding(top = 8.dp)) {
        SectionHead(
            title = "For You",
            meta = if (items.size == 1) "1 title picked for you" else "${items.size} titles picked for you",
        )
        // Same three-column rhythm as the "More movies" grid on Home, so the
        // page scrolls down instead of trapping a sideways carousel.
        items.chunked(3).forEach { chunk ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                chunk.forEach { item ->
                    PosterCard(
                        item = item,
                        onClick = { onOpen(item) },
                        modifier = Modifier.weight(1f),
                        fillWidth = true,
                    )
                }
                repeat(3 - chunk.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

/* ------------------------------------------------------------------ */

/** 24:13 for short films, 1:02:11 for long ones. */
private fun positionText(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpisodeBlock(vm: MainViewModel, d: MediaDetails) {
    val palette = LocalMoviyanPalette.current
    val season = d.seasons.firstOrNull { it.number == vm.selectedSeason } ?: d.seasons.first()

    Column(Modifier.padding(top = 22.dp)) {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Episodes", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Text(
                "${season.episodes.size} in season ${season.number}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))

        if (d.seasons.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                items(d.seasons) { s ->
                    SelectChip(
                        text = "Season ${s.number}",
                        selected = s.number == vm.selectedSeason,
                        onClick = {
                            vm.selectEpisode(s.number, s.episodes.firstOrNull()?.number ?: 1)
                        },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        FlowRow(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
            maxItemsInEachRow = 7,
        ) {
            season.episodes.forEach { ep ->
                val selected = vm.selectedEpisode == ep.number
                Box(
                    Modifier
                        .size(width = 42.dp, height = 40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            if (selected) palette.accent
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                        .border(
                            1.dp,
                            if (selected) Color.Transparent else MaterialTheme.colorScheme.border,
                            RoundedCornerShape(11.dp),
                        )
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { vm.selectEpisode(season.number, ep.number) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        ep.number.toString(),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (selected) palette.onAccent else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceRow(
    release: Release,
    resolving: Boolean,
    onPlay: () -> Unit,
) {
    val palette = LocalMoviyanPalette.current
    val shape = RoundedCornerShape(15.dp)
    Pressable(onClick = onPlay) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
                .border(1.dp, MaterialTheme.colorScheme.border, shape)
                .padding(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(width = 46.dp, height = 44.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(palette.accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                if (resolving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = palette.accent,
                    )
                } else {
                    Text(
                        qualityLabel(release),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.accent,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                // Long file names glide past instead of being cut with an
                // ellipsis, so the whole quality and codec stay readable.
                Text(
                    TextKit.prettyName(release.filename),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                )
                Spacer(Modifier.height(3.dp))
                val meta = buildList {
                    release.codec?.let { add(it) }
                    release.language?.let { add(it) }
                    formatSize(release.sizeBytes)?.let { add(it) }
                    if (release.isStreamOnly) add("Stream only")
                    add(release.sourceLabel)
                }.joinToString(" · ")
                Text(
                    meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Structure placeholder that matches the details layout while it loads. */
@Composable
private fun DetailsSkeleton(onBack: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SkeletonBox(Modifier.fillMaxWidth().height(211.dp), 0.dp)
            Spacer(Modifier.height(18.dp))
            Column(Modifier.padding(horizontal = 20.dp)) {
                SkeletonBox(Modifier.fillMaxWidth(0.72f).height(26.dp), 8.dp)
                Spacer(Modifier.height(12.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.55f).height(11.dp), 5.dp)
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SkeletonBox(Modifier.weight(1f).height(52.dp), 14.dp)
                    SkeletonBox(Modifier.width(116.dp).height(52.dp), 14.dp)
                }
                Spacer(Modifier.height(22.dp))
                SkeletonBox(Modifier.fillMaxWidth().height(11.dp), 5.dp)
                Spacer(Modifier.height(7.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.92f).height(11.dp), 5.dp)
                Spacer(Modifier.height(7.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.6f).height(11.dp), 5.dp)
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CircleAction(Icons.Rounded.ArrowBack, onBack, size = 40.dp, iconSize = 18.dp, contentDescription = "Back")
        }
    }
}
