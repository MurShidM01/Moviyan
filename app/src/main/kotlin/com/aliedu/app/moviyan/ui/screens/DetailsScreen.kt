package com.aliedu.app.moviyan.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.aliedu.app.moviyan.core.ErrorText
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.ReleaseBundle
import com.aliedu.app.moviyan.data.model.formatSize
import com.aliedu.app.moviyan.ui.state.Loadable
import com.aliedu.app.moviyan.ui.state.MainViewModel
import com.aliedu.app.moviyan.ui.components.AccentButton
import com.aliedu.app.moviyan.ui.components.AccentDot
import com.aliedu.app.moviyan.ui.components.CircleAction
import com.aliedu.app.moviyan.ui.components.ErrorState
import com.aliedu.app.moviyan.ui.components.Eyebrow
import com.aliedu.app.moviyan.ui.components.Hairline
import com.aliedu.app.moviyan.ui.components.LabelValue
import com.aliedu.app.moviyan.ui.components.LoadingState
import com.aliedu.app.moviyan.ui.components.SkeletonBox
import com.aliedu.app.moviyan.ui.components.MetaChip
import com.aliedu.app.moviyan.ui.components.Pressable
import com.aliedu.app.moviyan.ui.components.SelectChip
import com.aliedu.app.moviyan.ui.theme.LocalMoviyanPalette
import com.aliedu.app.moviyan.ui.theme.border
import com.aliedu.app.moviyan.ui.theme.onAccent

@Composable
fun DetailsScreen(vm: MainViewModel, onBack: () -> Unit) {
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

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                item { Backdrop(d, favorite, onBack) { vm.toggleFavorite(vm.toCatalog(d)) } }

                item {
                    Row(
                        Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AccentButton(
                            text = if (vm.resolvingRelease != null) "Resolving" else "Play now",
                            icon = Icons.Rounded.PlayArrow,
                            loading = vm.resolvingRelease != null,
                            onClick = {
                                val bundle = (vm.releases as? Loadable.Ready<ReleaseBundle>)?.value
                                bundle?.let { vm.bestRelease(it) }?.let { vm.play(d, it) }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(10.dp))
                        CircleAction(
                            icon = if (favorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            onClick = { vm.toggleFavorite(vm.toCatalog(d)) },
                            size = 46.dp,
                            iconSize = 20.dp,
                            tint = if (favorite) LocalMoviyanPalette.current.accent else null,
                        )
                    }
                }

                if (!d.description.isNullOrBlank()) {
                    item {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Eyebrow("Overview", color = LocalMoviyanPalette.current.accent)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                d.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (expanded) Int.MAX_VALUE else 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .animateContentSize()
                                    .clickable { expanded = !expanded },
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (expanded) "Show less" else "Read more",
                                style = MaterialTheme.typography.labelMedium,
                                color = LocalMoviyanPalette.current.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { expanded = !expanded }
                                    .padding(vertical = 2.dp),
                            )
                            Spacer(Modifier.height(18.dp))
                        }
                    }
                }

                item { InfoBlock(d) }

                if (d.isSeries && d.seasons.isNotEmpty()) {
                    item { EpisodeBlock(vm, d) }
                }

                item { SourcesBlock(vm, d) }
            }
        }
    }
}

/* ------------------------------------------------------------------ */

