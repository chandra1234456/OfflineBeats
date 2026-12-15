package com.chandra.offlinebeats.ui

import android.media.MediaPlayer
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chandra.offlinebeats.R
import com.chandra.offlinebeats.data.Song
import com.chandra.offlinebeats.enhancer.AudioProbe
import com.chandra.offlinebeats.enhancer.AudioQuality
import com.chandra.offlinebeats.enhancer.EnhanceEngine
import com.chandra.offlinebeats.enhancer.EnhanceError
import com.chandra.offlinebeats.enhancer.EnhanceJob
import com.chandra.offlinebeats.enhancer.EnhancerState
import com.chandra.offlinebeats.enhancer.JobStatus
import com.chandra.offlinebeats.enhancer.Mp3Encoder
import com.chandra.offlinebeats.ui.theme.Brand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private enum class EnhTab(@StringRes val label: Int) { Queue(R.string.enh_tab_queue), Done(R.string.enh_tab_done), Failed(R.string.enh_tab_failed) }

/** Original songs only: the enhanced copies in Music/Processed are not offered again. */
private fun Song.isEnhancedCopy() = folder.trimEnd('/').endsWith(EnhanceEngine.FOLDER)

private fun Song.isMp3At320Estimate() = AudioProbe.codecOfSong(this) == "MP3" && AudioProbe.estimateKbps(this) >= 310

@StringRes
private fun EnhanceError.message(): Int = when (this) {
    EnhanceError.Unsupported -> R.string.enh_err_unsupported
    EnhanceError.Corrupted -> R.string.enh_err_corrupted
    EnhanceError.NoSpace -> R.string.enh_err_space
    EnhanceError.EncoderMissing -> R.string.enh_err_encoder
    EnhanceError.SaveFailed -> R.string.enh_err_save
    EnhanceError.CheckFailed -> R.string.enh_err_check
    EnhanceError.Unknown -> R.string.enh_err_unknown
}

// ───────────────────────────── 1. Dashboard ─────────────────────────────

@Composable
fun EnhancerScreen(vm: MusicViewModel, nav: Navigator) {
    val state by vm.enhancer.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    var tab by rememberSaveable { mutableStateOf(EnhTab.Queue) }
    val context = LocalContext.current

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.enh_title), onBack = nav::back) {
                IconButton(onClick = { nav.push(Route.EnhancerSettings) }) {
                    Icon(Icons.Rounded.Tune, stringResource(R.string.enh_settings_title))
                }
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                item { Hero() }
                if (!Mp3Encoder.available) item { NoteCard(stringResource(R.string.enh_err_encoder), warn = true) }
                item { StatsGrid(state, songs.count { !it.isEnhancedCopy() }) }
                state.running?.let { job -> item { CurrentCard(vm, job) } }
                item { Controls(vm, state, onPick = { nav.push(Route.EnhancerPick) }) }
                if (state.jobs.isNotEmpty()) {
                    item {
                        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val counts = mapOf(
                                EnhTab.Queue to state.jobs.count { it.status == JobStatus.Pending || it.status == JobStatus.Running },
                                EnhTab.Done to state.done.size + state.skipped,
                                EnhTab.Failed to state.failed.size,
                            )
                            EnhTab.entries.forEach { t -> Pill("${stringResource(t.label)} (${counts[t]})", tab == t) { tab = t } }
                        }
                    }
                    val rows = when (tab) {
                        EnhTab.Queue -> state.jobs.filter { it.status == JobStatus.Pending || it.status == JobStatus.Running }
                        EnhTab.Done -> state.jobs.filter { it.status == JobStatus.Done || it.status == JobStatus.Skipped }.sortedByDescending { it.finishedAt }
                        EnhTab.Failed -> state.failed
                    }
                    if (rows.isEmpty()) item {
                        Text(
                            stringResource(R.string.enh_empty_tab), style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        )
                    }
                    items(rows, key = { "${it.songId}-${it.status}" }) { job ->
                        JobRow(vm, job, onPlay = {
                            val copy = vm.songById(job.outputId)
                            if (copy != null) vm.play(listOf(copy), 0)
                            else Toast.makeText(context, context.getString(R.string.enh_not_in_library_yet), Toast.LENGTH_SHORT).show()
                        })
                    }
                    if (tab == EnhTab.Done && rows.isNotEmpty()) item {
                        TextButton(onClick = vm::enhancerClearFinished, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(stringResource(R.string.enh_clear_finished))
                        }
                    }
                }
                item {
                    NoteCard(stringResource(R.string.enh_honest_note))
                    NoteCard(stringResource(R.string.enh_saved_to, "Music/${EnhanceEngine.FOLDER}"))
                }
            }
        }
    }
}

