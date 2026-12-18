package com.chandra.offlinebeats.playback

import androidx.media3.common.Player
import android.app.PendingIntent
import android.content.ContentUris
import android.content.Intent
import android.provider.MediaStore
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * Plays local files in the background, with lock-screen / notification controls
 * and headset buttons handled by Media3.
 */
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null

    @androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true) // pause when headphones are unplugged
            .setWakeMode(C.WAKE_MODE_LOCAL)    // local files only: no Wi-Fi lock needed
            .build()

        player.addListener(widgetUpdater)

        // Equalizer / bass boost / 3D effect run on this player's audio session.
        AudioEffects.attach(this, player.audioSessionId)

        val openApp = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(
                this, 0, it,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }

        session = MediaSession.Builder(this, player)
            .setCallback(LocalOnlyCallback)
            .apply { if (openApp != null) setSessionActivity(openApp) }
            .build()
    }

    private val artExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var artFor: String? = null
    private var art: android.graphics.Bitmap? = null

    /** Keeps the home-screen widgets in step with the player (song, cover, play/pause). */
    private val widgetUpdater = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (!events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_METADATA_CHANGED)) return
            if (!NowPlayingWidget.hasWidgets(this@PlaybackService)) return
            val item = player.currentMediaItem
            val meta = player.mediaMetadata
            val title = meta.title?.toString()
            val artist = meta.artist?.toString()
            val playing = player.isPlaying
            val id = item?.mediaId
            if (id == artFor) {
                NowPlayingWidget.update(this@PlaybackService, NowPlayingWidget.Snapshot(title, artist, playing, art))
                return
            }
            NowPlayingWidget.update(this@PlaybackService, NowPlayingWidget.Snapshot(title, artist, playing, null))
            val uri = item?.localConfiguration?.uri
            artExecutor.execute {
                val bmp = NowPlayingWidget.loadArt(this@PlaybackService, uri)
                artFor = id
                art = bmp
                NowPlayingWidget.update(this@PlaybackService, NowPlayingWidget.Snapshot(title, artist, player.isPlaying, bmp))
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        artExecutor.shutdown()
        NowPlayingWidget.update(this, NowPlayingWidget.Snapshot(null, null, false, null))
        AudioEffects.release()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    /** Resolves media IDs back to on-device content URIs (e.g. from other controllers). */
    private object LocalOnlyCallback : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val resolved = mediaItems.mapNotNull { item ->
                if (item.localConfiguration != null) return@mapNotNull item
                val id = item.mediaId.toLongOrNull() ?: return@mapNotNull null
                item.buildUpon()
                    .setUri(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id))
                    .build()
            }.toMutableList()
            return Futures.immediateFuture(resolved)
        }
    }
}
