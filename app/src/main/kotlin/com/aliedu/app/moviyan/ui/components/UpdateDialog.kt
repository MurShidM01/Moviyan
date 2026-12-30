package com.aliedu.app.moviyan.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import com.aliedu.app.moviyan.ui.theme.LocalMoviyanPalette
import com.aliedu.app.moviyan.ui.theme.onAccent

/**
 * The one place a required update is announced. The app never downloads or
 * installs packages; the viewer opens the release page in their browser and
 * installs the APK from there.
 */
@Composable
fun UpdateDialog(
    version: String,
    notes: String?,
    publishedAt: String?,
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
                    "A newer build is required to keep using Moviyan. Open the release page in your browser to download it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(18.dp))

                ChangelogCard(notes = notes, publishedAt = publishedAt)

                Spacer(Modifier.height(20.dp))

                DialogAction(
                    text = "Open release page",
                    onClick = onOpenRelease,
                    modifier = Modifier.fillMaxWidth(),
                )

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
    // The changelog is whatever the GitHub release says. When a release has no
    // body there is nothing to show, so the card is skipped instead of filling
    // in invented notes.
    val blocks = remember(notes) { Changelog.parse(notes) }
    if (blocks.isEmpty()) return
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
