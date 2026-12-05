package com.aliedu.app.moviyan.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aliedu.app.moviyan.R
import com.aliedu.app.moviyan.core.Changelog
import com.aliedu.app.moviyan.data.model.formatSize
import com.aliedu.app.moviyan.ui.state.UpdateDownload
import com.aliedu.app.moviyan.ui.theme.LocalMoviyanPalette
import com.aliedu.app.moviyan.ui.theme.onAccent
import java.util.Locale

/**
 * The one place an update is offered: check, download and install all happen
 * inside this dialog, without sending the viewer to a browser.
 */
@Composable
fun UpdateDialog(
    version: String,
    download: UpdateDownload,
    hasApk: Boolean,
    apkSize: Long?,
    notes: String?,
    publishedAt: String?,
    onUpdate: () -> Unit,
    onInstall: () -> Unit,
    onOpenRelease: () -> Unit,
) {
    val palette = LocalMoviyanPalette.current
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 26.dp),
        ) {
            Column(
                Modifier
                    .padding(24.dp)
                    // A long release note plus the progress block can outgrow
                    // a small screen; the dialog scrolls instead of clipping.
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.moviyan_mark),
                            contentDescription = null,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            "UPDATE REQUIRED",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "Moviyan $version",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    if (hasApk) {
                        "A newer build is required to keep using Moviyan. It downloads and installs right here."
                    } else {
                        "A newer build is required to keep using Moviyan. Open the release page to get it."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(18.dp))

                ChangelogCard(notes = notes, publishedAt = publishedAt)

                Spacer(Modifier.height(18.dp))

                when (val state = download) {
                    is UpdateDownload.Downloading -> DownloadingBlock(
                        fraction = state.fraction,
                        received = state.received,
                        total = state.total,
                    )

                    is UpdateDownload.Ready -> ReadyBlock()

                    is UpdateDownload.Failed -> FailedBlock(state.message)

                    UpdateDownload.Idle -> IdleBlock(version, apkSize)
                }

                Spacer(Modifier.height(20.dp))

                when (download) {
                    is UpdateDownload.Downloading -> Text(
                        "Keep the app open until the download finishes.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    is UpdateDownload.Ready -> DialogAction(
                        text = "Install update",
                        onClick = onInstall,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    is UpdateDownload.Failed -> {
                        // A failed download must not trap the viewer behind a
                        // non-dismissable dialog: the release page is always a
                        // way out, including when the release has no APK for
                        // this device at all.
                        DialogAction(
                            text = "Try again",
                            onClick = onUpdate,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        ReleaseLink(onOpenRelease)
                    }

                    UpdateDownload.Idle -> if (hasApk) {
                        DialogAction(
                            text = "Update now",
                            onClick = onUpdate,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        DialogAction(
                            text = "Open release page",
                            onClick = onOpenRelease,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    "This update is required. Your watchlist and history stay intact.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * The release notes, drawn like a release post: a dated heading and the list
 * of changes in a soft card. Markdown is reduced to what a changelog uses, so
 * no `###` or `**` ever reaches the screen.
 */
@Composable
private fun ChangelogCard(notes: String?, publishedAt: String?) {
    val palette = LocalMoviyanPalette.current
    val blocks = remember(notes) { Changelog.parse(notes) }
    val date = remember(publishedAt) { Changelog.date(publishedAt) }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow("What's new", color = palette.accent)
            Spacer(Modifier.weight(1f))
            if (date != null) {
                Text(
                    date,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 180.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            if (blocks.isEmpty()) {
                Text(
                    "Bug fixes and performance improvements.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                blocks.forEachIndexed { index, block ->
                    when (block) {
                        is Changelog.Block.Heading -> {
                            if (index > 0) Spacer(Modifier.height(10.dp))
                            Text(
                                block.text.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accent,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(4.dp))
                        }

                        is Changelog.Block.Item -> Row(
                            Modifier.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                "•",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.accent,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                inlineMarkdown(block.text),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        is Changelog.Block.Paragraph -> Text(
                            inlineMarkdown(block.text),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

private val INLINE = Regex("\\*\\*(.+?)\\*\\*|`([^`]+)`|\\*([^*]+)\\*")
private val LINK = Regex("\\[([^\\]]+)\\]\\([^)]*\\)")

/** Bold, code and links, which is all a release note ever needs. */
private fun inlineMarkdown(text: String): AnnotatedString {
    val clean = text.replace(LINK, "$1")
    return buildAnnotatedString {
        var index = 0
        INLINE.findAll(clean).forEach { match ->
            if (match.range.first > index) append(clean.substring(index, match.range.first))
            val bold = match.groupValues[1]
            val code = match.groupValues[2]
            val italic = match.groupValues[3]
            when {
                bold.isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(bold)
                }
                code.isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) {
                    append(code)
                }
                italic.isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(italic)
                }
            }
            index = match.range.last + 1
        }
        if (index < clean.length) append(clean.substring(index))
    }
}

@Composable
private fun IdleBlock(version: String, apkSize: Long?) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Download,
            contentDescription = null,
            tint = LocalMoviyanPalette.current.accent,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "Version $version is ready to download",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        formatSize(apkSize)?.let { size ->
            Text(
                size,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DownloadingBlock(fraction: Float, received: Long, total: Long) {
    val palette = LocalMoviyanPalette.current
    Column {
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = palette.accent,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Downloading update",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                buildString {
                    append(String.format(Locale.US, "%d%%", (fraction * 100).toInt()))
                    val done = formatSize(received)
                    val all = formatSize(total)
                    if (done != null && all != null) append("  ·  $done of $all")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ReadyBlock() {
    val palette = LocalMoviyanPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "Downloaded. Tap Install to finish.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun FailedBlock(message: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun ReleaseLink(onClick: () -> Unit) {
    Pressable(onClick = onClick) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "Open release page",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DialogAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMoviyanPalette.current
    Surface(
        shape = CircleShape,
        color = palette.accent,
        contentColor = palette.onAccent,
        modifier = modifier,
    ) {
        Pressable(onClick = onClick) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text,
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.onAccent,
                )
            }
        }
    }
}
