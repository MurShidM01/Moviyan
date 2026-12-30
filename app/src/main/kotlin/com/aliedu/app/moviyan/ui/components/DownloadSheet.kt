package com.aliedu.app.moviyan.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download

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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.formatSize
import com.aliedu.app.moviyan.data.model.isStreamOnly
import com.aliedu.app.moviyan.ui.theme.LocalMoviyanPalette
import com.aliedu.app.moviyan.ui.theme.onAccent

/**
 * Sheet behind the Download button on the details screen. A film lets you tick
 * the mirrors you want; a series adds an episode grid and a quality filter, so
 * a whole run of episodes can be queued in one go.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadSheet(
    heading: String,
    isSeries: Boolean,
    season: Int,
    episodes: List<Int>,
    currentEpisode: Int,
    releases: List<Release>,
    busy: Boolean,
    onDismiss: () -> Unit,
    onDownloadReleases: (List<Release>) -> Unit,
    onDownloadEpisodes: (season: Int, episodes: List<Int>, qualities: Set<String>) -> Unit,
) {
    val palette = LocalMoviyanPalette.current
    val haptics = LocalHapticFeedback.current
    BackHandler(onBack = onDismiss)
    var chosenEpisodes by remember(season, currentEpisode) { mutableStateOf(setOf(currentEpisode)) }
    // Keep the selection across a reload of the same title. Keying this on
    // `releases` reset the ticks whenever the source list was rebuilt, which
    // made the Download button fall back to "0 files" right after picking one.
    var chosenReleases by remember { mutableStateOf(emptySet<String>()) }
    var chosenQualities by remember { mutableStateOf(emptySet<String>()) }

    val downloadable = remember(releases) { releases.filterNot { it.isStreamOnly } }
    val downloadableKeys = remember(downloadable) { downloadable.map { it.key }.toSet() }
    val episodeNumbers = remember(episodes) { episodes.toSet() }

    LaunchedEffect(downloadableKeys) {
        chosenReleases = chosenReleases.intersect(downloadableKeys)
    }
    LaunchedEffect(episodeNumbers) {
        chosenEpisodes = chosenEpisodes.intersect(episodeNumbers)
    }

    val qualities = remember(releases) {
        releases.mapNotNull { it.quality?.takeIf { q -> q.isNotBlank() } }
            .distinct()
            .sortedByDescending { q ->
                // "4K" carries no digits, so a plain digit scan would put it
                // last even though it is the best file.
                when {
                    q.equals("4k", true) || q.equals("uhd", true) -> 2160
                    else -> q.filter(Char::isDigit).toIntOrNull() ?: 0
                }
            }
    }

    val qualityKeys = remember(qualities) { qualities.toSet() }
    LaunchedEffect(qualityKeys) {
        chosenQualities = chosenQualities.intersect(qualityKeys)
    }

    val canConfirm = if (isSeries) chosenEpisodes.isNotEmpty() else chosenReleases.isNotEmpty()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Keep the scrim as a sibling behind the sheet. The sheet then only
        // needs to swallow taps on its own blank areas instead of consuming
        // every pointer event, so buttons and the nested scroll keep working.
        Box(
            Modifier
                .fillMaxSize()
                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f))
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onDismiss() })
                }
        )
        val listMaxHeight = minOf(360.dp, maxHeight * 0.55f)
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                .background(MaterialTheme.colorScheme.surface)
                .navigationBarsPadding()
                .pointerInput(Unit) {
                    detectTapGestures { }
                }
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 34.dp, height = 3.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f))
            )
            Spacer(Modifier.height(16.dp))
            Text("Download", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(2.dp))
            Text(
                heading,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(16.dp))

            Column(
                Modifier
                    .heightIn(max = listMaxHeight)
                    .verticalScroll(rememberScrollState())
            ) {
                if (isSeries) {
                    SectionHeader(
                        label = "Episodes",
                        action = if (chosenEpisodes.size == episodes.size) "Clear" else "Select all",
                        onAction = {
                            chosenEpisodes = if (chosenEpisodes.size == episodes.size) {
                                emptySet()
                            } else {
                                episodes.toSet()
                            }
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        maxItemsInEachRow = 7,
                    ) {
                        episodes.forEach { number ->
                            val selected = number in chosenEpisodes
                            Box(
                                Modifier
                                    .size(width = 42.dp, height = 40.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(
                                        if (selected) palette.accent
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    )
                                    .semantics {
                                        contentDescription = "Episode $number"
                                        stateDescription = if (selected) "Selected" else "Not selected"
                                    }
                                    .toggleable(
                                        value = selected,
                                        role = Role.Checkbox,
                                        onValueChange = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            chosenEpisodes = if (selected) {
                                                chosenEpisodes - number
                                            } else {
                                                chosenEpisodes + number
                                            }
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    number.toString(),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) palette.onAccent
                                    else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    SectionHeader(label = "Quality", action = null, onAction = {})
                    Spacer(Modifier.height(10.dp))
                    if (qualities.isEmpty()) {
                        Text(
                            "Quality is chosen per episode; the best source is used.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            qualities.forEach { quality ->
                                SelectChip(
                                    text = qualityLabel(quality),
                                    selected = quality in chosenQualities,
                                    onClick = {
                                        chosenQualities = if (quality in chosenQualities) {
                                            chosenQualities - quality
                                        } else {
                                            chosenQualities + quality
                                        }
                                    },
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (chosenQualities.isEmpty()) "Best available is used for every episode."
                            else "One file per selected quality, per episode.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                } else {
                    SectionHeader(
                        label = "Sources",
                        action = if (downloadable.isEmpty()) null
                        else if (chosenReleases.size == downloadable.size) "Clear" else "Select all",
                        onAction = {
                            chosenReleases = if (chosenReleases.size == downloadable.size) {
                                emptySet()
                            } else {
                                downloadableKeys
                            }
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                    if (releases.isEmpty()) {
                        Text(
                            "No sources to download yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (downloadable.isEmpty()) {
                        Text(
                            "Only a streaming source is available for this title — no file can be saved. " +
                                "Switch audio in Resources to look for a downloadable track.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    releases.forEach { release ->
                        val streamOnly = release.isStreamOnly
                        val selected = !streamOnly && release.key in chosenReleases
                        ReleaseRow(
                            release = release,
                            selected = selected,
                            downloadable = !streamOnly,
                            onClick = {
                                if (!streamOnly) {
                                    chosenReleases = if (selected) {
                                        chosenReleases - release.key
                                    } else {
                                        chosenReleases + release.key
                                    }
                                }
                            },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            AccentButton(
                text = when {
                    busy -> "Adding…"
                    isSeries && chosenEpisodes.isEmpty() -> "Select an episode"
                    isSeries && chosenEpisodes.size != 1 -> "Download ${chosenEpisodes.size} episodes"
                    isSeries -> "Download episode ${chosenEpisodes.firstOrNull() ?: ""}"
                    downloadable.isEmpty() -> "No download available"
                    chosenReleases.isEmpty() -> "Select a source"
                    chosenReleases.size != 1 -> "Download ${chosenReleases.size} files"
                    else -> "Download"
                },
                icon = Icons.Rounded.Download,
                loading = busy,
                enabled = canConfirm && !busy,
                onClick = {
                    if (!canConfirm || busy) return@AccentButton
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (isSeries) {
                        onDownloadEpisodes(season, chosenEpisodes.toList(), chosenQualities)
                    } else {
                        val picked = releases.filter { it.key in chosenReleases && !it.isStreamOnly }
                        if (picked.isEmpty()) return@AccentButton
                        onDownloadReleases(picked)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SectionHeader(label: String, action: String?, onAction: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (action != null) {
            Text(
                action,
                style = MaterialTheme.typography.labelMedium,
                color = LocalMoviyanPalette.current.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun ReleaseRow(
    release: Release,
    selected: Boolean,
    downloadable: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalMoviyanPalette.current
    val shape = RoundedCornerShape(15.dp)
    Pressable(
        onClick = onClick,
        enabled = downloadable,
        role = null,
        modifier = Modifier.semantics {
            if (downloadable) {
                role = Role.Checkbox
                toggleableState = ToggleableState(selected)
                stateDescription = if (selected) "Selected" else "Not selected"
            } else {
                stateDescription = "Stream only, cannot download"
            }
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    if (selected) palette.accent.copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (downloadable) 0.34f else 0.2f)
                )
                .padding(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) palette.accent
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = if (downloadable) 0.12f else 0.05f)
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = palette.onAccent,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    qualityLabel(release),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                val meta = buildList {
                    if (!downloadable) add("Stream only")
                    add(release.provider.short)
                    release.codec?.takeIf { it.isNotBlank() }?.let { add(it) }
                    release.language?.takeIf { it.isNotBlank() }?.let { add(it) }
                    formatSize(release.sizeBytes)?.let { add(it) }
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
