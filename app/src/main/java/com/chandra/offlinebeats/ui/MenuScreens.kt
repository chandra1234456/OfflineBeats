package com.chandra.offlinebeats.ui

import androidx.compose.material.icons.rounded.Lyrics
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

/** Musium "Menu": song actions in a full-screen sheet. */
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
            CenterMessage { Text("This song is no longer on the device.") }
        }
        return
    }
    val isLiked = song.id in liked
    val playlist = playlistId?.let { id -> data.playlists.firstOrNull { it.id == id } }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                IconButton(onClick = { vm.toggleLike(song) }) {
                    Icon(
                        if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isLiked) "Unlike" else "Like",
                        tint = scheme.primary,
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { nav.push(Route.AddToPlaylist(listOf(song.id))) }) {
                    Icon(Icons.Rounded.Add, "Add to playlist")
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

            MenuItem(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to playlist") { nav.push(Route.AddToPlaylist(listOf(song.id))) }
            MenuItem(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue") { vm.addToQueue(listOf(song)); toast = "Added to queue" }
            MenuItem(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play next") { vm.playNext(listOf(song)); toast = "Plays next" }
            if (playlist != null && song.id in playlist.songIds) {
                MenuItem(Icons.Rounded.RemoveCircleOutline, "Remove from playlist") {
                    vm.removeFromPlaylist(playlist.id, song.id)
                    toast = "Removed from “${playlist.name}”"
                }
            }
            MenuItem(Icons.Rounded.Lyrics, "Add or edit lyrics") { nav.push(Route.EditLyrics(song.id)) }
            MenuItem(Icons.Rounded.Image, "Share lyrics as image") { nav.push(Route.LyricImage(song.id)) }
            MenuItem(Icons.Rounded.Info, "Show credits & file info") { nav.push(Route.SongInfo(song.id)) }
            MenuItem(Icons.Rounded.Person, "View Artist") {
                artists.firstOrNull { it.key == "artist:${song.artist}" }?.let { nav.openInShell(Route.Group(it)) }
            }
            MenuItem(Icons.Rounded.Album, "View Album") {
                albums.firstOrNull { it.key == "album:${song.albumId}" }?.let { nav.openInShell(Route.Group(it)) }
            }
            MenuItem(Icons.Rounded.Share, "Share file") { shareSong(context, song) }
            MenuItem(Icons.Rounded.Inventory2, "Export as songpack") { nav.push(Route.Export(songIds = listOf(song.id))) }
            MenuItem(Icons.Rounded.QrCode2, "Share as QR code") { nav.push(Route.QrShare(songId = song.id)) }
            MenuItem(Icons.Rounded.Bedtime, "Sleep Timer") { nav.push(Route.SleepTimer) }
            MenuItem(Icons.Rounded.VisibilityOff, "Hide song") {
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

private data class SleepOption(val label: String, val seconds: Int?)

private val sleepOptions = listOf(
    SleepOption("End of Track", null),
    SleepOption("60 seconds", 60),
    SleepOption("5 minutes", 5 * 60),
    SleepOption("10 minutes", 10 * 60),
    SleepOption("15 minutes", 15 * 60),
    SleepOption("30 minutes", 30 * 60),
    SleepOption("45 minutes", 45 * 60),
    SleepOption("1 hour", 60 * 60),
)

/** Musium "Sleep timer": "Stop audio in" list, with the running timer shown as a ring. */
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
            IconButton(onClick = nav::back, modifier = Modifier.padding(4.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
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
                Text("Stop audio in", style = MaterialTheme.typography.headlineSmall)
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
                            option.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (chosen) scheme.primary else scheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        if (chosen) Icon(Icons.Rounded.Check, "Selected", tint = scheme.primary, modifier = Modifier.size(20.dp))
                    }
                }
                if (active) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { vm.setSleepTimer(null); nav.back() },
                        border = BorderStroke(1.dp, scheme.primary),
                    ) { Text("Turn off timer", color = scheme.primary) }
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
                if (remainingMs != null) formatDuration(remainingMs) else "End",
                style = MaterialTheme.typography.headlineMedium,
                color = teal,
            )
            Text(
                if (remainingMs != null) "left" else "of this track",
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
            TopBar("Credits & file info", onBack = nav::back)
            if (song == null) {
                CenterMessage { Text("This song is no longer on the device.") }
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
                val rows = buildList {
                    add("Title" to song.title)
                    add("Artist" to song.artist)
                    add("Album" to song.album)
                    tech["Composer"]?.let { add("Composer" to it) }
                    tech["Writer"]?.let { add("Writer" to it) }
                    tech["Year"]?.let { add("Year" to it) }
                    if (song.genre.isNotBlank()) add("Genre" to song.genre)
                    add("Duration" to formatDuration(song.durationMs))
                    add("Format" to song.mimeType.ifBlank { "Unknown" })
                    tech["Bitrate"]?.let { add("Bitrate" to it) }
                    tech["Sample rate"]?.let { add("Sample rate" to it) }
                    add("Size" to formatSize(song.sizeBytes))
                    add("Folder" to song.folder)
                    if (song.dateAdded > 0) add("Added" to DateFormat.getDateInstance().format(Date(song.dateAdded * 1000)))
                }
                rows.forEach { (k, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(k, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(110.dp))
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

/** Musium "Queue": now playing, next in queue, next from the album / playlist; select, remove, reorder. */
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
                IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Column {
                    Text("PLAYING FROM ${state.playingFromKind.uppercase()}", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    Text(state.playingFromTitle, style = MaterialTheme.typography.labelLarge, color = scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
                item { QueueHeader("now playing :") }
                item {
                    val now = queue.nowPlaying
                    if (now == null) Hint("Nothing is playing.")
                    else ListRow(
                        title = now.title,
                        subtitle = now.artist,
                        onClick = { nav.back() },
                        leading = { AlbumArt(now, Modifier.size(48.dp), corner = 4.dp) },
                    )
                }

                item {
                    Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { QueueHeader("next in queue :") }
                        if (queue.queued.isNotEmpty()) {
                            OutlinedButton(
                                onClick = vm::clearQueue,
                                border = BorderStroke(1.dp, scheme.primary),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp),
                            ) { Text("CLEAR QUEUE", style = MaterialTheme.typography.labelSmall, color = scheme.primary) }
                        }
                    }
                }
                if (queue.queued.isEmpty()) item { Hint("Use “Add to queue” in a song's menu to line songs up here.") }
                queueSection(queue.queued, selected, onToggle = { selected = selected.toggle(it) }, onMove = vm::moveQueueItem)

                item { QueueHeader("next in ‘${state.playingFromTitle}’ :") }
                if (queue.upNext.isEmpty()) item { Hint("That's the end of the list.") }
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
                        Text("REMOVE", color = scheme.primary, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = {
                        vm.promoteToQueue(queue.upNext.filter { it.index in selected })
                        selected = emptySet()
                    }) {
                        Text("ADD TO QUEUE", color = scheme.primary, fontWeight = FontWeight.Bold)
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
                contentDescription = if (isSelected) "Selected" else "Not selected",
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
                Icon(Icons.Rounded.DragHandle, contentDescription = "Drag to reorder", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

