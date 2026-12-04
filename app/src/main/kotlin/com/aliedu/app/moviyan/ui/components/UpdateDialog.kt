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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aliedu.app.moviyan.R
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
            Column(Modifier.padding(24.dp)) {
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

                when (val state = download) {
                    is UpdateDownload.Downloading -> DownloadingBlock(
                        fraction = state.fraction,
                        received = state.received,
                        total = state.total,
                    )

                    is UpdateDownload.Ready -> ReadyBlock()

                    is UpdateDownload.Failed -> FailedBlock(state.message)

                    UpdateDownload.Idle -> IdleBlock(version)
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

@Composable
private fun IdleBlock(version: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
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
        )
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
