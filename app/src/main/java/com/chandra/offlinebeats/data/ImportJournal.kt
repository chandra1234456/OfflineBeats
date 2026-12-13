package com.chandra.offlinebeats.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Everything the last import changed, so it can be undone exactly — and nothing else.
 * Stored in app-private storage; only the most recent import is kept.
 */
data class ImportJournal(
    val time: Long,
    val label: String,
    /** Song files the import created (they belong to OfflineBeats). */
    val insertedSongIds: List<Long>,
    val createdPlaylistIds: List<Long>,
    val createdFolderIds: List<Long>,
    /** Playlists the import changed (replaced, or re-pointed to a replacement song): their songs before. */
    val previousPlaylistSongs: Map<Long, List<Long>>,
    val likedAdded: Set<Long>,
    /** Old versions hidden because a new version replaced them. */
    val hiddenAdded: Set<Long>,
    /** Lyrics the import added, as song id → language tags. */
    val lyricsAdded: Map<Long, List<String>> = emptyMap(),
)

class ImportJournalStore(private val context: Context) {
    private val file = File(context.filesDir, "last_import.json")

    fun load(): ImportJournal? = runCatching {
        if (!file.exists()) return null
        val o = JSONObject(file.readText())
        val prev = o.getJSONObject("previousPlaylistSongs")
        ImportJournal(
            time = o.getLong("time"),
            label = o.optString("label"),
            insertedSongIds = o.getJSONArray("inserted").longs(),
            createdPlaylistIds = o.getJSONArray("createdPlaylists").longs(),
            createdFolderIds = o.getJSONArray("createdFolders").longs(),
            previousPlaylistSongs = prev.keys().asSequence().associate { it.toLong() to prev.getJSONArray(it).longs() },
            likedAdded = o.getJSONArray("likedAdded").longs().toSet(),
            hiddenAdded = o.getJSONArray("hiddenAdded").longs().toSet(),
            lyricsAdded = o.optJSONObject("lyricsAdded")?.let { l ->
                l.keys().asSequence().associate { k -> k.toLong() to l.getJSONArray(k).let { a -> (0 until a.length()).map(a::getString) } }
            }.orEmpty(),
        )
    }.getOrNull()

    fun save(j: ImportJournal) {
        val o = JSONObject().apply {
            put("time", j.time)
            put("label", j.label)
            put("inserted", JSONArray(j.insertedSongIds))
            put("createdPlaylists", JSONArray(j.createdPlaylistIds))
            put("createdFolders", JSONArray(j.createdFolderIds))
            put("previousPlaylistSongs", JSONObject().apply {
                j.previousPlaylistSongs.forEach { (id, songs) -> put(id.toString(), JSONArray(songs)) }
            })
            put("likedAdded", JSONArray(j.likedAdded.toList()))
            put("hiddenAdded", JSONArray(j.hiddenAdded.toList()))
            put("lyricsAdded", JSONObject().apply { j.lyricsAdded.forEach { (id, tags) -> put(id.toString(), JSONArray(tags)) } })
        }
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(file)
    }

    fun clear() {
        file.delete()
    }

    /** Removes the audio files an import added. Returns how many could not be removed. */
    fun deleteImportedSongs(ids: List<Long>): Int = ids.count { id ->
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
        // Android 9 and older: the file sits in the app's own music folder; delete it directly too.
        @Suppress("DEPRECATION")
        val path = runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        val removedRow = runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
        val removedFile = path?.let { p ->
            val f = File(p)
            val own = context.getExternalFilesDir(null)?.absolutePath
            own != null && f.absolutePath.startsWith(own) && (!f.exists() || f.delete())
        } ?: false
        !(removedRow || removedFile)
    }

    private fun JSONArray.longs(): List<Long> = (0 until length()).map { getLong(it) }
}
