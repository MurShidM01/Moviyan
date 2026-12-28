@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aliedu.app.moviyan.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cronet.CronetDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.aliedu.app.moviyan.core.CronetNet
import com.aliedu.app.moviyan.core.Net
import com.aliedu.app.moviyan.data.model.Header
import com.aliedu.app.moviyan.ui.theme.LocalMoviyanPalette
import com.aliedu.app.moviyan.ui.theme.onAccent
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Inline 16:9 player that sits at the top of the details page, the way the
 * reference app opens a title. It plays the provider's trailer, or the title
 * itself when the source ships none, muted by default (a tap on the speaker
 * brings the sound in). It keeps its position when scrolled out of view and
 * falls back to the poster when nothing can be played.
 */
@Composable
fun MiniPlayer(
    url: String?,
    headers: List<Header> = emptyList(),
    badge: String = "TRAILER",
    startAt: Long = 0L,
    poster: String?,
    title: String,
    favorite: Boolean,
    onBack: () -> Unit,
    onFavorite: () -> Unit,
    onWatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var failed by remember(url) { mutableStateOf(false) }

    if (url.isNullOrBlank()) {
        PosterHero(
            poster = poster,
            title = title,
            favorite = favorite,
            onBack = onBack,
            onFavorite = onFavorite,
            onWatch = onWatch,
            modifier = modifier,
        )
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalMoviyanPalette.current

    var muted by rememberSaveable(url) { mutableStateOf(true) }
    var playing by rememberSaveable(url) { mutableStateOf(true) }
    var savedPosition by rememberSaveable(url) { mutableStateOf(startAt) }
    var buffering by remember(url) { mutableStateOf(true) }
    var ended by remember(url) { mutableStateOf(false) }
    var position by remember(url) { mutableStateOf(0L) }
    var duration by remember(url) { mutableStateOf(0L) }

    // Reading the saved position here is deliberate: it is the resume point for
    // the freshly built player and must not rebuild it when it changes later.
    val player = remember(url, headers) {
        runCatching { buildTrailerPlayer(context, url, savedPosition, headers) }.getOrNull()
    }

    if (failed || player == null) {
        PosterHero(
            poster = poster,
            title = title,
            favorite = favorite,
            onBack = onBack,
            onFavorite = onFavorite,
            onWatch = onWatch,
            modifier = modifier,
        )
        return
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                playing = playWhenReady
            }

            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                ended = state == Player.STATE_ENDED
                if (state == Player.STATE_READY) {
                    duration = player.duration.coerceAtLeast(0)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                failed = true
            }
        }
        player.addListener(listener)
        onDispose {
            // The item leaves the composition when it scrolls away; remember the
            // frame so coming back picks up where the preview left off.
            savedPosition = player.currentPosition.coerceAtLeast(0)
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, muted) {
        player.volume = if (muted) 0f else 1f
    }

    LaunchedEffect(player, playing) {
        if (playing) player.play() else player.pause()
    }

    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0)
            duration = player.duration.coerceAtLeast(0)
            delay(500)
        }
    }

    // Nothing should keep talking once the app goes to the background.
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f

    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    this.player = player
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Tap anywhere on the frame to play or pause.
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    if (player.isPlaying) {
                        player.pause()
                    } else {
                        if (ended) player.seekTo(0)
                        player.play()
                    }
                }
        )

        Box(
            Modifier
                .fillMaxWidth()
                .height(96.dp)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.55f),
                        1f to Color.Transparent,
                    )
                )
        )

        when {
            ended -> CenterControl(Icons.Rounded.Replay, label = "Replay") {
                player.seekTo(0)
                player.play()
            }

            buffering && playing -> CircularProgressIndicator(
                color = palette.accent,
                strokeWidth = 2.dp,
                modifier = Modifier.align(Alignment.Center).size(34.dp),
            )

            !playing -> CenterControl(Icons.Rounded.PlayArrow, label = "Play") {
                player.play()
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerGlassButton(Icons.Rounded.ArrowBack, "Back", onClick = onBack)
            PlayerGlassButton(
                icon = if (favorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                label = if (favorite) "Remove from list" else "Add to list",
                tint = if (favorite) palette.accent else Color.White,
                onClick = onFavorite,
            )
        }

        Row(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlayerGlassButton(
                icon = if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                label = if (muted) "Unmute" else "Mute",
                onClick = { muted = !muted },
            )
            PlayerGlassButton(
                Icons.Rounded.Fullscreen,
                "Watch now",
                onClick = {
                    // Stop the preview before the full player asks for audio
                    // focus, so the two never talk over each other.
                    player.pause()
                    onWatch()
                },
            )
        }

        Row(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 14.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.52f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                )
            }
            if (duration > 0) {
                Spacer(Modifier.width(7.dp))
                Text(
                    "${clock(position)} / ${clock(duration)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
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
                    .fillMaxWidth(fraction)
                    .height(2.dp)
                    .background(palette.accent)
            )
        }
    }
}

