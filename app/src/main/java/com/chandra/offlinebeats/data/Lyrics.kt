package com.chandra.offlinebeats.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** Languages OfflineBeats speaks, for its interface and for song lyrics. */
enum class AppLanguage(val tag: String, val nativeName: String, val englishName: String) {
    English("en", "English", "English"),
    Telugu("te", "తెలుగు", "Telugu"),
    Hindi("hi", "हिन्दी", "Hindi"),
    Tamil("ta", "தமிழ்", "Tamil"),
    Kannada("kn", "ಕನ್ನಡ", "Kannada");

    /** Indic scripts need taller lines than Latin text. */
    val needsRoomyText: Boolean get() = this != English

    companion object {
        fun of(tag: String?): AppLanguage? = entries.firstOrNull { it.tag == tag }

        /** The app's chosen language, or the phone's if supported, else English. */
        fun resolve(chosenTag: String): AppLanguage = of(chosenTag) ?: of(Locale.getDefault().language) ?: English
    }
}

/** Lyrics shown for a song, plus every version available. */
data class SongLyrics(
    /** Language of [text]; null when it comes from the file's own tags. */
    val language: AppLanguage?,
    val text: String,
    /** Saved versions by language. */
    val saved: Map<AppLanguage, String>,
    /** Lyrics embedded in the audio file, if any. */
    val embedded: String?,
)

/**
 * Lyrics the user typed or imported, per song and language, in app-private storage.
 * Embedded lyrics in the audio files are never modified.
 */
class LyricsStore(context: Context) {
    private val file = File(context.filesDir, "lyrics.json")
    private var cache: MutableMap<Long, MutableMap<AppLanguage, String>>? = null

    @Synchronized
    private fun all(): MutableMap<Long, MutableMap<AppLanguage, String>> = cache ?: runCatching {
        val root = if (file.exists()) JSONObject(file.readText()) else JSONObject()
        val map = HashMap<Long, MutableMap<AppLanguage, String>>()
        root.keys().forEach { id ->
            val o = root.getJSONObject(id)
            map[id.toLong()] = o.keys().asSequence().mapNotNull { t -> AppLanguage.of(t)?.let { it to o.getString(t) } }.toMap(HashMap())
        }
        map
    }.getOrElse { HashMap() }.let { HashMap<Long, MutableMap<AppLanguage, String>>(it) }.also { cache = it }

    @Synchronized
    fun get(songId: Long): Map<AppLanguage, String> = all()[songId].orEmpty().toMap()

    /** Saves (or, with blank [text], removes) one language version. */
    @Synchronized
    fun put(songId: Long, language: AppLanguage, text: String) {
        val map = all()
        val clean = text.trim()
        if (clean.isEmpty()) {
            map[songId]?.remove(language)
            if (map[songId].isNullOrEmpty()) map.remove(songId)
        } else {
            map.getOrPut(songId) { HashMap() }[language] = clean
        }
        save(map)
    }

    @Synchronized
    private fun save(map: Map<Long, Map<AppLanguage, String>>) {
        val root = JSONObject()
        map.forEach { (id, langs) -> root.put(id.toString(), JSONObject().apply { langs.forEach { (l, t) -> put(l.tag, t) } }) }
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(root.toString())
        tmp.renameTo(file)
    }

    /** Picks what to show: saved lyrics in [preferred], then English, then the file's own, then any saved version. */
    fun resolve(context: Context, song: Song, preferred: AppLanguage): SongLyrics? {
        val saved = get(song.id)
        val embedded = LyricsReader.read(context, song)
        val pick = saved[preferred]?.let { preferred to it }
            ?: saved[AppLanguage.English]?.let { AppLanguage.English to it }
            ?: embedded?.let { null to it }
            ?: saved.entries.firstOrNull()?.let { it.key to it.value }
            ?: return null
        return SongLyrics(pick.first, pick.second, saved, embedded)
    }
}
