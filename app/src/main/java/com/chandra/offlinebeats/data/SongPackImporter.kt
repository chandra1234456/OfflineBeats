package com.chandra.offlinebeats.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.StringRes
import com.chandra.offlinebeats.R
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

/** How a pack song relates to the device library. */
sealed interface SongMatch {
    /** Not on this device. */
    data object New : SongMatch

    /** Already exists: same audio file (size and content fingerprint match). */
    data class Exact(val existing: Song) : SongMatch

    /** Different version: same title, artist and length, but the file differs (e.g. another bitrate). */
    data class Similar(val existing: Song) : SongMatch
}

val SongMatch?.existing: Song?
    get() = when (this) {
        is SongMatch.Exact -> existing
        is SongMatch.Similar -> existing
        else -> null
    }

/** What to do with a song that is already on the device. */
enum class DuplicateChoice(val label: String, @StringRes val labelRes: Int) {
    /** Use the copy on this phone; playlists link to it. */
    Skip("Skip", R.string.core_choice_skip),

    /** Import the new file and use it everywhere in OfflineBeats; the old file is hidden, not deleted. */
    Replace("Replace", R.string.core_choice_replace),

    /** Import the file as an extra, separate song. */
    ImportAsNew("Import as new", R.string.core_choice_import_new),
}

/** What to do with a playlist whose name already exists. */
enum class PlaylistChoice(val label: String, @StringRes val labelRes: Int) {
    Skip("Skip", R.string.core_choice_skip),
    Replace("Replace", R.string.core_choice_replace),
    ImportAsNew("Import as new", R.string.core_choice_import_new),
}

data class PackAnalysis(
    val songMatches: Map<String, SongMatch>,
    /** Pack playlist key → existing playlist with the same name. */
    val playlistConflicts: Map<String, Playlist>,
    /** Conflicting playlists whose songs are the same as the existing one. */
    val identicalPlaylists: Set<String>,
)

data class ImportRequest(
    val songKeys: Set<String>,
    val playlistKeys: Set<String>,
    /** For songs that already exist (same file). */
    val existsChoice: DuplicateChoice,
    /** For songs with a different version on the device. */
    val differentChoice: DuplicateChoice,
    val playlistChoices: Map<String, PlaylistChoice>,
)

/** A playlist to write once all songs are in place, applied in a single save. */
data class PlaylistPlan(
    val name: String,
    val folder: String?,
    val songIds: List<Long>,
    val choice: PlaylistChoice,
    val replaceId: Long?,
    val createdAt: Long,
)

data class ImportOutcome(
    val importedSongs: Int,
    val reusedSongs: Int,
    /** Old device song id → newly imported id, for "Replace". */
    val replacements: Map<Long, Long>,
    /** Every song file this import created (for undo). */
    val insertedIds: List<Long>,
    val failed: List<Pair<String, String>>,
    val likedIds: Set<Long>,
    /** Lyrics that came in the pack, by the song id they now belong to. */
    val lyricsBySongId: Map<Long, Map<String, String>>,
    val playlistPlans: List<PlaylistPlan>,
    val skippedPlaylists: Int,
)

class SongPackImporter(private val context: Context) {

    /** Matches pack songs to device songs (fingerprint first, then title/artist/length) and finds playlist name clashes. */
    fun analyze(pack: SongPack, device: List<Song>, data: PlaylistData): PackAnalysis {
        val bySize = device.groupBy { it.sizeBytes }
        val byMeta = device.groupBy { metaKey(it.title, it.artist) }
        val fingerprints = HashMap<Long, String?>()

        val matches = pack.songs.associate { s ->
            val exact = bySize[s.sizeBytes].orEmpty().firstOrNull { d ->
                s.fingerprint.isNotBlank() &&
                    fingerprints.getOrPut(d.id) { Fingerprint.ofUri(context, d.uri, d.sizeBytes) } == s.fingerprint
            }
            val match = when {
                exact != null -> SongMatch.Exact(exact)
                else -> byMeta[metaKey(s.title, s.artist)].orEmpty()
                    .firstOrNull { kotlin.math.abs(it.durationMs - s.durationMs) <= 2_000 }
                    ?.let { SongMatch.Similar(it) }
                    ?: SongMatch.New
            }
            s.key to match
        }

        val existingByName = data.playlists.associateBy { it.name.trim().lowercase() }
        val conflicts = pack.playlists.mapNotNull { p ->
            existingByName[p.name.trim().lowercase()]?.let { p.key to it }
        }.toMap()
        val identical = conflicts.filter { (key, existing) ->
            val p = pack.playlists.first { it.key == key }
            val mapped = p.songKeys.map { k -> (matches[k] as? SongMatch.Exact)?.existing?.id }
            mapped.none { it == null } && mapped == existing.songIds
        }.keys
        return PackAnalysis(matches, conflicts, identical)
    }

