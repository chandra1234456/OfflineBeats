package com.chandra.offlinebeats.enhancer

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.chandra.offlinebeats.data.LyricsReader
import com.chandra.offlinebeats.data.Song
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

data class EnhanceSettings(
    val noiseReduction: Boolean = true,
    /** 0.1 (gentle) … 1 (strong). */
    val strength: Float = 0.5f,
    /** Leave MP3s that are already 320 kbps alone. */
    val skip320: Boolean = true,
)

/** Why a song failed; the screens turn these into messages in the app language. */
enum class EnhanceError { Unsupported, Corrupted, NoSpace, EncoderMissing, SaveFailed, CheckFailed, Unknown }

class EnhanceException(val kind: EnhanceError, message: String, cause: Throwable? = null) : Exception(message, cause)

data class EnhanceResult(val mediaId: Long, val fileName: String, val outRate: Int, val sizeBytes: Long)

/**
 * The whole pipeline for one song: decode (MediaCodec) → optional noise reduction → LAME MP3 320 kbps
 * CBR → ID3 tags and cover → checks → saved as a new file in Music/Processed. The original is never
 * modified. Audio streams through in small blocks, so memory use stays flat.
 */
object EnhanceEngine {

    const val OUTPUT_KBPS = 320
    const val FOLDER = "Processed"
    const val PREVIEW_MS = 15_000L

    /** Full song → new library entry. */
    suspend fun enhance(
        context: Context,
        song: Song,
        settings: EnhanceSettings,
        onProgress: (Float) -> Unit,
        cancelled: () -> Boolean,
    ): EnhanceResult {
        if (!Mp3Encoder.available) throw EnhanceException(EnhanceError.EncoderMissing, "MP3 encoder not available")
        checkSpace(context, song)
        val work = File(context.cacheDir, "enhancer").apply { mkdirs() }
        val temp = File(work, "s${song.id}.mp3.part")
        try {
            val rate = encodeTo(context, song, settings, temp, startMs = 0, lengthMs = null, withTags = true, onProgress, cancelled)
            verify(temp, song.durationMs)
            val name = fileName(song)
            val id = save(context, temp, name)
            return EnhanceResult(id, name, Mp3Encoder.outputRateFor(rate), temp.length())
        } finally {
            temp.delete()
        }
    }

    /** A short enhanced clip from the middle of the song, for listening before committing. */
    fun preview(context: Context, song: Song, settings: EnhanceSettings, startMs: Long, cancelled: () -> Boolean): File {
        if (!Mp3Encoder.available) throw EnhanceException(EnhanceError.EncoderMissing, "MP3 encoder not available")
        val dir = File(context.cacheDir, "enhancer").apply { mkdirs() }
        dir.listFiles { f -> f.name.startsWith("preview_") }?.forEach { it.delete() }
        val file = File(dir, "preview_${song.id}_${System.nanoTime()}.mp3")
        encodeTo(context, song, settings, file, startMs, PREVIEW_MS, withTags = false, onProgress = {}, cancelled = cancelled)
        return file
    }

    fun previewStartMs(song: Song): Long =
        if (song.durationMs <= PREVIEW_MS) 0 else (song.durationMs / 3).coerceAtMost(60_000).coerceAtMost(song.durationMs - PREVIEW_MS)

    private fun encodeTo(
        context: Context,
        song: Song,
        settings: EnhanceSettings,
        target: File,
        startMs: Long,
        lengthMs: Long?,
        withTags: Boolean,
        onProgress: (Float) -> Unit,
        cancelled: () -> Boolean,
    ): Int {
        var sampleRate = 0
        try {
            BufferedOutputStream(target.outputStream(), 256 * 1024).use { out ->
                if (withTags) Id3Writer.write(readTags(context, song), out)
                var encoder: Mp3Encoder? = null
                var reducer: NoiseReducer? = null
                var pcm = ShortArray(8192)
                try {
                    val write: (FloatArray, FloatArray, Int) -> Unit = { l, r, n ->
                        if (pcm.size < n * 2) pcm = ShortArray(n * 2)
                        for (k in 0 until n) {
                            pcm[2 * k] = toShort(l[k])
                            pcm[2 * k + 1] = toShort(r[k])
                        }
                        encoder!!.encode(pcm, n)
                    }
                    val decoder = PcmDecoder(context, song.uri)
                    decoder.onFormat = { rate ->
                        sampleRate = rate
                        encoder = Mp3Encoder(rate, 2, Mp3Encoder.outputRateFor(rate), OUTPUT_KBPS, quality = 2, out = out)
                        if (settings.noiseReduction) reducer = NoiseReducer(rate, settings.strength)
                    }
                    val total = (lengthMs ?: song.durationMs).coerceAtLeast(1) * 1000
                    var lastReport = -1
                    decoder.decode(startMs, lengthMs, cancelled) { l, r, n, timeUs ->
                        val nr = reducer
                        if (nr != null) nr.process(l, r, n, write) else write(l, r, n)
                        val pct = (((timeUs - startMs * 1000).toFloat() / total) * 1000).toInt().coerceIn(0, 1000)
                        if (pct != lastReport) { lastReport = pct; onProgress(pct / 1000f) }
                    }
                    reducer?.flush(write)
                    encoder?.finish()
                } finally {
                    encoder?.close()
                }
            }
        } catch (e: Exception) {
            target.delete()
            throw when (e) {
                is kotlin.coroutines.cancellation.CancellationException -> e
                is EnhanceException -> e
                is UnsupportedAudioException -> EnhanceException(EnhanceError.Unsupported, e.message ?: "", e)
                is CorruptAudioException -> EnhanceException(EnhanceError.Corrupted, e.message ?: "", e)
                is java.io.IOException -> if (lowOnSpace(context)) EnhanceException(EnhanceError.NoSpace, "Storage full", e)
                    else EnhanceException(EnhanceError.SaveFailed, e.message ?: "", e)
                else -> EnhanceException(EnhanceError.Unknown, e.message ?: e.javaClass.simpleName, e)
            }
        }
        onProgress(1f)
        return sampleRate
    }

