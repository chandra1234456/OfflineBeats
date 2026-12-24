package com.chandra.offlinebeats.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater

/*
 * QR sharing — what fits and what doesn't.
 *
 * A QR code holds at most ~3 KB, so it can't carry audio, and fetching audio "from" a QR code would
 * need a server or a network transfer (OfflineBeats has no internet permission by design).
 * Instead a QR code carries a song's or playlist's *details*: title, artist, file size, a short
 * content fingerprint and length. The scanning phone matches them against its own library, rebuilds
 * the playlist from songs it already has and lists the missing ones (send those as a .songpack).
 *
 * Payload: "OBQR1:" + base64url(deflate(JSON))
 *   { "k": "s" | "p", "n": name, "i": [ [title, artist, sizeBytes, fp8, durationSec], … ] }
 */

data class QrItem(val title: String, val artist: String, val sizeBytes: Long, val fp: String, val durationSec: Int)

data class QrPayload(val isPlaylist: Boolean, val name: String, val items: List<QrItem>)

sealed interface QrBuild {
    data class Ok(val text: String, val bitmap: Bitmap, val songCount: Int) : QrBuild
    data class TooLarge(val songCount: Int, val maxSongs: Int) : QrBuild
}

/** One QR entry checked against this phone. */
data class QrMatch(val item: QrItem, val song: Song?, val exact: Boolean)

object QrShare {
    private const val PREFIX = "OBQR1:"

    /** Keeps codes small enough to scan reliably from another phone's screen. */
    private const val MAX_CHARS = 1_800

    fun itemFor(context: Context, song: Song): QrItem {
        val fp = Fingerprint.ofUri(context, song.uri, song.sizeBytes)?.substringAfterLast(':')?.take(8).orEmpty()
        return QrItem(song.title, song.artist, song.sizeBytes, fp, (song.durationMs / 1000).toInt())
    }

    /** Encodes and renders; tries shorter titles before giving up. */
    fun build(payload: QrPayload, sizePx: Int = 900): QrBuild {
        for ((titleMax, artistMax) in listOf(60 to 40, 32 to 20, 20 to 12)) {
            val text = encode(payload, titleMax, artistMax)
            if (text.length <= MAX_CHARS) return QrBuild.Ok(text, render(text, sizePx), payload.items.size)
        }
        // Rough guess of how many songs would fit, to tell the user.
        val perSong = encode(payload, 20, 12).length / payload.items.size.coerceAtLeast(1)
        return QrBuild.TooLarge(payload.items.size, (MAX_CHARS / perSong.coerceAtLeast(1)).coerceAtLeast(1))
    }

    private fun encode(p: QrPayload, titleMax: Int, artistMax: Int): String {
        val json = JSONObject().apply {
            put("k", if (p.isPlaylist) "p" else "s")
            put("n", p.name.take(60))
            put("i", JSONArray().apply {
                p.items.forEach { i ->
                    put(JSONArray().apply {
                        put(i.title.take(titleMax)); put(i.artist.take(artistMax)); put(i.sizeBytes); put(i.fp); put(i.durationSec)
                    })
                }
            })
        }.toString().toByteArray()
        val deflater = Deflater(Deflater.BEST_COMPRESSION).apply { setInput(json); finish() }
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!deflater.finished()) out.write(buf, 0, deflater.deflate(buf))
        deflater.end()
        return PREFIX + Base64.encodeToString(out.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    /** Null when the text isn't an OfflineBeats code. */
    fun decode(text: String): QrPayload? = runCatching {
        if (!text.startsWith(PREFIX)) return null
        val packed = Base64.decode(text.removePrefix(PREFIX), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val inflater = Inflater().apply { setInput(packed) }
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!inflater.finished()) {
            val n = inflater.inflate(buf)
            if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
            out.write(buf, 0, n)
            if (out.size() > 256 * 1024) error("too large")
        }
        inflater.end()
        val o = JSONObject(out.toString(Charsets.UTF_8.name()))
        val arr = o.getJSONArray("i")
        QrPayload(
            isPlaylist = o.optString("k") == "p",
            name = o.optString("n"),
            items = (0 until minOf(arr.length(), 2_000)).mapNotNull { idx ->
                val a = arr.optJSONArray(idx) ?: return@mapNotNull null
                QrItem(a.optString(0), a.optString(1), a.optLong(2), a.optString(3), a.optInt(4))
            },
        )
    }.getOrNull()

    /** Black-on-white QR code for any text (also used for transfer invitations). */
    fun render(text: String, size: Int, forLogo: Boolean = false): Bitmap {
        val level = when {
            // Highest correction: about 30% of the code can be covered (by the logo) and it still scans.
            forLogo && text.length < 1_200 -> ErrorCorrectionLevel.H
            text.length < 1_000 -> ErrorCorrectionLevel.M
            else -> ErrorCorrectionLevel.L
        }
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to level,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
        val w = matrix.width
        val h = matrix.height
        val pixels = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) pixels[y * w + x] = if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Reads a QR code from a saved picture or screenshot. */
    fun decodeImage(context: Context, uri: Uri): String? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1_600) sample *= 2
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val source = RGBLuminanceSource(bmp.width, bmp.height, pixels)
        val reader = MultiFormatReader().apply {
            setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true))
        }
        runCatching { reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text }.getOrNull()
            ?: reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source))).text
    }.getOrNull()

    /** Finds each QR entry on this phone: same file first (size + fingerprint), then same title/artist/length. */
    fun match(context: Context, items: List<QrItem>, device: List<Song>): List<QrMatch> {
        val bySize = device.groupBy { it.sizeBytes }
        val byMeta = device.groupBy { key(it.title, it.artist) }
        val fps = HashMap<Long, String>()
        return items.map { item ->
            val exact = if (item.fp.isBlank()) null else bySize[item.sizeBytes].orEmpty().firstOrNull { d ->
                fps.getOrPut(d.id) {
                    Fingerprint.ofUri(context, d.uri, d.sizeBytes)?.substringAfterLast(':')?.take(8).orEmpty()
                } == item.fp
            }
            val similar = exact ?: byMeta[key(item.title, item.artist)].orEmpty()
                .firstOrNull { item.durationSec == 0 || kotlin.math.abs(it.durationMs / 1000 - item.durationSec) <= 2 }
                // Titles in the code may have been shortened to fit.
                ?: device.firstOrNull {
                    item.title.length >= 12 && it.title.startsWith(item.title, ignoreCase = true) &&
                        it.artist.startsWith(item.artist, ignoreCase = true)
                }
            QrMatch(item, similar, exact != null)
        }
    }

    private fun key(t: String, a: String) = "${t.trim().lowercase()}\u0000${a.trim().lowercase()}"
}
