package com.chandra.offlinebeats.data

import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.chandra.offlinebeats.R

/** Reads the audio files stored on this device through MediaStore. No network involved. */
class MusicRepository(private val context: Context) {

    /** RELATIVE_PATH on Android 10+, the full file path before that. */
    @Suppress("DEPRECATION")
    private val folderColumn: String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Audio.Media.RELATIVE_PATH
        else MediaStore.Audio.Media.DATA

    fun loadSongs(minDurationMs: Long): List<Song> {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val hasGenreColumn = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.IS_PODCAST)
            add(folderColumn)
            if (hasGenreColumn) add(MediaStore.Audio.Media.GENRE)
        }.toTypedArray()

        // Music, podcasts and audiobooks; skip short clips (ringtones, notification sounds).
        val kinds = buildString {
            append("(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.IS_PODCAST} != 0")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) append(" OR ${MediaStore.Audio.Media.IS_AUDIOBOOK} != 0")
            append(")")
        }
        val selection = "$kinds AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val args = arrayOf(minDurationMs.toString())
        val sort = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val legacyGenres = if (hasGenreColumn) emptyMap() else runCatching { loadGenresLegacy() }.getOrDefault(emptyMap())

        val songs = mutableListOf<Song>()
        context.contentResolver.query(collection, projection, selection, args, sort)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val sizeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val addedCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val mimeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val podcastCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_PODCAST)
            val folderCol = c.getColumnIndexOrThrow(folderColumn)
            val genreCol = if (hasGenreColumn) c.getColumnIndex(MediaStore.Audio.Media.GENRE) else -1
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val genre = if (genreCol >= 0) c.getString(genreCol) else legacyGenres[id]
                songs += Song(
                    id = id,
                    title = c.getString(titleCol).orEmpty().ifBlank { context.getString(R.string.core_untitled) },
                    artist = c.getString(artistCol).cleanTag(context.getString(R.string.core_unknown_artist)),
                    album = c.getString(albumCol).cleanTag(context.getString(R.string.core_unknown_album)),
                    albumId = c.getLong(albumIdCol),
                    durationMs = c.getLong(durationCol),
                    sizeBytes = c.getLong(sizeCol),
                    dateAdded = c.getLong(addedCol),
                    folder = folderName(c.getString(folderCol)),
                    genre = genre.orEmpty().trim(),
                    mimeType = c.getString(mimeCol).orEmpty(),
                    isPodcast = c.getInt(podcastCol) != 0,
                )
            }
        }
        return songs
    }

    /** Before Android 11 genres live in a separate table: build songId -> genre. */
    private fun loadGenresLegacy(): Map<Long, String> {
        val result = HashMap<Long, String>()
        val genres = mutableListOf<Pair<Long, String>>()
        context.contentResolver.query(
            MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) genres += c.getLong(0) to c.getString(1).orEmpty()
        }
        for ((genreId, name) in genres) {
            if (name.isBlank()) continue
            context.contentResolver.query(
                MediaStore.Audio.Genres.Members.getContentUri("external", genreId),
                arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                null, null, null,
            )?.use { c ->
                while (c.moveToNext()) result.putIfAbsent(c.getLong(0), name)
            }
        }
        return result
    }

    private fun folderName(raw: String?): String {
        if (raw.isNullOrBlank()) return context.getString(R.string.core_unknown_folder)
        val path = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) raw else raw.substringBeforeLast('/')
        return path.trim('/').substringAfter("storage/emulated/0/").ifBlank { context.getString(R.string.core_internal_storage) }
    }

    private fun String?.cleanTag(fallback: String): String =
        if (this.isNullOrBlank() || this == MediaStore.UNKNOWN_STRING) fallback else this
}
