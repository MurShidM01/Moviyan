package com.aliedu.app.moviyan.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.ui.state.Loadable
import com.aliedu.app.moviyan.ui.state.MainViewModel
import com.aliedu.app.moviyan.ui.components.ErrorState
import com.aliedu.app.moviyan.ui.components.Eyebrow
import com.aliedu.app.moviyan.ui.components.SkeletonBox
import com.aliedu.app.moviyan.ui.components.PosterCard
import com.aliedu.app.moviyan.ui.components.SelectChip
import com.aliedu.app.moviyan.ui.theme.LocalMoviyanPalette
import com.aliedu.app.moviyan.ui.theme.border

private val suggestions = listOf(
    "Action", "Thriller", "Sci-fi", "Romance", "Anime", "Comedy", "Horror", "Documentary",
)

@Composable
fun SearchScreen(vm: MainViewModel, onOpen: (CatalogItem) -> Unit) {
    val palette = LocalMoviyanPalette.current
    val focus = remember { FocusRequester() }
    val state = vm.search

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(6.dp))
            Eyebrow("Search", color = palette.accent)
            Spacer(Modifier.height(8.dp))
            Text("One query,\nevery source.", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(16.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f))
                    .border(
                        1.dp,
                        if (vm.searchQuery.isNotBlank()) palette.accent.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.border,
                        RoundedCornerShape(16.dp),
                    )
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Search,
                    null,
                    tint = if (vm.searchQuery.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else palette.accent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (vm.searchQuery.isBlank()) {
                        Text(
                            "Movies, series, anime…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        )
                    }
                    BasicTextField(
                        value = vm.searchQuery,
                        onValueChange = { vm.updateQuery(it) },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { vm.submitQuery() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focus),
                    )
                }
                if (vm.searchQuery.isNotEmpty()) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .clickable(role = Role.Button) { vm.updateQuery("") },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            items(ProviderKind.entries.filter { it != ProviderKind.LOCAL }) { kind ->
                SelectChip(
                    text = kind.short,
                    selected = kind in vm.searchProviders,
                    onClick = { vm.toggleSearchProvider(kind) },
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        when (state) {
            Loadable.Idle -> IdleSuggestions(
                modifier = Modifier.weight(1f),
                recents = vm.recentSearches,
                onPick = { query ->
                    vm.updateQuery(query)
                    vm.submitQuery()
                },
                onClearRecents = { vm.clearRecentSearches() },
            )

            Loadable.Loading -> SearchSkeleton()

            is Loadable.Failed -> {
                val offline = state.message == com.aliedu.app.moviyan.core.ErrorText.OFFLINE
                ErrorState(
                    message = state.message,
                    title = if (offline) "You're offline" else "Nothing found",
                    onRetry = { vm.submitQuery() },
                )
            }

            is Loadable.Ready -> {
                val bundle = state.value
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 140.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${bundle.items.size} results",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.weight(1f))
                            if (bundle.failures.isNotEmpty()) {
                                Text(
                                    "${bundle.failures.size} sources offline",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    items(bundle.items, key = { it.id.key }) { item ->
                        PosterCard(
                            item,
                            onClick = {
                                vm.recordSearch(vm.searchQuery)
                                onOpen(item)
                            },
                            fillWidth = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IdleSuggestions(
    modifier: Modifier = Modifier,
    recents: List<String>,
    onPick: (String) -> Unit,
    onClearRecents: () -> Unit,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp)) {
        if (recents.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.History,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Eyebrow("Recent")
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(role = Role.Button, onClick = onClearRecents),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Clear",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(recents) { query ->
                    SelectChip(text = query, selected = false, onClick = { onPick(query) })
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        Eyebrow("Try a mood")
        Spacer(Modifier.height(12.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            // Weighted, not a fixed height: on short screens the old 340.dp
            // grid ran past the bottom and the last rows were unreachable.
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
            items(suggestions) { label ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .border(1.dp, MaterialTheme.colorScheme.border, RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button) { onPick(label) }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        Icons.Rounded.Search,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchSkeleton() {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 140.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        items(6) {
            Column {
                SkeletonBox(Modifier.fillMaxWidth().aspectRatio(0.68f), 16.dp)
                Spacer(Modifier.height(9.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.86f).height(11.dp), 5.dp)
                Spacer(Modifier.height(5.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.45f).height(9.dp), 4.dp)
            }
        }
    }
}
