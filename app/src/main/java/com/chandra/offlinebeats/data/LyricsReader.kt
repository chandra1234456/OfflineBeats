package com.chandra.offlinebeats.data

import android.content.Context
import java.io.InputStream
import java.nio.charset.Charset

/**
 * Reads unsynchronised lyrics (ID3v2 "USLT" frame) embedded in MP3 files.
 * Purely local: the file is read from the device, nothing is fetched.
 */
object LyricsReader {

    private const val MAX_TAG_BYTES = 4 * 1024 * 1024

    fun read(context: Context, song: Song): String? = runCatching {
        if (song.mimeType.isNotEmpty() && !song.mimeType.contains("mpeg") && !song.mimeType.contains("mp3")) return null
        context.contentResolver.openInputStream(song.uri)?.use { readId3Lyrics(it) }
    }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    /** Lyrics from any MP3 stream, e.g. a song inside a songpack before it is imported. */
    fun read(input: InputStream): String? = runCatching { readId3Lyrics(input) }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    private fun readId3Lyrics(input: InputStream): String? {
        val header = input.readExactly(10) ?: return null
        if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) return null
        val major = header[3].toInt()
        if (major !in 3..4) return null
        val flags = header[5].toInt()
        val tagSize = syncSafe(header, 6)
        if (tagSize <= 0 || tagSize > MAX_TAG_BYTES) return null
        val tag = input.readExactly(tagSize) ?: return null

        var pos = 0
        if (flags and 0x40 != 0) { // extended header
            val extSize = if (major == 4) syncSafe(tag, 0) else int32(tag, 0) + 4
            pos += extSize
        }
        while (pos + 10 <= tag.size) {
            val id = String(tag, pos, 4, Charsets.ISO_8859_1)
            if (id[0].code == 0) break
            val size = if (major == 4) syncSafe(tag, pos + 4) else int32(tag, pos + 4)
            val dataStart = pos + 10
            if (size <= 0 || dataStart + size > tag.size) break
            if (id == "USLT") return decodeUslt(tag.copyOfRange(dataStart, dataStart + size))
            pos = dataStart + size
        }
        return null
    }

    private fun decodeUslt(data: ByteArray): String? {
        if (data.size < 5) return null
        val encoding = data[0].toInt()
        val charset: Charset = when (encoding) {
            0 -> Charsets.ISO_8859_1
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            else -> Charsets.UTF_8
        }
        val wide = encoding == 1 || encoding == 2
        // Skip the 3-byte language code, then the content descriptor up to its terminator.
        var i = 4
        if (wide) {
            while (i + 1 < data.size && !(data[i].toInt() == 0 && data[i + 1].toInt() == 0)) i += 2
            i += 2
        } else {
            while (i < data.size && data[i].toInt() != 0) i++
            i += 1
        }
        if (i >= data.size) return null
        return String(data, i, data.size - i, charset).trimEnd('\u0000')
    }

    private fun syncSafe(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0x7f) shl 21) or ((b[o + 1].toInt() and 0x7f) shl 14) or
            ((b[o + 2].toInt() and 0x7f) shl 7) or (b[o + 3].toInt() and 0x7f)

    private fun int32(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0xff) shl 24) or ((b[o + 1].toInt() and 0xff) shl 16) or
            ((b[o + 2].toInt() and 0xff) shl 8) or (b[o + 3].toInt() and 0xff)

    private fun InputStream.readExactly(n: Int): ByteArray? {
        val buf = ByteArray(n)
        var read = 0
        while (read < n) {
            val r = read(buf, read, n - read)
            if (r < 0) return null
            read += r
        }
        return buf
    }
}
