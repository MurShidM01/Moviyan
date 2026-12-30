@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aliedu.app.moviyan.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Build
import android.util.Rational
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cronet.CronetDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.aliedu.app.moviyan.core.CronetNet
import com.aliedu.app.moviyan.core.ErrorText
import com.aliedu.app.moviyan.core.MediaUrls
import com.aliedu.app.moviyan.core.Net
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.Subtitle
import com.aliedu.app.moviyan.data.model.formatSize
import com.aliedu.app.moviyan.ui.components.qualityLabel
import com.aliedu.app.moviyan.ui.state.MainViewModel
import com.aliedu.app.moviyan.ui.theme.LocalMoviyanPalette
import com.aliedu.app.moviyan.ui.theme.border
import com.aliedu.app.moviyan.ui.theme.onAccent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class Sheet { NONE, SPEED, SUBTITLE, AUDIO, QUALITY }

private data class Burst(val forward: Boolean, val id: Long)

@Composable
fun PlayerScreen(vm: MainViewModel, details: MediaDetails, release: Release, onBack: () -> Unit) {
    val source = vm.playbackSource
    val palette = LocalMoviyanPalette.current
    val context = LocalContext.current
    val activity = context as? Activity
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val haptic = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }

    if (source == null) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = palette.accent)
        }
        return
    }

    var resizeMode by remember { mutableStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var controlsVisible by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var buffered by remember { mutableLongStateOf(0L) }
    var speed by remember { mutableFloatStateOf(1f) }
    var sheet by remember { mutableStateOf(Sheet.NONE) }
    BackHandler(enabled = sheet != Sheet.NONE) { sheet = Sheet.NONE }
    var error by remember { mutableStateOf<String?>(null) }
    var ended by remember(source.url) { mutableStateOf(false) }
    var resumeAt by remember(source.url) { mutableStateOf<Long?>(null) }

    var locked by remember { mutableStateOf(false) }
    var lockHint by remember { mutableStateOf(false) }
    // While locked the unlock affordance peeks in for a few seconds and then
    // fades away; a tap anywhere brings it back.
    var lockUiVisible by remember { mutableStateOf(false) }
    var burst by remember { mutableStateOf<Burst?>(null) }
    var seekPreview by remember { mutableStateOf<Long?>(null) }
    var seekDelta by remember { mutableLongStateOf(0L) }
    var volumeLevel by remember { mutableStateOf<Float?>(null) }
    var brightnessLevel by remember { mutableStateOf<Float?>(null) }
    var boosting by remember { mutableStateOf(false) }
    var lastTap by remember { mutableLongStateOf(0L) }
    var tapToken by remember { mutableIntStateOf(0) }
    // Survives a source swap so a quality change resumes where it left off.
    var carryPosition by remember { mutableStateOf<Long?>(null) }
    var switching by remember { mutableStateOf(false) }
    var switchNote by remember { mutableStateOf<String?>(null) }

    val season = release.season ?: 0
    val episode = release.episode ?: 0
    val resumeKey = "${details.id.key}:s${season}e${episode}"

    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    val originalBrightness = remember {
        activity?.window?.attributes?.screenBrightness ?: -1f
    }

    val player = remember(source.url) {
        val headers = source.headers.associate { it.name to it.value }
        // A source that names its own user agent (FilmyFlow's CDN answers 428
        // to the generic player UA) must keep it; the player default is only
        // for sources that do not send one.
        val userAgent = source.headers
            .firstOrNull { it.name.equals("User-Agent", ignoreCase = true) }
            ?.value
            ?.takeIf { it.isNotBlank() }
            ?: Net.MEDIA_UA
        val requestHeaders = headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
        val okhttp = OkHttpDataSource.Factory(Net.client)
            .setUserAgent(userAgent)
            .setDefaultRequestProperties(requestHeaders)
        // Stream through Cronet when available: the same CDNs that serve the
        // downloads reject OkHttp's TLS fingerprint with 428/429. OkHttp stays
        // as the fallback factory for devices where Cronet failed to start.
        val httpFactory = CronetNet.cronetEngine?.let { engine ->
            CronetDataSource.Factory(engine, CronetNet.playbackExecutor)
                .setDefaultRequestProperties(requestHeaders)
                .setUserAgent(userAgent)
                .setConnectionTimeoutMs(15_000)
                .setReadTimeoutMs(25_000)
                .setFallbackFactory(okhttp)
        } ?: okhttp
        val dataSource = DefaultDataSource.Factory(context, httpFactory)
        val mediaFactory = DefaultMediaSourceFactory(dataSource)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaFactory)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                val subs = source.subtitles.mapNotNull { sub ->
                    runCatching {
                        // Subtitle URLs often carry a query string, so the
                        // extension has to be read from the path alone.
                        val path = sub.url.substringBefore('?').substringBefore('#').lowercase()
                        val mime = when {
                            path.endsWith(".vtt") -> MimeTypes.TEXT_VTT
                            path.endsWith(".ass") || path.endsWith(".ssa") -> MimeTypes.TEXT_SSA
                            else -> MimeTypes.APPLICATION_SUBRIP
                        }
                        MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(sub.url))
                            .setMimeType(mime)
                            .setLanguage(sub.lang?.lowercase()?.take(3))
                            .setLabel(sub.name)
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build()
                    }.getOrNull()
                }
                val item = MediaItem.Builder()
                    .setUri(source.url)
                    // Sources stored in the database before MIME normalisation,
                    // or mirrors like Pixeldrain returning `video/matroska`,
                    // must map to the canonical Media3 constant or ExoPlayer
                    // reports the file as unsupported.
                    .apply { MediaUrls.normalizeMimeType(source.mimeHint)?.let { setMimeType(it) } }
                    .setSubtitleConfigurations(subs)
                    .build()
                setMediaItem(item)
                // A quality/source swap creates a fresh player; keep the
                // viewer's chosen speed instead of dropping back to 1x.
                setPlaybackSpeed(speed)
                prepare()
                playWhenReady = true
            }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(value: Boolean) {
                isPlaying = value
            }

            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                // Assign both ways: the flag has to drop back to false when
                // the next episode starts, or autoplay can only ever fire once.
                ended = state == Player.STATE_ENDED
            }

            override fun onPlayerError(e: PlaybackException) {
                sheet = Sheet.NONE
                error = playbackMessage(e)
            }
        }
        player.addListener(listener)
        // Without this the listener survives a quality switch and the next
        // player's state is reported twice (once by each listener).
        onDispose { player.removeListener(listener) }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    // The screen outlives a source swap, so the exit handler has to read the
    // player that is actually on screen. Holding the first ExoPlayer here saved
    // position 0 (a released player reports no position) after a quality change.
    val exitPlayer by rememberUpdatedState(player)
    val exitDetails by rememberUpdatedState(details)
    val exitSeason by rememberUpdatedState(season)
    val exitEpisode by rememberUpdatedState(episode)

    // Immersive playback: hide the system bars, keep the screen awake, and always
    // hand orientation + brightness back to the rest of the app when leaving.
    DisposableEffect(Unit) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            window?.let { w ->
                val attrs = w.attributes
                attrs.screenBrightness = originalBrightness
                w.attributes = attrs
            }
            vm.addToHistory(
                exitDetails,
                exitSeason,
                exitEpisode,
                exitPlayer.currentPosition,
                exitPlayer.duration.coerceAtLeast(0),
            )
        }
    }

    LaunchedEffect(player) {
        val carry = carryPosition
        if (carry != null) {
            carryPosition = null
            player.seekTo(carry)
        }
        var checked = carry != null
        while (true) {
            position = player.currentPosition.coerceAtLeast(0)
            duration = player.duration.coerceAtLeast(0)
            buffered = player.bufferedPosition.coerceAtLeast(0)
            if (!checked && duration > 0) {
                checked = true
                val saved = vm.resumePosition(resumeKey)
                if (saved != null && saved.positionMs > 8_000 && saved.positionMs < duration - 10_000) {
                    // Tapping Resume on the details screen means jump straight
                    // in; the prompt is only for people who press play.
                    if (vm.startFromResume) player.seekTo(saved.positionMs) else resumeAt = saved.positionMs
                }
                vm.clearResumeIntent()
            }
            delay(400)
        }
    }

    LaunchedEffect(player) {
        while (true) {
            delay(12_000)
            if (player.currentPosition > 0) {
                vm.addToHistory(details, season, episode, player.currentPosition, player.duration.coerceAtLeast(0))
            }
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, sheet, locked) {
        if (!locked && controlsVisible && isPlaying && sheet == Sheet.NONE) {
            delay(4200)
            controlsVisible = false
        }
    }

    LaunchedEffect(lockHint) {
        if (lockHint) {
            delay(5000)
            lockHint = false
        }
    }

    // Locked mode keeps the screen clean: the unlock button shows briefly after
    // locking or after a tap, then fades out on its own.
    LaunchedEffect(locked, lockUiVisible) {
        if (locked && lockUiVisible) {
            delay(3600)
            lockUiVisible = false
            lockHint = false
        }
    }

    LaunchedEffect(source.url) {
        switching = false
    }

    LaunchedEffect(vm.resolveError) {
        val message = vm.resolveError ?: return@LaunchedEffect
        if (switching) {
            switching = false
            carryPosition = null
            switchNote = "Couldn't switch quality"
        } else {
            // Autoplay failed to find the next episode; say so in the player.
            switchNote = message
        }
        vm.dismissResolveError()
    }

    // The note has its own timer keyed on the note itself: clearing the error
    // above restarts the previous effect, so a delay inside it never ran and
    // the chip stayed on screen forever.
    LaunchedEffect(switchNote) {
        if (switchNote != null) {
            delay(2600)
            switchNote = null
        }
    }

    // A mirror that never answers should not leave the switch chip on screen.
    LaunchedEffect(switching) {
        if (switching) {
            delay(15_000)
            if (switching) {
                switching = false
                carryPosition = null
            }
        }
    }

    // Rotating re-opens the controls, otherwise the rail (and the lock on it)
    // would stay hidden on the orientation the viewer just switched to.
    val configuration = LocalConfiguration.current
    LaunchedEffect(configuration.orientation) {
        controlsVisible = true
    }
    val currentError by rememberUpdatedState(error)
    val currentDuration by rememberUpdatedState(duration)
    val currentSpeed by rememberUpdatedState(speed)

    LaunchedEffect(ended) {
        if (ended && prefs.autoplayNext) {
            vm.playNextEpisode(details, season, episode)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    this.resizeMode = resizeMode
                    subtitleView?.apply {
                        setStyle(
                            CaptionStyleCompat(
                                android.graphics.Color.WHITE,
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT,
                                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                                android.graphics.Color.BLACK,
                                null,
                            )
                        )
                        setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * prefs.subtitleScale)
                    }
                }
            },
            update = { view ->
                // A quality switch builds a new ExoPlayer; the PlayerView has
                // to follow it or it keeps painting the released one.
                if (view.player !== player) view.player = player
                view.resizeMode = resizeMode
                view.subtitleView?.setFractionalTextSize(
                    SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * prefs.subtitleScale
                )
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Gesture surface: tap, double-tap, hold-for-speed, horizontal scrub,
        // vertical volume (right) and brightness (left).
        Box(
            Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = "Video player"
                    role = Role.Button
                    stateDescription = if (isPlaying) "Playing" else "Paused"
                    onClick(label = if (isPlaying) "Pause" else "Play") {
                        if (error != null) return@onClick true
                        if (player.isPlaying) player.pause() else player.play()
                        controlsVisible = true
                        true
                    }
                }
                .focusable()
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || error != null) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionCenter, Key.Spacebar, Key.Enter -> {
                            if (player.isPlaying) player.pause() else player.play()
                            controlsVisible = true
                            haptic()
                            true
                        }
                        Key.DirectionLeft -> {
                            player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0))
                            true
                        }
                        Key.DirectionRight -> {
                            val raw = player.currentPosition + 10_000
                            player.seekTo(if (duration > 0) raw.coerceAtMost(duration) else raw)
                            true
                        }
                        else -> false
                    }
                }
                .pointerInput(player, locked, haptics) {
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)

                        if (currentError != null) {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                                if (event.changes.none { it.pressed }) break
                            }
                            return@awaitEachGesture
                        }

                        if (locked) {
                            lockUiVisible = true
                            lockHint = true
                            controlsVisible = false
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                                if (event.changes.none { it.pressed }) break
                            }
                            return@awaitEachGesture
                        }

                        val start = down.position
                        val screenW = size.width.toFloat()
                        val screenH = size.height.toFloat()
                        var mode = 0 // 0 none · 1 scrub · 2 volume/brightness · 3 hold-speed
                        var dx = 0f
                        var dy = 0f
                        // Position when the scrub began. Measuring from the live
                        // position instead made the target creep forward while
                        // the finger was still moving.
                        var scrubBase = 0L
                        val startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        val startBrightness = run {
                            val current = activity?.window?.attributes?.screenBrightness ?: -1f
                            if (current < 0f) 0.5f else current
                        }

                        val boostJob = scope.launch {
                            delay(430)
                            if (mode == 0) {
                                mode = 3
                                boosting = true
                                player.setPlaybackSpeed(2f)
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }

                        var pressed = true
                        var completed = false
                        try {
                            while (pressed) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                dx = change.position.x - start.x
                                dy = change.position.y - start.y

                                if (mode == 0 && (abs(dx) > slop || abs(dy) > slop)) {
                                    boostJob.cancel()
                                    mode = if (abs(dx) > abs(dy)) 1 else 2
                                    if (mode == 1) scrubBase = player.currentPosition
                                }

                                when (mode) {
                                    1 -> {
                                        val delta = (dx / screenW * 150_000f).toLong()
                                        seekDelta = delta
                                        // Before the duration is known the upper
                                        // bound is 0, which would pin every scrub
                                        // to the start of the film.
                                        val raw = scrubBase + delta
                                        seekPreview = if (currentDuration > 0) raw.coerceIn(0, currentDuration)
                                        else raw.coerceAtLeast(0)
                                        controlsVisible = true
                                    }
                                    2 -> {
                                        if (start.x > screenW / 2f) {
                                            val target = (startVolume + (-dy / screenH) * maxVolume * 1.4f)
                                                .roundToInt()
                                                .coerceIn(0, maxVolume)
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                                            volumeLevel = target.toFloat() / maxVolume
                                        } else {
                                            val target = (startBrightness + (-dy / screenH))
                                                .coerceIn(0.04f, 1f)
                                            activity?.window?.let { window ->
                                                val attrs = window.attributes
                                                attrs.screenBrightness = target
                                                window.attributes = attrs
                                            }
                                            brightnessLevel = target
                                        }
                                    }
                                }

                                pressed = change.pressed
                            }
                            completed = true
                        } finally {
                            // If the gesture is cancelled (source swap, rotation,
                            // error) do not leave hold-speed or a HUD stuck on.
                            boostJob.cancel()
                            if (!completed) {
                                if (mode == 3) {
                                    player.setPlaybackSpeed(currentSpeed)
                                    boosting = false
                                }
                                if (mode == 1) {
                                    seekPreview = null
                                    seekDelta = 0
                                }
                                if (mode == 2) {
                                    volumeLevel = null
                                    brightnessLevel = null
                                }
                            }
                        }

                        when (mode) {
                            3 -> {
                                player.setPlaybackSpeed(currentSpeed)
                                boosting = false
                            }
                            1 -> {
                                seekPreview?.let { player.seekTo(it) }
                                burst = Burst(seekDelta >= 0, System.nanoTime())
                                seekPreview = null
                                seekDelta = 0
                            }
                            2 -> {
                                scope.launch {
                                    delay(650)
                                    volumeLevel = null
                                    brightnessLevel = null
                                }
                            }
                            else -> {
                                val now = System.currentTimeMillis()
                                if (now - lastTap < 300) {
                                    lastTap = 0
                                    // The first tap of the pair queued a toggle;
                                    // this seek replaces it, so cancel the timer.
                                    tapToken++
                                    val forward = start.x > screenW / 2f
                                    val raw = player.currentPosition + if (forward) 10_000 else -10_000
                                    // A zero duration means "not known yet"; clamping
                                    // to it would seek back to 0 instead of +10s.
                                    val target = if (currentDuration > 0) raw.coerceIn(0, currentDuration)
                                    else raw.coerceAtLeast(0)
                                    player.seekTo(target)
                                    position = target
                                    burst = Burst(forward, System.nanoTime())
                                    controlsVisible = true
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } else {
                                    lastTap = now
                                    val token = ++tapToken
                                    scope.launch {
                                        delay(260)
                                        if (tapToken == token) controlsVisible = !controlsVisible
                                    }
                                }
                            }
                        }
                    }
                }
        )

        if (buffering && error == null) {
            Box(Modifier.align(Alignment.Center).size(46.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent, strokeWidth = 2.dp)
            }
        }

        // Quality switch feedback, kept tiny so it never fights the video.
        if (switching || switchNote != null) {
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 24.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 13.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (switching) {
                    CircularProgressIndicator(
                        color = palette.accent,
                        strokeWidth = 1.5.dp,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        "Switching quality…",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                    )
                } else {
                    switchNote?.let { note ->
                        Text(
                            note,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                        )
                    }
                }
            }
        }

        // Double-tap burst
        burst?.let { b ->
            key(b.id) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 46.dp),
                    contentAlignment = if (b.forward) Alignment.CenterEnd else Alignment.CenterStart,
                ) {
                    SeekBurst(b.forward) { burst = null }
                }
            }
        }

        // Horizontal scrub preview
        seekPreview?.let { target ->
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 26.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    fmt(target),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                Text(
                    (if (seekDelta >= 0) "+" else "−") + fmt(abs(seekDelta)),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.accent,
                )
            }
        }

        // Hold-for-2x badge
        if (boosting) {
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 24.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 13.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Speed, null, tint = palette.accent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text("2× playing", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
        }

        // Volume / brightness HUD
        volumeLevel?.let { level ->
            GestureHud(
                icon = if (level <= 0f) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                level = level,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 22.dp),
            )
        }
        brightnessLevel?.let { level ->
            GestureHud(
                icon = Icons.Rounded.Brightness6,
                level = level,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 22.dp),
            )
        }

        error?.let { message ->
            PlayerError(message, onRetry = {
                error = null
                player.prepare()
                player.play()
            }, onBack = onBack)
        }

        // Resume prompt: never jump the viewer without asking first.
        resumeAt?.takeIf { error == null }?.let { saved ->
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, bottom = 108.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.82f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Continue watching",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.55f),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Resume from ${fmt(saved)}",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                    )
                }
                Text(
                    "Start over",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.68f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(role = Role.Button) {
                            resumeAt = null
                            player.seekTo(0)
                            controlsVisible = true
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(palette.accent)
                        .clickable(role = Role.Button) {
                            player.seekTo(saved)
                            resumeAt = null
                            controlsVisible = true
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(
                        "Resume",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.onAccent,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = !locked && error == null && (controlsVisible || sheet != Sheet.NONE),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.62f),
                                0.22f to Color.Black.copy(alpha = 0.18f),
                                0.62f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.92f),
                            )
                        )
                )

                Row(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .windowInsetsPadding(WindowInsets.displayCutout)
                        .padding(start = 8.dp, end = 8.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(start = 4.dp, end = 6.dp)
                    ) {
                        Text(
                            details.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            buildString {
                                append(release.provider.short)
                                if (season > 0) append("  ·  S$season E$episode")
                                if (release.provider == ProviderKind.LOCAL) {
                                    append("  ·  On this device")
                                } else {
                                    append("  ·  ").append(qualityLabel(release))
                                    release.codec?.let { append("  ·  $it") }
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.55f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (details.isSeries) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { vm.playNextEpisode(details, season, episode) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.SkipNext,
                                contentDescription = "Next episode",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) {
                                    runCatching {
                                        activity?.enterPictureInPictureMode(
                                            PictureInPictureParams.Builder()
                                                .setAspectRatio(Rational(16, 9))
                                                .build()
                                        )
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.PictureInPictureAlt,
                                contentDescription = "Picture in picture",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                }

                Row(
                    Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(26.dp),
                ) {
                    PlayerCircle(
                        { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) },
                        size = 46,
                        fill = 0.14f,
                        label = "Rewind 10 seconds",
                    ) {
                        Icon(Icons.Rounded.Replay10, null, tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Box(
                        Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .semantics {
                                contentDescription = if (isPlaying) "Pause" else "Play"
                                role = Role.Button
                            }
                            .clickable {
                                haptic()
                                if (player.isPlaying) player.pause() else player.play()
                                controlsVisible = true
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            null,
                            tint = palette.onAccent,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    PlayerCircle(
                        {
                            val raw = player.currentPosition + 10_000
                            player.seekTo(if (duration > 0) raw.coerceAtMost(duration) else raw)
                        },
                        size = 46,
                        fill = 0.14f,
                        label = "Forward 10 seconds",
                    ) {
                        Icon(Icons.Rounded.Forward10, null, tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                }

                // Lock rail: thumb height on the left edge, the way MX Player
                // does it. The cutout inset keeps it on-screen in landscape,
                // where a camera hole can otherwise sit right on the corner.
                Column(
                    Modifier
                        .align(Alignment.CenterStart)
                        .windowInsetsPadding(WindowInsets.displayCutout)
                        .padding(start = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PlayerCircle(
                        onClick = {
                            locked = true
                            controlsVisible = false
                            lockUiVisible = true
                            lockHint = true
                        },
                        size = 46,
                        fill = 0.30f,
                        label = "Lock controls",
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "LOCK",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                        color = Color.White.copy(alpha = 0.5f),
                    )
                }

                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .windowInsetsPadding(WindowInsets.displayCutout)
                        .padding(start = 18.dp, end = 18.dp, bottom = 6.dp)
                ) {
                    PlayerSeekBar(
                        position = position,
                        duration = duration,
                        buffered = buffered,
                        accent = palette.accent,
                        onSeek = {
                            player.seekTo(it)
                            position = it
                            controlsVisible = true
                        },
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            fmt(position),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                        )
                        Text(
                            "  /  ${fmt(duration)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.45f),
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "−${fmt((duration - position).coerceAtLeast(0))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.45f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    val qualityTag = if (release.provider == ProviderKind.LOCAL) {
                        "Local"
                    } else {
                        qualityLabel(release)
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ToolAction(Icons.Rounded.Speed, "${speed}x") { sheet = Sheet.SPEED }
                        ToolAction(Icons.Rounded.Subtitles, "Subs") { sheet = Sheet.SUBTITLE }
                        ToolAction(Icons.Rounded.Audiotrack, "Audio") { sheet = Sheet.AUDIO }
                        ToolAction(Icons.Rounded.HighQuality, qualityTag) { sheet = Sheet.QUALITY }
                        ToolAction(Icons.Rounded.AspectRatio, aspectLabel(resizeMode)) {
                            resizeMode = when (resizeMode) {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        }
                        ToolAction(Icons.Rounded.ScreenRotation, "Rotate") {
                            // Use the actual current orientation: requestedOrientation
                            // is UNSPECIFIED when the player opens already in
                            // landscape, which made the button a no-op.
                            val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                            activity?.requestedOrientation =
                                if (landscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        }
                    }
                }
            }
        }

        // Locked mode: the unlock affordance sits exactly where the lock was,
        // then fades out so nothing sits on top of the video.
        AnimatedVisibility(
            visible = locked && lockUiVisible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .align(Alignment.CenterStart)
                        .windowInsetsPadding(WindowInsets.displayCutout)
                        .padding(start = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PlayerCircle(
                        onClick = {
                            locked = false
                            lockHint = false
                            lockUiVisible = false
                            controlsVisible = true
                        },
                        size = 46,
                        fill = 0.45f,
                        label = "Unlock controls",
                    ) {
                        Icon(
                            Icons.Rounded.LockOpen,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    AnimatedVisibility(visible = lockHint, enter = fadeIn(), exit = fadeOut()) {
                        Text(
                            "UNLOCK",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                            color = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }

        // One row per available source, best quality first. The sheet scrolls
        // when a title has many mirrors instead of squeezing them together.
        val qualityOptions = remember(release, vm.playbackReleases) {
            (listOf(release) + vm.playbackReleases)
                .distinctBy { it.key }
                .sortedWith(
                    compareByDescending<Release> { it.resolution }
                        .thenBy { it.provider.short }
                )
        }

        AnimatedVisibility(
            visible = sheet != Sheet.NONE,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            TrackPanel(
                sheet = sheet,
                player = player,
                speed = speed,
                subtitles = source.subtitles,
                current = release,
                qualities = qualityOptions,
                onSpeed = {
                    speed = it
                    player.setPlaybackSpeed(it)
                },
                onQuality = { chosen ->
                    sheet = Sheet.NONE
                    if (chosen.key != release.key) {
                        carryPosition = player.currentPosition
                        switching = true
                        vm.play(details, chosen)
                    }
                },
                onClose = { sheet = Sheet.NONE },
            )
        }
    }
}

/* ------------------------------------------------------------------ */

@Composable
private fun SeekBurst(forward: Boolean, onDone: () -> Unit) {
    val scale = remember { Animatable(0.7f) }
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        launch { scale.animateTo(1f, tween(240, easing = FastOutSlowInEasing)) }
        alpha.animateTo(0f, tween(380, delayMillis = 300))
        onDone()
    }
    Column(
        Modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
            }
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            if (forward) Icons.Rounded.Forward10 else Icons.Rounded.Replay10,
            null,
            tint = Color.White,
            modifier = Modifier.size(30.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (forward) "+10 sec" else "−10 sec",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
        )
    }
}

@Composable
private fun GestureHud(icon: ImageVector, level: Float, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.62f))
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .size(width = 4.dp, height = 74.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f))
        ) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(74.dp * level.coerceIn(0f, 1f))
                    .background(LocalMoviyanPalette.current.accent)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "${(level.coerceIn(0f, 1f) * 100).toInt()}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
        )
    }
}

/**
 * Slim scrubber in the MX Player idiom: a buffered underlay, an accent
 * progress fill and a small thumb. Dragging keeps a local preview so the bar
 * never fights the position ticker, then commits on release.
 */
@Composable
private fun PlayerSeekBar(
    position: Long,
    duration: Long,
    buffered: Long,
    accent: Color,
    onSeek: (Long) -> Unit,
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var trackWidth by remember { mutableStateOf(1f) }
    var focused by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val progress = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val bufferedFraction = if (duration > 0) (buffered.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val shown = dragFraction ?: progress
    val thumbPx = with(LocalDensity.current) { 11.dp.toPx() }

    Box(
        Modifier
            .fillMaxWidth()
            .height(30.dp)
            .border(
                width = if (focused) 1.5.dp else 0.dp,
                color = if (focused) accent else Color.Transparent,
                shape = RoundedCornerShape(8.dp),
            )
            .onFocusChanged { focused = it.isFocused }
            .semantics {
                contentDescription = "Playback position"
                stateDescription = "${fmt(position)} of ${fmt(duration)}"
                progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                setProgress { target ->
                    if (duration > 0f) {
                        onSeek((target.coerceIn(0f, 1f) * duration).toLong())
                        true
                    } else false
                }
            }
            .focusable()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> {
                        onSeek((position - 10_000).coerceAtLeast(0))
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        true
                    }
                    Key.DirectionRight -> {
                        val raw = position + 10_000
                        onSeek(if (duration > 0) raw.coerceAtMost(duration) else raw)
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        true
                    }
                    else -> false
                }
            }
            .onSizeChanged { trackWidth = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(duration) {
                detectTapGestures { offset ->
                    val f = (offset.x / trackWidth).coerceIn(0f, 1f)
                    if (duration > 0) onSeek((f * duration).toLong())
                }
            }
            .pointerInput(duration) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragFraction = (offset.x / trackWidth).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        dragFraction?.let { f ->
                            if (duration > 0) onSeek((f * duration).toLong())
                        }
                        dragFraction = null
                    },
                    onDragCancel = { dragFraction = null },
                    onHorizontalDrag = { change, _ ->
                        dragFraction = (change.position.x / trackWidth).coerceIn(0f, 1f)
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.20f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(bufferedFraction)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.34f))
            )
            Box(
                Modifier
                    .fillMaxWidth(shown)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
        }
        Box(
            Modifier
                .offset { IntOffset((shown * trackWidth - thumbPx / 2f).roundToInt(), 0) }
                .size(11.dp)
                .clip(CircleShape)
                .background(accent)
        )
    }
}

@Composable
private fun PlayerCircle(
    onClick: () -> Unit,
    size: Int = 40,
    fill: Float = 0.22f,
    modifier: Modifier = Modifier,
    label: String? = null,
    content: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Box(
        modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = fill))
            .semantics {
                if (label != null) contentDescription = label
                role = Role.Button
            }
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun ToolAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .semantics {
                contentDescription = label
                role = Role.Button
            }
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 7.dp, vertical = 6.dp),
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(21.dp))
        Spacer(Modifier.height(5.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp),
            color = Color.White.copy(alpha = 0.55f),
            maxLines = 1,
        )
    }
}

