package com.aliedu.app.moviyan.ui.screens

import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.aliedu.app.moviyan.data.prefs.HistoryEntry
import com.aliedu.app.moviyan.data.prefs.Prefs
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.core.AdultContent
import com.aliedu.app.moviyan.data.model.HomeRow
import com.aliedu.app.moviyan.data.model.MediaType
import com.aliedu.app.moviyan.ui.state.Loadable
import com.aliedu.app.moviyan.ui.state.MainViewModel
import com.aliedu.app.moviyan.ui.components.AccentButton
import com.aliedu.app.moviyan.ui.components.AccentDot
import com.aliedu.app.moviyan.ui.components.ErrorState
import com.aliedu.app.moviyan.ui.components.GhostButton
import com.aliedu.app.moviyan.ui.components.SkeletonBox
import com.aliedu.app.moviyan.ui.components.FamilyMask
import com.aliedu.app.moviyan.ui.components.LocalFamilyBlockedNotice
import com.aliedu.app.moviyan.ui.components.LocalFamilyMode
import com.aliedu.app.moviyan.ui.components.PosterCard
import com.aliedu.app.moviyan.ui.components.SectionHead
import com.aliedu.app.moviyan.ui.components.WideCard
import com.aliedu.app.moviyan.ui.theme.FabShape
import com.aliedu.app.moviyan.ui.theme.LocalMoviyanPalette
import com.aliedu.app.moviyan.ui.theme.border
import com.aliedu.app.moviyan.ui.theme.onAccent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: MainViewModel,
    prefs: Prefs,
    onOpen: (CatalogItem) -> Unit,
    onPlayNow: (CatalogItem) -> Unit,
    onSearch: () -> Unit,
    onHistory: (HistoryEntry) -> Unit,
) {
    LaunchedEffect(Unit) { vm.loadHome() }

    val listState = rememberLazyListState()
    // Ask for the next page once the last few rows are in view. The view-model
    // ignores duplicate calls, so this may safely fire on every scroll frame.
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (last, total) ->
                if (total > 0 && last >= total - 3) vm.loadMoreHome()
            }
    }

    val palette = LocalMoviyanPalette.current
    val state = vm.home
    val rows = (state as? Loadable.Ready)?.value.orEmpty()
    // The hero carousel highlights the newest arrivals: the "New Releases"
    // shelf (and any shelf whose title says the same thing) is the source, so
    // the sliding cards always show recent movies instead of a flat mix.
    val featured = rows
        .filter { it.title.equals("New Releases", ignoreCase = true) }
        .flatMap { it.items }
        .distinctBy { "${it.type}:${it.title.trim().lowercase()}:${it.year.orEmpty()}" }
        .take(7)
        // Fall back to the old behaviour when no "New Releases" shelf is present,
        // so the carousel never disappears if the provider layout changes.
        .ifEmpty {
            rows.flatMap { it.items }
                .distinctBy { "${it.type}:${it.title.trim().lowercase()}:${it.year.orEmpty()}" }
                .take(7)
        }
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to MaterialTheme.colorScheme.surface,
                    0.28f to MaterialTheme.colorScheme.background,
                )
            )
    ) {
        PullToRefreshBox(
            isRefreshing = vm.homeRefreshing,
            onRefresh = { vm.loadHome(true) },
            modifier = Modifier.fillMaxSize(),
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 140.dp),
        ) {
            item { HomeTopBar() }

            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        buildAnnotatedString {
                            append("Watch\nsomething ")
                            withStyle(SpanStyle(color = palette.accent)) { append("good.") }
                        },
                        style = MaterialTheme.typography.displayMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Every provider. One quiet place to press play.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(18.dp))
                    SearchTeaser(onSearch)
                }
            }

            if (featured.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(22.dp))
                    HeroCarousel(featured, onOpen, onPlayNow)
                }
            }

            val continueWatching = prefs.history.distinctBy { it.details.id.key }.take(12)
            if (continueWatching.isNotEmpty()) {
                item {
                    SectionHead(
                        index = "01",
                        title = "Keep watching",
                        meta = "${continueWatching.size} in progress",
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(continueWatching, key = { it.details.id.key }) { entry ->
                            WideCard(
                                title = entry.details.title,
                                subtitle = if (entry.season > 0) "S${entry.season} · E${entry.episode}" else null,
                                poster = entry.details.poster,
                                progress = entry.progress,
                                onClick = { onHistory(entry) },
                                details = entry.details,
                            )
                        }
                    }
                }
            }

            if (rows.isNotEmpty()) {
                itemsIndexed(
                    rows,
                    key = { index, row -> "$index:${row.title}" },
                ) { index, row ->
                    HomeRowSection(
                        row = row,
                        index = (index + if (prefs.history.isEmpty()) 1 else 2)
                            .toString()
                            .padStart(2, '0'),
                        onOpen = onOpen,
                    )
                }
            }

            // Extra pages collect into one quiet grid under a single heading,
            // instead of repeating the same shelf names with a number attached.
            if (vm.homeMore.isNotEmpty()) {
                item {
                    SectionHead(
                        index = (rows.size + if (prefs.history.isEmpty()) 1 else 2)
                            .toString()
                            .padStart(2, '0'),
                        title = "More movies",
                        meta = "${vm.homeMore.size} titles",
                    )
                }
                items(
                    vm.homeMore.chunked(3),
                    key = { chunk -> chunk.first().id.key },
                ) { chunk ->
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
                        repeat(3 - chunk.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            when (state) {
                Loadable.Loading -> item { HomeSkeleton() }
                Loadable.Idle -> item { HomeSkeleton() }
                is Loadable.Failed -> item { ErrorState(state.message) { vm.loadHome(true) } }
                is Loadable.Ready -> Unit
            }

            if (rows.isNotEmpty() || vm.homeMore.isNotEmpty()) item { HomePagerFooter(vm) }

            item { Spacer(Modifier.height(26.dp)) }
        }
        }

        FloatingActionButton(
            onClick = onSearch,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 20.dp, bottom = 92.dp),
            shape = FabShape,
            containerColor = palette.accent,
            contentColor = palette.onAccent,
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = 8.dp,
                pressedElevation = 3.dp,
                focusedElevation = 8.dp,
                hoveredElevation = 10.dp,
            ),
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = "Search",
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/* ------------------------------------------------------------------ */