@Composable
private fun Hero() {
    val brand = Brand.colors
    Column(
        Modifier
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(brand.accentGradient))
            .padding(20.dp),
    ) {
        Icon(Icons.Rounded.AutoAwesome, null, tint = brand.onAccent, modifier = Modifier.size(28.dp))
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.enh_hero_title), style = MaterialTheme.typography.titleLarge, color = brand.onAccent, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.enh_hero_body), style = MaterialTheme.typography.bodyMedium, color = brand.onAccent.copy(alpha = 0.85f))
    }
}

@Composable
private fun StatsGrid(state: EnhancerState, librarySongs: Int) {
    val remaining = state.jobs.count { it.status == JobStatus.Pending || it.status == JobStatus.Running }
    val tiles = listOf(
        librarySongs.toString() to R.string.enh_stat_library,
        state.jobs.size.toString() to R.string.enh_stat_selected,
        (state.done.size + state.skipped).toString() to R.string.enh_stat_done,
        remaining.toString() to R.string.enh_stat_remaining,
        state.failed.size.toString() to R.string.enh_stat_failed,
        "${EnhanceEngine.OUTPUT_KBPS}" to R.string.enh_stat_output,
    )
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (value, label) -> Tile(value, stringResource(label), Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Tile(value: String, label: String, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = scheme.primary, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CurrentCard(vm: MusicViewModel, job: EnhanceJob) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.enh_now_processing), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(vm.songById(job.songId), Modifier.size(56.dp), corner = 10.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(job.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(job.artist, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                QualityArrow(job.codec, job.inKbps)
            }
            Text("${(job.progress * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, color = scheme.primary)
        }
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(progress = { job.progress }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
    }
}

/** "MP3 · 128 kbps → MP3 · 320 kbps" */
@Composable
private fun QualityArrow(codec: String, kbps: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        QualityChip("$codec · ${kbpsText(kbps)}", kbps)
        Text("  →  ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        QualityChip("MP3 · ${EnhanceEngine.OUTPUT_KBPS} kbps", EnhanceEngine.OUTPUT_KBPS)
    }
}

private fun kbpsText(kbps: Int) = if (kbps > 0) "$kbps kbps" else "? kbps"

/** Colour-coded quality label: red below 128 kbps, amber below 256, green from 256 (or lossless). */
@Composable
private fun QualityChip(text: String, kbps: Int, lossless: Boolean = false) {
    val color = when {
        lossless || kbps >= 256 -> Color(0xFF2EAD68)
        kbps >= 128 -> Color(0xFFE0A030)
        else -> Color(0xFFE5484D)
    }
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun Controls(vm: MusicViewModel, state: EnhancerState, onPick: () -> Unit) {
    val hasWork = state.jobs.any { it.status == JobStatus.Pending || it.status == JobStatus.Running }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hasWork) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    state.paused -> Button(onClick = vm::enhancerResume, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.enh_resume))
                    }
                    state.running != null -> Button(onClick = vm::enhancerPause, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Pause, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.enh_pause))
                    }
                    else -> Button(onClick = vm::enhancerResume, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.enh_start))
                    }
                }
                OutlinedButton(onClick = vm::enhancerCancel, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Stop, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.enh_cancel))
                }
            }
            if (state.paused) Text(stringResource(R.string.enh_paused_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hasWork) OutlinedButton(onClick = onPick, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.enh_add_more)) }
            else Button(onClick = onPick, enabled = Mp3Encoder.available, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.enh_choose_songs)) }
            if (state.failed.isNotEmpty()) OutlinedButton(onClick = { vm.enhancerRetry() }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Refresh, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.enh_retry_failed))
            }
        }
    }
}

