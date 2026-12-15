package com.chandra.offlinebeats.enhancer

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import java.nio.ByteOrder
import kotlin.coroutines.cancellation.CancellationException

class UnsupportedAudioException(message: String) : Exception(message)
class CorruptAudioException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Streams any format the phone can decode (MP3, AAC/M4A, FLAC, WAV, Ogg, Opus …) as stereo float
 * PCM in small blocks, so even a long FLAC never sits in memory whole. Uses the platform
 * MediaExtractor + MediaCodec, no extra library.
 */
class PcmDecoder(private val context: Context, private val uri: Uri) {

    /** Called once, before the first block, with the decoded sample rate. */
    var onFormat: (sampleRate: Int) -> Unit = {}

    /**
     * Decodes from [startMs] for at most [lengthMs] (whole song when null). [block] receives left,
     * right, frame count and the position in microseconds. [cancelled] is polled between buffers.
     */
    fun decode(
        startMs: Long = 0,
        lengthMs: Long? = null,
        cancelled: () -> Boolean = { false },
        block: (FloatArray, FloatArray, Int, Long) -> Unit,
    ) {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            try {
                ex.setDataSource(context, uri, null)
            } catch (e: Exception) {
                throw CorruptAudioException("Cannot open file", e)
            }
            val track = (0 until ex.trackCount).firstOrNull {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
            } ?: throw UnsupportedAudioException("No audio track")
            ex.selectTrack(track)
            val format = ex.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            codec = try {
                MediaCodec.createDecoderByType(mime).also { it.configure(format, null, null, 0); it.start() }
            } catch (e: Exception) {
                throw UnsupportedAudioException("No decoder for $mime")
            }
            if (startMs > 0) ex.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val endUs = lengthMs?.let { (startMs + it) * 1000 } ?: Long.MAX_VALUE

            var channels = format.getIntOr(MediaFormat.KEY_CHANNEL_COUNT, 2)
            var rate = format.getIntOr(MediaFormat.KEY_SAMPLE_RATE, 44_100)
            var isFloat = false
            var announced = false
            var left = FloatArray(4096)
            var right = FloatArray(4096)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var badFrames = 0

            while (!outputDone) {
                if (cancelled()) throw CancellationException()
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!
                        val size = ex.readSampleData(buf, 0)
                        if (size < 0 || ex.sampleTime > endUs) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(i, 0, size, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val o = try {
                    codec.dequeueOutputBuffer(info, 10_000)
                } catch (e: MediaCodec.CodecException) {
                    if (++badFrames > 20) throw CorruptAudioException("Decoder failed", e) else continue
                }
                when {
                    o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        channels = f.getIntOr(MediaFormat.KEY_CHANNEL_COUNT, channels)
                        rate = f.getIntOr(MediaFormat.KEY_SAMPLE_RATE, rate)
                        isFloat = Build.VERSION.SDK_INT >= 24 &&
                            f.getIntOr(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT) == AudioFormat.ENCODING_PCM_FLOAT
                    }
                    o >= 0 -> {
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                        if (info.size > 0 && info.presentationTimeUs <= endUs) {
                            if (!announced) { onFormat(rate); announced = true }
                            val buf = codec.getOutputBuffer(o)!!.apply {
                                position(info.offset); limit(info.offset + info.size); order(ByteOrder.nativeOrder())
                            }
                            val ch = channels.coerceAtLeast(1)
                            val frames = if (isFloat) info.size / 4 / ch else info.size / 2 / ch
                            if (left.size < frames) { left = FloatArray(frames); right = FloatArray(frames) }
                            if (isFloat) {
                                val fb = buf.asFloatBuffer()
                                for (k in 0 until frames) {
                                    left[k] = fb.get(k * ch)
                                    right[k] = if (ch > 1) fb.get(k * ch + 1) else left[k]
                                }
                            } else {
                                val sb = buf.asShortBuffer()
                                for (k in 0 until frames) {
                                    left[k] = sb.get(k * ch) / 32768f
                                    right[k] = if (ch > 1) sb.get(k * ch + 1) / 32768f else left[k]
                                }
                            }
                            // More than two channels: front left/right are kept (a full downmix would need the layout).
                            block(left, right, frames, info.presentationTimeUs)
                        } else if (info.presentationTimeUs > endUs) {
                            outputDone = true
                        }
                        codec.releaseOutputBuffer(o, false)
                    }
                }
            }
            if (!announced) throw CorruptAudioException("No audio decoded")
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            ex.release()
        }
    }

    private fun MediaFormat.getIntOr(key: String, fallback: Int) = if (containsKey(key)) getInteger(key) else fallback
}
