package com.chandra.offlinebeats.enhancer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.chandra.offlinebeats.MainActivity
import com.chandra.offlinebeats.R
import com.chandra.offlinebeats.data.LocalStore
import com.chandra.offlinebeats.data.MusicRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/**
 * Works through the Enhancer queue one song at a time (keeps CPU, memory and heat low), as a
 * foreground job with a progress notification so it keeps going when the app is in the background.
 * WorkManager restarts it after the app is killed; the queue remembers where it was.
 */
class EnhanceWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val ctx get() = applicationContext
    private val text get() = MainActivity.localized(ctx, LocalStore(ctx).language)

    override suspend fun doWork(): Result = withContext(Dispatchers.Default) {
        EnhancerQueue.init(ctx)
        channel()
        runCatching { setForeground(info(text.getString(R.string.enh_notif_starting), 0, true)) }
        fun loadSongs() = runCatching { MusicRepository(ctx).loadSongs(0) }.getOrDefault(emptyList()).associateBy { it.id }
        var songs = loadSongs()
        var lastNotified = -1
        while (!isStopped) {
            val job = EnhancerQueue.next() ?: break
            // Songs added to the queue while this worker runs may be newer than the list it loaded.
            val song = songs[job.songId] ?: loadSongs().also { songs = it }[job.songId]
            if (song == null) {
                EnhancerQueue.change(job.songId) { it.copy(status = JobStatus.Failed, error = EnhanceError.Corrupted, detail = "Song not found") }
                continue
            }
            val settings = EnhancerQueue.state.value.settings
            // Already MP3 at 320 kbps: re-encoding could only lose quality.
            val quality = AudioProbe.probe(ctx, song.uri, song.sizeBytes)
            if (quality != null) EnhancerQueue.change(job.songId, persist = false) { it.copy(inKbps = quality.kbps, codec = quality.codec) }
            if (settings.skip320 && quality?.isMp3At320 == true) {
                EnhancerQueue.change(job.songId) { it.copy(status = JobStatus.Skipped, progress = 1f, finishedAt = System.currentTimeMillis()) }
                continue
            }
            EnhancerQueue.change(job.songId) { it.copy(status = JobStatus.Running, progress = 0f) }
            try {
                val result = EnhanceEngine.enhance(ctx, song, settings, onProgress = { p ->
                    EnhancerQueue.progress(job.songId, p)
                    val pct = (p * 100).toInt()
                    if (pct != lastNotified) {
                        lastNotified = pct
                        notify(song.title, pct)
                    }
                }, cancelled = { isStopped })
                EnhancerQueue.change(job.songId) {
                    it.copy(status = JobStatus.Done, progress = 1f, outputId = result.mediaId, outputName = result.fileName, finishedAt = System.currentTimeMillis())
                }
            } catch (e: CancellationException) {
                EnhancerQueue.change(job.songId) { it.copy(status = JobStatus.Pending, progress = 0f) }
                break
            } catch (e: EnhanceException) {
                EnhancerQueue.change(job.songId) { it.copy(status = JobStatus.Failed, error = e.kind, detail = e.message, finishedAt = System.currentTimeMillis()) }
                if (e.kind == EnhanceError.NoSpace || e.kind == EnhanceError.EncoderMissing) break // the rest would fail too
            } catch (e: Exception) {
                EnhancerQueue.change(job.songId) { it.copy(status = JobStatus.Failed, error = EnhanceError.Unknown, detail = e.message, finishedAt = System.currentTimeMillis()) }
            }
        }
        // isStopped: paused, cancelled or stopped by the system → put the song back in line.
        EnhancerQueue.state.value.running?.let { r -> EnhancerQueue.change(r.songId) { it.copy(status = JobStatus.Pending, progress = 0f) } }
        if (!isStopped) finished()
        Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = info(text.getString(R.string.enh_notif_starting), 0, true)

    private fun notify(title: String, pct: Int) {
        val s = EnhancerQueue.state.value
        val doneCount = s.done.size + s.failed.size + s.skipped
        val total = s.jobs.size
        val body = text.getString(R.string.enh_notif_progress, doneCount + 1, total, pct)
        runCatching { setForegroundAsync(info(title, pct, false, body)) }
    }

    private fun info(title: String, pct: Int, indeterminate: Boolean, body: String? = null): ForegroundInfo {
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_enhance)
            .setContentTitle(title)
            .setContentText(body)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setProgress(100, pct, indeterminate)
            .setContentIntent(openApp())
            .build()
        return if (Build.VERSION.SDK_INT >= 35) {
            ForegroundInfo(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
        } else if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, n)
        }
    }

    /** A normal (dismissible) notification once the whole queue is finished. */
    private fun finished() {
        val s = EnhancerQueue.state.value
        if (s.jobs.isEmpty()) return
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_enhance)
            .setContentTitle(text.getString(R.string.enh_notif_done_title))
            .setContentText(text.getString(R.string.enh_notif_done_body, s.done.size, s.failed.size))
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build()
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(DONE_ID, n) }
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        ctx, 0,
        Intent(ctx, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(EXTRA_OPEN, true),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun channel() {
        if (Build.VERSION.SDK_INT < 26) return
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, text.getString(R.string.enh_title), NotificationManager.IMPORTANCE_LOW),
        )
    }

    companion object {
        const val CHANNEL = "audio_enhancer"
        const val EXTRA_OPEN = "open_enhancer"
        private const val NOTIFICATION_ID = 4410
        private const val DONE_ID = 4411
    }
}