/**
 * Structure placeholder that mirrors the real home layout, so the first paint
 * does not jump when the providers answer.
 */
@Composable
private fun HomeSkeleton() {
    Column {
        Spacer(Modifier.height(22.dp))
        SkeletonBox(
            Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .height(430.dp),
            corner = 26.dp,
        )
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            repeat(5) { i ->
                SkeletonBox(Modifier.width(if (i == 0) 22.dp else 8.dp).height(2.dp), 1.dp)
            }
        }
        Spacer(Modifier.height(26.dp))

        repeat(2) { rowIndex ->
            Row(
                Modifier.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkeletonBox(Modifier.width(20.dp).height(9.dp), 4.dp)
                Spacer(Modifier.width(10.dp))
                SkeletonBox(Modifier.width((130 - rowIndex * 18).dp).height(13.dp), 6.dp)
                Spacer(Modifier.weight(1f))
                SkeletonBox(Modifier.width(46.dp).height(9.dp), 4.dp)
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(3) {
                    Column(Modifier.width(124.dp)) {
                        SkeletonBox(Modifier.fillMaxWidth().height(186.dp), 16.dp)
                        Spacer(Modifier.height(9.dp))
                        SkeletonBox(Modifier.fillMaxWidth(0.86f).height(11.dp), 5.dp)
                        Spacer(Modifier.height(5.dp))
                        SkeletonBox(Modifier.fillMaxWidth(0.5f).height(9.dp), 4.dp)
                    }
                }
            }
            Spacer(Modifier.height(26.dp))
        }
    }
}

/**
 * Quiet end-of-list marker: a spinner while the next page loads, a retry when
 * it failed, and a plain "caught up" line once the providers run dry.
 */
