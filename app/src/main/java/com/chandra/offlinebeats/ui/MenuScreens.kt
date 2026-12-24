package com.chandra.offlinebeats.ui

import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Speed
import androidx.annotation.StringRes
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.ui.res.stringResource
import com.chandra.offlinebeats.R
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.coroutines.delay
import com.chandra.offlinebeats.ui.theme.Brand
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chandra.offlinebeats.data.Song
import com.chandra.offlinebeats.data.formatDuration
import com.chandra.offlinebeats.data.formatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** "Menu": song actions in a full-screen sheet. */
@Composable
fun SongMenuScreen(vm: MusicViewModel, nav: Navigator, songId: Long, playlistId: Long?) {
    val song = vm.songById(songId)
    val liked by vm.liked.collectAsStateWithLifecycle()
    val albums by vm.albums.collectAsStateWithLifecycle()
    val artists by vm.artists.collectAsStateWithLifecycle()
    val data by vm.playlistData.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var toast by remember { mutableStateOf<String?>(null) }

    if (song == null) {
        Surface(Modifier.fillMaxSize(), color = scheme.background) {
            CenterMessage { Text(stringResource(R.string.player_song_missing)) }
        }
        return
    }
    val isLiked = song.id in liked
    val playlist = playlistId?.let { id -> data.playlists.firstOrNull { it.id == id } }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.player_cd_back)) }
                IconButton(onClick = { vm.toggleLike(song) }) {
                    Icon(
                        if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = stringResource(if (isLiked) R.string.player_cd_unlike else R.string.player_cd_like),
                        tint = scheme.primary,
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { nav.push(Route.AddToPlaylist(listOf(song.id))) }) {
                    Icon(Icons.Rounded.Add, stringResource(R.string.player_add_to_playlist))
                }
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                AlbumArt(song, Modifier.size(170.dp), corner = 6.dp)
                Spacer(Modifier.height(16.dp))
                Text(song.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
                Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                toast?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                }
            }
            Spacer(Modifier.height(20.dp))

            MenuItem(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.player_add_to_playlist)) { nav.push(Route.AddToPlaylist(listOf(song.id))) }
            MenuItem(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.player_add_to_queue)) { vm.addToQueue(listOf(song)); toast = context.getString(R.string.player_added_to_queue) }
            MenuItem(Icons.AutoMirrored.Rounded.PlaylistPlay, stringResource(R.string.player_play_next)) { vm.playNext(listOf(song)); toast = context.getString(R.string.player_plays_next) }
            if (playlist != null && song.id in playlist.songIds) {
                MenuItem(Icons.Rounded.RemoveCircleOutline, stringResource(R.string.player_remove_from_playlist)) {
                    vm.removeFromPlaylist(playlist.id, song.id)
                    toast = context.getString(R.string.player_removed_from, playlist.name)
                }
            }
            MenuItem(Icons.Rounded.Lyrics, stringResource(R.string.player_add_edit_lyrics)) { nav.push(Route.EditLyrics(song.id)) }
            MenuItem(Icons.Rounded.Image, stringResource(R.string.player_share_lyrics_image)) { nav.push(Route.LyricImage(song.id)) }
            MenuItem(Icons.Rounded.Edit, stringResource(R.string.feat_edit_info)) { nav.push(Route.EditSongInfo(song.id)) }
            MenuItem(Icons.Rounded.Info, stringResource(R.string.player_show_credits)) { nav.push(Route.SongInfo(song.id)) }
            MenuItem(Icons.Rounded.Person, stringResource(R.string.player_view_artist)) {
                artists.firstOrNull { it.key == "artist:${song.artist}" }?.let { nav.openInShell(Route.Group(it)) }
            }
            MenuItem(Icons.Rounded.Album, stringResource(R.string.player_view_album)) {
                albums.firstOrNull { it.key == "album:${song.albumId}" }?.let { nav.openInShell(Route.Group(it)) }
            }
            MenuItem(Icons.Rounded.Share, stringResource(R.string.player_share_file)) { shareSong(context, song) }
            MenuItem(Icons.Rounded.Inventory2, stringResource(R.string.player_export_songpack)) { nav.push(Route.Export(songIds = listOf(song.id))) }
            MenuItem(Icons.Rounded.QrCode2, stringResource(R.string.feat_send_qr)) { nav.push(Route.Export(songIds = listOf(song.id), sendNearby = true)) }
            MenuItem(Icons.Rounded.Bedtime, stringResource(R.string.player_sleep_timer)) { nav.push(Route.SleepTimer) }
            MenuItem(Icons.Rounded.Speed, stringResource(R.string.feat_speed)) { nav.push(Route.PlaybackSpeed) }
            MenuItem(Icons.Rounded.DirectionsCar, stringResource(R.string.feat_car_mode)) { nav.push(Route.CarMode) }
            MenuItem(Icons.Rounded.VisibilityOff, stringResource(R.string.player_hide_song)) {
                vm.hideSong(song)
                nav.back()
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun MenuItem(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 32.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(18.dp))
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

private data class SleepOption(@StringRes val label: Int, val seconds: Int?)

private val sleepOptions = listOf(
    SleepOption(R.string.player_sleep_end_of_track, null),
    SleepOption(R.string.player_sleep_60_seconds, 60),
    SleepOption(R.string.player_sleep_5_minutes, 5 * 60),
    SleepOption(R.string.player_sleep_10_minutes, 10 * 60),
    SleepOption(R.string.player_sleep_15_minutes, 15 * 60),
    SleepOption(R.string.player_sleep_30_minutes, 30 * 60),
    SleepOption(R.string.player_sleep_45_minutes, 45 * 60),
    SleepOption(R.string.player_sleep_1_hour, 60 * 60),
)

/** "Sleep timer": "Stop audio in" list, with the running timer shown as a ring. */
@Composable
fun SleepTimerScreen(vm: MusicViewModel, nav: Navigator) {
    val state by vm.player.collectAsStateWithLifecycle()
    val active = state.sleepAtMillis != null || state.sleepAtEndOfTrack
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(Brand.colors.stageGradient))
    ) {
        Column(Modifier.safeDrawingPadding().fillMaxSize()) {
            IconButton(onClick = nav::back, modifier = Modifier.padding(4.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.player_cd_back)) }
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (active) {
                    SleepRing(state)
                    Spacer(Modifier.height(20.dp))
                } else {
                    Icon(Icons.Rounded.Bedtime, null, tint = scheme.primary, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(12.dp))
                }
                Text(stringResource(R.string.player_stop_audio_in), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(16.dp))
                sleepOptions.forEach { option ->
                    val chosen = if (option.seconds == null) state.sleepAtEndOfTrack
                    else state.sleepAtMillis != null && state.sleepTotalSeconds == option.seconds
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (chosen) scheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable {
                                if (option.seconds == null) vm.sleepAtEndOfTrack() else vm.setSleepTimer(option.seconds)
                                nav.back()
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(option.label),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (chosen) scheme.primary else scheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        if (chosen) Icon(Icons.Rounded.Check, stringResource(R.string.player_cd_selected), tint = scheme.primary, modifier = Modifier.size(20.dp))
                    }
                }
                if (active) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { vm.setSleepTimer(null); nav.back() },
                        border = BorderStroke(1.dp, scheme.primary),
                    ) { Text(stringResource(R.string.player_turn_off_timer), color = scheme.primary) }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private val speedOptions = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

