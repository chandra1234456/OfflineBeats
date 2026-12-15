package com.chandra.offlinebeats.enhancer

import java.io.ByteArrayOutputStream
import java.io.OutputStream

/** Song details copied into the enhanced MP3. */
data class TagInfo(
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String? = null,
    val genre: String? = null,
    val year: String? = null,
    val track: String? = null,
    val lyrics: String? = null,
    val picture: ByteArray? = null,
    val encoderNote: String? = null,
)

/**
 * Writes an ID3v2.3 tag (the version almost every player reads). Text is UTF-16 so Telugu, Hindi,
 * Tamil and Kannada titles survive; the cover goes in an APIC frame, lyrics in USLT.
 */
object Id3Writer {

    fun write(tag: TagInfo, out: OutputStream) {
        val frames = ByteArrayOutputStream()
        text(frames, "TIT2", tag.title)
        text(frames, "TPE1", tag.artist)
        text(frames, "TALB", tag.album)
        text(frames, "TPE2", tag.albumArtist)
        text(frames, "TCON", tag.genre)
        text(frames, "TYER", tag.year?.take(4))
        text(frames, "TRCK", tag.track)
        text(frames, "TSSE", tag.encoderNote)
        tag.lyrics?.takeIf { it.isNotBlank() }?.let { lyrics ->
            val body = ByteArrayOutputStream()
            body.write(1)                                   // UTF-16
            body.write("XXX".toByteArray(Charsets.ISO_8859_1)) // language unknown
            body.write(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0, 0)) // empty description
            body.write(utf16(lyrics))
            frame(frames, "USLT", body.toByteArray())
        }
        tag.picture?.takeIf { it.isNotEmpty() }?.let { pic ->
            val png = pic.size > 4 && pic[0] == 0x89.toByte() && pic[1] == 'P'.code.toByte()
            val body = ByteArrayOutputStream()
            body.write(0)
            body.write((if (png) "image/png" else "image/jpeg").toByteArray(Charsets.ISO_8859_1)); body.write(0)
            body.write(3)                                   // front cover
            body.write(0)                                   // empty description
            body.write(pic)
            frame(frames, "APIC", body.toByteArray())
        }
        val content = frames.toByteArray()
        val padding = 512
        val size = content.size + padding
        out.write(byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0))
        out.write(byteArrayOf((size shr 21 and 0x7F).toByte(), (size shr 14 and 0x7F).toByte(), (size shr 7 and 0x7F).toByte(), (size and 0x7F).toByte()))
        out.write(content)
        out.write(ByteArray(padding))
    }

    private fun text(out: ByteArrayOutputStream, id: String, value: String?) {
        if (value.isNullOrBlank()) return
        frame(out, id, byteArrayOf(1) + byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + utf16(value))
    }

    private fun utf16(s: String) = s.toByteArray(Charsets.UTF_16LE) + byteArrayOf(0, 0)

    private fun frame(out: ByteArrayOutputStream, id: String, body: ByteArray) {
        out.write(id.toByteArray(Charsets.ISO_8859_1))
        val n = body.size
        out.write(byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte())) // v2.3: plain size
        out.write(byteArrayOf(0, 0))
        out.write(body)
    }
}
