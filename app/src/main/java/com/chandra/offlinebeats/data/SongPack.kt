package com.chandra.offlinebeats.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.annotation.StringRes
import com.chandra.offlinebeats.R
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/*
 * .songpack — OfflineBeats' portable, versioned sharing format.
 *
 * A zip archive:
 *   songs/s0.mp3, songs/s1.flac, …   the audio files, stored as-is
 *   manifest.json                     what the pack contains (written last)
 *
 * manifest.json:
 * {
 *   "format": "offlinebeats.songpack", "version": 1,
 *   "type": "song" | "songs" | "playlist" | "playlists" | "library",
 *   "createdAt": <epoch ms>,
 *   "songs": [ { "key", "file", "title", "artist", "album", "genre", "durationMs", "sizeBytes",
 *                "mimeType", "displayName", "isPodcast", "liked", "fingerprint" } ],
 *   "playlists": [ { "key", "name", "folder", "createdAt", "updatedAt", "songs": [song keys, in order] } ]
 * }
 * One format covers a single song, a selection, playlists (with their songs) and a full backup.
 */
object SongPackFormat {
    const val FORMAT = "offlinebeats.songpack"
    const val VERSION = 1
    const val EXTENSION = "songpack"
    const val MIME = "application/octet-stream"
    const val MANIFEST = "manifest.json"
}

enum class PackType(val id: String, val label: String, @StringRes val labelRes: Int) {
    Song("song", "Song", R.string.core_pack_song),
    Songs("songs", "Songs", R.string.core_pack_songs),
    Playlist("playlist", "Playlist", R.string.core_pack_playlist),
    Playlists("playlists", "Playlists", R.string.core_pack_playlists),
    Library("library", "Complete library", R.string.core_pack_library);

    companion object {
        fun of(id: String?): PackType? = entries.firstOrNull { it.id == id }

        /** Picks the type that describes a selection. */
        fun forSelection(songCount: Int, playlistCount: Int, wholeLibrary: Boolean): PackType = when {
            wholeLibrary -> Library
            playlistCount == 1 -> Playlist
            playlistCount > 1 -> Playlists
            songCount == 1 -> Song
            else -> Songs
        }
    }
}

data class PackSong(
    val key: String,
    /** Zip entry holding the audio; null when the "pack" is a single plain audio file. */
    val entry: String?,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val mimeType: String,
    val displayName: String,
    val isPodcast: Boolean,
    val liked: Boolean,
    val fingerprint: String,
    /** Saved lyrics by language tag ("en", "te", …). */
    val lyrics: Map<String, String> = emptyMap(),
)

data class PackPlaylist(
    val key: String,
    val name: String,
    val folder: String?,
    val createdAt: Long,
    val updatedAt: Long,
    /** Song keys in playlist order. */
    val songKeys: List<String>,
)

/** An opened pack: its contents plus the local copy the audio is read from. */
class SongPack(
    val file: File,
    val type: PackType,
    val createdAt: Long,
    val songs: List<PackSong>,
    val playlists: List<PackPlaylist>,
    /** True when the user opened a plain audio file rather than a .songpack. */
    val isPlainAudio: Boolean = false,
    /** Name of the file as the sending app called it. */
    val sourceName: String? = null,
    val version: Int = SongPackFormat.VERSION,
) {
    val sizeBytes: Long get() = file.length()

    val songsByKey: Map<String, PackSong> = songs.associateBy { it.key }

    /** Streams one song's audio. */
    fun <T> openSong(song: PackSong, block: (InputStream) -> T): T =
        if (song.entry == null) file.inputStream().use(block)
        else ZipFile(file).use { zip ->
            val entry = zip.getEntry(song.entry) ?: throw MissingAudioException(song.title)
            zip.getInputStream(entry).use(block)
        }
}

class SongPackException(message: String) : Exception(message)

/** A pack song whose audio entry is missing from the archive; the importer reports it in the user's language. */
class MissingAudioException(val title: String) : IllegalStateException("Missing audio for “$title”")

/** Content fingerprint: file size + SHA-256 of the first 256 KB. Stable across copies of the same file. */
object Fingerprint {
    private const val HEAD = 256 * 1024