@Composable
private fun HomePagerFooter(vm: MainViewModel) {
    val palette = LocalMoviyanPalette.current
    when {
        vm.homeLoadingMore -> Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = palette.accent,
            )
        }

        vm.homeLoadMoreFailed -> Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Couldn't load more movies",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "Try again",
                style = MaterialTheme.typography.labelLarge,
                color = palette.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { vm.retryLoadMoreHome() }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
            )
        }

        vm.homeEndReached -> Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "You're all caught up",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HomeTopBar() {
    val palette = LocalMoviyanPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 16.dp, top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.accent),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(palette.onAccent))
            }
            Spacer(Modifier.width(9.dp))
            Text(
                "MOVIYAN",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun SearchTeaser(onSearch: () -> Unit) {
    val palette = LocalMoviyanPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .border(1.dp, MaterialTheme.colorScheme.border, RoundedCornerShape(15.dp))
            .clickable(role = Role.Button, onClick = onSearch)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Search,
            null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            "Search movies, series, anime",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(palette.accent.copy(alpha = 0.14f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text("GO", style = MaterialTheme.typography.labelSmall, color = palette.accent)
        }
    }
}

/* ------------------------------------------------------------------ */

@Composable
private fun HeroCarousel(
    items: List<CatalogItem>,
    onOpen: (CatalogItem) -> Unit,
    onPlayNow: (CatalogItem) -> Unit,
) {
    val palette = LocalMoviyanPalette.current
    val pager = rememberPagerState(pageCount = { items.size })

    LaunchedEffect(items.size) {
        if (items.size <= 1) return@LaunchedEffect
        while (true) {
            delay(7000)
            try {
                pager.animateScrollToPage((pager.currentPage + 1) % items.size, animationSpec = tween(750))
            } catch (cancel: CancellationException) {
                // A finger on the pager cancels the running animation. Only
                // stop when the screen itself is gone; otherwise keep rotating.
                if (!currentCoroutineContext().isActive) throw cancel
            }
        }
    }

    Column {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 20.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            HeroCard(items[page], onOpen, onPlayNow)
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                items.indices.forEach { index ->
                    val active = index == pager.currentPage
                    Box(
                        Modifier
                            .height(2.dp)
                            .width(if (active) 22.dp else 8.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) palette.accent
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)
                            )
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                "${(pager.currentPage + 1).toString().padStart(2, '0')} / ${items.size.toString().padStart(2, '0')}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HeroCard(
    item: CatalogItem,
    onOpen: (CatalogItem) -> Unit,
    onPlayNow: (CatalogItem) -> Unit,
) {
    val palette = LocalMoviyanPalette.current
    val shape = RoundedCornerShape(26.dp)
    val blocked = LocalFamilyMode.current && AdultContent.isAdult(item)
    val notice = LocalFamilyBlockedNotice.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(430.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.border, shape)
    ) {
        val art = item.backdrop ?: item.poster
        if (!art.isNullOrBlank()) {
            AsyncImage(
                model = art,
                contentDescription = if (blocked) null else item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (blocked) Modifier.blur(28.dp) else Modifier),
            )
        }
        if (blocked) FamilyMask()
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.30f),
                        0.34f to Color.Black.copy(alpha = 0.05f),
                        0.62f to Color.Black.copy(alpha = 0.62f),
                        1f to Color.Black.copy(alpha = 0.94f),
                    )
                )
        )

        // Top row: featured label + rating
        Row(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.42f))
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AccentDot(5.dp, palette.accent)
                Spacer(Modifier.width(6.dp))
                Text(
                    "NEW RELEASE",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                )
            }
            Spacer(Modifier.weight(1f))
            item.rating?.let { rating ->
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.42f))
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Star, null, tint = palette.accent, modifier = Modifier.size(11.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(rating, style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
        }

        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(20.dp)
        ) {
            Text(
                if (blocked) "Hidden by Family mode" else item.title,
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val parts = buildList {
                    add(if (item.type == MediaType.SERIES) "Series" else "Film")
                    item.year?.let { add(it) }
                    item.seasonCount?.takeIf { it > 0 }?.let { add("$it seasons") }
                }
                parts.forEachIndexed { i, part ->
                    if (i > 0) {
                        Text(
                            "  ·  ",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.42f),
                        )
                    }
                    Text(
                        part,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.78f),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccentButton(
                    "Play now",
                    Icons.Rounded.PlayArrow,
                    onClick = { if (blocked) notice(item.title) else onPlayNow(item) },
                )
                Spacer(Modifier.width(9.dp))
                GhostButton(
                    "Details",
                    onClick = { if (blocked) notice(item.title) else onOpen(item) },
                    tint = Color.White,
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ */

@Composable
private fun HomeRowSection(row: HomeRow, index: String, onOpen: (CatalogItem) -> Unit) {
    Column {
        SectionHead(
            index = index,
            title = row.title,
            meta = "${row.items.size} titles",
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(row.items, key = { it.id.key }) { item ->
                PosterCard(item, onClick = { onOpen(item) })
            }
        }
    }
}