@Composable
private fun JobRow(vm: MusicViewModel, job: EnhanceJob, onPlay: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(vm.songById(job.songId) ?: vm.songById(job.outputId), Modifier.size(48.dp), corner = 8.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(job.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                when (job.status) {
                    JobStatus.Skipped -> QualityChip(stringResource(R.string.enh_skipped_320), 320)
                    JobStatus.Failed -> Text(
                        stringResource(job.error?.message() ?: R.string.enh_err_unknown), style = MaterialTheme.typography.bodySmall,
                        color = scheme.error, maxLines = 2,
                    )
                    JobStatus.Done -> Text(
                        job.outputName ?: "", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    else -> QualityArrow(job.codec, job.inKbps)
                }
            }
            when (job.status) {
                JobStatus.Done -> IconButton(onClick = onPlay) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.enh_play_copy), tint = scheme.primary) }
                JobStatus.Failed -> IconButton(onClick = { vm.enhancerRetry(job.songId) }) { Icon(Icons.Rounded.Refresh, stringResource(R.string.enh_retry)) }
                JobStatus.Pending -> IconButton(onClick = { vm.enhancerRemove(job.songId) }) { Icon(Icons.Rounded.Close, stringResource(R.string.enh_remove)) }
                JobStatus.Skipped -> Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF2EAD68), modifier = Modifier.padding(12.dp))
                JobStatus.Running -> Text("${(job.progress * 100).toInt()}%", color = scheme.primary, modifier = Modifier.padding(12.dp))
            }
        }
        if (job.status == JobStatus.Running) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { job.progress }, modifier = Modifier.fillMaxWidth().padding(start = 60.dp))
        }
    }
}

@Composable
private fun NoteCard(text: String, warn: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (warn) scheme.errorContainer else scheme.surfaceVariant.copy(alpha = 0.4f))
            .padding(14.dp),
    ) {
        Icon(if (warn) Icons.Rounded.ErrorOutline else Icons.Rounded.Info, null, tint = if (warn) scheme.onErrorContainer else scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = if (warn) scheme.onErrorContainer else scheme.onSurfaceVariant)
    }
}

// ───────────────────────────── 2. Song selection ─────────────────────────────

