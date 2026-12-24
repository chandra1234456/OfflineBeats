package com.chandra.offlinebeats.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.runtime.produceState
import com.chandra.offlinebeats.data.LyricsReader
import com.chandra.offlinebeats.data.SongPack
import com.chandra.offlinebeats.data.existing
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import com.chandra.offlinebeats.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chandra.offlinebeats.data.DuplicateChoice
import com.chandra.offlinebeats.data.ImportRequest
import com.chandra.offlinebeats.data.PackSong
import com.chandra.offlinebeats.data.PackType
import com.chandra.offlinebeats.data.PlaylistChoice
import com.chandra.offlinebeats.data.SongMatch
import com.chandra.offlinebeats.data.SongPackFormat
import com.chandra.offlinebeats.data.formatDuration
import com.chandra.offlinebeats.data.formatSize
import com.chandra.offlinebeats.ui.theme.Brand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ═════════════════════════════════ Export ═════════════════════════════════

/** Pick songs and/or playlists, review, then create a .songpack and share or save it. */
@Composable
fun ExportScreen(vm: MusicViewModel, nav: Navigator, preSongs: List<Long>, prePlaylists: List<Long>, sendNearby: Boolean = false, sendHotspot: Boolean = false) {
    val songs by vm.exportableSongs.collectAsStateWithLifecycle()
    val data by vm.playlistData.collectAsStateWithLifecycle()
    val export by vm.exportState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme

    var selectedSongs by remember { mutableStateOf(preSongs.toSet()) }
    var selectedLists by remember { mutableStateOf(prePlaylists.toSet()) }
    var reviewing by remember { mutableStateOf(preSongs.isNotEmpty() || prePlaylists.isNotEmpty()) }
    var tab by remember { mutableIntStateOf(if (prePlaylists.isNotEmpty() && preSongs.isEmpty()) 1 else 0) }
    var query by remember { mutableStateOf("") }

    DisposableEffect(Unit) { onDispose { vm.resetExport() } }
    // "Send via QR": as soon as the pack is ready, show the QR code for the friend to scan.
    var sentToNearby by remember { mutableStateOf(false) }
    LaunchedEffect(export) {
        if ((sendNearby || sendHotspot) && !sentToNearby && export is ExportState.Ready) {
            sentToNearby = true
            nav.push(if (sendHotspot) Route.HotspotSend else Route.NearbySend)
        }
    }

    val songIds = remember(songs) { songs.map { it.id }.toSet() }
    val chosenLists = data.playlists.filter { it.id in selectedLists }
    val fromLists = chosenLists.flatMap { it.songIds }.filter { it in songIds && it !in selectedSongs }.toSet()
    val totalSongs = selectedSongs.count { it in songIds } + fromLists.size
    val totalBytes = songs.filter { it.id in selectedSongs || it.id in fromLists }.sumOf { it.sizeBytes }
    val wholeLibrary = songs.isNotEmpty() && data.playlists.isNotEmpty() &&
        selectedSongs.containsAll(songIds) && selectedLists.containsAll(data.playlists.map { it.id })
    val type = PackType.forSelection(totalSongs, chosenLists.size, wholeLibrary)
    val nothing = totalSongs == 0 && chosenLists.isEmpty()

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(
                title = when {
                    (sendNearby || sendHotspot) && !reviewing -> stringResource(R.string.feat_send_qr_pick)
                    reviewing -> stringResource(R.string.share_review_export_title)
                    else -> stringResource(R.string.share_export_title)
                },
                onBack = { if (reviewing && export !is ExportState.Ready) reviewing = false else nav.back() },
            )

            when (val e = export) {
                is ExportState.Working -> ProgressPanel(
                    title = stringResource(R.string.share_creating_pack),
                    detail = if (e.total > 0) stringResource(R.string.share_packing_song, e.done, e.total) else stringResource(R.string.share_writing_playlists),
                    progress = if (e.total > 0) e.done / e.total.toFloat() else null,
                )
                is ExportState.Ready -> ExportDone(e, onDone = nav::back, onSendNearby = { nav.push(Route.NearbySend) })
                else -> if (reviewing) {
                    ExportReview(
                        type = type,
                        picked = selectedSongs.count { it in songIds },
                        fromLists = fromLists.size,
                        totalBytes = totalBytes,
                        playlistNames = chosenLists.map { it.name },
                        error = (e as? ExportState.Failed)?.message,
                        onCreate = { name, withAudio -> vm.exportPack(selectedSongs, selectedLists, name, withAudio) },
                        onEdit = { reviewing = false },
                    )
                } else {
                    // Quick picks for the common cases.
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Pill(stringResource(R.string.share_complete_library), wholeLibrary) {
                            selectedSongs = songIds; selectedLists = data.playlists.map { it.id }.toSet()
                        }
                        Pill(stringResource(R.string.share_all_songs), selectedSongs.containsAll(songIds) && songIds.isNotEmpty()) {
                            selectedSongs = if (selectedSongs.containsAll(songIds)) emptySet() else songIds
                        }
                        Pill(stringResource(R.string.share_all_playlists), data.playlists.isNotEmpty() && selectedLists.containsAll(data.playlists.map { it.id })) {
                            val all = data.playlists.map { it.id }.toSet()
                            selectedLists = if (selectedLists.containsAll(all)) emptySet() else all
                        }
                        Pill(stringResource(R.string.share_clear), false) { selectedSongs = emptySet(); selectedLists = emptySet() }
                    }
                    SecondaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                        Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.share_tab_songs, selectedSongs.count { it in songIds })) })
                        Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.share_tab_playlists, selectedLists.size)) })
                    }
                    Box(Modifier.weight(1f)) {
                        if (tab == 0) {
                            val q = query.trim()
                            val shown = if (q.isEmpty()) songs else songs.filter {
                                it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true)
                            }
                            LazyColumn(contentPadding = PaddingValues(bottom = 12.dp)) {
                                item { SearchField(query) { query = it } }
                                item {
                                    val allShown = shown.isNotEmpty() && shown.all { it.id in selectedSongs }
                                    SelectAllRow(
                                        label = if (q.isEmpty()) stringResource(R.string.share_select_all_songs) else stringResource(R.string.share_select_all_results, shown.size),
                                        checked = allShown,
                                    ) {
                                        val ids = shown.map { it.id }
                                        selectedSongs = if (allShown) selectedSongs - ids.toSet() else selectedSongs + ids
                                    }
                                }
                                if (shown.isEmpty()) item { Hint(if (q.isEmpty()) stringResource(R.string.share_no_songs_on_device) else stringResource(R.string.share_no_songs_match_query, q)) }
                                items(shown, key = { it.id }) { s ->
                                    CheckRow(
                                        checked = s.id in selectedSongs || s.id in fromLists,
                                        locked = s.id in fromLists,
                                        title = s.title,
                                        subtitle = if (s.id in fromLists) stringResource(R.string.share_included_with_playlist) else "${s.artist} · ${formatSize(s.sizeBytes)}",
                                    ) {
                                        selectedSongs = if (s.id in selectedSongs) selectedSongs - s.id else selectedSongs + s.id
                                    }
                                }
                            }
                        } else {
                            LazyColumn(contentPadding = PaddingValues(bottom = 12.dp)) {
                                item { Hint(stringResource(R.string.share_export_playlist_hint)) }
                                if (data.playlists.isEmpty()) item { Hint(stringResource(R.string.share_no_playlists_yet)) }
                                items(data.playlists, key = { it.id }) { p ->
                                    val count = p.songIds.count { it in songIds }
                                    val folder = data.folders.firstOrNull { it.id == p.folderId }?.name
                                    CheckRow(
                                        checked = p.id in selectedLists,
                                        title = p.name,
                                        subtitle = listOfNotNull(stringResource(R.string.share_n_songs, count), folder?.let { stringResource(R.string.share_in_folder, it) }).joinToString(" · "),
                                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                    ) {
                                        selectedLists = if (p.id in selectedLists) selectedLists - p.id else selectedLists + p.id
                                    }
                                }
                            }
                        }
                    }
                    BottomAction(
                        summary = if (nothing) stringResource(R.string.share_nothing_selected) else stringResource(R.string.share_export_summary, totalSongs, chosenLists.size, formatSize(totalBytes)),
                        action = stringResource(R.string.share_review),
                        enabled = !nothing,
                        onClick = { reviewing = true },
                    )
                }
            }
        }
    }
}

