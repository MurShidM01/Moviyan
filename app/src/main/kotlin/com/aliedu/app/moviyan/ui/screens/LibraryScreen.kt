package com.aliedu.app.moviyan.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.aliedu.app.moviyan.data.prefs.HistoryEntry
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.ui.state.MainViewModel
import com.aliedu.app.moviyan.ui.components.EmptyState
import com.aliedu.app.moviyan.ui.components.Eyebrow
import com.aliedu.app.moviyan.ui.components.PosterCard
import com.aliedu.app.moviyan.ui.components.Pressable
import com.aliedu.app.moviyan.ui.components.SectionHead
import com.aliedu.app.moviyan.ui.components.Segmented
import com.aliedu.app.moviyan.ui.theme.LocalMoviyanPalette
import com.aliedu.app.moviyan.ui.theme.border
import com.aliedu.app.moviyan.ui.theme.onAccent

@Composable
fun LibraryScreen(
    vm: MainViewModel,
    onOpen: (CatalogItem) -> Unit,
    onHistory: (HistoryEntry) -> Unit,
) {
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(0) }
    val palette = LocalMoviyanPalette.current

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(6.dp))
            Eyebrow("Library", color = palette.accent)
            Spacer(Modifier.height(8.dp))
            Text("Your shelf.", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(6.dp))
            Text(
                "${prefs.favorites.size} saved · ${prefs.history.size} watched",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
        }

        Segmented(
            options = listOf("Watchlist", "History"),
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        Spacer(Modifier.height(4.dp))

        if (tab == 0) {
            if (prefs.favorites.isEmpty()) {
                EmptyState(
                    "Nothing saved yet",
                    "Tap the bookmark on any title and it will wait for you here.",
                    Icons.Rounded.Bookmark,
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 140.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(prefs.favorites, key = { it.id.key }) { item ->
                        PosterCard(item, onClick = { onOpen(item) }, fillWidth = true, compact = true)
                    }
                }
            }
        } else {
            if (prefs.history.isEmpty()) {
                EmptyState(
                    "No history",
                    "Titles you start watching appear here with your progress.",
                    Icons.Rounded.History,
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        SectionHead(
                            title = "Recently watched",
                            meta = "${prefs.history.size} titles",
                            action = "Clear",
                            onAction = { vm.clearHistory() },
                        )
                    }
                    items(prefs.history, key = { it.details.id.key }) { entry ->
                        HistoryRow(entry) { onHistory(entry) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(entry: HistoryEntry, onClick: () -> Unit) {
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
                    .size(width = 50.dp, height = 70.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                if (!entry.details.poster.isNullOrBlank()) {
                    AsyncImage(
                        model = entry.details.poster,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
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
                    entry.details.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (entry.season > 0) {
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
