package com.aliedu.app.moviyan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.core.Connectivity
import com.aliedu.app.moviyan.ui.components.FamilyModeDialog
import com.aliedu.app.moviyan.ui.components.LocalFamilyBlockedNotice
import com.aliedu.app.moviyan.ui.components.LocalFamilyMode
import com.aliedu.app.moviyan.ui.components.UpdateDialog
import com.aliedu.app.moviyan.ui.state.MainViewModel
import com.aliedu.app.moviyan.ui.state.UpdateState
import com.aliedu.app.moviyan.ui.screens.DetailsScreen
import com.aliedu.app.moviyan.ui.screens.DownloadsScreen
import com.aliedu.app.moviyan.ui.screens.HomeScreen
import com.aliedu.app.moviyan.ui.screens.LibraryScreen
import com.aliedu.app.moviyan.ui.screens.PlayerScreen
import com.aliedu.app.moviyan.ui.screens.SearchScreen
import com.aliedu.app.moviyan.ui.screens.SettingsScreen
import com.aliedu.app.moviyan.ui.theme.LocalMoviyanPalette
import com.aliedu.app.moviyan.ui.theme.MoviyanTheme
import com.aliedu.app.moviyan.ui.theme.onAccent
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        setContent {
            val vm: MainViewModel = viewModel()
            val prefs by vm.prefs.collectAsStateWithLifecycle()
            MoviyanTheme(theme = prefs.theme) {
                CompositionLocalProvider(
                    LocalFamilyMode provides prefs.familyMode,
                ) {
                    LaunchedEffect(Unit) { vm.checkForUpdates(force = true) }
                    var splashDone by remember { mutableStateOf(false) }
                    val update = vm.updateState
                    Box(Modifier.fillMaxSize()) {
                        MoviyanRoot(vm)
                        IntroSplash(vm) { splashDone = true }
                    }
                    if (splashDone && update is UpdateState.Available) {
                        UpdateDialog(
                            version = update.version,
                            download = vm.updateDownload,
                            hasApk = update.apk != null,
                            apkSize = update.apk?.size,
                            notes = update.notes,
                            publishedAt = update.publishedAt,
                            onUpdate = { vm.startUpdateDownload() },
                            onInstall = { vm.installUpdate() },
                            onOpenRelease = {
                                val parsed = Uri.parse(update.url)
                                val host = parsed.host?.lowercase().orEmpty()
                                val trusted = parsed.scheme.equals("https", true) &&
                                    (host == "github.com" || host.endsWith(".github.com"))
                                val safeUri = if (trusted) parsed else Uri.parse(BuildConfig.GITHUB_RELEASES)
                                runCatching {
                                    startActivity(Intent(Intent.ACTION_VIEW, safeUri))
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun encodeKey(key: String): String =
    Base64.encodeToString(key.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

private fun decodeKey(value: String): String =
    runCatching {
        String(Base64.decode(value, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))
    }.getOrDefault(value)

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Home", Icons.Rounded.Home),
    Tab("downloads", "Downloads", Icons.Rounded.Download),
    Tab("library", "Library", Icons.Rounded.Bookmark),
    Tab("settings", "Settings", Icons.Rounded.Tune),
)

@Composable
private fun MoviyanRoot(vm: MainViewModel) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showBar = route in tabs.map { it.route }

    // The downloads table remembers what was saved, not what is still on disk.
    // Re-check it every time the app comes back so a file moved or deleted in
    // the system file manager disappears from Downloads right away.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.verifyDownloads()
                vm.refreshLocalVideos()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Ask for notification permission up front so download progress can post
    // its notification later without interrupting playback.
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(vm.playback) {
        if (vm.playback != null && route != "player") {
            nav.navigate("player") { launchSingleTop = true }
        }
    }

    var blockedTitle by remember { mutableStateOf<String?>(null) }
    val familyBlock by vm.familyBlockTitle.collectAsStateWithLifecycle()

    // Synchronize the card-triggered block and the ViewModel-triggered block
    // into one dialog. The VM signal also pops the user back from Details.
    val activeBlock = blockedTitle ?: familyBlock
    LaunchedEffect(familyBlock) {
        if (familyBlock != null && route?.startsWith("details/") == true) {
            nav.popBackStack()
        }
    }

    CompositionLocalProvider(
        LocalFamilyBlockedNotice provides { blockedTitle = it },
    ) {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        NavHost(
            navController = nav,
            startDestination = "home",
            enterTransition = { fadeIn(tween(240)) },
            exitTransition = { fadeOut(tween(160)) },
            popEnterTransition = { fadeIn(tween(220)) },
            popExitTransition = { fadeOut(tween(160)) },
            modifier = Modifier.fillMaxSize(),
        ) {
            composable("home") {
                HomeScreen(
                    vm = vm,
                    prefs = prefs,
                    onOpen = { item ->
                        // Start the load before the route composes, so the new
                        // screen never shows the previous title for a frame.
                        vm.openDetails(item.id)
                        nav.navigate("details/${encodeKey(item.id.key)}")
                    },
                    onPlayNow = { item ->
                        vm.openDetails(item.id, autoPlay = true)
                        nav.navigate("details/${encodeKey(item.id.key)}")
                    },
                    onSearch = { nav.navigate("search") { launchSingleTop = true } },
                    onHistory = { entry ->
                        if (entry.details.id.provider == ProviderKind.LOCAL) {
                            vm.playLocalFromHistory(entry)
                        } else {
                            vm.openDetails(entry.details.id)
                            nav.navigate("details/${encodeKey(entry.details.id.key)}")
                        }
                    },
                )
            }
            composable("search") {
                SearchScreen(vm) { item ->
                    vm.openDetails(item.id)
                    nav.navigate("details/${encodeKey(item.id.key)}")
                }
            }
            composable("downloads") { DownloadsScreen(vm) }
            composable("library") {
                LibraryScreen(
                    vm = vm,
                    onOpen = { item ->
                        vm.openDetails(item.id)
                        nav.navigate("details/${encodeKey(item.id.key)}")
                    },
                    onHistory = { entry ->
                        if (entry.details.id.provider == ProviderKind.LOCAL) {
                            vm.playLocalFromHistory(entry)
                        } else {
                            vm.openDetails(entry.details.id)
                            nav.navigate("details/${encodeKey(entry.details.id.key)}")
                        }
                    },
                    onPlayLocal = { video -> vm.playLocal(video) },
                )
            }
            composable("settings") { SettingsScreen(vm) }

            composable("details/{key}") { entry ->
                val key = decodeKey(entry.arguments?.getString("key").orEmpty())
                LaunchedEffect(key) {
                    val provider = runCatching { ProviderKind.valueOf(key.substringBefore(':')) }.getOrNull()
                    val value = key.substringAfter(':', "")
                    if (provider != null && value.isNotBlank()) {
                        val id = com.aliedu.app.moviyan.data.model.MediaId(provider, value)
                        // A tap already asked for this title before navigating;
                        // only a deep link or a restored screen needs the load.
                        if (!vm.isShowing(id)) vm.openDetails(id)
                    }
                }
                DetailsScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onOpen = { item ->
                        vm.openDetails(item.id)
                        nav.navigate("details/${encodeKey(item.id.key)}")
                    },
                    onSwitchAudio = { id ->
                        // The dub is its own subject, so the route has to move
                        // with it; replacing the entry keeps Back going to the
                        // page the viewer came from, not the previous audio.
                        val current = nav.currentDestination?.id
                        vm.openDetails(id)
                        nav.navigate("details/${encodeKey(id.key)}") {
                            if (current != null) popUpTo(current) { inclusive = true }
                        }
                    },
                )
            }

            composable("player") {
                // Hold the last playback while the exit transition runs, otherwise
                // the now-null state pops the back stack a second time and lands
                // the user on Home instead of the details screen.
                var last by remember { mutableStateOf(vm.playback) }
                vm.playback?.let { last = it }
                val current = vm.playback ?: last

                if (current == null) {
                    LaunchedEffect(Unit) { nav.popBackStack() }
                } else {
                    val leave = {
                        nav.popBackStack()
                        vm.consumePlayback()
                    }
                    BackHandler(onBack = leave)
                    androidx.compose.runtime.DisposableEffect(Unit) {
                        onDispose { vm.consumePlayback() }
                    }
                    PlayerScreen(
                        vm = vm,
                        details = current.first,
                        release = current.second,
                        onBack = leave,
                    )
                }
            }
        }

        val activeDownloads by vm.activeDownloadCount.collectAsStateWithLifecycle()

        if (showBar) {
            MoviyanBottomBar(
                route = route,
                badge = activeDownloads,
                onSelect = { target ->
                    nav.navigate(target) {
                        popUpTo("home") { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        activeBlock?.let { title ->
            FamilyModeDialog(
                title = title,
                onDismiss = {
                    blockedTitle = null
                    vm.clearFamilyBlock()
                },
                onOpenSettings = {
                    blockedTitle = null
                    vm.clearFamilyBlock()
                    nav.navigate("settings") {
                        popUpTo("home") { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        }
    }
    }
}

@Composable
private fun MoviyanBottomBar(
    route: String?,
    badge: Int,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMoviyanPalette.current
    Column(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f))
        )
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val selected = route == tab.route
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onSelect(tab.route) },
                        )
                        .padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // The highlight lives in its own clipped layer: clipping the
                    // outer box used to shear the corner off the download badge.
                    Box(
                        Modifier.size(width = 44.dp, height = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) palette.accent.copy(alpha = 0.14f)
                                    else Color.Transparent
                                )
                        )
                        Icon(
                            tab.icon,
                            contentDescription = null,
                            tint = if (selected) palette.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                        if (tab.route == "downloads" && badge > 0) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent)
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
                                    color = palette.onAccent,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) palette.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private enum class SplashPhase { CONNECTION, PROVIDERS, VERSION }

/**
 * The one and only splash, drawn in the theme the viewer actually picked: the
 * system splash is reduced to a bare background (transparent icon), so this is
 * the only splash they see — background, ink and accent all come from the
 * active palette, light or dark.
 */
@Composable
private fun IntroSplash(vm: MainViewModel, onFinished: () -> Unit) {
    val palette = LocalMoviyanPalette.current
    var visible by remember { mutableStateOf(true) }
    var started by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    // The system splash can only use an XML colour, so start from that exact
    // value and cross-fade into the theme the viewer picked. No hard cut.
    val systemCanvas = colorResource(R.color.splash_background)
    val canvas by animateColorAsState(
        targetValue = if (started) MaterialTheme.colorScheme.background else systemCanvas,
        animationSpec = tween(durationMillis = 340),
        label = "splashCanvas",
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 420),
        label = "splashAlpha",
    )
    val markScale by animateFloatAsState(
        targetValue = if (started) 1f else 0.92f,
        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
        label = "splashScale",
    )

    var phase by remember { mutableStateOf(SplashPhase.CONNECTION) }
    var online by remember { mutableStateOf(true) }
    var providerCount by remember { mutableIntStateOf(0) }
    var versionRevealed by remember { mutableStateOf(false) }
    var skipped by remember { mutableStateOf(false) }
    val context = LocalContext.current

    // A short minimum, then wait for the release probe so the splash never ends
    // before the answer arrives. A tap skips immediately; the probe keeps
    // running and the update dialog still appears once it settles. The ceiling
    // keeps a dead connection from trapping anyone here.
    LaunchedEffect(Unit) {
        started = true
        val began = System.currentTimeMillis()
        val minimum = 3_000L
        val ceiling = 12_000L

        suspend fun waitPhase(ms: Long) {
            val until = System.currentTimeMillis() + ms
            while (!skipped && System.currentTimeMillis() < until) delay(50)
        }

        phase = SplashPhase.CONNECTION
        online = Connectivity.isOnline(context)
        waitPhase(1_400)

        if (!skipped) {
            phase = SplashPhase.PROVIDERS
            providerCount = vm.prefs.value.enabledProviders.size
            waitPhase(1_200)
        }

        if (!skipped) {
            phase = SplashPhase.VERSION
            val versionBegan = System.currentTimeMillis()
            while (true) {
                val elapsed = System.currentTimeMillis() - began
                val state = vm.updateState
                val settled = state !is UpdateState.Checking && state !is UpdateState.Idle
                if (!versionRevealed && System.currentTimeMillis() - versionBegan >= 700) {
                    versionRevealed = true
                }
                progress = (elapsed.toFloat() / minimum).coerceIn(0f, 0.97f)
                if (skipped || (elapsed >= minimum && (settled || elapsed >= ceiling))) break
                delay(80)
            }
        }
        progress = 1f
        delay(if (skipped) 40 else 180)
        visible = false
        onFinished()
    }

    val updateState = vm.updateState
    val checking = phase != SplashPhase.VERSION ||
        !versionRevealed ||
        updateState is UpdateState.Checking ||
        updateState is UpdateState.Idle
    val status = when {
        phase == SplashPhase.CONNECTION -> "Checking internet connection…"
        phase == SplashPhase.PROVIDERS -> "Checking $providerCount providers…"
        !versionRevealed -> "Checking version…"
        updateState is UpdateState.Available -> "${updateState.version} available"
        updateState is UpdateState.Current -> "Up to date"
        !online -> "No connection · starting offline"
        updateState is UpdateState.NoReleases -> "Ready"
        updateState is UpdateState.Unavailable -> "Couldn't reach the update server"
        else -> "Checking version…"
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(60)),
        exit = fadeOut(tween(280)),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(canvas)
                .clickable(onClickLabel = "Skip intro") { skipped = true },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset(y = (-16).dp)
                    .alpha(contentAlpha)
                    .scale(markScale),
            ) {
                Image(
                    painter = painterResource(R.drawable.moviyan_mark),
                    contentDescription = null,
                    modifier = Modifier.size(108.dp),
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    "MOVIYAN",
                    style = MaterialTheme.typography.titleLarge.copy(
                        letterSpacing = 7.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                AnimatedContent(
                    targetState = status,
                    transitionSpec = {
                        (slideInVertically { it / 2 } + fadeIn(tween(180))) togetherWith
                            (slideOutVertically { -it / 2 } + fadeOut(tween(140)))
                    },
                    label = "splashStatus",
                ) { line ->
                    Row(
                        Modifier.padding(top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (checking) {
                            CircularProgressIndicator(
                                color = palette.accent,
                                strokeWidth = 1.5.dp,
                                modifier = Modifier.size(11.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                        }
                        Text(
                            line,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (updateState is UpdateState.Available) palette.accent
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 58.dp)
                    .width(84.dp)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                )
            }
        }
    }
}