@Composable
private fun Backdrop(d: MediaDetails, favorite: Boolean, onBack: () -> Unit, onFavorite: () -> Unit) {
    val palette = LocalMoviyanPalette.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(452.dp)
    ) {
        if (!d.poster.isNullOrBlank()) {
            AsyncImage(
                model = d.poster,
                contentDescription = d.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    // The poster dissolves into the page well before the title
                    // block, so the title can use the theme ink instead of
                    // fighting a bright poster with white text.
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.46f),
                        0.16f to Color.Black.copy(alpha = 0.24f),
                        0.30f to Color.Transparent,
                        0.44f to Color.Black.copy(alpha = 0.40f),
                        0.58f to MaterialTheme.colorScheme.background.copy(alpha = 0.86f),
                        0.66f to MaterialTheme.colorScheme.background,
                        1f to MaterialTheme.colorScheme.background,
                    )
                )
        )

        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CircleAction(
                Icons.Rounded.ArrowBack,
                onBack,
                size = 40.dp,
                tint = Color.White,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
            )
            CircleAction(
                if (favorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                onFavorite,
                size = 40.dp,
                tint = if (favorite) palette.accent else Color.White,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
            )
        }

        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 20.dp)
                .padding(bottom = 6.dp)
        ) {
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
                    Text(rating, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                val parts = buildList {
                    d.year?.let { add(it) }
                    d.duration?.let { add(it) }
                    if (d.seasons.isNotEmpty()) add("${d.seasons.size} seasons")
                    d.genres.take(2).forEach { add(it) }
                }
                parts.forEachIndexed { index, part ->
                    if (index > 0) {
                        Text(
                            "  ·  ",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        )
                    }
                    Text(
                        part,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun InfoBlock(d: MediaDetails) {
    val entries = buildList {
        d.director?.let { add("Director" to it) }
        d.stars?.let { add("Cast" to it) }
        d.audios?.let { add("Audio" to it) }
        d.prints?.let { add("Print" to it) }
    }
    if (entries.isEmpty()) return
    Column(Modifier.padding(horizontal = 20.dp)) {
        Hairline()
        Spacer(Modifier.height(6.dp))
        entries.forEach { (label, value) -> LabelValue(label, value) }
        Spacer(Modifier.height(6.dp))
        Hairline()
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
                        .clickable { vm.selectEpisode(season.number, ep.number) },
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
private fun SourcesBlock(vm: MainViewModel, d: MediaDetails) {
    val state = vm.releases
    Column(Modifier.padding(top = 24.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Sources", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            if (state is Loadable.Ready) {
                Text(
                    "${state.value.releases.size} available",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        when (state) {
            Loadable.Idle, Loadable.Loading -> LoadingState("Finding mirrors")
            is Loadable.Failed -> ErrorState(state.message) {
                vm.loadReleases(d, vm.selectedSeason, vm.selectedEpisode)
            }
            is Loadable.Ready -> {
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    vm.resolveError?.let { message ->
                        ErrorState(message) { vm.dismissResolveError() }
                    }
                    vm.downloadNotice?.let { notice ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(LocalMoviyanPalette.current.accent.copy(alpha = 0.10f))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Download,
                                null,
                                tint = LocalMoviyanPalette.current.accent,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                notice,
                                style = MaterialTheme.typography.labelMedium,
                                color = LocalMoviyanPalette.current.accent,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "Dismiss",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { vm.dismissDownloadNotice() }
                                    .padding(4.dp),
                            )
                        }
                    }
                    state.value.releases.take(24).forEachIndexed { index, release ->
                        SourceRow(
                            index = index,
                            release = release,
                            resolving = vm.resolvingRelease?.let {
                                it.resourceId == release.resourceId && it.filename == release.filename
                            } == true,
                            onPlay = { vm.play(d, release) },
                            onDownload = { vm.download(d, release) },
                        )
                    }
                    if (state.value.failures.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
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
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SourceRow(
    index: Int,
    release: Release,
    resolving: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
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
                    .size(44.dp)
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
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            release.quality?.replace("p", "") ?: "HD",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.accent,
                        )
                        Text(
                            "P",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent.copy(alpha = 0.6f),
                        )
                    }
                }
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    release.filename,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                val meta = buildList {
                    release.codec?.let { add(it) }
                    release.language?.let { add(it) }
                    formatSize(release.sizeBytes)?.let { add(it) }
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
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.border, CircleShape)
                    .clickable(onClick = onDownload),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Download,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.border, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp),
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
            SkeletonBox(Modifier.fillMaxWidth().height(420.dp), 0.dp)
            Spacer(Modifier.height(18.dp))
            Column(Modifier.padding(horizontal = 20.dp)) {
                SkeletonBox(Modifier.fillMaxWidth(0.72f).height(26.dp), 8.dp)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { SkeletonBox(Modifier.width(64.dp).height(24.dp), 50.dp) }
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SkeletonBox(Modifier.weight(1f).height(46.dp), 14.dp)
                    SkeletonBox(Modifier.width(46.dp).height(46.dp), 50.dp)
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
            CircleAction(Icons.Rounded.ArrowBack, onBack, size = 40.dp, iconSize = 18.dp)
        }
    }
}