@Composable
private fun ExportReview(
    type: PackType,
    picked: Int,
    fromLists: Int,
    totalBytes: Long,
    playlistNames: List<String>,
    error: String?,
    onCreate: (name: String, includeAudio: Boolean) -> Unit,
    onEdit: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var includeAudio by remember { mutableStateOf(true) }
    val date = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val typeLabel = stringResource(type.labelRes)
    val what = if (type == PackType.Playlist && playlistNames.size == 1) playlistNames.first() else typeLabel
    val defaultName = stringResource(R.string.share_default_file_name, what, date)
    var name by remember(type) { mutableStateOf(defaultName) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp)) {
        item {
            Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Inventory2, null, tint = scheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(typeLabel, style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(Modifier.height(14.dp))
                    SummaryLine(stringResource(R.string.share_songs_you_picked), "$picked")
                    if (fromLists > 0) SummaryLine(stringResource(R.string.share_added_from_playlists), "+$fromLists")
                    SummaryLine(stringResource(R.string.share_total_songs), "${picked + fromLists}")
                    SummaryLine(stringResource(R.string.share_playlists), "${playlistNames.size}")
                    SummaryLine(stringResource(R.string.share_estimated_size), formatSize(totalBytes))
                    if (playlistNames.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            playlistNames.take(6).joinToString(" · ") + if (playlistNames.size > 6) " · " + stringResource(R.string.share_n_more, playlistNames.size - 6) else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(80) },
                label = { Text(stringResource(R.string.share_file_name)) },
                suffix = { Text(".${SongPackFormat.EXTENSION}") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = scheme.primary, focusedLabelColor = scheme.primary),
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.nx_include_audio), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(if (includeAudio) R.string.nx_include_audio_on else R.string.nx_include_audio_off),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                androidx.compose.material3.Switch(checked = includeAudio, onCheckedChange = { includeAudio = it })
            }
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.share_export_includes),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            RightsNote()
            if (error != null) {
                Spacer(Modifier.height(12.dp))
                Text(error, color = scheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(24.dp))
            TealButton(stringResource(R.string.share_create_pack), { onCreate(name, includeAudio) }, Modifier.fillMaxWidth())
            TextButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.share_change_selection), color = scheme.primary) }
        }
    }
}

