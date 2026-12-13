package com.chandra.offlinebeats.ui

import androidx.compose.material.icons.rounded.Translate
import com.chandra.offlinebeats.data.AppLanguage
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Check
import androidx.compose.ui.graphics.Brush
import com.chandra.offlinebeats.ui.theme.AccentPalette
import com.chandra.offlinebeats.ui.theme.AppFont
import com.chandra.offlinebeats.ui.theme.Brand
import com.chandra.offlinebeats.ui.theme.TextSize
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Download
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chandra.offlinebeats.data.GroupKind
import com.chandra.offlinebeats.data.SongGroup
import com.chandra.offlinebeats.data.StatsCalculator
import com.chandra.offlinebeats.data.StatsRange
import com.chandra.offlinebeats.ui.theme.Ink
import com.chandra.offlinebeats.ui.theme.InkHigh
import com.chandra.offlinebeats.ui.theme.PaperWhite
import com.chandra.offlinebeats.ui.theme.Porcelain
import com.chandra.offlinebeats.ui.theme.TealBright
import com.chandra.offlinebeats.ui.theme.TealInk
import com.chandra.offlinebeats.ui.theme.ThemeMode

private val statsTabs = listOf("Tracks", "Artists", "Albums")

/** Stats: "Top" tracks / artists / albums for 30 days, 6 months, 1 year or lifetime. */
@Composable
fun StatsScreen(vm: MusicViewModel, nav: Navigator) {
    val plays by vm.plays.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var range by rememberSaveable { mutableStateOf(StatsRange.Days30) }
    val ranked = remember(plays, songs, range, tab) { StatsCalculator.rank(plays, songs, range, tab) }
    val scheme = MaterialTheme.colorScheme

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            Box(Modifier.fillMaxWidth()) {
                TopBar("", onBack = nav::back)
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Top", style = MaterialTheme.typography.titleLarge)
                    Text(range.title, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
            }
            SecondaryTabRow(
                selectedTabIndex = tab,
                containerColor = Color.Transparent,
                divider = {},
                modifier = Modifier.padding(horizontal = 20.dp),
            ) {
                statsTabs.forEachIndexed { i, title ->
                    Tab(
                        selected = tab == i,
                        onClick = { tab = i },
                        text = { Text(title, fontWeight = FontWeight.SemiBold) },
                        selectedContentColor = scheme.primary,
                        unselectedContentColor = scheme.onSurface,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.weight(1f)) {
                if (ranked.isEmpty()) {
                    CenterMessage {
                        Text(
                            "No plays in this period yet.\nYour listening stats are counted on this device as you play music.",
                            textAlign = TextAlign.Center,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(ranked, key = { _, r -> r.key }) { i, item ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(scheme.surfaceContainer)
                                    .clickable {
                                        vm.playGroup(SongGroup(item.key, item.title, "", item.songs, GroupKind.MostPlayed))
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("#${i + 1}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(36.dp))
                                AlbumArt(item.cover, Modifier.size(44.dp), corner = if (tab == 1) 22.dp else 4.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("${item.plays} plays", style = MaterialTheme.typography.labelMedium, color = scheme.primary)
                            }
                        }
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                StatsRange.entries.forEach { r ->
                    Text(
                        r.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (r == range) scheme.primary else scheme.onSurface,
                        fontWeight = if (r == range) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { range = r }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: MusicViewModel, nav: Navigator) {
    val name by vm.profileName.collectAsStateWithLifecycle()
    val skipShort by vm.skipShortClips.collectAsStateWithLifecycle()
    val hidden by vm.hiddenSongs.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    val scanning by vm.isScanning.collectAsStateWithLifecycle()
    val appearance by vm.appearance.collectAsStateWithLifecycle()
    val languageTag by vm.languageTag.collectAsStateWithLifecycle()
    val importState by vm.importState.collectAsStateWithLifecycle()
    val lastImport by vm.lastImport.collectAsStateWithLifecycle()
    val undoMessage by vm.undoMessage.collectAsStateWithLifecycle()
    var confirmUndo by remember { mutableStateOf(false) }
    if (confirmUndo) UndoImportDialog(onConfirm = { confirmUndo = false; vm.undoLastImport() }, onDismiss = { confirmUndo = false })
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { vm.clearUndoMessage() } }
    val pickPack = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.openPack(uri) }
    var editName by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar("Settings", onBack = nav::back)
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SettingsHeader("Profile")
                SettingsRow(Icons.Rounded.Edit, "Name", name.ifBlank { "Guest" }) { editName = true }

                SettingsHeader("Appearance")
                SettingsRow(Icons.Rounded.Translate, "Language", AppLanguage.of(languageTag)?.nativeName ?: "Phone's language") {
                    nav.push(Route.Language)
                }
                ThemePicker(appearance.mode, vm::setThemeMode)
                SubLabel("Accent colour")
                AccentPicker(appearance.accent, vm::setAccent)
                SubLabel("Font style")
                FontPicker(appearance.font, vm::setFont)
                SubLabel("Text size")
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextSize.entries.forEach { t -> Pill(t.label, appearance.textSize == t) { vm.setTextSize(t) } }
                }

                SettingsHeader("Library")
                SettingsRow(
                    Icons.Rounded.Refresh,
                    if (scanning) "Scanning…" else "Rescan device",
                    "${songs.size} songs found on this device",
                ) { vm.scanLibrary() }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { vm.setSkipShortClips(!skipShort) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Ignore short clips", style = MaterialTheme.typography.titleSmall)
                        Text("Skip audio under 10 seconds, like ringtones", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = skipShort,
                        onCheckedChange = { vm.setSkipShortClips(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = scheme.primaryContainer),
                    )
                }
                SettingsRow(Icons.Rounded.VisibilityOff, "Hidden songs", "${hidden.size} hidden") { nav.push(Route.HiddenSongs) }

                SettingsHeader("Playback")
                SettingsRow(Icons.Rounded.GraphicEq, "Equalizer", "Presets, bass boost and 3D effect") { nav.push(Route.Equalizer) }
                SettingsRow(Icons.Rounded.Bedtime, "Sleep timer", "Stop the music after a while") { nav.push(Route.SleepTimer) }

                SettingsHeader("Share & backup")
                SettingsRow(Icons.Rounded.Inventory2, "Export songs & playlists", "Create a .songpack to share or keep as a backup") { nav.push(Route.Export()) }
                SettingsRow(Icons.Rounded.Download, "Import a songpack", "From WhatsApp, Telegram, Bluetooth or your files") {
                    if (importState is ImportState.Idle) pickPack.launch(arrayOf("*/*")) else nav.push(Route.Import)
                }

                lastImport?.let { j ->
                    SettingsRow(
                        Icons.AutoMirrored.Rounded.Undo,
                        "Undo last import",
                        "${j.label} · ${java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(j.time))}",
                    ) { confirmUndo = true }
                }
                undoMessage?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }
                SettingsRow(Icons.Rounded.QrCodeScanner, "Scan a QR code", "Rebuild a friend's playlist from songs you have") { nav.push(Route.QrScan) }

                SettingsHeader("Privacy")
                SettingsRow(Icons.Rounded.DeleteSweep, "Clear listening history", "Resets stats and recently played") { confirmClear = true }

                HorizontalDivider(Modifier.padding(vertical = 16.dp), color = scheme.outlineVariant)
                Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.OfflinePin, null, tint = scheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "OfflineBeats works 100% offline. It does not have internet permission, " +
                            "so your music, playlists, likes and stats never leave this device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }

    if (editName) {
        NameDialog(
            title = "Your name",
            initial = name,
            placeholder = "Name",
            confirm = "Save",
            onConfirm = { vm.setProfileName(it); editName = false },
            onDismiss = { editName = false },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear listening history?") },
            text = { Text("Your stats and recently played list will be reset. Playlists and liked songs are kept.") },
            confirmButton = { TextButton(onClick = { vm.clearHistory(); confirmClear = false }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SettingsHeader(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun SettingsRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun HiddenSongsScreen(vm: MusicViewModel, nav: Navigator) {
    val hidden by vm.hiddenSongs.collectAsStateWithLifecycle()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar("Hidden songs", onBack = nav::back)
            if (hidden.isEmpty()) {
                CenterMessage {
                    Text(
                        "No hidden songs. Use “Hide song” in a song's menu to keep it out of your library.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn {
                    items(hidden, key = { it.id }) { song ->
                        ListRow(
                            title = song.title,
                            subtitle = song.artist,
                            onClick = { vm.unhideSong(song) },
                            leading = { AlbumArt(song, Modifier.size(54.dp), corner = 6.dp) },
                            trailing = {
                                TextButton(onClick = { vm.unhideSong(song) }) { Text("Unhide") }
                            },
                        )
                    }
                }
            }
        }
    }
}

/** System / Light / Dark as three preview cards. */
@Composable
private fun ThemePicker(current: ThemeMode, onPick: (ThemeMode) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ThemeMode.entries.forEach { mode ->
            val selected = mode == current
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) scheme.primary else scheme.outline,
                        shape = RoundedCornerShape(14.dp),
                    )
                    .clickable { onPick(mode) }
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ThemeSwatch(mode, Modifier.fillMaxWidth().height(64.dp))
                Spacer(Modifier.height(8.dp))
                Text(
                    mode.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) scheme.primary else scheme.onSurface,
                )
            }
        }
    }
}

/** A tiny mock screen: background, a card and a teal pill. */
@Composable
private fun ThemeSwatch(mode: ThemeMode, modifier: Modifier) {
    val dark = listOf(Ink, InkHigh, TealBright)
    val light = listOf(Porcelain, PaperWhite, TealInk)
    Canvas(modifier.clip(RoundedCornerShape(8.dp))) {
        fun panel(colors: List<Color>, left: Float, width: Float) {
            drawRect(colors[0], topLeft = Offset(left, 0f), size = Size(width, size.height))
            drawRoundRect(
                colors[1],
                topLeft = Offset(left + width * 0.14f, size.height * 0.18f),
                size = Size(width * 0.72f, size.height * 0.34f),
                cornerRadius = CornerRadius(6f),
            )
            drawRoundRect(
                colors[2],
                topLeft = Offset(left + width * 0.14f, size.height * 0.64f),
                size = Size(width * 0.42f, size.height * 0.16f),
                cornerRadius = CornerRadius(size.height),
            )
        }
        when (mode) {
            ThemeMode.Light -> panel(light, 0f, size.width)
            ThemeMode.Dark -> panel(dark, 0f, size.width)
            ThemeMode.System -> {
                panel(light, 0f, size.width / 2)
                panel(dark, size.width / 2, size.width / 2)
            }
        }
    }
}

@Composable
private fun SubLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp),
    )
}

/** Colour dots; the chosen one gets a ring and a check. */
@Composable
private fun AccentPicker(current: AccentPalette, onPick: (AccentPalette) -> Unit) {
    val dark = Brand.colors.isDark
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AccentPalette.entries.forEach { a ->
            val selected = a == current
            Column(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onPick(a) }
                    .padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .border(if (selected) 2.dp else 0.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(a.bright, a.base))),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    a.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) (if (dark) a.bright else a.ink) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Each option previews itself in its own font. */
@Composable
private fun FontPicker(current: AppFont, onPick: (AppFont) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AppFont.entries.forEach { f ->
            val selected = f == current
            Column(
                Modifier
                    .width(84.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(if (selected) 2.dp else 1.dp, if (selected) scheme.primary else scheme.outline, RoundedCornerShape(14.dp))
                    .clickable { onPick(f) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Aa", fontFamily = f.family, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
                Text(f.label, fontFamily = f.family, style = MaterialTheme.typography.labelMedium, color = if (selected) scheme.primary else scheme.onSurfaceVariant)
            }
        }
    }
}