    /**
     * Copies the chosen songs into the phone's music library and returns the playlist plan.
     * Nothing on the device is deleted or overwritten: duplicates are either reused or copied as new files,
     * and a song that fails to copy is cleaned up and reported.
     */
    suspend fun import(
        pack: SongPack,
        analysis: PackAnalysis,
        request: ImportRequest,
        onProgress: (done: Int, total: Int, title: String) -> Unit,
    ): ImportOutcome {
        val playlists = pack.playlists.filter { it.key in request.playlistKeys }
        // A selected playlist always brings its songs along.
        val neededKeys = request.songKeys + playlists.flatMap { it.songKeys }
        val songs = pack.songs.filter { it.key in neededKeys }

        val idOf = HashMap<String, Long>()
        val failed = mutableListOf<Pair<String, String>>()
        val liked = mutableSetOf<Long>()
        val replacements = HashMap<Long, Long>()
        val inserted = mutableListOf<Long>()
        var imported = 0
        var reused = 0

        songs.forEachIndexed { i, s ->
            onProgress(i, songs.size, s.title)
            val match = analysis.songMatches[s.key]
            val existing = match.existing
            val choice = when (match) {
                is SongMatch.Exact -> request.existsChoice
                is SongMatch.Similar -> request.differentChoice
                else -> DuplicateChoice.ImportAsNew
            }
            if (existing != null && (choice == DuplicateChoice.Skip || s.entry == null)) {
                // Also when the pack has no audio for it: the phone's own copy is used.
                idOf[s.key] = existing.id
                reused++
            } else if (s.entry == null) {
                failed += s.title to context.getString(R.string.core_err_audio_not_included)
            } else {
                runCatching { writeSong(pack, s) }
                    .onSuccess { id ->
                        idOf[s.key] = id
                        inserted += id
                        if (existing != null && choice == DuplicateChoice.Replace) replacements[existing.id] = id else imported++
                    }
                    .onFailure {
                        val reason = if (it is MissingAudioException) context.getString(R.string.core_err_missing_audio, it.title)
                        else it.message ?: context.getString(R.string.core_err_copy_failed)
                        failed += s.title to reason
                    }
            }
            idOf[s.key]?.let { if (s.liked) liked += it }
        }
        onProgress(songs.size, songs.size, "")

        var skipped = 0
        val plans = playlists.mapNotNull { p ->
            val conflict = analysis.playlistConflicts[p.key]
            val choice = if (conflict == null) PlaylistChoice.ImportAsNew
            else request.playlistChoices[p.key] ?: PlaylistChoice.ImportAsNew
            if (choice == PlaylistChoice.Skip) {
                skipped++
                return@mapNotNull null
            }
            PlaylistPlan(
                name = p.name,
                folder = p.folder,
                songIds = p.songKeys.mapNotNull(idOf::get).distinct(),
                choice = choice,
                replaceId = if (choice == PlaylistChoice.Replace) conflict?.id else null,
                createdAt = p.createdAt,
            )
        }
        val lyrics = songs.mapNotNull { s -> idOf[s.key]?.takeIf { s.lyrics.isNotEmpty() }?.let { it to s.lyrics } }.toMap()
        return ImportOutcome(imported, reused, replacements, inserted, failed, liked, lyrics, plans, skipped)
    }

    /** Inserts one song into MediaStore (Music/OfflineBeats) and returns its new id. */
    private suspend fun writeSong(pack: SongPack, s: PackSong): Long {
        val name = safeFileName(s)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) writeScoped(pack, s, name) else writeLegacy(pack, s, name)
    }

    private fun writeScoped(pack: SongPack, s: PackSong, name: String): Long {
        val resolver = context.contentResolver
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, s.mimeType.takeIf { it.startsWith("audio/") && it != "audio/*" } ?: "audio/mpeg")
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                if (s.isPodcast) "${Environment.DIRECTORY_PODCASTS}/OfflineBeats" else "${Environment.DIRECTORY_MUSIC}/OfflineBeats",
            )
            put(MediaStore.Audio.Media.TITLE, s.title)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri: Uri = resolver.insert(collection, values) ?: error(context.getString(R.string.core_err_library_refused))
        try {
            resolver.openOutputStream(uri, "w")?.use { out -> pack.openSong(s) { it.copyTo(out) } }
                ?: error(context.getString(R.string.core_err_write_failed))
            resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            return ContentUris.parseId(uri)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    /** Android 9 and older: app music folder, then ask the media scanner to index it. */
    private suspend fun writeLegacy(pack: SongPack, s: PackSong, name: String): Long {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "OfflineBeats").apply { mkdirs() }
        var target = File(dir, name)
        var n = 1
        while (target.exists()) target = File(dir, "${name.substringBeforeLast('.')} ($n).${name.substringAfterLast('.')}").also { n++ }
        try {
            target.outputStream().use { out -> pack.openSong(s) { it.copyTo(out) } }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        val uri = suspendCancellableCoroutine<Uri?> { cont ->
            MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), null) { _, u -> if (cont.isActive) cont.resume(u) }
        }
        return uri?.let(ContentUris::parseId)?.takeIf { it > 0 } ?: run {
            target.delete()
            error(context.getString(R.string.core_err_index_failed))
        }
    }

    private fun safeFileName(s: PackSong): String {
        val ext = s.displayName.substringAfterLast('.', "").takeIf { it.length in 2..5 } ?: extensionFor(s.mimeType)
        val base = s.displayName.substringBeforeLast('.').ifBlank { "${s.artist} - ${s.title}" }
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim().trimStart('.').take(120).ifBlank { "song" }
        return "$base.$ext"
    }

    private fun metaKey(title: String, artist: String) = "${title.trim().lowercase()}\u0000${artist.trim().lowercase()}"
}
