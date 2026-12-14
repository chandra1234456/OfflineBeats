package com.chandra.offlinebeats.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** A .songpack received from another phone and not yet imported (or kept after a partial import). */
data class ReceivedPack(
    val file: File,
    val from: String,
    val receivedAt: Long,
    val songs: Int,
    val playlists: Int,
    val withAudio: Boolean,
) {
    val sizeBytes: Long get() = file.length()
}

/**
 * The app's own transfer folder (files/transfers). Only packs that arrived through the phone-to-phone
 * transfer live here, so cleaning it up can never touch the user's backups or other files.
 */
class TransferInbox(context: Context) {
    private val dir = File(context.filesDir, "transfers")

    /** Packs waiting to be reviewed, newest first. Half-written or orphaned files are removed. */
    fun list(): List<ReceivedPack> {
        val files = dir.listFiles().orEmpty()
        files.filter { it.name.endsWith(".part") }.forEach { it.delete() }
        return files.filter { it.name.endsWith(".${SongPackFormat.EXTENSION}") }.mapNotNull { f ->
            val meta = metaOf(f)
            runCatching {
                val o = JSONObject(meta.readText())
                ReceivedPack(f, o.optString("from"), o.optLong("time"), o.optInt("songs"), o.optInt("playlists"), o.optBoolean("audio", true))
            }.getOrElse {
                ReceivedPack(f, "", f.lastModified(), 0, 0, true)
            }
        }.sortedByDescending { it.receivedAt }
    }

    fun isManaged(file: File): Boolean =
        runCatching { file.canonicalFile.parentFile == dir.canonicalFile }.getOrDefault(false)

    /**
     * Writes an incoming pack, then checks its size and SHA-256 before it becomes visible.
     * Returns null (and keeps nothing) when the bytes don't match what the sender announced.
     */
    fun store(
        input: InputStream,
        fileName: String,
        expectedSize: Long,
        expectedSha256: String,
        from: String,
        songs: Int,
        playlists: Int,
        withAudio: Boolean,
    ): ReceivedPack? {
        dir.mkdirs()
        val base = fileName.substringBeforeLast('.').replace(Regex("[^\\p{L}\\p{N} ._-]"), "_").take(60).ifBlank { "songpack" }
        var target = File(dir, "$base.${SongPackFormat.EXTENSION}")
        var n = 2
        while (target.exists()) target = File(dir, "$base ($n).${SongPackFormat.EXTENSION}").also { n++ }
        val part = File(dir, target.name + ".part")
        try {
            val md = MessageDigest.getInstance("SHA-256")
            var size = 0L
            part.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val r = input.read(buf)
                    if (r < 0) break
                    md.update(buf, 0, r)
                    out.write(buf, 0, r)
                    size += r
                }
            }
            val sha = md.digest().joinToString("") { "%02x".format(it) }
            if (size != expectedSize || !sha.equals(expectedSha256, ignoreCase = true)) {
                part.delete()
                return null
            }
            if (!part.renameTo(target)) {
                part.delete()
                throw java.io.IOException("rename failed")
            }
            val time = System.currentTimeMillis()
            metaOf(target).writeText(
                JSONObject().put("from", from).put("time", time).put("songs", songs).put("playlists", playlists).put("audio", withAudio).toString()
            )
            return ReceivedPack(target, from, time, songs, playlists, withAudio)
        } catch (e: Exception) {
            part.delete()
            throw e
        }
    }

    /** Deletes one received pack. Refuses anything outside the transfer folder. */
    fun delete(file: File): Boolean {
        if (!isManaged(file)) return false
        metaOf(file).delete()
        return file.delete() || !file.exists()
    }

    private fun metaOf(f: File) = File(dir, f.name + ".json")
}
