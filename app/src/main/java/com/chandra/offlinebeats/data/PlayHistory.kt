package com.chandra.offlinebeats.data

import android.content.Context
import java.io.File

/** One play of a song, at [atMillis] (wall clock). */
data class PlayEvent(val songId: Long, val atMillis: Long)

/** Append-only log of plays used for the Stats screen. Kept on the device only. */
class PlayHistory(context: Context) {

    private val file = File(context.filesDir, "plays.log")

    fun load(): List<PlayEvent> = runCatching {
        if (!file.exists()) return emptyList()
        file.readLines().mapNotNull { line ->
            val parts = line.split(',')
            if (parts.size != 2) return@mapNotNull null
            val id = parts[0].toLongOrNull() ?: return@mapNotNull null
            val at = parts[1].toLongOrNull() ?: return@mapNotNull null
            PlayEvent(id, at)
        }
    }.getOrDefault(emptyList())

    fun append(event: PlayEvent) {
        runCatching { file.appendText("${event.songId},${event.atMillis}\n") }
    }

    fun clear() {
        file.delete()
    }
}

enum class StatsRange(val label: String, val title: String, val days: Long?) {
    Days30("30 days", "Past 30 Days", 30),
    Months6("6 Months", "Past 6 Months", 182),
    Year("1 Year", "Past Year", 365),
    Lifetime("Lifetime", "All Time", null),
}

data class RankedItem(val key: String, val title: String, val subtitle: String, val cover: Song?, val plays: Int, val songs: List<Song>)

/** Rank tracks, artists or albums by number of plays in [range]. */
object StatsCalculator {
    fun rank(
        events: List<PlayEvent>,
        songs: List<Song>,
        range: StatsRange,
        by: Int, // 0 tracks, 1 artists, 2 albums
        now: Long = System.currentTimeMillis(),
    ): List<RankedItem> {
        val from = range.days?.let { now - it * 24 * 60 * 60 * 1000 } ?: Long.MIN_VALUE
        val byId = songs.associateBy { it.id }
        val counts = events.asSequence()
            .filter { it.atMillis >= from }
            .mapNotNull { byId[it.songId] }
            .groupingBy { it.id }
            .eachCount()
        val played = counts.keys.mapNotNull { byId[it] }
        val items = when (by) {
            0 -> played.map { s -> RankedItem("t${s.id}", s.title, s.artist, s, counts[s.id] ?: 0, listOf(s)) }
            1 -> played.groupBy { it.artist }.map { (artist, list) ->
                RankedItem("a$artist", artist, "${list.size} songs played", list.first(), list.sumOf { counts[it.id] ?: 0 }, list)
            }
            else -> played.groupBy { it.albumId }.map { (_, list) ->
                RankedItem("l${list.first().albumId}", list.first().album, list.first().artist, list.first(), list.sumOf { counts[it.id] ?: 0 }, list)
            }
        }
        return items.sortedByDescending { it.plays }.take(50)
    }
}
