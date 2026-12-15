package com.chandra.offlinebeats.enhancer

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.chandra.offlinebeats.data.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class JobStatus { Pending, Running, Done, Skipped, Failed }

data class EnhanceJob(
    val songId: Long,
    val title: String,
    val artist: String,
    val codec: String,
    /** Original bitrate (kbps), estimated until the song is analysed. */
    val inKbps: Int,
    val status: JobStatus = JobStatus.Pending,
    val progress: Float = 0f,
    val error: EnhanceError? = null,
    val detail: String? = null,
    /** MediaStore id of the enhanced copy. */
    val outputId: Long = 0,
    val outputName: String? = null,
    val finishedAt: Long = 0,
)

data class EnhancerState(
    val jobs: List<EnhanceJob> = emptyList(),
    val paused: Boolean = false,
    val settings: EnhanceSettings = EnhanceSettings(),
) {
    val pending get() = jobs.count { it.status == JobStatus.Pending }
    val running get() = jobs.firstOrNull { it.status == JobStatus.Running }
    val done get() = jobs.filter { it.status == JobStatus.Done }
    val failed get() = jobs.filter { it.status == JobStatus.Failed }
    val skipped get() = jobs.count { it.status == JobStatus.Skipped }
    val active get() = running != null || (pending > 0 && !paused)
    /** Original song id → enhanced copy, to avoid making the same copy twice. */
    fun outputFor(songId: Long) = jobs.firstOrNull { it.songId == songId && it.status == JobStatus.Done }
}

/**
 * The Enhancer's to-do list: the single place the worker and the screens read and change.
 * Kept in memory as a StateFlow for live progress, saved to files/enhancer/state.json so it survives
 * the app being closed or the phone restarting.
 */
object EnhancerQueue {