/** "Playback speed": one list, the current speed marked. Applies to every song until changed. */
@Composable
fun PlaybackSpeedScreen(vm: MusicViewModel, nav: Navigator) {
    val state by vm.player.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(Brand.colors.stageGradient))
    ) {
        Column(Modifier.safeDrawingPadding().fillMaxSize()) {
            IconButton(onClick = nav::back, modifier = Modifier.padding(4.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.player_cd_back)) }
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.Speed, null, tint = scheme.primary, modifier = Modifier.size(40.dp))
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.feat_speed), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.feat_speed_desc), color = scheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 40.dp, vertical = 8.dp))
                speedOptions.forEach { option ->
                    val chosen = kotlin.math.abs(state.speed - option) < 0.01f
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (chosen) scheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { vm.setSpeed(option); nav.back() }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (option == 1f) stringResource(R.string.feat_speed_normal) else "${option}×",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (chosen) scheme.primary else scheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        if (chosen) Icon(Icons.Rounded.Check, stringResource(R.string.player_cd_selected), tint = scheme.primary, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** Remaining time inside a teal ring that empties as the timer runs. */
@Composable
private fun SleepRing(state: PlayerUiState) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.sleepAtMillis) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val teal = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outline
    val remainingMs = state.sleepAtMillis?.let { (it - now).coerceAtLeast(0) }
    val fraction = when {
        remainingMs != null && state.sleepTotalSeconds != null ->
            (remainingMs / (state.sleepTotalSeconds * 1000f)).coerceIn(0f, 1f)
        else -> 1f
    }
    Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 8.dp.toPx()
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(stroke / 2, stroke / 2)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            drawArc(teal, -90f, 360f * fraction, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (remainingMs != null) formatDuration(remainingMs) else stringResource(R.string.player_ring_end),
                style = MaterialTheme.typography.headlineMedium,
                color = teal,
            )
            Text(
                stringResource(if (remainingMs != null) R.string.player_ring_left else R.string.player_ring_of_this_track),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "Show credits" / tags: everything we know about the file, read locally. */
@Composable
fun SongInfoScreen(vm: MusicViewModel, nav: Navigator, songId: Long) {
    val song = vm.songById(songId)
    val context = LocalContext.current
    val tech by produceState<Map<String, String>>(emptyMap(), songId) {
        if (song == null) return@produceState
        value = withContext(Dispatchers.IO) { readTechnicalInfo(context, song) }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.player_credits_title), onBack = nav::back)
            if (song == null) {
                CenterMessage { Text(stringResource(R.string.player_song_missing)) }
                return@Column
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 12.dp)) {
                    AlbumArt(song, Modifier.size(72.dp), corner = 6.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(song.title, style = MaterialTheme.typography.titleMedium)
                        Text(song.artist, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val unknown = stringResource(R.string.player_info_unknown)
                // Labels are string resources; the map keys from readTechnicalInfo stay internal.
                val rows = buildList {
                    add(R.string.player_info_title to song.title)
                    add(R.string.player_info_artist to song.artist)
                    add(R.string.player_info_album to song.album)
                    tech["Composer"]?.let { add(R.string.player_info_composer to it) }
                    tech["Writer"]?.let { add(R.string.player_info_writer to it) }
                    tech["Year"]?.let { add(R.string.player_info_year to it) }
                    if (song.genre.isNotBlank()) add(R.string.player_info_genre to song.genre)
                    add(R.string.player_info_duration to formatDuration(song.durationMs))
                    add(R.string.player_info_format to song.mimeType.ifBlank { unknown })
                    tech["Bitrate"]?.let { add(R.string.player_info_bitrate to it) }
                    tech["Sample rate"]?.let { add(R.string.player_info_sample_rate to it) }
                    add(R.string.player_info_size to formatSize(song.sizeBytes))
                    add(R.string.player_info_folder to song.folder)
                    if (song.dateAdded > 0) add(R.string.player_info_added to DateFormat.getDateInstance().format(Date(song.dateAdded * 1000)))
                }
                rows.forEach { (k, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(stringResource(k), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(110.dp))
                        Text(v, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private fun readTechnicalInfo(context: android.content.Context, song: Song): Map<String, String> {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(context, song.uri)
        buildMap {
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()?.let { put("Bitrate", "${it / 1000} kbps") }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()?.let { put("Sample rate", "%.1f kHz".format(it / 1000f)) }
            }
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER)?.takeIf { it.isNotBlank() }?.let { put("Composer", it) }
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_WRITER)?.takeIf { it.isNotBlank() }?.let { put("Writer", it) }
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)?.takeIf { it.isNotBlank() && it != "0" }?.let { put("Year", it) }
        }
    } catch (_: Exception) {
        emptyMap()
    } finally {
        runCatching { r.release() }
    }
}

/** "Queue": now playing, next in queue, next from the album / playlist; select, remove, reorder. */
@Composable
fun QueueScreen(vm: MusicViewModel, nav: Navigator) {
    val queue by vm.queue.collectAsStateWithLifecycle()
    val state by vm.player.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf(setOf<Int>()) }
    val scheme = MaterialTheme.colorScheme

    // Drop selections that no longer exist after the queue changes.
    val validIndices = (queue.queued + queue.upNext).map { it.index }.toSet()
    if (!validIndices.containsAll(selected)) selected = selected intersect validIndices

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.player_cd_back)) }
                Column {
                    Text(stringResource(R.string.player_playing_from, state.playingFromKind.uppercase()), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    Text(state.playingFromTitle, style = MaterialTheme.typography.labelLarge, color = scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
                item { QueueHeader(stringResource(R.string.player_now_playing_header)) }
                item {
                    val now = queue.nowPlaying
                    if (now == null) Hint(stringResource(R.string.player_nothing_playing))
                    else ListRow(
                        title = now.title,
                        subtitle = now.artist,
                        onClick = { nav.back() },
                        leading = { AlbumArt(now, Modifier.size(48.dp), corner = 4.dp) },
                    )
                }

                item {
                    Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { QueueHeader(stringResource(R.string.player_next_in_queue)) }
                        if (queue.queued.isNotEmpty()) {
                            OutlinedButton(
                                onClick = vm::clearQueue,
                                border = BorderStroke(1.dp, scheme.primary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp),
                            ) { Text(stringResource(R.string.player_clear_queue), style = MaterialTheme.typography.labelSmall, color = scheme.primary) }
                        }
                    }
                }
                if (queue.queued.isEmpty()) item { Hint(stringResource(R.string.player_queue_empty_hint)) }
                queueSection(queue.queued, selected, onToggle = { selected = selected.toggle(it) }, onMove = vm::moveQueueItem)

                item { QueueHeader(stringResource(R.string.player_next_in, state.playingFromTitle)) }
                if (queue.upNext.isEmpty()) item { Hint(stringResource(R.string.player_end_of_list)) }
                queueSection(queue.upNext, selected, onToggle = { selected = selected.toggle(it) }, onMove = vm::moveQueueItem)
            }

            if (selected.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(scheme.surfaceContainerLowest)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(onClick = { vm.removeFromQueue(selected); selected = emptySet() }) {
                        Text(stringResource(R.string.player_remove_caps), color = scheme.primary, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = {
                        vm.promoteToQueue(queue.upNext.filter { it.index in selected })
                        selected = emptySet()
                    }) {
                        Text(stringResource(R.string.player_add_to_queue_caps), color = scheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun Set<Int>.toggle(i: Int) = if (i in this) this - i else this + i

@Composable
private fun QueueHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp),
    )
}

/** Rows with a selection circle and a drag handle that moves the song up or down. */
private fun LazyListScope.queueSection(
    entries: List<QueueEntry>,
    selected: Set<Int>,
    onToggle: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    itemsIndexed(entries, key = { _, e -> "${e.index}:${e.song.id}" }) { pos, entry ->
        val rowHeightPx = with(LocalDensity.current) { 60.dp.toPx() }
        var dragY by remember { mutableFloatStateOf(0f) }
        val isSelected = entry.index in selected
        Row(
            Modifier
                .fillMaxWidth()
                .height(60.dp)
                .graphicsLayer { translationY = dragY }
                .background(if (dragY != 0f) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                .clickable { onToggle(entry.index) }
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (isSelected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = stringResource(if (isSelected) R.string.player_cd_selected else R.string.player_cd_not_selected),
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(entry.song.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Box(
                Modifier
                    .size(48.dp)
                    .pointerInput(entry.index, entries.size) {
                        detectDragGestures(
                            onDragEnd = {
                                val steps = (dragY / rowHeightPx).roundToInt()
                                val target = (pos + steps).coerceIn(0, entries.lastIndex)
                                dragY = 0f
                                if (target != pos) onMove(entry.index, entries[target].index)
                            },
                            onDragCancel = { dragY = 0f },
                        ) { change, amount ->
                            change.consume()
                            dragY += amount.y
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.DragHandle, contentDescription = stringResource(R.string.player_cd_drag_reorder), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

