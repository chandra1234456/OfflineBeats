package com.chandra.offlinebeats.enhancer

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.chandra.offlinebeats.data.Song

/** What a song file really contains, read from its container (MediaExtractor). */
data class AudioQuality(
    /** e.g. "MP3", "AAC", "FLAC". */
    val codec: String,
    val mime: String,
    /** Average bitrate in kbps (from the container, else size ÷ duration). */
    val kbps: Int,
    val sampleRate: Int,
    val channels: Int,
    val durationMs: Long,
    val sizeBytes: Long,
    val lossless: Boolean,
) {
    /** Already MP3 at (about) 320 kbps: converting again would only lose quality. */
    val isMp3At320: Boolean get() = mime == MediaFormat.MIMETYPE_AUDIO_MPEG && kbps >= 310
}

object AudioProbe {

    fun probe(context: Context, uri: Uri, sizeBytes: Long): AudioQuality? {
        val ex = MediaExtractor()
        return try {
            ex.setDataSource(context, uri, null)
            val index = (0 until ex.trackCount).firstOrNull {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
            } ?: return null
            val f = ex.getTrackFormat(index)
            val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
            val duration = if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) / 1000 else 0L
            val declared = if (f.containsKey(MediaFormat.KEY_BIT_RATE)) f.getInteger(MediaFormat.KEY_BIT_RATE) / 1000 else 0
            AudioQuality(
                codec = codecName(mime),
                mime = mime,
                kbps = if (declared > 0) declared else estimateKbps(sizeBytes, duration),
                sampleRate = f.getIntOr(MediaFormat.KEY_SAMPLE_RATE),
                channels = f.getIntOr(MediaFormat.KEY_CHANNEL_COUNT),
                durationMs = duration,
                sizeBytes = sizeBytes,
                lossless = mime in LOSSLESS,
            )
        } catch (e: Exception) {
            null
        } finally {
            ex.release()
        }
    }

    /** Fast guess for long lists, without opening the file. */
    fun estimateKbps(song: Song): Int = estimateKbps(song.sizeBytes, song.durationMs)

    fun estimateKbps(sizeBytes: Long, durationMs: Long): Int =
        if (durationMs <= 0) 0 else (sizeBytes * 8 / durationMs).toInt()

    fun codecName(mime: String): String = when (mime) {
        MediaFormat.MIMETYPE_AUDIO_MPEG, "audio/mp3" -> "MP3"
        MediaFormat.MIMETYPE_AUDIO_AAC, "audio/mp4", "audio/x-m4a" -> "AAC"
        MediaFormat.MIMETYPE_AUDIO_FLAC, "audio/x-flac" -> "FLAC"
        MediaFormat.MIMETYPE_AUDIO_RAW, "audio/wav", "audio/x-wav" -> "WAV"
        MediaFormat.MIMETYPE_AUDIO_VORBIS, "audio/ogg" -> "Vorbis"
        MediaFormat.MIMETYPE_AUDIO_OPUS -> "Opus"
        MediaFormat.MIMETYPE_AUDIO_AMR_NB, MediaFormat.MIMETYPE_AUDIO_AMR_WB -> "AMR"
        "audio/alac" -> "ALAC"
        else -> mime.substringAfter('/').uppercase().ifBlank { "?" }
    }

    /** Song-list label from the MediaStore MIME type, e.g. "MP3". */
    fun codecOfSong(song: Song): String = codecName(song.mimeType)

    private val LOSSLESS = setOf(MediaFormat.MIMETYPE_AUDIO_FLAC, "audio/x-flac", MediaFormat.MIMETYPE_AUDIO_RAW, "audio/alac")

    private fun MediaFormat.getIntOr(key: String) = if (containsKey(key)) getInteger(key) else 0
}
