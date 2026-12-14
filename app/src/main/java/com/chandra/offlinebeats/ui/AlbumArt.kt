package com.chandra.offlinebeats.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chandra.offlinebeats.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Loads each song's own artwork, with a small in-memory cache. Cached per song, not per album:
 * downloaded songs often share one MediaStore album ("Various", same folder) but each has its own cover.
 */
private object ArtLoader {
    private val cache = LruCache<Long, ImageBitmap>(120)
    private val missing = mutableSetOf<Long>()

    /** Android 10+ reads the cover embedded in the song file; older versions only have the album's cover. */
    private fun keyOf(song: Song) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) song.id else -song.albumId - 1

    fun cached(song: Song): ImageBitmap? = cache.get(keyOf(song))

    fun load(context: Context, song: Song): ImageBitmap? {
        val key = keyOf(song)
        cache.get(key)?.let { return it }
        synchronized(missing) { if (key in missing) return null }
        val bitmap = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(song.uri, Size(512, 512), null)
            } else {
                context.contentResolver.openInputStream(song.albumArtUri)?.use(BitmapFactory::decodeStream)
            }
        }.getOrNull()?.asImageBitmap()
        if (bitmap != null) cache.put(key, bitmap) else synchronized(missing) { missing += key }
        return bitmap
    }
}

private val fallbackPalettes = listOf(
    Color(0xFF5EF2B6) to Color(0xFF2B6CB0),
    Color(0xFFB69CFF) to Color(0xFF3A1F7A),
    Color(0xFFFF8FB1) to Color(0xFF7A1F4A),
    Color(0xFFFFC36B) to Color(0xFF8A3B12),
    Color(0xFF6BD5FF) to Color(0xFF1B3B6F),
)

@Composable
fun AlbumArt(
    song: Song?,
    modifier: Modifier = Modifier,
    corner: Dp = 12.dp,
) {
    val context = LocalContext.current
    // Keyed by the song: when it changes, the old cover is replaced (or cleared) right away.
    val art by produceState(song?.let(ArtLoader::cached), song?.id) {
        value = song?.let(ArtLoader::cached)
        if (song != null && value == null) {
            value = withContext(Dispatchers.IO) { ArtLoader.load(context.applicationContext, song) }
        }
    }
    val (c1, c2) = fallbackPalettes[abs((song?.album ?: "").hashCode()) % fallbackPalettes.size]
    Box(
        modifier
            .clip(RoundedCornerShape(corner))
            .background(Brush.linearGradient(listOf(c1, c2))),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = art
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxSize(0.45f),
            )
        }
    }
}