/* ------------------------------------------------------------------ */

@Composable
private fun BoxScope.CenterControl(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .align(Alignment.Center)
            .size(56.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.46f))
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun PlayerGlassButton(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.46f))
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
    }
}

/** Poster stand-in for titles whose provider ships no trailer. */
@Composable
private fun PosterHero(
    poster: String?,
    title: String,
    favorite: Boolean,
    onBack: () -> Unit,
    onFavorite: () -> Unit,
    onWatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMoviyanPalette.current
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (!poster.isNullOrBlank()) {
            AsyncImage(
                model = poster,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.50f),
                        0.45f to Color.Black.copy(alpha = 0.20f),
                        1f to Color.Black.copy(alpha = 0.55f),
                    )
                )
        )
        CenterControl(Icons.Rounded.PlayArrow, label = "Watch now", onClick = onWatch)
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerGlassButton(Icons.Rounded.ArrowBack, "Back", onClick = onBack)
            PlayerGlassButton(
                icon = if (favorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                label = if (favorite) "Remove from list" else "Add to list",
                tint = if (favorite) palette.accent else Color.White,
                onClick = onFavorite,
            )
        }
    }
}

/* ------------------------------------------------------------------ */

private fun buildTrailerPlayer(
    context: Context,
    url: String,
    startAt: Long,
    headers: List<Header>,
): ExoPlayer {
    // Some sources only serve their files when the request carries a Referer
    // or a particular user agent, so the preview sends the same headers the
    // full player would.
    val request = headers.associate { it.name to it.value }
    val userAgent = headers
        .firstOrNull { it.name.equals("User-Agent", ignoreCase = true) }
        ?.value
        ?.takeIf { it.isNotBlank() }
        ?: Net.MEDIA_UA
    val requestHeaders = request.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
    val okhttp = OkHttpDataSource.Factory(Net.client)
        .setUserAgent(userAgent)
    if (requestHeaders.isNotEmpty()) okhttp.setDefaultRequestProperties(requestHeaders)
    // Same CDN behaviour as the full player: Cronet first, OkHttp as fallback.
    val httpFactory = CronetNet.cronetEngine?.let { engine ->
        val cronet = CronetDataSource.Factory(engine, CronetNet.playbackExecutor)
            .setUserAgent(userAgent)
            .setConnectionTimeoutMs(15_000)
            .setReadTimeoutMs(25_000)
            .setFallbackFactory(okhttp)
        if (requestHeaders.isNotEmpty()) cronet.setDefaultRequestProperties(requestHeaders)
        cronet
    } ?: okhttp
    val dataSource = DefaultDataSource.Factory(context, httpFactory)
    return ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            // The preview starts muted, so it must not steal audio focus from
            // whatever the viewer was listening to before opening the page.
            false,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()
        .apply {
            setMediaItem(MediaItem.fromUri(url))
            volume = 0f
            prepare()
            if (startAt > 0) seekTo(startAt)
            playWhenReady = true
        }
}

private fun clock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val minutes = total / 60
    val seconds = total % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
