package com.chandra.offlinebeats.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.Size
import androidx.annotation.StringRes
import com.chandra.offlinebeats.R
import java.io.File

/** Look of a lyric card. [dark] decides white or dark text. */
enum class CardStyle(val label: String, val dark: Boolean, @StringRes val labelRes: Int) {
    AlbumArt("Album art", true, R.string.core_card_album_art),
    Accent("Accent", true, R.string.core_card_accent),
    Sunset("Sunset", true, R.string.core_card_sunset),
    Midnight("Midnight", true, R.string.core_card_midnight),
    Paper("Paper", false, R.string.core_card_paper),
}

enum class CardShape(val label: String, val width: Int, val height: Int, @StringRes val labelRes: Int) {
    Square("Square", 1080, 1080, R.string.core_card_square),
    Story("Status / Story", 1080, 1920, R.string.core_card_story),
}

enum class CardFont(val label: String, @StringRes val labelRes: Int) {
    Modern("Modern", R.string.core_font_modern),
    Classic("Classic", R.string.core_font_classic),
    Condensed("Condensed", R.string.core_font_condensed),
    Mono("Mono", R.string.core_font_mono),
}

data class CardSpec(
    val lines: String,
    val title: String,
    val artist: String,
    val style: CardStyle,
    val shape: CardShape,
    val font: CardFont,
    /** Accent gradient (start, end) as ARGB ints. */
    val accent: Pair<Int, Int>,
)

/**
 * Draws shareable lyric images with Android's own Canvas: works offline, and StaticLayout shapes
 * Telugu, Hindi, Tamil and Kannada text correctly.
 */
object LyricImage {

