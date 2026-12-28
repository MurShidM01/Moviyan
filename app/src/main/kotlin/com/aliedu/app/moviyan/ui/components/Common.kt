package com.aliedu.app.moviyan.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.aliedu.app.moviyan.core.AdultContent
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.MediaType
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.ui.theme.LocalMoviyanPalette
import com.aliedu.app.moviyan.ui.theme.border
import com.aliedu.app.moviyan.ui.theme.hairline
import com.aliedu.app.moviyan.ui.theme.onAccent

/** True while Family mode is on; adult artwork is blurred and cannot be opened. */
val LocalFamilyMode = compositionLocalOf { false }

/** Shows the plain "Family mode is on" dialog for a blocked title. */
val LocalFamilyBlockedNotice = staticCompositionLocalOf<(String) -> Unit> { {} }

@Composable
internal fun familyBlocked(title: String?): Boolean =
    LocalFamilyMode.current && AdultContent.isAdult(title)

@Composable
internal fun familyBlocked(item: CatalogItem): Boolean =
    LocalFamilyMode.current && AdultContent.isAdult(item)

/* ------------------------------------------------------------------ */
/*  Interaction                                                        */
/* ------------------------------------------------------------------ */

@Composable
fun Pressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.968f else 1f,
        animationSpec = spring(stiffness = 700f, dampingRatio = 0.7f),
        label = "press",
    )
    Box(
        modifier = modifier
            .scale(scale)
            .then(
                if (focused) {
                    Modifier.border(
                        2.dp,
                        LocalMoviyanPalette.current.accent,
                        RoundedCornerShape(12.dp),
                    )
                } else Modifier
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = role,
                onClick = onClick,
            )
    ) { content() }
}

/* ------------------------------------------------------------------ */
/*  Lines & labels                                                     */
/* ------------------------------------------------------------------ */

@Composable
fun Hairline(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.hairline) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

@Composable
fun Eyebrow(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = modifier,
    )
}

@Composable
fun AccentDot(size: Dp = 6.dp, color: Color = LocalMoviyanPalette.current.accent) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

/* ------------------------------------------------------------------ */
/*  Section header                                                     */
/* ------------------------------------------------------------------ */