@Composable
private fun ExportDone(state: ExportState.Ready, onDone: () -> Unit, onSendNearby: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var saved by remember { mutableStateOf<String?>(null) }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(SongPackFormat.MIME)) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out -> state.file.inputStream().use { it.copyTo(out) } }
                }.isSuccess
            }
            saved = context.getString(if (ok) R.string.share_saved_to_device else R.string.share_save_failed)
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.CheckCircle, null, tint = scheme.primary, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.share_pack_ready), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.share_ready_summary, stringResource(state.type.labelRes), state.songCount, state.playlistCount, formatSize(state.file.length())),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Text(state.file.name, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        // Straight to a phone nearby: QR pairing + Nearby Connections, no internet.
        TealButton(stringResource(R.string.nx_send_nearby), onSendNearby, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = { sharePack(context, state.file) },
            border = BorderStroke(1.dp, scheme.primary),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.share_share), color = scheme.primary) }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = { saveLauncher.launch(state.file.name) },
            border = BorderStroke(1.dp, scheme.primary),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Save, null, tint = scheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.share_save_to_device), color = scheme.primary)
        }
        saved?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = MaterialTheme.typography.labelLarge, color = scheme.primary)
        }
        TextButton(onClick = onDone) { Text(stringResource(R.string.share_done)) }
    }
}

/** Android Sharesheet: Bluetooth, Nearby Share, WhatsApp, Telegram, email, … */
private fun sharePack(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = SongPackFormat.MIME
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TITLE, file.name)
        clipData = ClipData.newRawUri(file.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(shareChooser(context, send, context.getString(R.string.share_chooser_title))) }
}

