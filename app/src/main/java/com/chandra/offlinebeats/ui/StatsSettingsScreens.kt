package com.chandra.offlinebeats.ui

import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material.icons.rounded.Wifi
import com.chandra.offlinebeats.data.RankedItem
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Email
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.ui.res.stringResource
import com.chandra.offlinebeats.R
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

private val statsTabs = listOf(R.string.player_stats_tracks, R.string.player_stats_artists, R.string.player_stats_albums)

@Composable
private fun StatFigure(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Stats: "Top" tracks / artists / albums for 30 days, 6 months, 1 year or lifetime. */
@Composable
fun StatsScreen(vm: MusicViewModel, nav: Navigator) {
    val plays by vm.plays.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var range by rememberSaveable { mutableStateOf(StatsRange.Days30) }
    val res = LocalContext.current.resources
    // Ranking a long play history can take a moment: done off the main thread.
    val ranked by produceState(emptyList<RankedItem>(), plays, songs, range, tab, res) {
        value = withContext(Dispatchers.Default) {
            StatsCalculator.rank(plays, songs, range, tab) { n -> res.getQuantityString(R.plurals.core_songs_played, n, n) }
        }
    }
    val scheme = MaterialTheme.colorScheme
    // Plays and approximate listening time in the chosen range (each play counted as the song's length).
    val summary = remember(plays, songs, range) {
        val since = range.days?.let { System.currentTimeMillis() - it * 86_400_000L } ?: 0L
        val byId = songs.associateBy { it.id }
        val inRange = plays.filter { it.atMillis >= since }
        inRange.size to inRange.sumOf { byId[it.songId]?.durationMs ?: 0L }
    }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            Box(Modifier.fillMaxWidth()) {
                TopBar("", onBack = nav::back)
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.player_stats_top), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(range.titleRes), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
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
                        text = { Text(stringResource(title), fontWeight = FontWeight.SemiBold) },
                        selectedContentColor = scheme.primary,
                        unselectedContentColor = scheme.onSurface,
                    )
                }
            }
            if (summary.first > 0) {
                val minutes = summary.second / 60_000
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.primary.copy(alpha = 0.12f))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    StatFigure(summary.first.toString(), stringResource(R.string.feat_stats_plays))
                    StatFigure(
                        if (minutes >= 120) stringResource(R.string.feat_stats_hours, minutes / 60) else stringResource(R.string.feat_stats_minutes, minutes),
                        stringResource(R.string.feat_stats_listened),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.weight(1f)) {
                if (ranked.isEmpty()) {
                    CenterMessage {
                        Text(
                            stringResource(R.string.player_stats_empty),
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
                                Text(stringResource(R.string.player_stats_plays, item.plays), style = MaterialTheme.typography.labelMedium, color = scheme.primary)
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
                        stringResource(r.labelRes),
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
            TopBar(stringResource(R.string.player_settings), onBack = nav::back)
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SettingsHeader(stringResource(R.string.player_profile))
                SettingsRow(Icons.Rounded.Edit, stringResource(R.string.player_name), name.ifBlank { stringResource(R.string.player_guest) }) { editName = true }

                SettingsHeader(stringResource(R.string.player_appearance))
                SettingsRow(Icons.Rounded.Translate, stringResource(R.string.player_language), AppLanguage.of(languageTag)?.nativeName ?: stringResource(R.string.player_phone_language)) {
                    nav.push(Route.Language)
                }
                ThemePicker(appearance.mode, vm::setThemeMode)
                SubLabel(stringResource(R.string.player_accent_colour))
                AccentPicker(appearance.accent, vm::setAccent)
                SubLabel(stringResource(R.string.player_font_style))
                FontPicker(appearance.font, vm::setFont)
                SubLabel(stringResource(R.string.player_text_size))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextSize.entries.forEach { t -> Pill(stringResource(t.labelRes), appearance.textSize == t) { vm.setTextSize(t) } }
                }

                SettingsHeader(stringResource(R.string.player_library))
                SettingsRow(
                    Icons.Rounded.Refresh,
                    if (scanning) stringResource(R.string.player_scanning) else stringResource(R.string.player_rescan_device),
                    stringResource(R.string.player_songs_found, songs.size),
                ) { vm.scanLibrary() }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { vm.setSkipShortClips(!skipShort) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.player_ignore_short), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.player_ignore_short_desc), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = skipShort,
                        onCheckedChange = { vm.setSkipShortClips(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = scheme.primaryContainer),
                    )
                }
                SettingsRow(Icons.Rounded.VisibilityOff, stringResource(R.string.player_hidden_songs), stringResource(R.string.player_hidden_count, hidden.size)) { nav.push(Route.HiddenSongs) }

                SettingsHeader(stringResource(R.string.player_playback))
                SettingsRow(Icons.Rounded.GraphicEq, stringResource(R.string.player_equalizer), stringResource(R.string.player_eq_desc)) { nav.push(Route.Equalizer) }
                SettingsRow(Icons.Rounded.DirectionsCar, stringResource(R.string.feat_car_mode), stringResource(R.string.feat_car_mode_desc)) { nav.push(Route.CarMode) }
                SettingsRow(Icons.Rounded.AutoAwesome, stringResource(R.string.enh_title), stringResource(R.string.enh_settings_row)) { nav.push(Route.Enhancer) }
                SettingsRow(Icons.Rounded.Bedtime, stringResource(R.string.player_sleep_timer), stringResource(R.string.player_sleep_timer_desc)) { nav.push(Route.SleepTimer) }

                SettingsHeader(stringResource(R.string.player_share_backup))
                SettingsRow(Icons.Rounded.Inventory2, stringResource(R.string.player_export_title), stringResource(R.string.player_export_desc)) { nav.push(Route.Export()) }
                SettingsRow(Icons.Rounded.Download, stringResource(R.string.player_import_title), stringResource(R.string.player_import_desc)) {
                    if (importState is ImportState.Idle) pickPack.launch(arrayOf("*/*")) else nav.push(Route.Import)
                }

                lastImport?.let { j ->
                    SettingsRow(
                        Icons.AutoMirrored.Rounded.Undo,
                        stringResource(R.string.player_undo_import),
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
                // Send: pick songs → QR code. Receive: one scanner reads both kinds of code
                // (songs from a nearby phone, or a shared playlist list).
                SettingsRow(Icons.Rounded.QrCode2, stringResource(R.string.feat_send_qr), stringResource(R.string.feat_send_qr_desc)) { nav.push(Route.Export(sendNearby = true)) }
                SettingsRow(Icons.Rounded.QrCodeScanner, stringResource(R.string.feat_scan_qr), stringResource(R.string.feat_scan_qr_desc)) { nav.push(Route.QrScan) }

                // Separate, experimental method: private Wi-Fi hotspot + direct download (no Bluetooth,
                // no Google Play services). Receiving uses the same "Scan a QR code".
                SettingsHeader(stringResource(R.string.hs_section))
                SettingsRow(Icons.Rounded.Wifi, stringResource(R.string.hs_send_row), stringResource(R.string.hs_send_row_desc)) { nav.push(Route.Export(sendHotspot = true)) }
                SettingsRow(Icons.Rounded.WifiFind, stringResource(R.string.hs_receive_row), stringResource(R.string.hs_receive_row_desc)) { nav.push(Route.QrScan) }

                SettingsHeader(stringResource(R.string.player_privacy))
                SettingsRow(Icons.Rounded.DeleteSweep, stringResource(R.string.player_clear_history), stringResource(R.string.player_clear_history_desc)) { confirmClear = true }

                SettingsHeader(stringResource(R.string.about_section))
                SettingsRow(Icons.Rounded.Policy, stringResource(R.string.about_privacy), stringResource(R.string.about_privacy_desc)) { nav.push(Route.Legal(LegalDoc.Privacy)) }
                SettingsRow(Icons.Rounded.Gavel, stringResource(R.string.about_terms), stringResource(R.string.about_terms_desc)) { nav.push(Route.Legal(LegalDoc.Terms)) }
                val aboutContext = LocalContext.current
                SettingsRow(Icons.Rounded.Description, stringResource(R.string.about_licences), stringResource(R.string.about_licences_desc)) { nav.push(Route.Licences) }
                SettingsRow(Icons.Rounded.Info, stringResource(R.string.about_version), remember { appVersion(aboutContext) }) {}
                SettingsRow(Icons.Rounded.Person, stringResource(R.string.about_developer), com.chandra.offlinebeats.AppInfo.DEVELOPER_NAME) {}
                SettingsRow(Icons.Rounded.Email, stringResource(R.string.about_contact), com.chandra.offlinebeats.AppInfo.DEVELOPER_EMAIL) { emailDeveloper(aboutContext) }

                HorizontalDivider(Modifier.padding(vertical = 16.dp), color = scheme.outlineVariant)
                Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.OfflinePin, null, tint = scheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(R.string.player_offline_note),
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
            title = stringResource(R.string.player_your_name),
            initial = name,
            placeholder = stringResource(R.string.player_name),
            confirm = stringResource(R.string.player_save),
            onConfirm = { vm.setProfileName(it); editName = false },
            onDismiss = { editName = false },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.player_clear_history_q)) },
            text = { Text(stringResource(R.string.player_clear_history_msg)) },
            confirmButton = { TextButton(onClick = { vm.clearHistory(); confirmClear = false }) { Text(stringResource(R.string.player_clear)) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.player_cancel)) } },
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
            TopBar(stringResource(R.string.player_hidden_songs), onBack = nav::back)
            if (hidden.isEmpty()) {
                CenterMessage {
                    Text(
                        stringResource(R.string.player_no_hidden),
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
                                TextButton(onClick = { vm.unhideSong(song) }) { Text(stringResource(R.string.player_unhide)) }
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
                    stringResource(mode.labelRes),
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

/** Colour dots in a grid; the chosen one gets a ring and a check. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentPicker(current: AccentPalette, onPick: (AccentPalette) -> Unit) {
    val dark = Brand.colors.isDark
    FlowRow(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        AccentPalette.entries.forEach { a ->
            val selected = a == current
            Column(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .width(68.dp)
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
                    stringResource(a.labelRes),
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
                Text(stringResource(f.labelRes), fontFamily = f.family, style = MaterialTheme.typography.labelMedium, color = if (selected) scheme.primary else scheme.onSurfaceVariant)
            }
        }
    }
}