@Composable
fun SectionHead(
    index: String? = null,
    title: String,
    meta: String? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 22.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (index != null) {
            Text(
                index,
                style = MaterialTheme.typography.labelSmall,
                color = LocalMoviyanPalette.current.accent,
                modifier = Modifier.padding(end = 10.dp, bottom = 3.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            if (meta != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (action != null && onAction != null) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    action,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(3.dp))
                Icon(
                    Icons.Rounded.ArrowForward,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/*  Poster card                                                        */
/* ------------------------------------------------------------------ */

@Composable
fun PosterCard(
    item: CatalogItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 126.dp,
    showTitle: Boolean = true,
    fillWidth: Boolean = false,
    compact: Boolean = false,
) {
    val shape = MaterialTheme.shapes.medium
    val blocked = familyBlocked(item)
    val notice = LocalFamilyBlockedNotice.current
    Column(modifier = if (fillWidth) modifier.fillMaxWidth() else modifier.width(width)) {
        Pressable(onClick = { if (blocked) notice(item.title) else onClick() }) {
            Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.68f)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.border, shape)
            ) {
                if (!item.poster.isNullOrBlank()) {
                    AsyncImage(
                        model = item.poster,
                        contentDescription = if (blocked) null else item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (blocked) Modifier.blur(24.dp) else Modifier),
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Movie,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                // Soft bottom shade so badges always read.
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.62f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.62f),
                            )
                        )
                )

                if (item.type == MediaType.SERIES && !compact) {
                    Box(
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(7.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            "SERIES",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }

                // Provider badge, mirroring the rating chip so the source of a
                // title is readable straight from the poster.
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.62f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(
                        item.id.provider.short,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            letterSpacing = 0.3.sp,
                        ),
                        color = Color.White,
                    )
                }

                item.rating?.let { rating ->
                    Row(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("★", style = MaterialTheme.typography.labelSmall, color = LocalMoviyanPalette.current.accent)
                        Spacer(Modifier.width(3.dp))
                        Text(
                            rating,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }

                if (blocked) FamilyMask()
            }

            if (showTitle) {
                Spacer(Modifier.height(if (compact) 6.dp else 8.dp))
                Text(
                    if (blocked) "Hidden by Family mode" else item.title,
                    style = if (compact) MaterialTheme.typography.labelLarge
                    else MaterialTheme.typography.titleSmall,
                    color = if (blocked) MaterialTheme.colorScheme.onSurfaceVariant
                    else LocalContentColor.current,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.year != null && !compact) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        item.year,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/*  Wide continue-watching card                                        */
/* ------------------------------------------------------------------ */

@Composable
fun WideCard(
    title: String,
    subtitle: String?,
    poster: String?,
    progress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 214.dp,
    height: Dp = 120.dp,
    details: com.aliedu.app.moviyan.data.model.MediaDetails? = null,
) {
    val shape = MaterialTheme.shapes.large
    val familyMode = LocalFamilyMode.current
    val isAdultContent = if (details != null) AdultContent.isAdult(details) else AdultContent.isAdult(title)
    val blocked = familyMode && isAdultContent
    val notice = LocalFamilyBlockedNotice.current
    Pressable(
        onClick = { if (blocked) notice(title) else onClick() },
        modifier = modifier.width(width),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.border, shape)
        ) {
            if (!poster.isNullOrBlank()) {
                AsyncImage(
                    model = poster,
                    contentDescription = if (blocked) null else title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (blocked) Modifier.blur(24.dp) else Modifier),
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.25f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.85f),
                        )
                    )
            )
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.4f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Movie, null, tint = Color.White, modifier = Modifier.size(15.dp))
            }
            if (blocked) FamilyMask()

            Column(Modifier.align(Alignment.BottomStart).padding(11.dp)) {
                Text(
                    if (blocked) "Hidden by Family mode" else title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.62f),
                        maxLines = 1,
                    )
                }
            }
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(2.dp)
                        .background(LocalMoviyanPalette.current.accent)
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/*  Buttons                                                            */
/* ------------------------------------------------------------------ */

@Composable
fun AccentButton(
    text: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    enabled: Boolean = true,
) {
    val palette = LocalMoviyanPalette.current
    val active = enabled && !loading
    Surface(
        shape = RoundedCornerShape(50),
        color = palette.accent,
        contentColor = palette.onAccent,
        modifier = modifier.alpha(if (enabled) 1f else 0.42f),
    ) {
        Pressable(
            onClick = onClick,
            enabled = active,
            modifier = Modifier.semantics {
                if (!enabled) stateDescription = "Unavailable"
            },
        ) {
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = palette.onAccent,
                    )
                } else if (icon != null) {
                    Icon(icon, null, tint = palette.onAccent, modifier = Modifier.size(17.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.onAccent,
                )
            }
        }
    }
}

@Composable
fun GhostButton(
    text: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
) {
    // `tint` exists for buttons that sit on artwork, where the theme's onSurface
    // would disappear into the poster.
    val ink = tint ?: MaterialTheme.colorScheme.onSurface
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.Transparent,
        contentColor = ink,
        border = BorderStroke(1.dp, tint?.copy(alpha = 0.38f) ?: MaterialTheme.colorScheme.border),
        modifier = modifier,
    ) {
        Pressable(onClick = onClick) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    Icon(icon, null, tint = ink, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                }
                Text(text, style = MaterialTheme.typography.labelLarge, color = ink)
            }
        }
    }
}