// ═════════════════════════════════ Import ═════════════════════════════════

@Composable
fun ImportScreen(vm: MusicViewModel, nav: Navigator) {
    val state by vm.importState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme

    if (state is ImportState.Idle) {
        LaunchedEffect(Unit) { nav.back() }
        return
    }
    DisposableEffect(Unit) { onDispose { vm.closeImport() } }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.share_import), onBack = nav::back)
            when (val s = state) {
                ImportState.Reading -> ProgressPanel(stringResource(R.string.share_opening_pack), stringResource(R.string.share_reading_file), null)
                is ImportState.Failed -> CenterMessage {
                    Icon(Icons.Rounded.ErrorOutline, null, tint = scheme.error, modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.share_cant_import), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(s.message, textAlign = TextAlign.Center, color = scheme.onSurfaceVariant)
                    Spacer(Modifier.height(20.dp))
                    TealButton(stringResource(R.string.share_close), nav::back)
                }
                is ImportState.Ready -> ImportPreview(s, onImport = vm::runImport)
                is ImportState.Importing -> ProgressPanel(
                    stringResource(R.string.share_importing),
                    if (s.total == 0) stringResource(R.string.share_getting_ready)
                    else if (s.done < s.total) stringResource(R.string.share_importing_song, s.done + 1, s.total, s.title)
                    else stringResource(R.string.share_saving_playlists),
                    if (s.total > 0) s.done / s.total.toFloat() else null,
                )
                is ImportState.Done -> ImportDone(
                    s.summary,
                    onLibrary = { nav.back(); nav.switchTab(Tab.Library) },
                    onDone = nav::back,
                    onUndo = { vm.undoLastImport(); nav.back() },
                    onDeleteReceived = vm::deleteImportSource,
                )
                ImportState.Idle -> Unit
            }
        }
    }
}

private enum class SongFilter(@StringRes val label: Int) {
    All(R.string.share_filter_all),
    New(R.string.share_filter_new),
    Exists(R.string.share_filter_exists),
    Different(R.string.share_filter_different),
}

private fun SongMatch?.filter(): SongFilter = when (this) {
    is SongMatch.Exact -> SongFilter.Exists
    is SongMatch.Similar -> SongFilter.Different
    else -> SongFilter.New
}