    fun loadArt(context: Context, song: Song): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.loadThumbnail(song.uri, Size(720, 720), null)
        } else {
            context.contentResolver.openInputStream(song.albumArtUri)?.use(BitmapFactory::decodeStream)
        }
    }.getOrNull()

    fun render(spec: CardSpec, art: Bitmap?): Bitmap {
        val w = spec.shape.width
        val h = spec.shape.height
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        drawBackground(c, w, h, spec, art)

        val ink = if (spec.style.dark) 0xFFFFFFFF.toInt() else 0xFF10191C.toInt()
        val soft = if (spec.style.dark) 0xB3FFFFFF.toInt() else 0x9910191C.toInt()
        val pad = w * 0.09f

        // Brand mark, top left.
        val mark = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = soft; textSize = w * 0.032f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        c.drawText("♪  OFFLINEBEATS", pad, pad + mark.textSize, mark)

        // Footer: artwork + title + artist.
        val thumb = w * 0.15f
        val footerTop = h - pad - thumb
        if (art != null) {
            val rect = RectF(pad, footerTop, pad + thumb, footerTop + thumb)
            c.save()
            c.clipPath(Path().apply { addRoundRect(rect, thumb * 0.12f, thumb * 0.12f, Path.Direction.CW) })
            c.drawBitmap(art, null, rect, Paint(Paint.FILTER_BITMAP_FLAG))
            c.restore()
        }
        val textLeft = if (art != null) pad + thumb + w * 0.04f else pad
        val textWidth = (w - pad - textLeft).toInt()
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = w * 0.042f; typeface = typeface(spec.font, true) }
        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = soft; textSize = w * 0.034f; typeface = typeface(spec.font, false) }
        val title = TextUtils.ellipsize(spec.title, titlePaint, textWidth.toFloat(), TextUtils.TruncateAt.END)
        val artist = TextUtils.ellipsize(spec.artist, artistPaint, textWidth.toFloat(), TextUtils.TruncateAt.END)
        val mid = footerTop + thumb / 2
        c.drawText(title, 0, title.length, textLeft, mid - w * 0.006f, titlePaint)
        c.drawText(artist, 0, artist.length, textLeft, mid + artistPaint.textSize + w * 0.004f, artistPaint)

        // Lyrics: as large as fits between the mark and the footer.
        val top = pad + mark.textSize + h * 0.06f
        val bottom = footerTop - h * 0.05f
        val boxWidth = (w - 2 * pad).toInt()
        val quote = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (spec.style.dark) spec.accent.first else spec.accent.second
            textSize = w * 0.16f; typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val quoteHeight = w * 0.09f
        var size = w * (if (spec.shape == CardShape.Story) 0.075f else 0.068f)
        lateinit var layout: StaticLayout
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; typeface = typeface(spec.font, true) }
        while (true) {
            paint.textSize = size
            layout = StaticLayout.Builder.obtain(spec.lines, 0, spec.lines.length, paint, boxWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(size * 0.25f, 1f)
                .setIncludePad(true)
                .build()
            if (layout.height + quoteHeight <= bottom - top || size < w * 0.03f) break
            size *= 0.92f
        }
        val blockTop = top + ((bottom - top) - (layout.height + quoteHeight)) / 2
        c.drawText("“", pad - w * 0.01f, blockTop + quoteHeight * 1.15f, quote)
        c.save()
        c.translate(pad, blockTop + quoteHeight)
        layout.draw(c)
        c.restore()
        return bmp
    }

    private fun drawBackground(c: Canvas, w: Int, h: Int, spec: CardSpec, art: Bitmap?) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun gradient(vararg colors: Int) {
            p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), colors, null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            p.shader = null
        }
        when (spec.style) {
            CardStyle.AlbumArt -> if (art != null) {
                // Blur by shrinking hard and scaling back up, then darken for legible text.
                val tiny = Bitmap.createScaledBitmap(art, 12, 12, true)
                val scale = maxOf(w, h).toFloat()
                c.drawBitmap(tiny, null, RectF((w - scale) / 2, (h - scale) / 2, (w + scale) / 2, (h + scale) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
                p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(0x66000000, 0xCC000000.toInt()), null, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
                p.shader = null
            } else gradient(spec.accent.second, 0xFF101010.toInt())
            CardStyle.Accent -> gradient(spec.accent.first, spec.accent.second, 0xFF0B2A30.toInt())
            CardStyle.Sunset -> gradient(0xFFFF7E5F.toInt(), 0xFFD9467E.toInt(), 0xFF5B2A86.toInt())
            CardStyle.Midnight -> gradient(0xFF0F2027.toInt(), 0xFF203A43.toInt(), 0xFF2C5364.toInt())
            CardStyle.Paper -> {
                c.drawColor(0xFFF8F4EC.toInt())
                p.color = spec.accent.second
                p.alpha = 40
                p.maskFilter = BlurMaskFilter(w * 0.2f, BlurMaskFilter.Blur.NORMAL)
                c.drawCircle(w * 0.85f, h * 0.12f, w * 0.35f, p)
                p.maskFilter = null
            }
        }
    }

    private fun typeface(font: CardFont, bold: Boolean): Typeface {
        val styleFlag = if (bold) Typeface.BOLD else Typeface.NORMAL
        return when (font) {
            CardFont.Modern -> Typeface.create(Typeface.SANS_SERIF, styleFlag)
            CardFont.Classic -> Typeface.create(Typeface.SERIF, styleFlag)
            CardFont.Condensed -> Typeface.create("sans-serif-condensed", styleFlag)
            CardFont.Mono -> Typeface.create(Typeface.MONOSPACE, styleFlag)
        }
    }

    /** PNG in the app cache, shareable through the FileProvider. */
    fun writeForSharing(context: Context, bitmap: Bitmap, name: String): File {
        val dir = File(context.cacheDir, "images").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60).ifBlank { "lyrics" }
        return File(dir, "$safe.png").apply { outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    /** Saves into Pictures/OfflineBeats (Android 10+; no permission needed). */
    fun saveToGallery(context: Context, bitmap: Bitmap, name: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.png")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/OfflineBeats")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: return false
        return runCatching {
            context.contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: error("no stream")
        }.onFailure { context.contentResolver.delete(uri, null, null) }.isSuccess
    }
}
