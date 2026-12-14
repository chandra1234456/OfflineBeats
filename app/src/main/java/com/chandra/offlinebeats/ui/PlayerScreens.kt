package com.chandra.offlinebeats.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.chandra.offlinebeats.R
import com.chandra.offlinebeats.data.AppLanguage
import androidx.compose.ui.res.stringResource
import com.chandra.offlinebeats.data.SongLyrics
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.foundation.horizontalScroll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chandra.offlinebeats.ui.theme.Brand
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.media3.common.Player
import com.chandra.offlinebeats.data.LyricsReader
import com.chandra.offlinebeats.data.Song
import com.chandra.offlinebeats.data.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private fun PlayerUiState.progress(): Float =
    if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

/** Shares the audio file itself (Bluetooth, Nearby Share, …): no internet involved. */
fun shareSong(context: Context, song: Song) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = song.mimeType.ifBlank { "audio/*" }
        putExtra(Intent.EXTRA_STREAM, song.uri)
        putExtra(Intent.EXTRA_TITLE, song.title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(send, context.getString(R.string.player_share_song_chooser, song.title))) }
}

/** Floating card above the bottom navigation. */
@Composable
fun MiniPlayer(
    song: Song,
    state: PlayerUiState,
    liked: Boolean,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onToggleLike: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        shape = RoundedCornerShape(10.dp),
        color = scheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpen)
                    .padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AlbumArt(song, Modifier.size(42.dp), corner = 6.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onToggleLike) {
                    Icon(
                        if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = stringResource(if (liked) R.string.player_cd_unlike else R.string.player_cd_like),
                        tint = if (liked) scheme.primary else scheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onPlayPause) {
                    Icon(
                        if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(if (state.isPlaying) R.string.player_cd_pause else R.string.player_cd_play),
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
            Box(
                Modifier
                    .padding(horizontal = 8.dp)
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(scheme.outline)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(state.progress())
                        .height(2.dp)
                        .background(scheme.primary)
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** Drag state for closing the player by pulling it down. */
@Stable
private class SwipeDownState(private val scope: CoroutineScope, private val onClose: () -> Unit) {
    private val anim = Animatable(0f)
    val offset: Float get() = anim.value
    val corner: Dp get() = if (anim.value > 0f) 24.dp else 0.dp
    private var closing = false

    private fun dragBy(dy: Float) { scope.launch { anim.snapTo((anim.value + dy).coerceAtLeast(0f)) } }

    private suspend fun settle(velocity: Float) {
        if (closing) return
        if (anim.value > 220f || (anim.value > 0f && velocity > 1800f)) {
            closing = true
            anim.animateTo(anim.value + 2400f, tween(180))
            onClose()
        } else if (anim.value > 0f) {
            anim.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        }
    }

    /** At the top of the page, a downward drag moves the whole player instead of scrolling. */
    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (anim.value > 0f && available.y < 0f) {
                val used = maxOf(available.y, -anim.value)
                dragBy(used)
                return Offset(0f, used)
            }
            return Offset.Zero
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput && available.y > 0f) {
                dragBy(available.y)
                return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (anim.value <= 0f) return Velocity.Zero
            settle(available.y)
            return available
        }
    }
}

@Composable
private fun rememberSwipeDownToClose(onClose: () -> Unit): SwipeDownState {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onClose)
    return remember { SwipeDownState(scope) { latest() } }
}

/** Musium "Song" screen. */
@Composable
fun NowPlayingScreen(vm: MusicViewModel, nav: Navigator, song: Song, state: PlayerUiState, liked: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val langTag by vm.languageTag.collectAsStateWithLifecycle()
    val lyricsVersion by vm.lyricsVersion.collectAsStateWithLifecycle()
    val lyrics by produceState<SongLyrics?>(null, song.id, langTag, lyricsVersion) {
        value = vm.lyricsFor(song, AppLanguage.resolve(langTag))
    }

    val swipe = rememberSwipeDownToClose(onClose = nav::back)

    Surface(
        Modifier
            .fillMaxSize()
            .offset { IntOffset(0, swipe.offset.roundToInt()) }
            .nestedScroll(swipe.connection)
            .clip(RoundedCornerShape(topStart = swipe.corner, topEnd = swipe.corner)),
        color = scheme.background,
    ) {
        BoxWithConstraints(Modifier.safeDrawingPadding()) {
            val artSize = min(maxWidth - 48.dp, maxHeight * 0.45f)
            // Grab handle: hints that the player can be swiped down.
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 4.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(scheme.onSurfaceVariant.copy(alpha = 0.4f))
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = nav::back) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = stringResource(R.string.player_cd_close_player), modifier = Modifier.size(30.dp))
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.player_playing_from, state.playingFromKind.uppercase()), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        Text(state.playingFromTitle, style = MaterialTheme.typography.labelLarge, color = scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { nav.push(Route.SongMenu(song.id, state.playingFromPlaylistId)) }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.player_cd_more_options))
                    }
                }

                Spacer(Modifier.height(20.dp))
                AlbumArt(song, Modifier.size(artSize), corner = 8.dp)
                Spacer(Modifier.height(24.dp))

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { shareSong(context, song) }) {
                        Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.player_share_file), tint = scheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { vm.toggleLike(song) }) {
                        Icon(
                            if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = stringResource(if (liked) R.string.player_cd_unlike else R.string.player_cd_like),
                            tint = if (liked) scheme.primary else scheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                SeekBar(state, vm::seekTo)

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = vm::toggleShuffle,
                        colors = IconButtonDefaults.iconButtonColors(containerColor = if (state.shuffle) scheme.surfaceContainerHigh else Color.Transparent),
                    ) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = stringResource(if (state.shuffle) R.string.player_cd_shuffle_on else R.string.player_cd_shuffle_off),
                            tint = if (state.shuffle) scheme.primary else scheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = vm::previous, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = stringResource(R.string.player_cd_previous), modifier = Modifier.size(38.dp))
                    }
                    FilledIconButton(
                        onClick = vm::togglePlayPause,
                        modifier = Modifier.size(72.dp),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = scheme.primaryContainer, contentColor = Color.White),
                    ) {
                        Icon(
                            if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(if (state.isPlaying) R.string.player_cd_pause else R.string.player_cd_play),
                            modifier = Modifier.size(42.dp),
                        )
                    }
                    IconButton(
                        onClick = vm::next,
                        enabled = state.hasNext || state.repeatMode != Player.REPEAT_MODE_OFF,
                        modifier = Modifier.size(56.dp),
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.player_cd_next), modifier = Modifier.size(38.dp))
                    }
                    IconButton(
                        onClick = vm::cycleRepeat,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = if (state.repeatMode != Player.REPEAT_MODE_OFF) scheme.surfaceContainerHigh else Color.Transparent,
                        ),
                    ) {
                        Icon(
                            if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = stringResource(
                                when (state.repeatMode) {
                                    Player.REPEAT_MODE_ONE -> R.string.player_cd_repeat_one
                                    Player.REPEAT_MODE_ALL -> R.string.player_cd_repeat_all
                                    else -> R.string.player_cd_repeat_off
                                }
                            ),
                            tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) scheme.primary else scheme.onSurfaceVariant,
                        )
                    }
                }

                // Secondary actions: queue · on-device · add to playlist
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { nav.push(Route.Queue) }) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = stringResource(R.string.player_cd_queue), tint = scheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DownloadDone, null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.player_on_this_device), style = MaterialTheme.typography.labelMedium, color = scheme.primary)
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { nav.push(Route.AddToPlaylist(listOf(song.id))) }) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = stringResource(R.string.player_add_to_playlist), tint = scheme.onSurfaceVariant)
                    }
                }

                if (state.sleepAtMillis != null || state.sleepAtEndOfTrack) {
                    SleepCountdown(state) { nav.push(Route.SleepTimer) }
                }

                LyricsCard(
                    lyrics = lyrics,
                    onEdit = { nav.push(Route.EditLyrics(song.id)) },
                    onImage = { nav.push(Route.LyricImage(song.id)) },
                )

                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.OfflinePin, null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.player_offline_data), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun LyricsCard(lyrics: SongLyrics?, onEdit: () -> Unit, onImage: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // Saved versions by language, plus the file's own lyrics; the user can switch between them.
    var picked by remember(lyrics) { mutableStateOf<AppLanguage?>(null) }
    var showOriginal by remember(lyrics) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.player_lyrics_header), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (lyrics != null) {
                IconButton(onClick = onImage) { Icon(Icons.Rounded.Image, contentDescription = stringResource(R.string.player_share_lyrics_image), tint = scheme.onSurfaceVariant) }
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Rounded.Edit, contentDescription = stringResource(if (lyrics == null) R.string.player_add_lyrics else R.string.player_edit_lyrics), tint = scheme.onSurfaceVariant)
            }
        }
        if (lyrics == null) {
            Text(
                stringResource(R.string.player_no_lyrics_yet),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            return@Column
        }
        val versions = lyrics.saved.keys.toList()
        if (versions.size + (if (lyrics.embedded != null) 1 else 0) > 1) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val current = if (showOriginal) null else picked ?: lyrics.language
                versions.forEach { l -> Pill(l.nativeName, current == l && !(showOriginal)) { picked = l; showOriginal = false } }
                if (lyrics.embedded != null) Pill(stringResource(R.string.player_from_file), showOriginal || current == null) { showOriginal = true }
            }
        }
        val text = when {
            showOriginal -> lyrics.embedded ?: lyrics.text
            picked != null -> lyrics.saved[picked] ?: lyrics.text
            else -> lyrics.text
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(Brand.colors.accentGradient))
                .verticalScroll(rememberScrollState())
                .padding(18.dp)
        ) {
            Text(text, style = MaterialTheme.typography.titleMedium, color = Color.White, lineHeight = MaterialTheme.typography.titleMedium.lineHeight)
        }
    }
}

@Composable
private fun SeekBar(state: PlayerUiState, onSeek: (Long) -> Unit) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val fraction = dragFraction ?: state.progress()
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Slider(
            value = fraction,
            onValueChange = { dragFraction = it },
            onValueChangeFinished = {
                dragFraction?.let { onSeek((it * state.durationMs).toLong()) }
                dragFraction = null
            },
            enabled = state.durationMs > 0,
            colors = SliderDefaults.colors(thumbColor = scheme.primary, activeTrackColor = scheme.primary, inactiveTrackColor = scheme.outline),
        )
        Row(Modifier.fillMaxWidth()) {
            Text(formatDuration((fraction * state.durationMs).toLong()), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(formatDuration(state.durationMs), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.End)
        }
    }
}

@Composable
fun SleepCountdown(state: PlayerUiState, onClick: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.sleepAtMillis) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val label = when {
        state.sleepAtEndOfTrack -> stringResource(R.string.player_stops_end_of_track)
        state.sleepAtMillis != null -> stringResource(R.string.player_stops_in, formatDuration((state.sleepAtMillis - now).coerceAtLeast(0)))
        else -> return
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Bedtime, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
    }
}