    private fun toShort(v: Float): Short {
        val s = (v * 32767f).roundToInt()
        return s.coerceIn(-32768, 32767).toShort()
    }

    private fun readTags(context: Context, song: Song): TagInfo {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, song.uri)
            fun meta(key: Int) = r.extractMetadata(key)?.takeIf { it.isNotBlank() }
            TagInfo(
                title = meta(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: song.title,
                artist = meta(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: song.artist,
                album = meta(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: song.album,
                albumArtist = meta(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
                genre = meta(MediaMetadataRetriever.METADATA_KEY_GENRE) ?: song.genre.ifBlank { null },
                year = meta(MediaMetadataRetriever.METADATA_KEY_YEAR),
                track = meta(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER),
                lyrics = LyricsReader.read(context, song),
                picture = r.embeddedPicture,
                encoderNote = "OfflineBeats Enhancer · LAME ${Mp3Encoder.version} · $OUTPUT_KBPS kbps CBR",
            )
        } catch (e: Exception) {
            TagInfo(song.title, song.artist, song.album, genre = song.genre.ifBlank { null })
        } finally {
            runCatching { r.release() }
        }
    }

    /** The new file must be a real MP3 that plays for about as long as the original. */
    private fun verify(file: File, expectedMs: Long) {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(file.absolutePath)
            val f = (0 until ex.trackCount).map(ex::getTrackFormat).firstOrNull {
                it.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
            } ?: throw EnhanceException(EnhanceError.CheckFailed, "No audio in output")
            val mime = f.getString(MediaFormat.KEY_MIME)
            if (mime != MediaFormat.MIMETYPE_AUDIO_MPEG) throw EnhanceException(EnhanceError.CheckFailed, "Output is $mime")
            val ms = if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) / 1000 else 0
            val minBytes = expectedMs / 1000 * OUTPUT_KBPS * 1000 / 8 * 9 / 10
            if (file.length() < minBytes) throw EnhanceException(EnhanceError.CheckFailed, "Output too small")
            if (expectedMs > 0 && ms > 0 && abs(ms - expectedMs) > maxOf(2_000, expectedMs / 50)) {
                throw EnhanceException(EnhanceError.CheckFailed, "Length $ms ms, expected $expectedMs ms")
            }
        } catch (e: EnhanceException) {
            throw e
        } catch (e: Exception) {
            throw EnhanceException(EnhanceError.CheckFailed, e.message ?: "Cannot read output", e)
        } finally {
            ex.release()
        }
    }

    /** "Title - Artist.mp3", safe for every file system. */
    fun fileName(song: Song): String {
        val base = listOf(song.title, song.artist).filter { it.isNotBlank() && it != "<unknown>" }.joinToString(" - ")
            .ifBlank { "Song ${song.id}" }
        return base.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().take(120) + ".mp3"
    }

    /** Music/Processed: through MediaStore on Android 10+, app music folder + media scanner before. */
    private suspend fun save(context: Context, temp: File, name: String): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, name) // MediaStore adds " (1)" if the name is taken
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/$FOLDER")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
                ?: throw EnhanceException(EnhanceError.SaveFailed, "MediaStore refused the file")
            try {
                resolver.openOutputStream(uri)?.use { out -> temp.inputStream().use { it.copyTo(out) } }
                    ?: throw EnhanceException(EnhanceError.SaveFailed, "Cannot write to Music/$FOLDER")
                resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
                ContentUris.parseId(uri)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw if (e is EnhanceException) e else EnhanceException(
                    if (lowOnSpace(context)) EnhanceError.NoSpace else EnhanceError.SaveFailed, e.message ?: "", e,
                )
            }
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), FOLDER).apply { mkdirs() }
            var target = File(dir, name)
            var n = 1
            while (target.exists()) target = File(dir, "${name.removeSuffix(".mp3")} ($n).mp3").also { n++ }
            try {
                temp.copyTo(target)
            } catch (e: Exception) {
                target.delete()
                throw EnhanceException(if (lowOnSpace(context)) EnhanceError.NoSpace else EnhanceError.SaveFailed, e.message ?: "", e)
            }
            val uri = suspendCancellableCoroutine { cont ->
                MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf("audio/mpeg")) { _, u ->
                    if (cont.isActive) cont.resume(u)
                }
            }
            uri?.let(ContentUris::parseId)?.takeIf { it > 0 } ?: run {
                target.delete()
                throw EnhanceException(EnhanceError.SaveFailed, "Media scanner did not index the file")
            }
        }
    }

    /** 320 kbps ≈ 2.4 MB a minute; the temporary copy and the saved copy both need room. */
    fun bytesNeeded(song: Song): Long = song.durationMs / 1000 * OUTPUT_KBPS * 1000 / 8 * 2 + 20L * 1024 * 1024

    private fun checkSpace(context: Context, song: Song) {
        if (freeBytes(context) < bytesNeeded(song)) throw EnhanceException(EnhanceError.NoSpace, "Not enough free space")
    }

    fun freeBytes(context: Context): Long = runCatching { StatFs(context.cacheDir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)

    private fun lowOnSpace(context: Context) = freeBytes(context) < 30L * 1024 * 1024
}