@Composable
private fun ImportPreview(ready: ImportState.Ready, onImport: (ImportRequest) -> Unit) {
    val pack = ready.pack
    val analysis = ready.analysis
    val scheme = MaterialTheme.colorScheme

    var songKeys by remember(pack) {
        mutableStateOf(
            if (pack.playlists.isEmpty() || pack.type == PackType.Library) pack.songs.map { it.key }.toSet() else emptySet()
        )
    }
    var listKeys by remember(pack) { mutableStateOf(pack.playlists.map { it.key }.toSet()) }
    var existsChoice by remember(pack) { mutableStateOf(DuplicateChoice.Skip) }
    var differentChoice by remember(pack) { mutableStateOf(DuplicateChoice.Skip) }
    var listChoices by remember(pack) {
        mutableStateOf(analysis.playlistConflicts.keys.associateWith {
            if (it in analysis.identicalPlaylists) PlaylistChoice.Skip else PlaylistChoice.ImportAsNew
        })
    }
    var tab by remember(pack) { mutableIntStateOf(if (pack.playlists.isNotEmpty() && pack.type != PackType.Library) 1 else 0) }
    var query by remember(pack) { mutableStateOf("") }
    var filter by remember(pack) { mutableStateOf(SongFilter.All) }
    var genre by remember(pack) { mutableStateOf<String?>(null) }
    var previewing by remember(pack) { mutableStateOf<PackSong?>(null) }

    val statusOf = remember(pack) { pack.songs.associate { it.key to analysis.songMatches[it.key].filter() } }
    val required = pack.playlists.filter { it.key in listKeys }.flatMap { it.songKeys }.toSet()
    val effective = songKeys + required
    val existsCount = effective.count { statusOf[it] == SongFilter.Exists }
    val differentCount = effective.count { statusOf[it] == SongFilter.Different }
    val newFiles = effective.size -
        (if (existsChoice == DuplicateChoice.Skip) existsCount else 0) -
        (if (differentChoice == DuplicateChoice.Skip) differentCount else 0)
    val bytes = pack.songs.filter { it.key in effective }.sumOf { it.sizeBytes }
    val genres = remember(pack) { pack.songs.map { it.genre.trim() }.filter { it.isNotEmpty() }.distinct().sorted() }
    val single = pack.songs.size == 1 && pack.playlists.isEmpty()

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            item { PackOverview(pack, statusOf) }

            if (single) {
                val s = pack.songs.first()
                item { SongPreviewCard(pack, s, analysis.songMatches[s.key]) }
            } else {
                if (pack.playlists.isNotEmpty()) {
                    item {
                        SecondaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                            Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.share_tab_songs, pack.songs.size)) })
                            Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.share_tab_playlists, pack.playlists.size)) })
                        }
                    }
                }
                if (tab == 0) {
                    item { SearchField(query) { query = it } }
                    item {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SongFilter.entries.forEach { f ->
                                val n = if (f == SongFilter.All) pack.songs.size else statusOf.values.count { it == f }
                                FilterChip(
                                    selected = filter == f,
                                    onClick = { filter = f },
                                    label = { Text("${stringResource(f.label)} ($n)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = scheme.primary.copy(alpha = 0.16f),
                                        selectedLabelColor = scheme.primary,
                                    ),
                                )
                            }
                        }
                    }
                    if (genres.size > 1) {
                        item {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Pill(stringResource(R.string.share_all_genres), genre == null) { genre = null }
                                genres.forEach { g -> Pill(g, genre == g) { genre = if (genre == g) null else g } }
                            }
                        }
                    }
                    val q = query.trim()
                    val shown = pack.songs.filter { s ->
                        (filter == SongFilter.All || statusOf[s.key] == filter) &&
                            (genre == null || s.genre.trim().equals(genre, true)) &&
                            (q.isEmpty() || s.title.contains(q, true) || s.artist.contains(q, true))
                    }
                    item {
                        val allShown = shown.isNotEmpty() && shown.all { it.key in effective }
                        SelectAllRow(
                            label = if (allShown) stringResource(R.string.share_deselect_all_n, shown.size) else stringResource(R.string.share_select_all_n, shown.size),
                            checked = allShown,
                        ) {
                            val keys = shown.map { it.key }.toSet()
                            songKeys = if (allShown) songKeys - keys else songKeys + keys
                        }
                    }
                    if (shown.isEmpty()) item { Hint(stringResource(R.string.share_no_songs_match)) }
                    items(shown, key = { "s:" + it.key }) { s ->
                        val locked = s.key in required
                        CheckRow(
                            checked = s.key in effective,
                            locked = locked,
                            title = s.title,
                            subtitle = listOfNotNull(
                                s.artist,
                                formatDuration(s.durationMs).takeIf { s.durationMs > 0 },
                                if (locked) stringResource(R.string.share_with_playlist) else null,
                            ).joinToString(" · "),
                            badge = statusOf[s.key]?.let { stringResource(statusBadgeRes(it)) },
                            onInfo = { previewing = s },
                        ) { songKeys = if (s.key in songKeys) songKeys - s.key else songKeys + s.key }
                    }
                } else {
                    item {
                        SectionHeader(stringResource(R.string.share_playlists), stringResource(R.string.share_n_of_m_selected, listKeys.size, pack.playlists.size)) {
                            listKeys = if (listKeys.size == pack.playlists.size) emptySet() else pack.playlists.map { it.key }.toSet()
                        }
                        Hint(stringResource(R.string.share_import_playlist_hint))
                    }
                    items(pack.playlists, key = { "p:" + it.key }) { p ->
                        val conflict = analysis.playlistConflicts[p.key]
                        val newSongs = p.songKeys.count { statusOf[it] == SongFilter.New }
                        Column {
                            CheckRow(
                                checked = p.key in listKeys,
                                title = p.name,
                                subtitle = listOfNotNull(
                                    stringResource(R.string.share_n_songs, p.songKeys.size),
                                    if (newSongs > 0) stringResource(R.string.share_n_new, newSongs) else null,
                                    p.folder?.let { stringResource(R.string.share_in_folder, it) },
                                ).joinToString(" · "),
                                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                badge = conflict?.let { if (p.key in analysis.identicalPlaylists) stringResource(R.string.share_badge_same) else stringResource(R.string.share_badge_name_used) },
                            ) { listKeys = if (p.key in listKeys) listKeys - p.key else listKeys + p.key }
                            if (conflict != null && p.key in listKeys) {
                                ChoiceRow(PlaylistChoice.entries, listChoices[p.key] ?: PlaylistChoice.ImportAsNew, { stringResource(it.labelRes) }) {
                                    listChoices = listChoices + (p.key to it)
                                }
                            }
                        }
                    }
                }
            }

            if (existsCount > 0 || differentCount > 0) {
                item {
                    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = scheme.outlineVariant)
                    Text(stringResource(R.string.share_duplicates), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp))
                    if (existsCount > 0) {
                        DuplicateGroup(stringResource(R.string.share_already_exists_n, existsCount), stringResource(R.string.share_same_file_here), existsChoice) { existsChoice = it }
                    }
                    if (differentCount > 0) {
                        DuplicateGroup(
                            stringResource(R.string.share_different_version_n, differentCount),
                            stringResource(R.string.share_different_version_detail),
                            differentChoice,
                        ) { differentChoice = it }
                    }
                    Text(
                        stringResource(R.string.share_duplicates_explain),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
            }
        }
        BottomAction(
            summary = stringResource(R.string.share_import_summary, effective.size, listKeys.size, newFiles, formatSize(bytes)),
            action = stringResource(R.string.share_import),
            enabled = effective.isNotEmpty() || listKeys.isNotEmpty(),
        ) {
            onImport(ImportRequest(songKeys, listKeys, existsChoice, differentChoice, listChoices))
        }
    }

    previewing?.let { song ->
        AlertDialog(
            onDismissRequest = { previewing = null },
            confirmButton = { TextButton(onClick = { previewing = null }) { Text(stringResource(R.string.share_close), color = scheme.primary) } },
            title = { Text(song.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = { SongDetails(pack, song, analysis.songMatches[song.key], scrollable = true) },
        )
    }
}

@Composable
private fun DuplicateGroup(title: String, detail: String, choice: DuplicateChoice, onChoice: (DuplicateChoice) -> Unit) {
    Column(Modifier.padding(top = 10.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 20.dp))
        Text(
            detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
        )
        ChoiceRow(DuplicateChoice.entries, choice, { stringResource(it.labelRes) }, startPadding = 20.dp, onSelect = onChoice)
    }
}

