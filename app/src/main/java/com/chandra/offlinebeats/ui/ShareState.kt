package com.chandra.offlinebeats.ui

import com.chandra.offlinebeats.data.PackAnalysis
import com.chandra.offlinebeats.data.PackType
import com.chandra.offlinebeats.data.SongPack
import java.io.File

sealed interface ExportState {
    data object Idle : ExportState
    data class Working(val done: Int, val total: Int) : ExportState
    data class Ready(val file: File, val type: PackType, val songCount: Int, val playlistCount: Int, val includeAudio: Boolean = true) : ExportState
    data class Failed(val message: String) : ExportState
}

data class ImportSummary(
    val importedSongs: Int,
    /** Songs replaced by a new version ("Replace"). */
    val updatedSongs: Int,
    /** Duplicates skipped: the existing copy was used. */
    val reusedSongs: Int,
    val failed: List<Pair<String, String>>,
    val playlistsCreated: Int,
    val playlistsReplaced: Int,
    val playlistsSkipped: Int,
    val canUndo: Boolean,
    /** Set when the pack came from a phone-to-phone transfer: what happened to the received file. */
    val received: ReceivedCleanup? = null,
)

enum class ReceivedCleanup {
    /** Everything imported: the temporary package was deleted. */
    Removed,
    /** Everything imported, but the file couldn't be deleted (the import itself is fine). */
    RemoveFailed,
    /** Partial selection or some failures: kept so the user can import the rest or retry. */
    Kept,
}

sealed interface ImportState {
    data object Idle : ImportState
    data object Reading : ImportState
    class Ready(val pack: SongPack, val analysis: PackAnalysis) : ImportState
    data class Importing(val done: Int, val total: Int, val title: String) : ImportState
    data class Done(val summary: ImportSummary) : ImportState
    data class Failed(val message: String) : ImportState
}
