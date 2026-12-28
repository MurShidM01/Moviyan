package com.aliedu.app.moviyan.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aliedu.app.moviyan.R
import com.aliedu.app.moviyan.BuildConfig
import com.aliedu.app.moviyan.core.Net
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import com.aliedu.app.moviyan.core.array
import com.aliedu.app.moviyan.core.isLocalOrPrivateHost
import com.aliedu.app.moviyan.core.runCatchingCancellable
import com.aliedu.app.moviyan.core.str
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.provider.AddonConfig
import com.aliedu.app.moviyan.ui.state.UpdateState
import com.aliedu.app.moviyan.ui.state.MainViewModel
import com.aliedu.app.moviyan.ui.components.ConfirmDialog
import com.aliedu.app.moviyan.ui.components.Eyebrow
import com.aliedu.app.moviyan.ui.components.Hairline
import com.aliedu.app.moviyan.ui.components.Pressable
import com.aliedu.app.moviyan.ui.components.SelectChip
import com.aliedu.app.moviyan.ui.theme.LocalMoviyanPalette
import com.aliedu.app.moviyan.ui.theme.border
import com.aliedu.app.moviyan.ui.theme.onAccent
import com.aliedu.app.moviyan.ui.theme.paletteFor
import com.aliedu.app.moviyan.ui.theme.themeOptions
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val palette = LocalMoviyanPalette.current
    var addonUrl by remember { mutableStateOf("") }
    var addonError by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    // The slider drags at frame rate; writing DataStore on every pixel made the
    // drag stutter. Keep the value locally and commit once the finger lifts.
    var subtitleScale by remember { mutableStateOf(prefs.subtitleScale) }
    LaunchedEffect(prefs.subtitleScale) { subtitleScale = prefs.subtitleScale }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 140.dp),
    ) {
        item {
            Eyebrow("Settings", color = palette.accent)
            Spacer(Modifier.height(8.dp))
            Text("Make it\nyours.", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(6.dp))
            Text(
                "Themes, sources and playback — all local.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
        }

        item { SectionLabel("Appearance") }
        item {
            Column(
                Modifier.padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                themeOptions.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { (key, label) ->
                            ThemeTile(
                                key = key,
                                label = label,
                                selected = prefs.theme == key,
                                modifier = Modifier.weight(1f),
                                onClick = { vm.setTheme(key) },
                            )
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        item { SectionLabel("Sources") }
        item {
            CardBlock {
                ProviderKind.entries.filterNot { it == ProviderKind.LOCAL }.forEachIndexed { index, kind ->
                    val enabled = kind.name in prefs.enabledProviders
                    if (index > 0) Hairline(Modifier.padding(horizontal = 2.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { vm.toggleProvider(kind.name) }
                            .padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(kind.label, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                when (kind) {
                                    ProviderKind.MOVIEBOX -> "Fast JSON API · widest catalogue"
                                    ProviderKind.FILMYFLOW -> "MovieBox catalogue · direct MP4 streams"
                                    ProviderKind.FOURKHDHUB -> "Direct mirrors · up to 4K"
                                    ProviderKind.DRAMACHI -> "Asian dramas & anime"
                                    ProviderKind.CINEMETA -> "Mainstream movies & series · IMDb"
                                    ProviderKind.ADDONS -> "Stremio addon ecosystem"
                                    ProviderKind.CIRCLEFT -> "BDIX intranet only"
                                    ProviderKind.DHAKAFLIX -> "BDIX intranet only"
                                    ProviderKind.LOCAL -> "Videos stored on this device"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        AppSwitch(enabled) { vm.toggleProvider(kind.name) }
                    }
                }
            }
        }

        item { SectionLabel("Addons") }
        item {
            CardBlock {
                if (prefs.addons.isEmpty()) {
                    Text(
                        "No addons installed yet. Paste a Stremio manifest URL below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                }
                prefs.addons.forEachIndexed { index, addon ->
                    if (index > 0) Hairline()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF5B2BFF), Color(0xFFFF2E9A))
                                    )
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                addon.name.take(1).uppercase(),
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                addon.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(1.dp))
                            Text(
                                buildList {
                                    if (addon.providesCatalog) add("catalog")
                                    if (addon.providesMeta) add("meta")
                                    if (addon.providesStream) add("streams")
                                }.joinToString(" · ").ifBlank { "addon" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        // Remove sits before the switch: a quiet ghost target that
                        // no longer collides with the toggle.
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .border(1.dp, MaterialTheme.colorScheme.border, CircleShape)
                                .clickable(role = Role.Button) {
                                    vm.saveAddons(prefs.addons.filterNot { it.manifestUrl == addon.manifestUrl })
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove ${addon.name}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        AppSwitch(addon.enabled) { on ->
                            vm.saveAddons(
                                prefs.addons.map {
                                    if (it.manifestUrl == addon.manifestUrl) it.copy(enabled = on) else it
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.border, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (addonUrl.isBlank()) {
                            Text(
                                "https://addon.example/manifest.json",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.padding(vertical = 11.dp),
                            )
                        }
                        BasicTextField(
                            value = addonUrl,
                            onValueChange = { addonUrl = it; addonError = null },
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(palette.accent),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 11.dp),
                        )
                    }
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (adding) MaterialTheme.colorScheme.surfaceVariant else palette.accent)
                            .clickable(enabled = !adding, role = Role.Button) {
                                if (addonUrl.isBlank()) return@clickable
                                adding = true
                                scope.launch {
                                    runCatchingCancellable { fetchAddon(addonUrl) }
                                        .onSuccess { config ->
                                            vm.saveAddons(
                                                prefs.addons.filterNot { it.manifestUrl == config.manifestUrl } + config
                                            )
                                            addonUrl = ""
                                        }
                                        .onFailure { addonError = "That add-on link couldn't be read. Check the URL and try again." }
                                    adding = false
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (adding) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = palette.accent,
                            )
                        } else {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = "Add add-on",
                                tint = palette.onAccent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                addonError?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        item { SectionLabel("Playback") }
        item {
            CardBlock {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Autoplay next episode", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Start the next one the moment this ends",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(prefs.autoplayNext) { vm.setAutoplay(it) }
                }
                Spacer(Modifier.height(14.dp))
                Hairline()
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Subtitle size", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(
                        "${(subtitleScale * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent,
                    )
                }
                Slider(
                    value = subtitleScale,
                    onValueChange = { subtitleScale = it },
                    onValueChangeFinished = { vm.setSubtitleScale(subtitleScale) },
                    valueRange = 0.7f..1.6f,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accent,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                )
                Spacer(Modifier.height(6.dp))
                Text("Preferred quality", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(9.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    listOf("auto", "2160p", "1080p", "720p").forEach { quality ->
                        SelectChip(
                            text = if (quality == "auto") "Auto" else quality,
                            selected = prefs.preferredQuality == quality,
                            onClick = { vm.setPreferredQuality(quality) },
                        )
                    }
                }
            }
        }

        item { SectionLabel("Family") }
        item {
            CardBlock {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Family mode", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Hides adult titles everywhere and blocks them from playing",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(prefs.familyMode) { vm.setFamilyMode(it) }
                }
            }
        }

        item { SectionLabel("Data") }
        item {
            CardBlock {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { confirmClear = true }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Clear watch history", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Removes progress and continue watching",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        item { SectionLabel("About") }
        item {
            CardBlock {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.moviyan_mark),
                        contentDescription = null,
                        modifier = Modifier.size(46.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Moviyan", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "${BuildConfig.VERSION_NAME}  ·  build ${BuildConfig.BUILD_STAMP}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    UpdatePill(vm.updateState)
                }
                Spacer(Modifier.height(8.dp))
                Hairline()
                AboutRow(
                    icon = Icons.Rounded.Code,
                    title = "Source code",
                    value = "github.com/MurShidM01/Moviyan",
                ) { openUrl(context, BuildConfig.GITHUB_URL) }
                Hairline()
                AboutRow(
                    icon = Icons.Rounded.NewReleases,
                    title = "Latest release",
                    value = releaseLabel(vm.updateState),
                    enabled = vm.updateState !is UpdateState.Checking,
                ) {
                    when (val state = vm.updateState) {
                        is UpdateState.Available -> openUrl(context, state.url)
                        is UpdateState.Unavailable -> vm.checkForUpdates(force = true)
                        UpdateState.Idle -> vm.checkForUpdates(force = true)
                        UpdateState.Checking -> Unit
                        else -> openUrl(context, BuildConfig.GITHUB_RELEASES)
                    }
                }
                Hairline()
                AboutRow(
                    icon = Icons.Rounded.BugReport,
                    title = "Report an issue",
                    value = "GitHub Issues",
                ) { openUrl(context, BuildConfig.GITHUB_ISSUES) }
                Hairline()
                AboutRow(
                    icon = Icons.Rounded.Description,
                    title = "License",
                    value = "MIT · open source",
                ) { openUrl(context, BuildConfig.GITHUB_LICENSE) }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "No ads. No tracking. No accounts.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                "Built with Jetpack Compose and Material 3.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    if (confirmClear) {
        ConfirmDialog(
            title = "Clear watch history?",
            message = "This removes your progress and Continue watching for every title. Your watchlist stays.",
            confirmLabel = "Clear",
            onConfirm = { vm.clearHistory() },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun UpdatePill(state: UpdateState) {
    val palette = LocalMoviyanPalette.current
    when (state) {
        is UpdateState.Checking -> CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            strokeWidth = 1.6.dp,
            color = palette.accent,
        )

        is UpdateState.Available -> Text(
            "UPDATE",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
            color = palette.onAccent,
            modifier = Modifier
                .clip(CircleShape)
                .background(palette.accent)
                .padding(horizontal = 9.dp, vertical = 4.dp),
        )

        else -> Unit
    }
}

private fun releaseLabel(state: UpdateState): String = when (state) {
    UpdateState.Idle -> "Tap to check"
    UpdateState.Checking -> "Checking for updates…"
    is UpdateState.Current -> "Up to date · ${state.version}"
    is UpdateState.Available -> "Update ${state.version} available"
    UpdateState.NoReleases -> "No releases yet · open GitHub"
    UpdateState.Unavailable -> "Couldn't check · tap to retry"
}

@Composable
private fun AboutRow(
    icon: ImageVector,
    title: String,
    value: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(1.dp))
            Text(
                value,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.Rounded.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(14.dp),
        )
    }
}

private fun openUrl(context: Context, url: String) {
    val parsed = url.trim().toHttpUrlOrNull() ?: return
    if (!parsed.isHttps) return
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(parsed.toString())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Eyebrow(
        text,
        color = LocalMoviyanPalette.current.accent,
        modifier = Modifier.padding(top = 22.dp, bottom = 8.dp, start = 2.dp),
    )
}

@Composable
private fun CardBlock(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f))
            .border(1.dp, MaterialTheme.colorScheme.border, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) { content() }
}

@Composable
private fun AppSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = LocalMoviyanPalette.current
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = palette.onAccent,
            checkedTrackColor = palette.accent,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
            uncheckedTrackColor = MaterialTheme.colorScheme.surface,
            uncheckedBorderColor = MaterialTheme.colorScheme.border,
        ),
    )
}

private suspend fun fetchAddon(raw: String): AddonConfig {
    var url = raw.trim()
    if (url.startsWith("stremio://")) url = "https://" + url.removePrefix("stremio://")
    if (!url.startsWith("http")) url = "https://$url"
    url = url.substringBefore('?').substringBefore('#')
    if (!url.endsWith("/manifest.json")) url = url.trimEnd('/') + "/manifest.json"
    val parsed = url.toHttpUrlOrNull() ?: error("Invalid add-on URL")
    if (!parsed.isHttps) error("Add-on URL must use HTTPS")
    if (isLocalOrPrivateHost(parsed.host)) error("Local or private add-on hosts are blocked")
    url = parsed.toString()

    val payload = Net.json.parseToJsonElement(Net.getText(url))
    val obj = payload as? JsonObject ?: error("Manifest is not a JSON object")
    val name = obj.str("name") ?: error("Manifest has no name")
    val resources = obj.array("resources")
    fun has(resource: String) = resources.any {
        it.str("name")?.equals(resource, true) == true ||
            (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.equals(resource, true) == true
    }
    val catalogs = obj.array("catalogs")
    return AddonConfig(
        manifestUrl = url,
        name = name,
        providesStream = has("stream"),
        providesMeta = has("meta"),
        providesCatalog = has("catalog") || catalogs.isNotEmpty(),
    )
}

@Composable
private fun ThemeTile(
    key: String,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val preview = paletteFor(key, isSystemInDarkTheme())
    // No clip on the wrapper: rounding the whole block used to shear the bottom
    // corners off the theme name. Only the preview card carries a shape.
    Pressable(
        onClick = onClick,
        role = Role.RadioButton,
        modifier = modifier.semantics { this.selected = selected },
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(preview.scheme.background)
                    .border(
                        if (selected) 2.dp else 1.dp,
                        if (selected) preview.accent else MaterialTheme.colorScheme.border,
                        RoundedCornerShape(16.dp),
                    )
                    .padding(8.dp)
            ) {
                // Miniature home screen mock: wordmark, two posters, nav dots.
                Column(Modifier.fillMaxSize()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(preview.accent)
                        )
                        Spacer(Modifier.width(3.dp))
                        Box(
                            Modifier
                                .width(20.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(preview.scheme.onBackground.copy(alpha = 0.65f))
                        )
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(preview.scheme.onBackground.copy(alpha = 0.25f))
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            Modifier
                                .weight(1.15f)
                                .height(30.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Brush.linearGradient(preview.heroGradient + preview.accent))
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .height(30.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(preview.scheme.surfaceVariant)
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Box(
                        Modifier
                            .fillMaxWidth(0.55f)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(preview.scheme.onBackground.copy(alpha = 0.3f))
                    )
                    Spacer(Modifier.weight(1f))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(3) { i ->
                            Box(
                                Modifier
                                    .padding(horizontal = 2.dp)
                                    .size(if (i == 0) 5.dp else 4.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (i == 0) preview.accent
                                        else preview.scheme.onBackground.copy(alpha = 0.18f)
                                    )
                            )
                        }
                    }
                }
                if (selected) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .size(17.dp)
                            .clip(CircleShape)
                            .background(preview.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Check,
                            null,
                            tint = preview.onAccent,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) LocalMoviyanPalette.current.accent
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(start = 2.dp),
            )
        }
    }
}