@Composable
fun CircleAction(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    filled: Boolean = false,
    tint: Color? = null,
    iconSize: Dp = 18.dp,
    contentDescription: String? = null,
) {
    val palette = LocalMoviyanPalette.current
    Surface(
        shape = CircleShape,
        color = when {
            filled -> palette.accent
            else -> Color.Transparent
        },
        contentColor = if (filled) palette.onAccent else LocalContentColor.current,
        border = if (filled) null else BorderStroke(1.dp, MaterialTheme.colorScheme.border),
        modifier = modifier,
    ) {
        Pressable(onClick = onClick, modifier = Modifier.size(size)) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    contentDescription = contentDescription,
                    tint = tint ?: if (filled) palette.onAccent else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/*  Chips                                                              */
/* ------------------------------------------------------------------ */

@Composable
fun MetaChip(
    text: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    val palette = LocalMoviyanPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (accent) palette.accent.copy(alpha = 0.13f) else Color.Transparent,
        contentColor = if (accent) palette.accent else LocalContentColor.current,
        border = BorderStroke(
            1.dp,
            if (accent) palette.accent.copy(alpha = 0.45f) else MaterialTheme.colorScheme.border,
        ),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (accent) palette.accent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
fun SelectChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMoviyanPalette.current
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (selected) palette.accent else Color.Transparent,
        contentColor = if (selected) palette.onAccent else LocalContentColor.current,
        border = BorderStroke(
            1.dp,
            if (selected) Color.Transparent else MaterialTheme.colorScheme.border,
        ),
    ) {
        Pressable(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
            role = null,
            modifier = Modifier.semantics {
                role = Role.Checkbox
                toggleableState = ToggleableState(selected)
                stateDescription = if (selected) "Selected" else "Not selected"
            },
        ) {
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) palette.onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/*  States                                                             */
/* ------------------------------------------------------------------ */

/**
 * Facebook-style placeholder block: a soft highlight sweeps left to right
 * across the base tone instead of pulsing the whole shape.
 */
@Composable
fun SkeletonBox(modifier: Modifier = Modifier, corner: Dp = 16.dp) {
    val base = MaterialTheme.colorScheme.surfaceVariant
    val sheen = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(
        initialValue = -420f,
        targetValue = 1400f,
        animationSpec = infiniteRepeatable(tween(1350, easing = LinearEasing)),
        label = "shimmerX",
    )
    Box(
        modifier
            .clip(RoundedCornerShape(corner))
            .background(
                Brush.linearGradient(
                    colors = listOf(base, sheen.compositeOver(base), base),
                    start = Offset(x, 0f),
                    end = Offset(x + 380f, 320f),
                )
            )
    )
}

@Composable
fun LoadingState(label: String = "Loading") {
    val palette = LocalMoviyanPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 26.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp),
                color = palette.accent,
            )
            Spacer(Modifier.width(9.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(3) {
                Column(Modifier.width(104.dp)) {
                    SkeletonBox(Modifier.fillMaxWidth().aspectRatio(0.68f))
                    Spacer(Modifier.height(8.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.85f).height(9.dp), corner = 4.dp)
                }
            }
        }
    }
}

@Composable
fun ErrorState(
    message: String,
    title: String = "Couldn't load this",
    onRetry: (() -> Unit)? = null,
) {
    val palette = LocalMoviyanPalette.current
    val offline = message == com.aliedu.app.moviyan.core.ErrorText.OFFLINE
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (offline) Icons.Rounded.CloudOff else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (offline) "You're offline" else title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onRetry != null) {
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onRetry)
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                ) {
                    Text(
                        "Try again",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accent,
                    )
                }
            }
        }
    }
}

