package com.chandra.offlinebeats.data

import android.content.Context
import androidx.core.content.edit

/** Small settings and lists kept in app-private storage on the device. */
class LocalStore(context: Context) {

    private val prefs = context.getSharedPreferences("offlinebeats", Context.MODE_PRIVATE)

    // Liked songs
    fun likedIds(): Set<Long> = longSet(KEY_LIKED)
    fun saveLiked(ids: Set<Long>) = saveLongSet(KEY_LIKED, ids)

    // Song info edited in the app (title / artist / album). The audio file itself is not changed.
    fun songEdits(): Map<Long, SongEdit> = runCatching {
        val o = org.json.JSONObject(prefs.getString("song_edits", "{}").orEmpty())
        o.keys().asSequence().mapNotNull { k ->
            val e = o.getJSONObject(k)
            k.toLongOrNull()?.let { it to SongEdit(e.optString("t"), e.optString("a"), e.optString("l")) }
        }.toMap()
    }.getOrDefault(emptyMap())

    fun saveSongEdits(edits: Map<Long, SongEdit>) {
        val o = org.json.JSONObject()
        edits.forEach { (id, e) -> o.put(id.toString(), org.json.JSONObject().put("t", e.title).put("a", e.artist).put("l", e.album)) }
        prefs.edit { putString("song_edits", o.toString()) }
    }

    // Hidden songs
    fun hiddenIds(): Set<Long> = longSet(KEY_HIDDEN)
    fun saveHidden(ids: Set<Long>) = saveLongSet(KEY_HIDDEN, ids)

    /** Most recent first. */
    fun recentIds(): List<Long> =
        prefs.getString(KEY_RECENT, "").orEmpty().split(',').mapNotNull(String::toLongOrNull)

    fun saveRecent(ids: List<Long>) = prefs.edit { putString(KEY_RECENT, ids.joinToString(",")) }

    // Profile & onboarding
    var profileName: String
        get() = prefs.getString(KEY_NAME, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_NAME, value) }

    var onboarded: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDED, false)
        set(value) = prefs.edit { putBoolean(KEY_ONBOARDED, value) }

    /** Ignore clips shorter than 10 seconds (ringtones, notification sounds). */
    var skipShortClips: Boolean
        get() = prefs.getBoolean(KEY_SKIP_SHORT, true)
        set(value) = prefs.edit { putBoolean(KEY_SKIP_SHORT, value) }

    /** Playback speed, 0.5–2.0 (1.0 = normal). Kept for the next session. */
    var playbackSpeed: Float
        get() = prefs.getFloat("playback_speed", 1f)
        set(value) = prefs.edit { putFloat("playback_speed", value) }

    /** 0 = follow system, 1 = light, 2 = dark (default: dark). */
    var themeMode: Int
        get() = prefs.getInt(KEY_THEME, 2)
        set(value) = prefs.edit { putInt(KEY_THEME, value) }

    var accent: Int
        get() = prefs.getInt("accent", 0)
        set(value) = prefs.edit { putInt("accent", value) }

    var font: Int
        get() = prefs.getInt("font", 0)
        set(value) = prefs.edit { putInt("font", value) }

    var textSize: Int
        get() = prefs.getInt("text_size", 1)
        set(value) = prefs.edit { putInt("text_size", value) }

    /** App language tag ("" = follow the phone). */
    var language: String
        get() = prefs.getString("language", "").orEmpty()
        set(value) = prefs.edit { putString("language", value) }

    // Equalizer
    var eqEnabled: Boolean
        get() = prefs.getBoolean(KEY_EQ_ON, false)
        set(value) = prefs.edit { putBoolean(KEY_EQ_ON, value) }

    /** -1 = custom band levels. */
    var eqPreset: Int
        get() = prefs.getInt(KEY_EQ_PRESET, -1)
        set(value) = prefs.edit { putInt(KEY_EQ_PRESET, value) }

    var eqBands: List<Int>
        get() = prefs.getString(KEY_EQ_BANDS, "").orEmpty().split(',').mapNotNull(String::toIntOrNull)
        set(value) = prefs.edit { putString(KEY_EQ_BANDS, value.joinToString(",")) }

    /** 0..1000 */
    var bassBoost: Int
        get() = prefs.getInt(KEY_BASS, 0)
        set(value) = prefs.edit { putInt(KEY_BASS, value) }

    /** 0..1000 */
    var virtualizer: Int
        get() = prefs.getInt(KEY_VIRT, 0)
        set(value) = prefs.edit { putInt(KEY_VIRT, value) }

    private fun longSet(key: String): Set<Long> =
        prefs.getStringSet(key, emptySet()).orEmpty().mapNotNull(String::toLongOrNull).toSet()

    private fun saveLongSet(key: String, ids: Set<Long>) =
        prefs.edit { putStringSet(key, ids.map(Long::toString).toSet()) }

    private companion object {
        const val KEY_LIKED = "liked_ids"
        const val KEY_HIDDEN = "hidden_ids"
        const val KEY_RECENT = "recent_ids"
        const val KEY_NAME = "profile_name"
        const val KEY_ONBOARDED = "onboarded"
        const val KEY_SKIP_SHORT = "skip_short"
        const val KEY_EQ_ON = "eq_enabled"
        const val KEY_EQ_PRESET = "eq_preset"
        const val KEY_EQ_BANDS = "eq_bands"
        const val KEY_BASS = "bass_boost"
        const val KEY_VIRT = "virtualizer"
        const val KEY_THEME = "theme_mode"
    }
}

/** Title, artist and album the user typed for a song; shown instead of the file's tags. */
data class SongEdit(val title: String, val artist: String, val album: String)
