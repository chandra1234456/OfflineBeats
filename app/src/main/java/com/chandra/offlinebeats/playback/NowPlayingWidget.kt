package com.chandra.offlinebeats.playback

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.view.KeyEvent
import android.widget.RemoteViews
import com.chandra.offlinebeats.R

/**
 * Home-screen widgets (small and large) with the current song, cover and controls.
 * The playback service pushes updates; buttons send media keys to that service, so they work
 * the same as headset buttons.
 */
open class NowPlayingWidget(private val layout: Int) : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context, layout, last)) }
    }

    /** What the widgets show; kept so a newly added widget shows the current song at once. */
    data class Snapshot(val title: String?, val artist: String?, val playing: Boolean, val art: Bitmap?)

    companion object {
        @Volatile
        private var last = Snapshot(null, null, false, null)

        private val providers = listOf(
            Small::class.java to R.layout.widget_small,
            Large::class.java to R.layout.widget_large,
        )

        fun update(context: Context, snapshot: Snapshot) {
            last = snapshot
            val manager = AppWidgetManager.getInstance(context)
            providers.forEach { (cls, layout) ->
                val ids = manager.getAppWidgetIds(ComponentName(context, cls))
                if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context, layout, snapshot))
            }
        }

        fun hasWidgets(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            return providers.any { (cls, _) -> manager.getAppWidgetIds(ComponentName(context, cls)).isNotEmpty() }
        }

        private fun views(context: Context, layout: Int, s: Snapshot) = RemoteViews(context.packageName, layout).apply {
            setTextViewText(R.id.widget_title, s.title ?: context.getString(R.string.app_name))
            setTextViewText(R.id.widget_artist, s.artist ?: context.getString(R.string.feat_widget_idle))
            if (s.art != null) setImageViewBitmap(R.id.widget_art, s.art) else setImageViewResource(R.id.widget_art, R.drawable.ic_widget_note)
            setImageViewResource(R.id.widget_play, if (s.playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            setContentDescription(R.id.widget_play, context.getString(if (s.playing) R.string.feat_pause else R.string.feat_play))
            setOnClickPendingIntent(R.id.widget_play, mediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            setOnClickPendingIntent(R.id.widget_next, mediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT))
            if (layout == R.layout.widget_large) setOnClickPendingIntent(R.id.widget_prev, mediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS))
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
        }

        private fun mediaKey(context: Context, code: Int): PendingIntent {
            val intent = Intent(Intent.ACTION_MEDIA_BUTTON)
                .setComponent(ComponentName(context, PlaybackService::class.java))
                .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, code))
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) PendingIntent.getForegroundService(context, code, intent, flags)
            else PendingIntent.getService(context, code, intent, flags)
        }

        /** Embedded cover of a local file, scaled down for the widget (RemoteViews have a size limit). */
        fun loadArt(context: Context, uri: android.net.Uri?): Bitmap? = runCatching {
            if (uri == null) return null
            val r = android.media.MediaMetadataRetriever()
            try {
                r.setDataSource(context, uri)
                val bytes = r.embeddedPicture ?: return null
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                var sample = 1
                while (opts.outWidth / (sample * 2) >= 256) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            } finally {
                r.release()
            }
        }.getOrNull()
    }

    class Small : NowPlayingWidget(R.layout.widget_small)
    class Large : NowPlayingWidget(R.layout.widget_large)
}
