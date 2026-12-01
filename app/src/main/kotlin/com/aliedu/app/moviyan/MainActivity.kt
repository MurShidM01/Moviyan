package com.aliedu.app.moviyan

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.aliedu.app.moviyan.ui.theme.FabShape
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
                LaunchedEffect(Unit) { vm.checkForUpdates() }
                Box(Modifier.fillMaxSize()) {
                    MoviyanRoot(vm)
                    IntroSplash(vm)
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
                        vm.openDetails(item.id)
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
                        vm.openDetails(com.aliedu.app.moviyan.data.model.MediaId(provider, value))
                    }
                }
                DetailsScreen(vm) { nav.popBackStack() }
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
                        .clickable { onSelect(tab.route) }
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
                            contentDescription = tab.label,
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

/**
 * The one and only splash, drawn in the theme the viewer actually picked: the
 * system splash is reduced to a bare background (transparent icon), so this is
 * the only splash they see — background, ink and accent all come from the
 * active palette, light or dark.
 */
@Composable
private fun IntroSplash(vm: MainViewModel) {
    val palette = LocalMoviyanPalette.current
    val update = vm.updateState
    var visible by remember { mutableStateOf(true) }
    var started by remember { mutableStateOf(false) }
    // The system splash can only use an XML colour, so start from that exact
    // value and cross-fade into the theme the viewer picked. No hard cut.
    val systemCanvas = colorResource(R.color.splash_background)
    val canvas by animateColorAsState(
        targetValue = if (started) MaterialTheme.colorScheme.background else systemCanvas,
        animationSpec = tween(durationMillis = 340),
        label = "splashCanvas",
    )
    val progress by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 720, easing = LinearEasing),
        label = "splashProgress",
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

    LaunchedEffect(Unit) {
        started = true
        delay(900)
        visible = false
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(60)),
        exit = fadeOut(tween(280)),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(canvas),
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
                AnimatedVisibility(
                    visible = update is UpdateState.Available,
                    enter = fadeIn(tween(240)),
                ) {
                    val version = (update as? UpdateState.Available)?.version.orEmpty()
                    Row(
                        Modifier
                            .padding(top = 14.dp)
                            .clip(CircleShape)
                            .background(palette.accent.copy(alpha = 0.14f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.SystemUpdateAlt,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "$version available",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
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
