package com.chandra.offlinebeats.data

import android.content.ContentUris
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.annotation.StringRes
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.chandra.offlinebeats.R

/** A track (or podcast episode) stored on the device. */
data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val sizeBytes: Long,
    /** Seconds since epoch when the file was added to the device. */
    val dateAdded: Long = 0,
    /** Folder the file lives in, e.g. "Music/Lo-fi". */
    val folder: String = "",
    val genre: String = "",
    val mimeType: String = "",
    val isPodcast: Boolean = false,
) {
    val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
    val albumArtUri: Uri get() = ContentUris.withAppendedId(ALBUM_ART_BASE, albumId)

    /** [queued] marks songs the user added with "Add to queue". */
    fun toMediaItem(queued: Boolean = false): MediaItem = MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(albumArtUri)
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setExtras(Bundle().apply { putBoolean(EXTRA_QUEUED, queued) })
                .build()
        )
        .build()

    companion object {
        const val EXTRA_QUEUED = "offlinebeats.queued"
        private val ALBUM_ART_BASE = "content://media/external/audio/albumart".toUri()
    }
}

enum class GroupKind(val label: String, @StringRes val labelRes: Int) {
    Album("album", R.string.core_kind_album),
    Artist("artist", R.string.core_kind_artist),
    Folder("folder", R.string.core_kind_folder),
    Mix("mix", R.string.core_kind_mix),
    Liked("liked songs", R.string.core_kind_liked),
    Recent("recently played", R.string.core_kind_recent),
    Added("recently added", R.string.core_kind_added),
    MostPlayed("most played", R.string.core_kind_most_played),
    Playlist("playlist", R.string.core_kind_playlist),
    Genre("genre", R.string.core_kind_genre),
    Show("show", R.string.core_kind_show),
    Library("your library", R.string.core_kind_library),
}

/** A playable collection of songs: an album, artist, folder, mix, playlist or list. */
data class SongGroup(
    val key: String,
    val title: String,
    val subtitle: String,
    val songs: List<Song>,
    val kind: GroupKind = GroupKind.Album,
    /** Set when this group is a user playlist, so songs can be removed from it. */
    val playlistId: Long? = null,
) {
    val cover: Song? get() = songs.firstOrNull()
}

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun formatSize(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024) "%.1f GB".format(mb / 1024) else "%.0f MB".format(mb)
}