@Composable
private fun PlayerError(message: String, onRetry: () -> Unit, onBack: () -> Unit) {
    val palette = LocalMoviyanPalette.current
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.90f))
            // Swallow taps so they cannot reach the gesture surface underneath
            // and start a hidden seek/volume gesture while the error is shown.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 340.dp)
                .padding(horizontal = 28.dp),
        ) {
            Box(
                Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.size(25.dp),
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                "Playback stopped",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
            Spacer(Modifier.height(7.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.58f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable(role = Role.Button, onClick = onBack)
                        .padding(horizontal = 22.dp, vertical = 12.dp)
                ) {
                    Text("Go back", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(palette.accent)
                        .clickable(role = Role.Button, onClick = onRetry)
                        .padding(horizontal = 22.dp, vertical = 12.dp)
                ) {
                    Text(
                        "Try again",
                        color = palette.onAccent,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/** Maps a decoder/network failure onto copy a viewer can act on. */
private fun playbackMessage(e: PlaybackException): String = when (e.errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> ErrorText.OFFLINE

    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
    PlaybackException.ERROR_CODE_TIMEOUT -> ErrorText.TIMEOUT

    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
    PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
    PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> ErrorText.SOURCE_FAILED

    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
    PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> ErrorText.PLAYBACK_FORMAT

    else -> ErrorText.PLAYBACK
}

@Composable
private fun TrackPanel(
    sheet: Sheet,
    player: ExoPlayer,
    speed: Float,
    subtitles: List<Subtitle>,
    current: Release,
    qualities: List<Release>,
    onSpeed: (Float) -> Unit,
    onQuality: (Release) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalMoviyanPalette.current
    var tracks by remember { mutableStateOf(player.currentTracks) }
    DisposableEffect(player) {
        // A quality switch hands over a fresh player; without this the sheet
        // would keep listing the tracks of the one that was just released.
        tracks = player.currentTracks
        val listener = object : Player.Listener {
            override fun onTracksChanged(t: Tracks) {
                tracks = t
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(onClick = onClose)) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                .background(MaterialTheme.colorScheme.surface)
                .navigationBarsPadding()
                // Consume taps on the sheet so they do not dismiss it, without
                // adding a fake unlabeled button to the accessibility tree.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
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
            Text(
                when (sheet) {
                    Sheet.SPEED -> "Playback speed"
                    Sheet.SUBTITLE -> "Subtitles"
                    Sheet.AUDIO -> "Audio track"
                    Sheet.QUALITY -> "Source"
                    Sheet.NONE -> ""
                },
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(Modifier.height(14.dp))

            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                when (sheet) {
                Sheet.SPEED -> {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { value ->
                            val selected = speed == value
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(
                                        if (selected) palette.accent
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .selectable(
                                        selected = selected,
                                        role = Role.RadioButton,
                                        onClick = { onSpeed(value) },
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    "${value}x",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) palette.onAccent else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                Sheet.QUALITY -> {
                    if (current.provider == ProviderKind.LOCAL) {
                        TrackRow("Original file", true, hint = "On this device") {}
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Local videos play at their native quality.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            if (qualities.size == 1) "1 source available"
                            else "${qualities.size} sources available",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        qualities.forEach { option ->
                            val selected = option.key == current.key
                            TrackRow(
                                label = qualityLabel(option),
                                selected = selected,
                                hint = buildString {
                                    append(option.provider.short)
                                    option.language?.takeIf { it.isNotBlank() }
                                        ?.let { append("  ·  ").append(it) }
                                    formatSize(option.sizeBytes)?.let { append("  ·  ").append(it) }
                                },
                            ) {
                                if (selected) onClose() else onQuality(option)
                            }
                        }
                    }
                }

                Sheet.AUDIO -> {
                    val groups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                    if (groups.isEmpty()) {
                        Text(
                            "No alternate audio",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    groups.forEach { group ->
                        (0 until group.length).forEach { index ->
                            val format = group.getTrackFormat(index)
                            val label = format.label ?: format.language?.uppercase() ?: "Track ${index + 1}"
                            TrackRow(label, group.isTrackSelected(index)) {
                                player.trackSelectionParameters = player.trackSelectionParameters
                                    .buildUpon()
                                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index))
                                    .build()
                                onClose()
                            }
                        }
                    }
                }

                Sheet.SUBTITLE -> {
                    val groups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
                    // "Off" is the state when nothing is selected, whether the
                    // viewer turned text off or the file simply has none chosen.
                    val anySelected = groups.any { group ->
                        (0 until group.length).any { group.isTrackSelected(it) }
                    }
                    TrackRow("Off", !anySelected) {
                        player.trackSelectionParameters = player.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                            .build()
                        onClose()
                    }
                    groups.forEach { group ->
                        (0 until group.length).forEach { index ->
                            val format = group.getTrackFormat(index)
                            val label = format.label ?: format.language?.uppercase() ?: "Subtitle ${index + 1}"
                            TrackRow(label, group.isTrackSelected(index)) {
                                player.trackSelectionParameters = player.trackSelectionParameters
                                    .buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index))
                                    .build()
                                onClose()
                            }
                        }
                    }
                    if (groups.isEmpty()) {
                        Text(
                            "No embedded subtitles found",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (subtitles.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${subtitles.size} external subtitle files attached",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Sheet.NONE -> Unit
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun TrackRow(
    label: String,
    selected: Boolean,
    hint: String? = null,
    onClick: () -> Unit,
) {
    val palette = LocalMoviyanPalette.current
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) palette.accent else MaterialTheme.colorScheme.onSurface,
            )
            if (hint != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                null,
                tint = palette.accent,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

private fun fmt(ms: Long): String {
    if (ms <= 0) return "0:00"
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

private fun aspectLabel(mode: Int): String = when (mode) {
    AspectRatioFrameLayout.RESIZE_MODE_FIT -> "Fit"
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
    AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Fill"
    else -> "Fit"
}