@Composable
fun EnhancerPickScreen(vm: MusicViewModel, nav: Navigator) {
    val songs by vm.songs.collectAsStateWithLifecycle()
    val state by vm.enhancer.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    var hide320 by rememberSaveable { mutableStateOf(true) }
    val selected = remember { mutableStateMapOf<Long, Boolean>() }
    val originals = remember(songs) { songs.filterNot { it.isEnhancedCopy() } }
    val shown = remember(originals, query, hide320) {
        originals.filter { s ->
            (query.isBlank() || s.title.contains(query, true) || s.artist.contains(query, true) || s.album.contains(query, true)) &&
                (!hide320 || !s.isMp3At320Estimate())
        }
    }
    val count = selected.count { it.value }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.enh_pick_title), onBack = nav::back)
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text(stringResource(R.string.enh_search)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                shape = RoundedCornerShape(14.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(8.dp))
                Pill(stringResource(R.string.enh_hide_320), hide320) { hide320 = !hide320 }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { shown.forEach { selected[it.id] = true } }) { Text(stringResource(R.string.enh_select_all)) }
                TextButton(onClick = { selected.clear() }) { Text(stringResource(R.string.enh_deselect_all)) }
            }
            LazyColumn(Modifier.weight(1f)) {
                items(shown, key = { it.id }) { song ->
                    val checked = selected[song.id] == true
                    val kbps = AudioProbe.estimateKbps(song)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { selected[song.id] = !checked }
                            .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { selected[song.id] = it })
                        AlbumArt(song, Modifier.size(48.dp), corner = 8.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(song.artist, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(3.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                QualityChip("${AudioProbe.codecOfSong(song)} · ~${kbpsText(kbps)}", kbps)
                                if (state.outputFor(song.id) != null) QualityChip(stringResource(R.string.enh_badge_enhanced), 320)
                            }
                        }
                        IconButton(onClick = { nav.push(Route.EnhancerSong(song.id)) }) {
                            Icon(Icons.Rounded.Info, stringResource(R.string.enh_details_title), tint = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
            HorizontalDivider()
            Button(
                onClick = {
                    vm.enhance(originals.filter { selected[it.id] == true })
                    nav.back()
                },
                enabled = count > 0 && Mp3Encoder.available,
                modifier = Modifier.fillMaxWidth().padding(20.dp).height(52.dp),
            ) {
                Text(stringResource(R.string.enh_enhance_n, count))
            }
        }
    }
}

// ───────────────────────────── 3. Quality details + preview ─────────────────────────────

private enum class PreviewKind { Original, Enhanced }

@Composable
fun EnhancerSongScreen(vm: MusicViewModel, nav: Navigator, songId: Long) {
    val song = remember(songId) { vm.songById(songId) }
    val state by vm.enhancer.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    if (song == null) {
        LaunchedEffectBack(nav)
        return
    }
    val quality by produceState<AudioQuality?>(null, song.id) {
        value = withContext(Dispatchers.IO) { AudioProbe.probe(context, song.uri, song.sizeBytes) }
    }

    // ---- preview player (separate from the music player) ----
    val scope = rememberCoroutineScope()
    var playing by remember { mutableStateOf<PreviewKind?>(null) }
    var preparing by remember { mutableStateOf(false) }
    val player = remember { arrayOfNulls<MediaPlayer>(1) }
    var stopJob by remember { mutableStateOf<Job?>(null) }
    var prepJob by remember { mutableStateOf<Job?>(null) }
    fun stop() {
        stopJob?.cancel()
        player[0]?.runCatching { stop(); release() }
        player[0] = null
        playing = null
    }
    DisposableEffect(Unit) { onDispose { prepJob?.cancel(); stop() } }
    val startMs = remember(song.id) { EnhanceEngine.previewStartMs(song) }
    fun play(kind: PreviewKind) {
        if (playing == kind) { stop(); return }
        stop()
        vm.pausePlayback()
        prepJob?.cancel()
        prepJob = scope.launch {
            try {
                val mp = MediaPlayer()
                if (kind == PreviewKind.Original) {
                    mp.setDataSource(context, song.uri)
                    withContext(Dispatchers.IO) { mp.prepare() }
                    mp.seekTo(startMs.toInt())
                } else {
                    preparing = true
                    val file = withContext(Dispatchers.Default) {
                        EnhanceEngine.preview(context, song, state.settings, startMs) { false }
                    }
                    preparing = false
                    mp.setDataSource(file.absolutePath)
                    withContext(Dispatchers.IO) { mp.prepare() }
                }
                mp.setOnCompletionListener { stop() }
                mp.start()
                player[0] = mp
                playing = kind
                stopJob = scope.launch { delay(EnhanceEngine.PREVIEW_MS); stop() }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                preparing = false
                Toast.makeText(context, context.getString(R.string.enh_preview_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.enh_details_title), onBack = nav::back)
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
                item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        AlbumArt(song, Modifier.size(180.dp), corner = 16.dp)
                        Spacer(Modifier.height(14.dp))
                        Text(song.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(18.dp))
                }
                item {
                    val q = quality
                    DetailCard(stringResource(R.string.enh_original)) {
                        if (q == null) {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
                        } else {
                            DetailRow(stringResource(R.string.enh_codec), q.codec)
                            DetailRow(stringResource(R.string.enh_bitrate)) { QualityChip(kbpsText(q.kbps), q.kbps, q.lossless) }
                            DetailRow(stringResource(R.string.enh_sample_rate), hz(q.sampleRate))
                            DetailRow(stringResource(R.string.enh_channels), channelsText(q.channels))
                            DetailRow(stringResource(R.string.enh_length), formatDuration(q.durationMs))
                            DetailRow(stringResource(R.string.enh_size), mb(q.sizeBytes))
                            DetailRow(stringResource(R.string.enh_type), stringResource(if (q.lossless) R.string.enh_lossless else R.string.enh_lossy))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    DetailCard(stringResource(R.string.enh_output)) {
                        DetailRow(stringResource(R.string.enh_codec), "MP3 (LAME)")
                        DetailRow(stringResource(R.string.enh_bitrate)) { QualityChip("${EnhanceEngine.OUTPUT_KBPS} kbps CBR", 320) }
                        DetailRow(stringResource(R.string.enh_sample_rate), q?.let { hz(Mp3Encoder.outputRateFor(it.sampleRate)) } ?: "—")
                        DetailRow(stringResource(R.string.enh_channels), stringResource(R.string.enh_stereo))
                        DetailRow(stringResource(R.string.enh_size), "≈ " + mb(song.durationMs / 1000 * EnhanceEngine.OUTPUT_KBPS * 1000 / 8))
                        DetailRow(
                            stringResource(R.string.enh_nr),
                            if (state.settings.noiseReduction) stringResource(strengthLabel(state.settings.strength)) else stringResource(R.string.enh_off),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    q?.let { NoteCardFlat(verdict(it)) }
                }
                item {
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.enh_preview_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.enh_preview_desc, formatDuration(startMs)), style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PreviewButton(stringResource(R.string.enh_original), playing == PreviewKind.Original, false, Modifier.weight(1f)) { play(PreviewKind.Original) }
                        PreviewButton(stringResource(R.string.enh_enhanced), playing == PreviewKind.Enhanced, preparing, Modifier.weight(1f)) { play(PreviewKind.Enhanced) }
                    }
                }
            }
            Button(
                onClick = { vm.enhance(listOf(song)); nav.back() },
                enabled = Mp3Encoder.available,
                modifier = Modifier.fillMaxWidth().padding(20.dp).height(52.dp),
            ) { Text(stringResource(R.string.enh_add_this)) }
        }
    }
}

@Composable
private fun LaunchedEffectBack(nav: Navigator) {
    androidx.compose.runtime.LaunchedEffect(Unit) { nav.back() }
}

@Composable
private fun verdict(q: AudioQuality): String = when {
    q.isMp3At320 -> stringResource(R.string.enh_verdict_320)
    q.lossless -> stringResource(R.string.enh_verdict_lossless)
    q.kbps in 1 until 320 -> stringResource(R.string.enh_verdict_low, q.kbps)
    else -> stringResource(R.string.enh_honest_note)
}

@Composable
private fun PreviewButton(label: String, playing: Boolean, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = if (playing) ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors()
    OutlinedButton(onClick = onClick, enabled = !busy, colors = colors, modifier = modifier.height(48.dp)) {
        when {
            busy -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else -> Icon(if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null)
        }
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

@Composable
private fun DetailCard(title: String, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = scheme.primary)
        Spacer(Modifier.height(6.dp))
        content()
    }
}

@Composable
private fun DetailRow(label: String, value: String) = DetailRow(label) {
    Text(value, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun DetailRow(label: String, value: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        value()
    }
}

@Composable
private fun NoteCardFlat(text: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.primary.copy(alpha = 0.10f))
            .padding(14.dp),
    ) {
        Icon(Icons.Rounded.Info, null, tint = scheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun channelsText(n: Int): String = when (n) {
    1 -> stringResource(R.string.enh_mono)
    2 -> stringResource(R.string.enh_stereo)
    0 -> "—"
    else -> "$n"
}

private fun hz(rate: Int) = if (rate <= 0) "—" else String.format(Locale.US, "%.1f kHz", rate / 1000f)

private fun mb(bytes: Long) = String.format(Locale.US, "%.1f MB", bytes / 1_048_576f)

private fun formatDuration(ms: Long): String {
    val s = ms / 1000
    return String.format(Locale.US, "%d:%02d", s / 60, s % 60)
}

@StringRes
private fun strengthLabel(v: Float): Int = when {
    v < 0.4f -> R.string.enh_strength_gentle
    v < 0.75f -> R.string.enh_strength_balanced
    else -> R.string.enh_strength_strong
}

// ───────────────────────────── 4. Settings ─────────────────────────────

@Composable
fun EnhancerSettingsScreen(vm: MusicViewModel, nav: Navigator) {
    val state by vm.enhancer.collectAsStateWithLifecycle()
    val s = state.settings
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.enh_settings_title), onBack = nav::back)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
                item {
                    SwitchRow(stringResource(R.string.enh_nr), stringResource(R.string.enh_nr_desc), s.noiseReduction) {
                        vm.enhancerSettings(s.copy(noiseReduction = it))
                    }
                    if (s.noiseReduction) {
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.enh_strength), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(stringResource(strengthLabel(s.strength)), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                        }
                        var slider by remember(s.strength) { mutableStateOf(s.strength) }
                        Slider(
                            value = slider, onValueChange = { slider = it }, valueRange = 0.1f..1f,
                            onValueChangeFinished = { vm.enhancerSettings(s.copy(strength = slider)) },
                        )
                        Text(stringResource(R.string.enh_strength_desc), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(16.dp))
                    SwitchRow(stringResource(R.string.enh_skip_320), stringResource(R.string.enh_skip_320_desc), s.skip320) {
                        vm.enhancerSettings(s.copy(skip320 = it))
                    }
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(12.dp))
                    DetailRow(stringResource(R.string.enh_output), "MP3 · ${EnhanceEngine.OUTPUT_KBPS} kbps CBR")
                    DetailRow(stringResource(R.string.enh_encoder), "LAME ${Mp3Encoder.version}")
                    DetailRow(stringResource(R.string.enh_folder), "Music/${EnhanceEngine.FOLDER}")
                    DetailRow(stringResource(R.string.enh_originals), stringResource(R.string.enh_originals_kept))
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.enh_settings_apply_note), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