@StringRes
private fun statusBadgeRes(f: SongFilter): Int = when (f) {
    SongFilter.Exists -> R.string.share_filter_exists
    SongFilter.Different -> R.string.share_filter_different
    else -> R.string.share_filter_new
}

/** File name, export date, size, version, and counts — before anything is imported. */
@Composable
private fun PackOverview(pack: SongPack, statusOf: Map<String, SongFilter>) {
    val scheme = MaterialTheme.colorScheme
    val newCount = statusOf.values.count { it == SongFilter.New }
    val dupCount = statusOf.size - newCount
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Verified, null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (pack.isPlainAudio) stringResource(R.string.share_audio_file) else stringResource(R.string.share_valid_pack, pack.version),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.primary,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                when {
                    pack.type == PackType.Library -> stringResource(R.string.share_complete_backup)
                    pack.type == PackType.Playlist && pack.playlists.size == 1 -> pack.playlists.first().name
                    pack.isPlainAudio -> pack.songs.first().title
                    else -> stringResource(pack.type.labelRes)
                },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            pack.sourceName?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                listOfNotNull(
                    pack.createdAt.takeIf { it > 0 && !pack.isPlainAudio }?.let { stringResource(R.string.share_exported_on, DateFormat.getDateInstance(DateFormat.LONG).format(Date(it))) },
                    formatSize(pack.sizeBytes),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("${pack.songs.size}", stringResource(R.string.share_songs), Modifier.weight(1f))
                StatTile("${pack.playlists.size}", stringResource(R.string.share_playlists), Modifier.weight(1f))
                StatTile("$newCount", stringResource(R.string.share_stat_new), Modifier.weight(1f))
                StatTile("$dupCount", stringResource(R.string.share_duplicates), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.background.copy(alpha = 0.6f))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = scheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun SongPreviewCard(pack: SongPack, song: PackSong, match: SongMatch?) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AlbumArt(null, Modifier.size(140.dp), corner = 12.dp)
        Spacer(Modifier.height(16.dp))
        Text(song.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        SongDetails(pack, song, match, scrollable = false)
    }
}

/** Details and embedded lyrics, read straight from the package. */
@Composable
private fun SongDetails(pack: SongPack, song: PackSong, match: SongMatch?, scrollable: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val lyrics by produceState<String?>(null, song.key) {
        value = withContext(Dispatchers.IO) {
            val mp3 = song.mimeType.contains("mpeg") || song.mimeType.contains("mp3") || song.displayName.endsWith(".mp3", true)
            if (!mp3) null else runCatching { pack.openSong(song) { LyricsReader.read(it) } }.getOrNull()
        }
    }
    val body: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            SummaryLine(stringResource(R.string.share_status), when (match) {
                is SongMatch.Exact -> stringResource(R.string.share_status_exists)
                is SongMatch.Similar -> stringResource(R.string.share_status_different)
                else -> stringResource(R.string.share_status_new)
            }, scheme.primary)
            if (song.album.isNotBlank()) SummaryLine(stringResource(R.string.share_album), song.album)
            if (song.genre.isNotBlank()) SummaryLine(stringResource(R.string.share_genre), song.genre)
            if (song.durationMs > 0) SummaryLine(stringResource(R.string.share_length), formatDuration(song.durationMs))
            SummaryLine(stringResource(R.string.share_size), formatSize(song.sizeBytes))
            SummaryLine(stringResource(R.string.share_format), song.displayName.substringAfterLast('.', "").uppercase().ifBlank { song.mimeType })
            match.existing?.let { SummaryLine(stringResource(R.string.share_yours), "${formatSize(it.sizeBytes)} · ${formatDuration(it.durationMs)}") }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.share_lyrics), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(
                lyrics ?: stringResource(R.string.share_no_lyrics),
                style = MaterialTheme.typography.bodyMedium,
                color = if (lyrics == null) scheme.onSurfaceVariant else scheme.onSurface,
            )
        }
    }
    if (scrollable) Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) { body() } else body()
}

