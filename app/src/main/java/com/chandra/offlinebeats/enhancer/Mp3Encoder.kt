package com.chandra.offlinebeats.enhancer

import java.io.Closeable
import java.io.OutputStream

/**
 * LAME 3.100 MP3 encoder (native, see src/main/cpp). Constant bitrate, 16-bit PCM input.
 * Not thread-safe: one instance per song, used from one thread.
 */
class Mp3Encoder(
    inSampleRate: Int,
    private val channels: Int,
    outSampleRate: Int,
    kbps: Int = 320,
    quality: Int = 2,
    private val out: OutputStream,
) : Closeable {

    private var handle: Long = nativeInit(inSampleRate, channels, outSampleRate, kbps, quality)
    // LAME's documented worst case: 1.25 * samples + 7200 bytes.
    private var buffer = ByteArray(16 * 1024)

    init {
        check(handle != 0L) { "LAME could not start ($inSampleRate Hz, $channels ch, $kbps kbps)" }
    }

    /** [pcm] holds [frames] frames, interleaved when stereo. */
    fun encode(pcm: ShortArray, frames: Int) {
        if (frames <= 0) return
        val need = (frames * 5 / 4) + 7200
        if (buffer.size < need) buffer = ByteArray(need)
        val n = nativeEncode(handle, pcm, frames, buffer)
        check(n >= 0) { "LAME encode error $n" }
        out.write(buffer, 0, n)
    }

    fun finish() {
        if (buffer.size < 7200) buffer = ByteArray(7200)
        val n = nativeFlush(handle, buffer)
        if (n > 0) out.write(buffer, 0, n)
    }

    override fun close() {
        if (handle != 0L) nativeClose(handle)
        handle = 0
    }

    companion object {
        /** False when the native library is missing for this phone's CPU. */
        val available: Boolean = runCatching { System.loadLibrary("obmp3") }.isSuccess

        val version: String get() = if (available) runCatching { nativeVersion() }.getOrDefault("?") else "—"

        /** Sample rates MPEG-1 Layer III supports at 320 kbps. */
        fun outputRateFor(inRate: Int): Int = when (inRate) {
            32_000, 44_100, 48_000 -> inRate
            in 0..44_100 -> 44_100
            else -> 48_000
        }

        @JvmStatic private external fun nativeInit(inRate: Int, channels: Int, outRate: Int, kbps: Int, quality: Int): Long
        @JvmStatic private external fun nativeEncode(handle: Long, pcm: ShortArray, frames: Int, out: ByteArray): Int
        @JvmStatic private external fun nativeFlush(handle: Long, out: ByteArray): Int
        @JvmStatic private external fun nativeClose(handle: Long)
        @JvmStatic private external fun nativeVersion(): String
    }
}
