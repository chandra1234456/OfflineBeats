package com.chandra.offlinebeats.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Playlist(
    val id: Long,
    val name: String,
    val songIds: List<Long>,
    val folderId: Long?,
    val createdAt: Long,
    val updatedAt: Long,
)

/** A folder that groups playlists ("moods", "blends", …). */
data class PlaylistFolder(
    val id: Long,
    val name: String,
    val createdAt: Long,
)

data class PlaylistData(
    val playlists: List<Playlist> = emptyList(),
    val folders: List<PlaylistFolder> = emptyList(),
)

/** Saves playlists and playlist folders as JSON in app-private storage. */
class PlaylistStore(context: Context) {

    private val file = File(context.filesDir, "playlists.json")

    fun load(): PlaylistData = runCatching {
        if (!file.exists()) return PlaylistData()
        val root = JSONObject(file.readText())
        val playlists = root.optJSONArray("playlists").objects().map { o ->
            Playlist(
                id = o.getLong("id"),
                name = o.getString("name"),
                songIds = o.optJSONArray("songs").longs(),
                folderId = if (o.isNull("folder")) null else o.optLong("folder"),
                createdAt = o.optLong("created"),
                updatedAt = o.optLong("updated"),
            )
        }
        val folders = root.optJSONArray("folders").objects().map { o ->
            PlaylistFolder(o.getLong("id"), o.getString("name"), o.optLong("created"))
        }
        PlaylistData(playlists, folders)
    }.getOrDefault(PlaylistData())

    fun save(data: PlaylistData) {
        val root = JSONObject()
        root.put("playlists", JSONArray().apply {
            data.playlists.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("songs", JSONArray().apply { p.songIds.forEach { put(it) } })
                    put("folder", p.folderId ?: JSONObject.NULL)
                    put("created", p.createdAt)
                    put("updated", p.updatedAt)
                })
            }
        })
        root.put("folders", JSONArray().apply {
            data.folders.forEach { f ->
                put(JSONObject().apply {
                    put("id", f.id)
                    put("name", f.name)
                    put("created", f.createdAt)
                })
            }
        })
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(root.toString())
        tmp.renameTo(file)
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONArray?.longs(): List<Long> =
        if (this == null) emptyList() else (0 until length()).map { optLong(it) }
}