    fun of(size: Long, head: ByteArray, headLength: Int): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(head, 0, headLength)
        val hex = md.digest().take(16).joinToString("") { "%02x".format(it) }
        return "v1:$size:$hex"
    }

    fun of(input: InputStream, size: Long): String {
        val buf = ByteArray(HEAD)
        var n = 0
        while (n < HEAD) {
            val r = input.read(buf, n, HEAD - n)
            if (r < 0) break
            n += r
        }
        return of(size, buf, n)
    }

    fun ofUri(context: Context, uri: Uri, size: Long): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { of(it, size) }
    }.getOrNull()
}

object SongPackWriter {

    /**
     * Writes [songs] (audio + details) and [playlists] (their song order refers to song ids) to [out].
     * Songs referenced by a playlist must be in [songs]. Reports progress per song.
     */
    fun write(
        context: Context,
        out: File,
        type: PackType,
        songs: List<Song>,
        liked: Set<Long>,
        playlists: List<Playlist>,
        folders: List<PlaylistFolder>,
        lyricsOf: (Long) -> Map<AppLanguage, String> = { emptyMap() },
        /** false: details only (matched against the receiver's own songs), no audio inside. */
        includeAudio: Boolean = true,
        onProgress: (done: Int, total: Int) -> Unit,
    ) {
        val keyOf = HashMap<Long, String>()
        val songJson = JSONArray()
        out.parentFile?.mkdirs()
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            // Audio is already compressed: store it without spending time on deflate.
            zip.setLevel(Deflater.NO_COMPRESSION)
            songs.forEachIndexed { i, song ->
                val key = "s$i"
                val displayName = displayName(context, song)
                val ext = displayName.substringAfterLast('.', "").ifBlank { extensionFor(song.mimeType) }
                val entryName = "songs/$key.$ext"
                if (includeAudio) zip.putNextEntry(ZipEntry(entryName))
                val sink = if (includeAudio) zip else DiscardStream
                val (written, fingerprint) = context.contentResolver.openInputStream(song.uri)?.use { input ->
                    copyWithFingerprint(input, sink, song.sizeBytes)
                } ?: throw SongPackException(context.getString(R.string.core_err_cant_read_song, song.title))
                if (includeAudio) zip.closeEntry()
                keyOf[song.id] = key
                songJson.put(JSONObject().apply {
                    put("key", key)
                    if (includeAudio) put("file", entryName)
                    put("title", song.title)
                    put("artist", song.artist)
                    put("album", song.album)
                    put("genre", song.genre)
                    put("durationMs", song.durationMs)
                    put("sizeBytes", written)
                    put("mimeType", song.mimeType)
                    put("displayName", displayName)
                    put("isPodcast", song.isPodcast)
                    put("liked", song.id in liked)
                    put("fingerprint", fingerprint)
                    val lyrics = lyricsOf(song.id)
                    if (lyrics.isNotEmpty()) put("lyrics", JSONObject().apply { lyrics.forEach { (l, t) -> put(l.tag, t) } })
                })
                onProgress(i + 1, songs.size)
            }

            val folderName = folders.associate { it.id to it.name }
            val playlistJson = JSONArray()
            playlists.forEachIndexed { i, p ->
                playlistJson.put(JSONObject().apply {
                    put("key", "p$i")
                    put("name", p.name)
                    put("folder", p.folderId?.let(folderName::get) ?: JSONObject.NULL)
                    put("createdAt", p.createdAt)
                    put("updatedAt", p.updatedAt)
                    put("songs", JSONArray().apply { p.songIds.mapNotNull(keyOf::get).forEach { put(it) } })
                })
            }

            val manifest = JSONObject().apply {
                put("format", SongPackFormat.FORMAT)
                put("version", SongPackFormat.VERSION)
                put("type", type.id)
                put("createdAt", System.currentTimeMillis())
                put("app", "OfflineBeats")
                put("songs", songJson)
                put("playlists", playlistJson)
            }
            zip.setLevel(Deflater.DEFAULT_COMPRESSION)
            zip.putNextEntry(ZipEntry(SongPackFormat.MANIFEST))
            zip.write(manifest.toString(2).toByteArray())
            zip.closeEntry()
        }
    }

    /** Copies everything, fingerprinting the first 256 KB on the way. Returns (bytes, fingerprint). */
    private fun copyWithFingerprint(input: InputStream, out: OutputStream, expectedSize: Long): Pair<Long, String> {
        val head = ByteArray(256 * 1024)
        var headLen = 0
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val r = input.read(buf)
            if (r < 0) break
            if (headLen < head.size) {
                val take = minOf(r, head.size - headLen)
                System.arraycopy(buf, 0, head, headLen, take)
                headLen += take
            }
            out.write(buf, 0, r)
            total += r
        }
        // The fingerprint uses the real byte count so it matches what the importer sees.
        val size = if (total > 0) total else expectedSize
        return total to Fingerprint.of(size, head, headLen)
    }

    private fun displayName(context: Context, song: Song): String = runCatching {
        context.contentResolver.query(song.uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: "${song.title}.${extensionFor(song.mimeType)}"
}

fun extensionFor(mime: String): String = when (mime.lowercase()) {
    "audio/mpeg", "audio/mp3" -> "mp3"
    "audio/flac", "audio/x-flac" -> "flac"
    "audio/mp4", "audio/m4a", "audio/x-m4a", "audio/aac", "audio/mp4a-latm" -> "m4a"
    "audio/ogg", "application/ogg", "audio/vorbis" -> "ogg"
    "audio/opus" -> "opus"
    "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
    "audio/amr" -> "amr"
    "audio/3gpp" -> "3gp"
    else -> "audio"
}

object SongPackReader {

    private const val MAX_MANIFEST_BYTES = 8L * 1024 * 1024
    private const val MAX_ITEMS = 50_000

    /**
     * Copies [uri] (from WhatsApp, Telegram, Bluetooth, a file manager, …) into app storage and reads it.
     * Recognises .songpack files and, as a convenience, single plain audio files.
     */
    fun open(context: Context, uri: Uri): SongPack {
        val dir = File(context.cacheDir, "imports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val name = queryName(context, uri)
        val local = File(dir, "incoming-${System.currentTimeMillis()}")
        val copied = context.contentResolver.openInputStream(uri)?.use { input ->
            local.outputStream().use { input.copyTo(it) }
        } ?: throw SongPackException(context.getString(R.string.core_err_open_file))
        if (copied <= 0) throw SongPackException(context.getString(R.string.core_err_file_empty))

        return if (isZip(local)) readPack(context, local, name) else readPlainAudio(context, local, name, uri)
    }

    private fun isZip(file: File): Boolean = file.inputStream().use { s ->
        val sig = ByteArray(4)
        s.read(sig) == 4 && sig[0] == 'P'.code.toByte() && sig[1] == 'K'.code.toByte()
    }

    private fun readPack(context: Context, file: File, sourceName: String?): SongPack {
        val manifest = try {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry(SongPackFormat.MANIFEST)
                    ?: throw SongPackException(context.getString(R.string.core_err_zip_not_pack))
                if (entry.size > MAX_MANIFEST_BYTES) throw SongPackException(context.getString(R.string.core_err_manifest_large))
                val entryNames = zip.entries().asSequence().map { it.name }.toSet()
                val json = JSONObject(zip.getInputStream(entry).use { it.readBytes().decodeToString() })
                json to entryNames
            }
        } catch (e: SongPackException) {
            throw e
        } catch (e: Exception) {
            throw SongPackException(context.getString(R.string.core_err_damaged))
        }
        val (root, entryNames) = manifest

        if (root.optString("format") != SongPackFormat.FORMAT) throw SongPackException(context.getString(R.string.core_err_not_pack))
        val version = root.optInt("version", 0)
        if (version < 1) throw SongPackException(context.getString(R.string.core_err_no_version))
        if (version > SongPackFormat.VERSION) throw SongPackException(context.getString(R.string.core_err_newer_version))

        val songsArr = root.optJSONArray("songs") ?: JSONArray()
        val listsArr = root.optJSONArray("playlists") ?: JSONArray()
        if (songsArr.length() > MAX_ITEMS || listsArr.length() > MAX_ITEMS) throw SongPackException(context.getString(R.string.core_err_pack_too_large))

        val songs = (0 until songsArr.length()).mapNotNull { i ->
            val o = songsArr.optJSONObject(i) ?: return@mapNotNull null
            val entry = o.optString("file")
            // Only accept audio that is really inside the archive; no "file" means details only.
            if (entry.isNotBlank() && entry !in entryNames) return@mapNotNull null
            PackSong(
                key = o.optString("key").ifBlank { "s$i" },
                entry = entry.ifBlank { null },
                title = o.optString("title").ifBlank { context.getString(R.string.core_unknown_title) },
                artist = o.optString("artist").ifBlank { context.getString(R.string.core_unknown_artist) },
                album = o.optString("album"),
                genre = o.optString("genre"),
                durationMs = o.optLong("durationMs"),
                sizeBytes = o.optLong("sizeBytes"),
                mimeType = o.optString("mimeType").ifBlank { "audio/*" },
                displayName = o.optString("displayName").ifBlank { entry.substringAfterLast('/') },
                isPodcast = o.optBoolean("isPodcast"),
                liked = o.optBoolean("liked"),
                fingerprint = o.optString("fingerprint"),
                lyrics = o.optJSONObject("lyrics")?.let { l ->
                    l.keys().asSequence().filter { AppLanguage.of(it) != null }.associateWith { l.optString(it) }
                        .filterValues { it.isNotBlank() }
                }.orEmpty(),
            )
        }.distinctBy { it.key }
        val keys = songs.map { it.key }.toSet()

        val playlists = (0 until listsArr.length()).mapNotNull { i ->
            val o = listsArr.optJSONObject(i) ?: return@mapNotNull null
            val refs = o.optJSONArray("songs") ?: JSONArray()
            PackPlaylist(
                key = o.optString("key").ifBlank { "p$i" },
                name = o.optString("name").ifBlank { context.getString(R.string.core_imported_playlist) },
                folder = if (o.isNull("folder")) null else o.optString("folder").ifBlank { null },
                createdAt = o.optLong("createdAt"),
                updatedAt = o.optLong("updatedAt"),
                songKeys = (0 until refs.length()).map { refs.optString(it) }.filter { it in keys },
            )
        }.distinctBy { it.key }

        if (songs.isEmpty() && playlists.isEmpty()) throw SongPackException(context.getString(R.string.core_err_pack_empty))
        val type = PackType.of(root.optString("type"))
            ?: PackType.forSelection(songs.size, playlists.size, wholeLibrary = false)
        return SongPack(file, type, root.optLong("createdAt"), songs, playlists, sourceName = sourceName, version = version)
    }

    private fun readPlainAudio(context: Context, file: File, name: String?, source: Uri): SongPack {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(file.absolutePath)
            val mime = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                ?: context.contentResolver.getType(source)
            val duration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (duration <= 0 && mime?.startsWith("audio") != true) {
                throw SongPackException(context.getString(R.string.core_err_not_audio))
            }
            val displayName = name ?: "${context.getString(R.string.core_shared_song)}.${extensionFor(mime.orEmpty())}"
            val song = PackSong(
                key = "s0",
                entry = null,
                title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
                    ?: displayName.substringBeforeLast('.'),
                artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() } ?: context.getString(R.string.core_unknown_artist),
                album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty(),
                genre = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE).orEmpty(),
                durationMs = duration,
                sizeBytes = file.length(),
                mimeType = mime ?: "audio/*",
                displayName = displayName,
                isPodcast = false,
                liked = false,
                fingerprint = file.inputStream().use { Fingerprint.of(it, file.length()) },
            )
            return SongPack(file, PackType.Song, System.currentTimeMillis(), listOf(song), emptyList(), isPlainAudio = true, sourceName = name)
        } catch (e: SongPackException) {
            throw e
        } catch (e: Exception) {
            throw SongPackException(context.getString(R.string.core_err_not_audio))
        } finally {
            runCatching { r.release() }
        }
    }

    private fun queryName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
}

/** Swallows bytes (OutputStream.nullOutputStream needs Android 13). */
private object DiscardStream : OutputStream() {
    override fun write(b: Int) {}
    override fun write(b: ByteArray, off: Int, len: Int) {}
}
