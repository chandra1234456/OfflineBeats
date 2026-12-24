package com.chandra.offlinebeats.ui

import com.chandra.offlinebeats.data.SongGroup

/** Bottom navigation tabs. */
enum class Tab { Home, Explore, Library }

/**
 * Screens pushed on top of the tabs. Screens with [fullScreen] = true cover the bottom bar and
 * mini player (player, menus, editors); the others show inside the app shell.
 */
sealed interface Route {
    val fullScreen: Boolean get() = false

    data class Group(val group: SongGroup) : Route
    data class PlaylistDetail(val id: Long) : Route
    data class FolderDetail(val id: Long) : Route
    data object Search : Route
    data object DeviceFolders : Route
    data object Podcasts : Route

    data object NowPlaying : Route { override val fullScreen = true }
    data object Queue : Route { override val fullScreen = true }
    data class SongMenu(val songId: Long, val playlistId: Long? = null) : Route { override val fullScreen = true }
    data class SongInfo(val songId: Long) : Route { override val fullScreen = true }
    data object SleepTimer : Route { override val fullScreen = true }
    data object PlaybackSpeed : Route { override val fullScreen = true }
    data object CarMode : Route { override val fullScreen = true }
    data class EditSongInfo(val songId: Long) : Route { override val fullScreen = true }
    data class AddToPlaylist(val songIds: List<Long>) : Route { override val fullScreen = true }
    data class PickSongs(val playlistId: Long) : Route { override val fullScreen = true }
    data class ReorderPlaylist(val playlistId: Long) : Route { override val fullScreen = true }
    data object Stats : Route { override val fullScreen = true }
    data object Equalizer : Route { override val fullScreen = true }
    data object Settings : Route { override val fullScreen = true }
    data object HiddenSongs : Route { override val fullScreen = true }

    /** Songpack export; preselected songs/playlists open straight on the review step. */
    /** [sendNearby]: go straight to the "send to a nearby phone" QR once the pack is made. */
    data class Export(
        val songIds: List<Long> = emptyList(),
        val playlistIds: List<Long> = emptyList(),
        val sendNearby: Boolean = false,
        /** Beta: send over this phone's private Wi-Fi hotspot instead. */
        val sendHotspot: Boolean = false,
    ) : Route {
        override val fullScreen = true
    }
    data object Import : Route { override val fullScreen = true }
    data class QrShare(val songId: Long? = null, val playlistId: Long? = null) : Route { override val fullScreen = true }
    data object QrScan : Route { override val fullScreen = true }
    data object NearbySend : Route { override val fullScreen = true }
    data object HotspotSend : Route { override val fullScreen = true }
    data class HotspotReceive(val code: String) : Route { override val fullScreen = true }
    data class Legal(val doc: LegalDoc) : Route { override val fullScreen = true }
    data object Licences : Route { override val fullScreen = true }
    data object Enhancer : Route { override val fullScreen = true }
    data object EnhancerPick : Route { override val fullScreen = true }
    data class EnhancerSong(val songId: Long) : Route { override val fullScreen = true }
    data object EnhancerSettings : Route { override val fullScreen = true }
    data class NearbyReceive(val invite: String) : Route { override val fullScreen = true }
    data class EditLyrics(val songId: Long) : Route { override val fullScreen = true }
    data class LyricImage(val songId: Long) : Route { override val fullScreen = true }
    data object Language : Route { override val fullScreen = true }
}

/** What screens can ask the shell to do. */
interface Navigator {
    fun push(route: Route)
    fun back()

    /** Closes full-screen overlays (player, menus) and opens [route] in the shell. */
    fun openInShell(route: Route)
    fun switchTab(tab: Tab)
}