@Composable
private fun ImportDone(summary: ImportSummary, onLibrary: () -> Unit, onDone: () -> Unit, onUndo: () -> Unit, onDeleteReceived: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var confirmUndo by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            val ok = summary.failed.isEmpty()
            Icon(
                if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                null,
                tint = if (ok) scheme.primary else scheme.error,
                modifier = Modifier.size(64.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(if (ok) stringResource(R.string.share_import_complete) else stringResource(R.string.share_import_with_problems), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
        }
        item {
            Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    SummaryLine(stringResource(R.string.share_songs_imported), "${summary.importedSongs}")
                    SummaryLine(stringResource(R.string.share_songs_updated), "${summary.updatedSongs}")
                    SummaryLine(stringResource(R.string.share_duplicates_skipped), "${summary.reusedSongs}")
                    SummaryLine(stringResource(R.string.share_playlists_imported), "${summary.playlistsCreated}")
                    if (summary.playlistsReplaced > 0) SummaryLine(stringResource(R.string.share_playlists_replaced), "${summary.playlistsReplaced}")
                    if (summary.playlistsSkipped > 0) SummaryLine(stringResource(R.string.share_playlists_skipped), "${summary.playlistsSkipped}")
                    SummaryLine(stringResource(R.string.share_failed), "${summary.failed.size}", if (summary.failed.isEmpty()) scheme.onSurface else scheme.error)
                }
            }
        }
        summary.received?.let { status -> item { ReceivedCleanupNote(status, onDeleteReceived) } }
        if (summary.failed.isNotEmpty()) {
            item {
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.share_not_imported), style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
            }
            items(summary.failed) { (title, reason) ->
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(title, style = MaterialTheme.typography.bodyMedium)
                    Text(reason, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
        }
        item {
            Spacer(Modifier.height(24.dp))
            if (summary.importedSongs + summary.updatedSongs > 0) {
                Text(
                    stringResource(R.string.share_new_songs_location),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
            }
            TealButton(stringResource(R.string.share_open_library), onLibrary, Modifier.fillMaxWidth())
            if (summary.canUndo) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { confirmUndo = true },
                    border = BorderStroke(1.dp, scheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.share_undo_this_import), color = scheme.primary) }
            }
            TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.share_done), color = scheme.primary) }
        }
    }
    if (confirmUndo) UndoImportDialog(onConfirm = { confirmUndo = false; onUndo() }, onDismiss = { confirmUndo = false })
}