/** Slim, dismissible banner used for resolve/download notices on any screen. */
@Composable
fun NoticeBanner(
    notice: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMoviyanPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.accent.copy(alpha = 0.14f))
            .border(1.dp, palette.accent.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Download,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            notice,
            style = MaterialTheme.typography.labelMedium,
            color = palette.accent,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier
                .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "Dismiss",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun EmptyState(title: String, message: String, icon: ImageVector = Icons.Rounded.Movie) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(5.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
fun Dot() {
    Box(
        Modifier
            .size(3.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
    )
}

@Composable
fun LabelValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(84.dp).padding(top = 2.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Convenience: full-width list padding used across screens. */
val ScreenGutter = PaddingValues(horizontal = 20.dp)

/**
 * Pill segment control shared by Library and Downloads so the two tabs read
 * as one product rather than two designs. [badges] adds a small count pill
 * to a segment without stuffing the number into the label.
 */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    badges: List<Int?> = emptyList(),
) {
    val palette = LocalMoviyanPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .border(1.dp, MaterialTheme.colorScheme.border, RoundedCornerShape(14.dp))
            .padding(4.dp),
    ) {
        options.forEachIndexed { index, label ->
            val isSelected = selected == index
            val badge = badges.getOrNull(index)
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (isSelected) palette.accent else Color.Transparent)
                    .selectable(
                        selected = isSelected,
                        onClick = { onSelect(index) },
                        role = Role.Tab,
                    )
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) palette.onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    if (badge != null && badge > 0) {
                        Spacer(Modifier.width(5.dp))
                        Box(
                            Modifier
                                .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) palette.onAccent.copy(alpha = 0.22f)
                                    else palette.accent.copy(alpha = 0.14f)
                                )
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (badge > 99) "99+" else badge.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    lineHeight = 9.sp,
                                    letterSpacing = 0.sp,
                                ),
                                color = if (isSelected) palette.onAccent else palette.accent,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Covers blocked artwork with a scrim, lock and a readable Family mode label. */
@Composable
fun FamilyMask() {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "FAMILY MODE",
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 0.8.sp,
                ),
                color = Color.White,
            )
        }
    }
}

/**
 * Professional blocked-content modal, styled to match UpdateDialog: icon
 * header, a clear explanation, and two actions — dismiss or jump straight
 * to Settings to turn Family mode off.
 */
@Composable
fun FamilyModeDialog(title: String, onDismiss: () -> Unit, onOpenSettings: (() -> Unit)? = null) {
    val palette = LocalMoviyanPalette.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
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
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            "FAMILY MODE",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "Content blocked",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    if (title.isNotBlank()) {
                        "\u201C$title\u201D is hidden while Family mode is on. " +
                            "This keeps adult content away from younger viewers."
                    } else {
                        "This title is hidden while Family mode is on. " +
                            "This keeps adult content away from younger viewers."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(20.dp))

                // Dismiss — always available.
                Surface(
                    shape = CircleShape,
                    color = palette.accent,
                    contentColor = palette.onAccent,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Pressable(onClick = onDismiss) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 13.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Got it",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.onAccent,
                            )
                        }
                    }
                }

                // Settings shortcut — only when the caller can actually navigate.
                if (onOpenSettings != null) {
                    Spacer(Modifier.height(10.dp))
                    Pressable(onClick = {
                        onDismiss()
                        onOpenSettings()
                    }) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Turn off in Settings",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Two-step confirmation for something that cannot be undone, such as clearing
 * the whole watch history.
 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalMoviyanPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title) },
        text = {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm()
                    onDismiss()
                }
            ) {
                Text(confirmLabel, color = palette.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

/**
 * One label for a release's quality, so the details list, the player's source
 * sheet and the download sheet all say the same thing: 4K, 1080p, HD.
 */
fun qualityLabel(quality: String?): String {
    val clean = quality?.trim().orEmpty()
    if (clean.isEmpty()) return "HD"
    return when {
        clean.equals("2160p", true) || clean.equals("4k", true) ||
            clean.equals("uhd", true) -> "4K"
        clean.equals("1080p", true) || clean.equals("720p", true) ||
            clean.equals("480p", true) || clean.equals("360p", true) -> clean.lowercase()
        else -> clean
    }
}

fun qualityLabel(release: Release): String = qualityLabel(release.quality)