    private const val WORK = "audio-enhancer"
    private val _state = MutableStateFlow(EnhancerState())
    val state: StateFlow<EnhancerState> = _state.asStateFlow()
    @Volatile private var file: File? = null
    private var lastSave = 0L

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.filesDir, "enhancer/state.json").also { file = it }
        val loaded = runCatching { parse(JSONObject(f.readText())) }.getOrNull() ?: EnhancerState()
        // A song that was mid-way when the app stopped starts again from the beginning.
        _state.value = loaded.copy(jobs = loaded.jobs.map {
            if (it.status == JobStatus.Running) it.copy(status = JobStatus.Pending, progress = 0f) else it
        })
    }

    fun add(context: Context, songs: List<Song>) {
        init(context)
        _state.update { s ->
            val busy = s.jobs.filter { it.status == JobStatus.Pending || it.status == JobStatus.Running }.map { it.songId }.toSet()
            val fresh = songs.filter { it.id !in busy }.map {
                EnhanceJob(it.id, it.title, it.artist, AudioProbe.codecOfSong(it), AudioProbe.estimateKbps(it))
            }
            // Re-adding a finished song replaces its old row.
            val ids = fresh.map { it.songId }.toSet()
            s.copy(jobs = s.jobs.filterNot { it.songId in ids && it.status != JobStatus.Done } + fresh, paused = false)
        }
        save(force = true)
        start(context)
    }

    fun start(context: Context) {
        init(context)
        _state.update { it.copy(paused = false) }
        save(force = true)
        if (_state.value.pending > 0) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                // APPEND: if a worker is just finishing, the next one picks up the songs added now.
                WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, OneTimeWorkRequestBuilder<EnhanceWorker>().build(),
            )
        }
    }

    /** Stops after cleaning up the current song; it starts over on Resume. */
    fun pause(context: Context) {
        _state.update { it.copy(paused = true) }
        save(force = true)
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    /** Drops everything still waiting and stops the current song. Finished copies stay. */
    fun cancel(context: Context) {
        _state.update { s -> s.copy(jobs = s.jobs.filter { it.status == JobStatus.Done || it.status == JobStatus.Failed || it.status == JobStatus.Skipped }, paused = false) }
        save(force = true)
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    fun retryFailed(context: Context, songId: Long? = null) {
        _state.update { s ->
            s.copy(jobs = s.jobs.map {
                if (it.status == JobStatus.Failed && (songId == null || it.songId == songId)) it.copy(status = JobStatus.Pending, progress = 0f, error = null, detail = null) else it
            })
        }
        start(context)
    }

    fun clearFinished() {
        _state.update { s -> s.copy(jobs = s.jobs.filter { it.status == JobStatus.Pending || it.status == JobStatus.Running }) }
        save(force = true)
    }

    fun remove(songId: Long) {
        _state.update { s -> s.copy(jobs = s.jobs.filterNot { it.songId == songId && it.status != JobStatus.Running }) }
        save(force = true)
    }

    fun setSettings(settings: EnhanceSettings) {
        _state.update { it.copy(settings = settings) }
        save(force = true)
    }

    // ---- used by the worker ----

    internal fun next(): EnhanceJob? = _state.value.takeIf { !it.paused }?.jobs?.firstOrNull { it.status == JobStatus.Pending }

    internal fun change(songId: Long, persist: Boolean = true, block: (EnhanceJob) -> EnhanceJob) {
        _state.update { s -> s.copy(jobs = s.jobs.map { if (it.songId == songId) block(it) else it }) }
        save(force = persist)
    }

    /** Progress changes often: kept in memory, written to disk at most every 2 s. */
    internal fun progress(songId: Long, value: Float) {
        _state.update { s -> s.copy(jobs = s.jobs.map { if (it.songId == songId) it.copy(progress = value) else it }) }
        save(force = false)
    }

    @Synchronized
    private fun save(force: Boolean) {
        val f = file ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastSave < 2_000) return
        lastSave = now
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(toJson(_state.value).toString())
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    private fun toJson(s: EnhancerState) = JSONObject().apply {
        put("paused", s.paused)
        put("settings", JSONObject().put("nr", s.settings.noiseReduction).put("strength", s.settings.strength.toDouble()).put("skip320", s.settings.skip320))
        put("jobs", JSONArray().apply {
            s.jobs.forEach { j ->
                put(JSONObject().put("id", j.songId).put("title", j.title).put("artist", j.artist).put("codec", j.codec)
                    .put("kbps", j.inKbps).put("status", j.status.name).put("progress", j.progress.toDouble())
                    .put("error", j.error?.name).put("detail", j.detail).put("out", j.outputId)
                    .put("name", j.outputName).put("at", j.finishedAt))
            }
        })
    }

    private fun parse(o: JSONObject): EnhancerState {
        val st = o.optJSONObject("settings")
        val arr = o.optJSONArray("jobs") ?: JSONArray()
        return EnhancerState(
            paused = o.optBoolean("paused"),
            settings = EnhanceSettings(
                noiseReduction = st?.optBoolean("nr", true) ?: true,
                strength = (st?.optDouble("strength", 0.5) ?: 0.5).toFloat(),
                skip320 = st?.optBoolean("skip320", true) ?: true,
            ),
            jobs = (0 until arr.length()).map { i ->
                val j = arr.getJSONObject(i)
                EnhanceJob(
                    songId = j.getLong("id"), title = j.optString("title"), artist = j.optString("artist"),
                    codec = j.optString("codec"), inKbps = j.optInt("kbps"),
                    status = runCatching { JobStatus.valueOf(j.optString("status")) }.getOrDefault(JobStatus.Pending),
                    progress = j.optDouble("progress", 0.0).toFloat(),
                    error = j.optString("error").takeIf { it.isNotBlank() && it != "null" }?.let { runCatching { EnhanceError.valueOf(it) }.getOrNull() },
                    detail = j.optString("detail").takeIf { it.isNotBlank() && it != "null" },
                    outputId = j.optLong("out"), outputName = j.optString("name").takeIf { it.isNotBlank() && it != "null" },
                    finishedAt = j.optLong("at"),
                )
            },
        )
    }
}