/** Shared by the import summary and Settings. */
@Composable
fun UndoImportDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_undo_title)) },
        text = {
            Text(stringResource(R.string.share_undo_message))
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.share_undo_import), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.share_cancel)) } },
    )
}

// ═════════════════════════════════ Shared bits ═════════════════════════════════

@Composable
private fun ProgressPanel(title: String, detail: String, progress: Float?) {
    val scheme = MaterialTheme.colorScheme
    CenterMessage {
        if (progress == null) CircularProgressIndicator(color = scheme.primary)
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = scheme.primary,
                trackColor = scheme.outline,
            )
            Spacer(Modifier.height(10.dp))
        }
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun SummaryLine(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelLarge, color = valueColor, textAlign = TextAlign.End)
    }
}

@Composable
private fun CheckRow(
    checked: Boolean,
    title: String,
    subtitle: String,
    locked: Boolean = false,
    icon: ImageVector? = null,
    badge: String? = null,
    onInfo: (() -> Unit)? = null,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !locked, onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            when {
                locked -> Icons.Rounded.Lock
                checked -> Icons.Rounded.CheckBox
                else -> Icons.Rounded.CheckBoxOutlineBlank
            },
            contentDescription = if (checked) stringResource(R.string.share_cd_selected) else stringResource(R.string.share_cd_not_selected),
            tint = if (checked) scheme.primary else scheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        if (icon != null) {
            Icon(icon, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (badge != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                badge,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(scheme.primary.copy(alpha = 0.12f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        if (onInfo != null) {
            IconButton(onClick = onInfo) { Icon(Icons.Rounded.Info, contentDescription = stringResource(R.string.share_cd_details_lyrics), tint = scheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun SelectAllRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    CheckRow(checked = checked, title = label, subtitle = if (checked) stringResource(R.string.share_tap_to_deselect) else stringResource(R.string.share_tap_to_select), onToggle = onToggle)
}

@Composable
private fun SectionHeader(title: String, count: String, onToggleAll: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(8.dp))
        Text(count, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        TextButton(onClick = onToggleAll) { Text(stringResource(R.string.share_select_all_none), color = MaterialTheme.colorScheme.primary) }
    }
}

@Composable
private fun <T> ChoiceRow(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    startPadding: androidx.compose.ui.unit.Dp = 52.dp,
    onSelect: (T) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = startPadding, end = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { o ->
            FilterChip(
                selected = o == selected,
                onClick = { onSelect(o) },
                label = { Text(label(o)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = scheme.primary.copy(alpha = 0.16f),
                    selectedLabelColor = scheme.primary,
                ),
            )
        }
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(stringResource(R.string.share_search_hint)) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun BottomAction(summary: String, action: String, enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(color = scheme.surfaceContainerHigh, shadowElevation = 8.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                summary,
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            // Not TealButton: that one fills the width and would squeeze the summary text.
            Button(
                onClick = onClick,
                enabled = enabled,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = Brand.colors.onAccent),
                contentPadding = PaddingValues(horizontal = 28.dp),
                modifier = Modifier.height(48.dp),
            ) { Text(action, style = MaterialTheme.typography.titleSmall) }
        }
    }
}
