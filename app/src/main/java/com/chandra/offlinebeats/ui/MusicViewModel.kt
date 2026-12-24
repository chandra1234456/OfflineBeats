package com.chandra.offlinebeats.ui

import com.chandra.offlinebeats.data.HotspotInvite
import com.chandra.offlinebeats.data.HotspotState
import com.chandra.offlinebeats.data.HotspotTransfer
import com.chandra.offlinebeats.data.SongEdit
import com.chandra.offlinebeats.enhancer.EnhanceSettings
import com.chandra.offlinebeats.enhancer.EnhancerQueue
import com.chandra.offlinebeats.enhancer.EnhancerState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import com.chandra.offlinebeats.data.NearbyTransfer
import com.chandra.offlinebeats.data.ReceivedPack
import com.chandra.offlinebeats.data.TransferInbox
import com.chandra.offlinebeats.data.TransferInvite
import com.chandra.offlinebeats.data.TransferState
import android.app.Application
import android.content.ComponentName
import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.chandra.offlinebeats.MainActivity
import com.chandra.offlinebeats.R
import com.chandra.offlinebeats.data.GroupKind
import com.chandra.offlinebeats.data.LocalStore
import com.chandra.offlinebeats.data.MusicRepository
import com.chandra.offlinebeats.data.PlayEvent
import com.chandra.offlinebeats.data.PlayHistory
import com.chandra.offlinebeats.data.Playlist
import com.chandra.offlinebeats.data.PlaylistData
import com.chandra.offlinebeats.data.PlaylistFolder
import com.chandra.offlinebeats.data.PlaylistStore
import com.chandra.offlinebeats.data.Song
import com.chandra.offlinebeats.data.SongGroup
import com.chandra.offlinebeats.data.AppLanguage
import com.chandra.offlinebeats.data.ImportJournal
import com.chandra.offlinebeats.data.LyricsStore
import com.chandra.offlinebeats.data.SongLyrics
import com.chandra.offlinebeats.data.ImportJournalStore
import com.chandra.offlinebeats.data.ImportRequest
import com.chandra.offlinebeats.data.PackType
import com.chandra.offlinebeats.data.PlaylistPlan
import com.chandra.offlinebeats.data.SongPackException
import com.chandra.offlinebeats.data.SongPackFormat
import com.chandra.offlinebeats.data.SongPackImporter
import com.chandra.offlinebeats.data.SongPackReader
import com.chandra.offlinebeats.data.SongPackWriter
import com.chandra.offlinebeats.playback.PlaybackService
import com.chandra.offlinebeats.ui.theme.AccentPalette
import com.chandra.offlinebeats.ui.theme.AppFont
import com.chandra.offlinebeats.ui.theme.Appearance
import com.chandra.offlinebeats.ui.theme.TextSize
import com.chandra.offlinebeats.ui.theme.ThemeMode
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PlayerUiState(
    val currentSongId: Long? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    /** Localized by the view model (e.g. "your library"). */
    val playingFromKind: String = "",
    /** Localized by the view model (e.g. "All songs"). */
    val playingFromTitle: String = "",
    /** Playlist the queue was started from, so a song can be removed from it. */
    val playingFromPlaylistId: Long? = null,
    /** Wall-clock time when the sleep timer pauses playback, or null. */
    val sleepAtMillis: Long? = null,
    val sleepAtEndOfTrack: Boolean = false,
    /** Length of the running timer, to mark the chosen option and draw progress. */
    val sleepTotalSeconds: Int? = null,
    /** Playback speed (1.0 = normal). */
    val speed: Float = 1f,
)

/** One entry of the play queue; [index] is its position in the player's playlist. */
data class QueueEntry(val index: Int, val song: Song, val queued: Boolean)

data class QueueState(
    val nowPlaying: Song? = null,
    /** Songs added with "Add to queue", in play order. */
    val queued: List<QueueEntry> = emptyList(),
    /** The rest of the album / playlist that was playing. */
    val upNext: List<QueueEntry> = emptyList(),
)

class MusicViewModel(private val app: Application) : AndroidViewModel(app) {

    private val store = LocalStore(app)

    // The application context follows the phone's language, not the app's: every user-visible
    // string the view model (or the data layer it calls) produces goes through this context.
    private var localizedCache: Pair<String, Context>? = null

    private fun ctx(): Context {
        val tag = store.language
        localizedCache?.let { (t, c) -> if (t == tag) return c }
        return MainActivity.localized(getApplication(), tag).also { localizedCache = tag to it }
    }

    private fun str(@StringRes id: Int, vararg args: Any): String = ctx().getString(id, *args)

    private fun plural(@PluralsRes id: Int, count: Int): String = ctx().resources.getQuantityString(id, count, count)

    private val repository: MusicRepository get() = MusicRepository(ctx())
    private val playlistStore = PlaylistStore(app)
    private val history = PlayHistory(app)

    // ---- Profile & onboarding -------------------------------------------------------------

    private val _profileName = MutableStateFlow(store.profileName)
    val profileName: StateFlow<String> = _profileName.asStateFlow()

    private val _onboarded = MutableStateFlow(store.onboarded)
    val onboarded: StateFlow<Boolean> = _onboarded.asStateFlow()

    fun finishOnboarding(name: String) {
        setProfileName(name)
        store.onboarded = true
        _onboarded.value = true
    }

    fun setProfileName(name: String) {
        val clean = name.trim().take(40)
        store.profileName = clean
        _profileName.value = clean
    }

    private val _appearance = MutableStateFlow(
        Appearance(
            mode = ThemeMode.entries.getOrElse(store.themeMode) { ThemeMode.Dark },
            accent = AccentPalette.entries.getOrElse(store.accent) { AccentPalette.Teal },
            font = AppFont.entries.getOrElse(store.font) { AppFont.Modern },
            textSize = TextSize.entries.getOrElse(store.textSize) { TextSize.Default },
        )
    )
    val appearance: StateFlow<Appearance> = _appearance.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        store.themeMode = mode.ordinal
        _appearance.update { it.copy(mode = mode) }
    }

    fun setAccent(accent: AccentPalette) {
        store.accent = accent.ordinal
        _appearance.update { it.copy(accent = accent) }
    }

    fun setFont(font: AppFont) {
        store.font = font.ordinal
        _appearance.update { it.copy(font = font) }
    }

    fun setTextSize(size: TextSize) {
        store.textSize = size.ordinal
        _appearance.update { it.copy(textSize = size) }
    }

    // ---- Language & lyrics -------------------------------------------------------------------

    private val _languageTag = MutableStateFlow(store.language)

    /** "" follows the phone. */
    val languageTag: StateFlow<String> = _languageTag.asStateFlow()

    /** Saves the app language; the activity restarts itself to apply it. */
    fun setLanguage(tag: String) {
        store.language = tag
        _languageTag.value = tag
        // Placeholders such as "Unknown artist" come from the scan, and "Playing from" from play().
        _player.update { it.copy(playingFromKind = playingFromKind(playingFrom), playingFromTitle = playingFromTitle(playingFrom)) }
        if (_hasScanned.value) scanLibrary()
    }

    private val lyricsStore = LyricsStore(app)
    private val _lyricsVersion = MutableStateFlow(0)

    /** Bumped whenever saved lyrics change, so screens reload them. */
    val lyricsVersion: StateFlow<Int> = _lyricsVersion.asStateFlow()

    suspend fun lyricsFor(song: Song, preferred: AppLanguage): SongLyrics? =
        withContext(Dispatchers.IO) { lyricsStore.resolve(getApplication(), song, preferred) }

    fun savedLyrics(songId: Long): Map<AppLanguage, String> = lyricsStore.get(songId)

    suspend fun embeddedLyrics(song: Song): String? =
        withContext(Dispatchers.IO) { com.chandra.offlinebeats.data.LyricsReader.read(getApplication(), song) }

    fun saveLyrics(songId: Long, language: AppLanguage, text: String) {
        viewModelScope.launch(Dispatchers.IO) {
            lyricsStore.put(songId, language, text)
            _lyricsVersion.update { it + 1 }
        }
    }

    private val _skipShortClips = MutableStateFlow(store.skipShortClips)
    val skipShortClips: StateFlow<Boolean> = _skipShortClips.asStateFlow()

    fun setSkipShortClips(skip: Boolean) {
        store.skipShortClips = skip
        _skipShortClips.value = skip
        scanLibrary()
    }

    // ---- Library ----------------------------------------------------------------------------

    private val _allSongs = MutableStateFlow<List<Song>>(emptyList())

    /** Every audio file found, hidden ones included (for matching shared songs). */
    val deviceSongs: StateFlow<List<Song>> = _allSongs.asStateFlow()

    private val _hidden = MutableStateFlow(store.hiddenIds())
    val hidden: StateFlow<Set<Long>> = _hidden.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _hasScanned = MutableStateFlow(false)
    val hasScanned: StateFlow<Boolean> = _hasScanned.asStateFlow()

    /** Everything visible (not hidden): music and podcasts. */
    private val visible: StateFlow<List<Song>> = combine(_allSongs, _hidden) { all, hidden ->
        all.filter { it.id !in hidden }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Music only. */
    val songs: StateFlow<List<Song>> = visible.map { list -> list.filterNot { it.isPodcast } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val hiddenSongs: StateFlow<List<Song>> = combine(_allSongs, _hidden) { all, hidden ->
        all.filter { it.id in hidden }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _liked = MutableStateFlow(store.likedIds())
    val liked: StateFlow<Set<Long>> = _liked.asStateFlow()

    private val _recentIds = MutableStateFlow(store.recentIds())

    val searchResults: StateFlow<List<Song>> = combine(visible, _query) { songs, q ->
        val term = q.trim()
        if (term.isEmpty()) emptyList() else songs.filter {
            it.title.contains(term, true) || it.artist.contains(term, true) ||
                it.album.contains(term, true) || it.folder.contains(term, true) || it.genre.contains(term, true)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val albums: StateFlow<List<SongGroup>> = songs.map { songs ->
        songs.groupBy { it.albumId }.map { (id, list) ->
            SongGroup("album:$id", list.first().album, list.first().artist, list, GroupKind.Album)
        }.sortedBy { it.title.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val artists: StateFlow<List<SongGroup>> = combine(songs, _languageTag) { songs, _ ->
        songs.groupBy { it.artist }.map { (name, list) ->
            val albumCount = list.distinctBy { it.albumId }.size
            SongGroup(
                "artist:$name", name,
                "${plural(R.plurals.core_songs_count, list.size)} · ${plural(R.plurals.core_albums_count, albumCount)}",
                list.sortedWith(compareBy({ it.album.lowercase() }, { it.title.lowercase() })),
                GroupKind.Artist,
            )
        }.sortedBy { it.title.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Device folders the files are stored in. */
    val deviceFolders: StateFlow<List<SongGroup>> = combine(visible, _languageTag) { songs, _ ->
        songs.groupBy { it.folder }.map { (path, list) ->
            SongGroup("folder:$path", path.substringAfterLast('/'), "${plural(R.plurals.core_songs_count, list.size)} · $path", list, GroupKind.Folder)
        }.sortedBy { it.title.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val genres: StateFlow<List<SongGroup>> = combine(songs, _languageTag) { songs, _ ->
        songs.filter { it.genre.isNotBlank() }
            .groupBy { it.genre.trim().replaceFirstChar(Char::uppercase) }
            .map { (genre, list) -> SongGroup("genre:$genre", genre, plural(R.plurals.core_songs_count, list.size), list, GroupKind.Genre) }
            .sortedByDescending { it.songs.size }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Podcasts & audiobooks grouped by show (album tag). */
    val shows: StateFlow<List<SongGroup>> = combine(visible, _languageTag) { list, _ ->
        list.filter { it.isPodcast }.groupBy { it.album }.map { (show, eps) ->
            SongGroup(
                "show:$show", show, "${plural(R.plurals.core_episodes_count, eps.size)} · ${eps.first().artist}",
                eps.sortedByDescending { it.dateAdded }, GroupKind.Show,
            )
        }.sortedBy { it.title.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val likedGroup: StateFlow<SongGroup> = combine(visible, _liked, _languageTag) { songs, liked, _ ->
        val list = songs.filter { it.id in liked }
        SongGroup("liked", str(R.string.core_liked_songs), plural(R.plurals.core_songs_count, list.size), list, GroupKind.Liked)
    }.stateIn(
        viewModelScope, SharingStarted.Eagerly,
        SongGroup("liked", str(R.string.core_liked_songs), plural(R.plurals.core_songs_count, 0), emptyList(), GroupKind.Liked),
    )

    val recent: StateFlow<List<Song>> = combine(visible, _recentIds) { songs, ids ->
        val byId = songs.associateBy { it.id }
        ids.mapNotNull { byId[it] }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recentlyAdded: StateFlow<List<Song>> = songs.map { songs ->
        songs.sortedByDescending { it.dateAdded }.take(20)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val mixes: StateFlow<List<SongGroup>> = combine(songs, _languageTag) { songs, _ ->
        if (songs.isEmpty()) return@combine emptyList<SongGroup>()
        val unknownArtist = str(R.string.core_unknown_artist)
        val byArtist = songs.groupBy { it.artist }
            .filterKeys { it != unknownArtist }
            .entries.sortedByDescending { it.value.size }
            .take(5)
            .map { (artist, list) ->
                SongGroup("mix:$artist", str(R.string.core_artist_mix, artist), plural(R.plurals.core_songs_count, list.size), list.shuffled(), GroupKind.Mix)
            }
        listOf(SongGroup("mix:all", str(R.string.core_shuffle_mix), plural(R.plurals.core_all_songs_count, songs.size), songs.shuffled(), GroupKind.Mix)) + byArtist
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // ---- Play history & stats ---------------------------------------------------------------

    private val _plays = MutableStateFlow<List<PlayEvent>>(emptyList())
    val plays: StateFlow<List<PlayEvent>> = _plays.asStateFlow()

    val mostPlayed: StateFlow<SongGroup> = combine(visible, _plays, _languageTag) { songs, plays, _ ->
        val counts = plays.groupingBy { it.songId }.eachCount()
        val list = songs.filter { (counts[it.id] ?: 0) > 0 }.sortedByDescending { counts[it.id] ?: 0 }.take(50)
        SongGroup("most", str(R.string.core_most_played), plural(R.plurals.core_songs_count, list.size), list, GroupKind.MostPlayed)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SongGroup("most", str(R.string.core_most_played), "", emptyList(), GroupKind.MostPlayed))

    fun clearHistory() {
        _plays.value = emptyList()
        _recentIds.value = emptyList()
        viewModelScope.launch(Dispatchers.IO) {
            history.clear()
            store.saveRecent(emptyList())
        }
    }

    // ---- Playlists & folders ----------------------------------------------------------------

    private val _playlistData = MutableStateFlow(PlaylistData())
    val playlistData: StateFlow<PlaylistData> = _playlistData.asStateFlow()

    fun playlistGroup(playlist: Playlist, all: List<Song> = visible.value): SongGroup {
        val byId = all.associateBy { it.id }
        val list = playlist.songIds.mapNotNull { byId[it] }
        return SongGroup("playlist:${playlist.id}", playlist.name, plural(R.plurals.core_songs_count, list.size), list, GroupKind.Playlist, playlist.id)
    }

    fun createPlaylist(name: String, folderId: Long? = null, songIds: List<Long> = emptyList()): Long {
        val now = System.currentTimeMillis()
        val id = now
        val playlist = Playlist(id, name.trim().ifBlank { str(R.string.core_my_playlist) }, songIds.distinct(), folderId, now, now)
        updatePlaylists { it.copy(playlists = it.playlists + playlist) }
        return id
    }

    fun renamePlaylist(id: Long, name: String) = updatePlaylist(id) { it.copy(name = name.trim().ifBlank { it.name }) }

    fun deletePlaylist(id: Long) = updatePlaylists { d -> d.copy(playlists = d.playlists.filterNot { it.id == id }) }

    fun movePlaylistToFolder(id: Long, folderId: Long?) = updatePlaylist(id) { it.copy(folderId = folderId) }

    fun addToPlaylist(id: Long, songIds: List<Long>) = updatePlaylist(id) { p ->
        p.copy(songIds = (p.songIds + songIds.filterNot { it in p.songIds }))
    }

    /** Moves one song inside a playlist (Reorder screen). */
    fun movePlaylistSong(id: Long, from: Int, to: Int) = updatePlaylist(id) { p ->
        if (from !in p.songIds.indices || to !in p.songIds.indices || from == to) p
        else p.copy(songIds = p.songIds.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun removeFromPlaylist(id: Long, songId: Long) = updatePlaylist(id) { p -> p.copy(songIds = p.songIds - songId) }

    fun createFolder(name: String): Long {
        val now = System.currentTimeMillis()
        updatePlaylists { it.copy(folders = it.folders + PlaylistFolder(now, name.trim().ifBlank { str(R.string.core_new_folder) }, now)) }
        return now
    }

    fun renameFolder(id: Long, name: String) = updatePlaylists { d ->
        d.copy(folders = d.folders.map { if (it.id == id) it.copy(name = name.trim().ifBlank { it.name }) else it })
    }

    /** Deletes the folder; its playlists move back to the top level. */
    fun deleteFolder(id: Long) = updatePlaylists { d ->
        d.copy(
            folders = d.folders.filterNot { it.id == id },
            playlists = d.playlists.map { if (it.folderId == id) it.copy(folderId = null) else it },
        )
    }

    private fun updatePlaylist(id: Long, change: (Playlist) -> Playlist) = updatePlaylists { d ->
        d.copy(playlists = d.playlists.map { if (it.id == id) change(it).copy(updatedAt = System.currentTimeMillis()) else it })
    }

    private fun updatePlaylists(change: (PlaylistData) -> PlaylistData) {
        val next = change(_playlistData.value)
        _playlistData.value = next
        viewModelScope.launch(Dispatchers.IO) { playlistStore.save(next) }
    }

    // ---- Songpack export & import ----------------------------------------------------------

    private val _export = MutableStateFlow<ExportState>(ExportState.Idle)
    val exportState: StateFlow<ExportState> = _export.asStateFlow()

    private val _import = MutableStateFlow<ImportState>(ImportState.Idle)
    val importState: StateFlow<ImportState> = _import.asStateFlow()

    private val importer: SongPackImporter get() = SongPackImporter(ctx())

    /** Songs that can be exported: everything visible, music and podcasts. */
    val exportableSongs: StateFlow<List<Song>> get() = visible

    /**
     * Builds a .songpack from the chosen songs and playlists. Songs of chosen playlists are
     * included automatically so the playlists work after import.
     */
    fun exportPack(songIds: Set<Long>, playlistIds: Set<Long>, fileName: String, includeAudio: Boolean = true) {
        if (_export.value is ExportState.Working) return
        val all = visible.value
        val data = _playlistData.value
        val playlists = data.playlists.filter { it.id in playlistIds }
        val byId = all.associateBy { it.id }
        val ids = LinkedHashSet<Long>().apply {
            all.filter { it.id in songIds }.forEach { add(it.id) }
            playlists.forEach { p -> p.songIds.filter { it in byId }.forEach { add(it) } }
        }
        val songs = ids.mapNotNull(byId::get)
        if (songs.isEmpty() && playlists.isEmpty()) return
        val whole = all.isNotEmpty() && data.playlists.isNotEmpty() &&
            songIds.containsAll(all.map { it.id }) && playlistIds.containsAll(data.playlists.map { it.id })
        val type = PackType.forSelection(songs.size, playlists.size, whole)
        val safeName = fileName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "OfflineBeats" }
        val out = java.io.File(java.io.File(getApplication<Application>().cacheDir, "exports").apply {
            listFiles()?.forEach { it.delete() }
        }, "$safeName.${SongPackFormat.EXTENSION}")

        _export.value = ExportState.Working(0, songs.size)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    SongPackWriter.write(
                        ctx(), out, type, songs, _liked.value, playlists, data.folders,
                        lyricsOf = lyricsStore::get,
                        includeAudio = includeAudio,
                    ) { done, total -> _export.value = ExportState.Working(done, total) }
                }
            }
            _export.value = result.fold(
                onSuccess = { ExportState.Ready(out, type, songs.size, playlists.size, includeAudio) },
                onFailure = { out.delete(); ExportState.Failed(it.message ?: str(R.string.core_export_failed)) },
            )
        }
    }

    fun resetExport() {
        if (_export.value !is ExportState.Working) _export.value = ExportState.Idle
    }

    // ---- Phone-to-phone transfer (Nearby Connections) ---------------------------------------

    private val inbox = TransferInbox(app)
    private val _received = MutableStateFlow<List<ReceivedPack>>(emptyList())

    /** Packs received from another phone that haven't been imported yet. */
    val receivedPacks: StateFlow<List<ReceivedPack>> = _received.asStateFlow()

    val transfer = NearbyTransfer(app, viewModelScope, inbox)
    val transferState: StateFlow<TransferState> get() = transfer.state

    private fun refreshInbox() {
        viewModelScope.launch(Dispatchers.IO) { _received.value = inbox.list() }
    }

    // ---- Fast transfer over a private Wi-Fi hotspot (beta) ----

    val hotspot = HotspotTransfer(app, viewModelScope, inbox)
    val hotspotState: StateFlow<HotspotState> get() = hotspot.state

    /** Offers the export that's ready over this phone's private hotspot. */
    fun startHotspotSending() {
        val ready = _export.value as? ExportState.Ready ?: return
        hotspot.startSending(ready.file, ready.songCount, ready.playlistCount, ready.includeAudio, deviceName())
    }

    fun startHotspotReceiving(invite: HotspotInvite) = hotspot.startReceiving(invite)

    fun stopHotspot() = hotspot.stop()

    private fun deviceName(): String = _profileName.value.ifBlank { android.os.Build.MODEL ?: "Android" }

    /** Offers the export that's ready to a nearby phone through a QR code. */
    fun startSending() {
        val ready = _export.value as? ExportState.Ready ?: return
        transfer.startSending(ready.file, ready.songCount, ready.playlistCount, ready.includeAudio, deviceName())
    }

    fun startReceiving(invite: TransferInvite) = transfer.startReceiving(invite, deviceName())

    fun answerTransfer(allow: Boolean) = transfer.answer(allow)

    fun stopTransfer() = transfer.stop()

    /** The received pack being imported, if the import came from the transfer inbox. */
    private var importSource: ReceivedPack? = null

    /** Opens a received pack in the normal import preview. Nothing is imported until the user confirms. */
    fun openReceived(pack: ReceivedPack) {
        openPack(android.net.Uri.fromFile(pack.file))
        importSource = pack
    }

    /** Deletes a received pack from the app's transfer folder (never anything else). */
    fun deleteReceived(pack: ReceivedPack) {
        viewModelScope.launch(Dispatchers.IO) {
            inbox.delete(pack.file)
            if (importSource?.file == pack.file) importSource = null
            _received.value = inbox.list()
        }
    }

    /** Opens a shared .songpack (or a single audio file) and checks it against the library. */
    fun openPack(uri: android.net.Uri) {
        if (_import.value is ImportState.Importing) return
        importSource = null
        _import.value = ImportState.Reading
        viewModelScope.launch {
            _import.value = withContext(Dispatchers.IO) {
                try {
                    val pack = SongPackReader.open(ctx(), uri)
                    // Duplicate checks need the device library.
                    _hasScanned.first { it }
                    _isScanning.first { !it }
                    ImportState.Ready(pack, importer.analyze(pack, _allSongs.value, _playlistData.value))
                } catch (e: SongPackException) {
                    ImportState.Failed(e.message ?: str(R.string.core_read_failed))
                } catch (e: Exception) {
                    ImportState.Failed(str(R.string.core_read_failed))
                }
            }
        }
    }

    private val journalStore = ImportJournalStore(app)
    private val _lastImport = MutableStateFlow<ImportJournal?>(null)

    /** The last import, while it can still be undone. */
    val lastImport: StateFlow<ImportJournal?> = _lastImport.asStateFlow()

    fun runImport(request: ImportRequest) {
        val ready = _import.value as? ImportState.Ready ?: return
        _import.value = ImportState.Importing(0, 0, "")
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    importer.import(ready.pack, ready.analysis, request) { done, total, title ->
                        _import.value = ImportState.Importing(done, total, title)
                    }
                }
            }.getOrElse {
                _import.value = ImportState.Failed(it.message ?: str(R.string.core_import_stopped))
                return@launch
            }

            // Playlists, likes and hidden songs: one save each, after every song is in place.
            val changes = applyPlaylistPlans(outcome.playlistPlans, outcome.replacements)
            val likedBefore = _liked.value
            val likedAdded = (outcome.likedIds +
                outcome.replacements.filterKeys { it in likedBefore }.values) - likedBefore
            if (likedAdded.isNotEmpty()) {
                val next = likedBefore + likedAdded
                _liked.value = next
                withContext(Dispatchers.IO) { store.saveLiked(next) }
            }
            // "Replace": the old version is hidden (still on the phone, and restorable), never deleted.
            val hiddenAdded = outcome.replacements.keys - _hidden.value
            if (hiddenAdded.isNotEmpty()) {
                val next = _hidden.value + hiddenAdded
                _hidden.value = next
                withContext(Dispatchers.IO) { store.saveHidden(next) }
            }

            // Lyrics: add languages a song doesn't have yet; never overwrite the user's own.
            val lyricsAdded = withContext(Dispatchers.IO) {
                outcome.lyricsBySongId.mapNotNull { (id, byTag) ->
                    val existing = lyricsStore.get(id)
                    val added = byTag.mapNotNull { (tag, text) ->
                        val lang = AppLanguage.of(tag) ?: return@mapNotNull null
                        if (lang in existing) null else { lyricsStore.put(id, lang, text); tag }
                    }
                    if (added.isEmpty()) null else id to added
                }.toMap()
            }
            if (lyricsAdded.isNotEmpty()) _lyricsVersion.update { it + 1 }

            val journal = ImportJournal(
                time = System.currentTimeMillis(),
                label = ready.pack.sourceName ?: str(ready.pack.type.labelRes),
                insertedSongIds = outcome.insertedIds,
                createdPlaylistIds = changes.createdPlaylistIds,
                createdFolderIds = changes.createdFolderIds,
                previousPlaylistSongs = changes.previousSongs,
                likedAdded = likedAdded,
                hiddenAdded = hiddenAdded,
                lyricsAdded = lyricsAdded,
            )
            val changedSomething = journal.lyricsAdded.isNotEmpty() || journal.insertedSongIds.isNotEmpty() || journal.createdPlaylistIds.isNotEmpty() ||
                journal.previousPlaylistSongs.isNotEmpty() || journal.likedAdded.isNotEmpty()
            if (changedSomething) {
                withContext(Dispatchers.IO) { journalStore.save(journal) }
                _lastImport.value = journal
            }
            reloadSongs()

            // A pack from the transfer inbox is deleted only when everything in it was imported without
            // errors; after a partial selection or a failure it stays so the user can come back to it.
            val source = importSource
            val received = if (source == null) null else {
                val everything = request.songKeys.containsAll(ready.pack.songs.map { it.key }) &&
                    request.playlistKeys.containsAll(ready.pack.playlists.map { it.key })
                if (everything && outcome.failed.isEmpty()) {
                    val deleted = withContext(Dispatchers.IO) { runCatching { inbox.delete(source.file) }.getOrDefault(false) }
                    if (deleted) importSource = null
                    if (deleted) ReceivedCleanup.Removed else ReceivedCleanup.RemoveFailed
                } else ReceivedCleanup.Kept
            }
            if (source != null) refreshInbox()
            _import.value = ImportState.Done(
                ImportSummary(
                    importedSongs = outcome.importedSongs,
                    updatedSongs = outcome.replacements.size,
                    reusedSongs = outcome.reusedSongs,
                    failed = outcome.failed,
                    playlistsCreated = changes.created,
                    playlistsReplaced = changes.replaced,
                    playlistsSkipped = outcome.skippedPlaylists,
                    canUndo = changedSomething,
                    received = received,
                )
            )
        }
    }

    /** Deletes the received pack the last import came from (the user chose to, after a partial import). */
    fun deleteImportSource() {
        importSource?.let(::deleteReceived)
        val done = _import.value as? ImportState.Done ?: return
        _import.value = done.copy(summary = done.summary.copy(received = ReceivedCleanup.Removed))
    }

    fun closeImport() {
        if (_import.value is ImportState.Importing) return
        importSource = null
        _import.value = ImportState.Idle
        viewModelScope.launch(Dispatchers.IO) {
            java.io.File(getApplication<Application>().cacheDir, "imports").listFiles()?.forEach { it.delete() }
        }
    }

    private val _undo = MutableStateFlow<String?>(null)

    /** Result message of the last undo, for a one-off notice. */
    val undoMessage: StateFlow<String?> = _undo.asStateFlow()

    fun clearUndoMessage() {
        _undo.value = null
    }

    /**
     * Reverses the last import: removes the song files it added, the playlists and folders it created,
     * restores playlists it changed, and takes back likes and hidden flags it set. Nothing else is touched.
     */
    fun undoLastImport() {
        val j = _lastImport.value ?: return
        viewModelScope.launch {
            val notRemoved = withContext(Dispatchers.IO) { journalStore.deleteImportedSongs(j.insertedSongIds) }
            updatePlaylists { d ->
                val playlists = d.playlists
                    .filterNot { it.id in j.createdPlaylistIds }
                    .map { p -> j.previousPlaylistSongs[p.id]?.let { p.copy(songIds = it) } ?: p }
                val folders = d.folders.filterNot { f -> f.id in j.createdFolderIds && playlists.none { it.folderId == f.id } }
                d.copy(playlists = playlists, folders = folders)
            }
            if (j.likedAdded.isNotEmpty()) {
                val next = _liked.value - j.likedAdded
                _liked.value = next
                withContext(Dispatchers.IO) { store.saveLiked(next) }
            }
            if (j.hiddenAdded.isNotEmpty()) {
                val next = _hidden.value - j.hiddenAdded
                _hidden.value = next
                withContext(Dispatchers.IO) { store.saveHidden(next) }
            }
            if (j.lyricsAdded.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    j.lyricsAdded.forEach { (id, tags) -> tags.mapNotNull(AppLanguage::of).forEach { lyricsStore.put(id, it, "") } }
                }
                _lyricsVersion.update { it + 1 }
            }
            withContext(Dispatchers.IO) { journalStore.clear() }
            _lastImport.value = null
            reloadSongs()
            _undo.value = if (notRemoved == 0) str(R.string.core_import_undone) else
                plural(R.plurals.core_import_undone_partial, notRemoved)
        }
    }

    private class PlaylistChanges(
        val created: Int,
        val replaced: Int,
        val createdPlaylistIds: List<Long>,
        val createdFolderIds: List<Long>,
        val previousSongs: Map<Long, List<Long>>,
    )

    /**
     * Writes imported playlists in one save, and points existing playlists at replacement songs.
     * Replacing a playlist keeps its id, folder and creation date.
     */
    private suspend fun applyPlaylistPlans(plans: List<PlaylistPlan>, replacements: Map<Long, Long>): PlaylistChanges {
        val now = System.currentTimeMillis()
        val current = _playlistData.value
        var nextId = maxOf(now, (current.playlists.maxOfOrNull { it.id } ?: 0) + 1,
            (current.folders.maxOfOrNull { it.id } ?: 0) + 1)
        val folders = current.folders.toMutableList()
        val previous = LinkedHashMap<Long, List<Long>>()
        val createdIds = mutableListOf<Long>()
        val createdFolders = mutableListOf<Long>()
        var replaced = 0

        // Existing playlists follow a replaced song to its new version.
        val playlists = current.playlists.map { p ->
            if (replacements.isNotEmpty() && p.songIds.any { it in replacements }) {
                previous[p.id] = p.songIds
                p.copy(songIds = p.songIds.map { replacements[it] ?: it }.distinct(), updatedAt = now)
            } else p
        }.toMutableList()
        val usedNames = playlists.map { it.name.lowercase() }.toMutableSet()

        fun folderId(name: String?): Long? {
            if (name.isNullOrBlank()) return null
            folders.firstOrNull { it.name.equals(name, ignoreCase = true) }?.let { return it.id }
            val f = PlaylistFolder(nextId++, name, now)
            folders += f
            createdFolders += f.id
            return f.id
        }

        plans.forEach { plan ->
            val target = plan.replaceId?.let { id -> playlists.indexOfFirst { it.id == id } } ?: -1
            if (target >= 0) {
                previous.putIfAbsent(playlists[target].id, current.playlists.first { it.id == playlists[target].id }.songIds)
                playlists[target] = playlists[target].copy(songIds = plan.songIds, updatedAt = now)
                replaced++
            } else {
                var name = plan.name
                if (name.lowercase() in usedNames) {
                    var n = 2
                    while ("${plan.name} ($n)".lowercase() in usedNames) n++
                    name = "${plan.name} ($n)"
                }
                usedNames += name.lowercase()
                val id = nextId++
                playlists += Playlist(id, name, plan.songIds, folderId(plan.folder), plan.createdAt.takeIf { it > 0 } ?: now, now)
                createdIds += id
            }
        }
        if (createdIds.isNotEmpty() || previous.isNotEmpty()) {
            val next = current.copy(playlists = playlists, folders = folders)
            _playlistData.value = next
            withContext(Dispatchers.IO) { playlistStore.save(next) }
        }
        return PlaylistChanges(createdIds.size, replaced, createdIds, createdFolders, previous)
    }

    private suspend fun reloadSongs() {
        _isScanning.first { !it }
        _isScanning.value = true
        val min = if (store.skipShortClips) 10_000L else 0L
        _allSongs.value = withContext(Dispatchers.IO) {
            runCatching { withEdits(repository.loadSongs(min)) }.getOrDefault(_allSongs.value)
        }
        _isScanning.value = false
        _hasScanned.value = true
    }

    // ---- Player ------------------------------------------------------------------------------

    private val _player = MutableStateFlow(PlayerUiState(playingFromKind = playingFromKind(null), playingFromTitle = playingFromTitle(null)))
    val player: StateFlow<PlayerUiState> = _player.asStateFlow()

    private val _queue = MutableStateFlow(QueueState())
    val queue: StateFlow<QueueState> = _queue.asStateFlow()

    /** Group the queue was started from; its labels are rebuilt when the language changes. */
    private var playingFrom: SongGroup? = null

    private fun playingFromKind(from: SongGroup?): String = str((from?.kind ?: GroupKind.Library).labelRes)

    private fun playingFromTitle(from: SongGroup?): String = when {
        from == null -> str(R.string.core_all_songs)
        from.key == "liked" -> str(R.string.core_liked_songs)
        from.key == "most" -> str(R.string.core_most_played)
        from.key == "mix:all" -> str(R.string.core_shuffle_mix)
        from.key.startsWith("mix:") -> str(R.string.core_artist_mix, from.key.removePrefix("mix:"))
        else -> from.title
    }

    private var controller: MediaController? = null
    private val controllerFuture: ListenableFuture<MediaController>
    private var sleepJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) && _player.value.sleepAtEndOfTrack) {
                player.pause()
                _player.update { it.copy(sleepAtEndOfTrack = false) }
            }
            syncFromPlayer()
        }
    }

    init {
        EnhancerQueue.init(app)
        // Each finished enhanced copy appears in the library (Music/Processed) straight away.
        viewModelScope.launch {
            EnhancerQueue.state.map { s -> s.done.size }.distinctUntilChanged().drop(1).collect { scanLibrary() }
        }
        // Received packs are found again on every start: the app may have been closed since.
        refreshInbox()
        viewModelScope.launch { transfer.state.collect { if (it is TransferState.Received) refreshInbox() } }
        viewModelScope.launch { hotspot.state.collect { if (it is HotspotState.Received) refreshInbox() } }
        viewModelScope.launch(Dispatchers.IO) {
            _lastImport.value = journalStore.load()
            _playlistData.value = playlistStore.load()
            _plays.value = history.load()
        }

        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(app, token).buildAsync()
        controllerFuture.addListener({
            controller = runCatching { controllerFuture.get() }.getOrNull()?.also {
                it.addListener(listener)
                store.playbackSpeed.takeIf { s -> s != 1f }?.let { s -> it.setPlaybackSpeed(s) }
                syncFromPlayer()
            }
        }, ContextCompat.getMainExecutor(app))

        viewModelScope.launch {
            while (isActive) {
                controller?.let { c ->
                    if (c.isPlaying) _player.update { it.copy(positionMs = c.currentPosition) }
                }
                delay(500)
            }
        }
    }

    fun scanLibrary() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val min = if (store.skipShortClips) 10_000L else 0L
            _allSongs.value = withContext(Dispatchers.IO) {
                runCatching { withEdits(repository.loadSongs(min)) }.getOrDefault(emptyList())
            }
            _isScanning.value = false
            _hasScanned.value = true
            syncFromPlayer()
        }
    }

    fun setQuery(value: String) {
        _query.value = value
    }

    // ---- Song info edits (kept in the app; files are not rewritten) ----------------------------

    private var songEdits: Map<Long, SongEdit> = emptyMap()

    /** Tags as read from the file, for "Reset" on the edit screen. */
    private val originals = java.util.concurrent.ConcurrentHashMap<Long, Song>()

    private fun withEdits(scanned: List<Song>): List<Song> {
        songEdits = store.songEdits()
        scanned.forEach { originals[it.id] = it }
        return scanned.map { s -> songEdits[s.id]?.let { e -> s.copy(title = e.title, artist = e.artist, album = e.album) } ?: s }
    }

    fun originalTags(id: Long): Song? = originals[id]

    fun isSongEdited(id: Long): Boolean = id in songEdits

    /** Saves new title / artist / album; null [edit] restores the file's own tags. */
    fun editSongInfo(id: Long, edit: SongEdit?) {
        val original = originals[id] ?: return
        songEdits = if (edit == null) songEdits - id else songEdits + (id to edit)
        val updated = if (edit == null) original else original.copy(
            title = edit.title.trim().ifBlank { original.title },
            artist = edit.artist.trim().ifBlank { original.artist },
            album = edit.album.trim().ifBlank { original.album },
        )
        if (edit != null) songEdits = songEdits + (id to SongEdit(updated.title, updated.artist, updated.album))
        _allSongs.value = _allSongs.value.map { if (it.id == id) updated else it }
        val snapshot = songEdits
        viewModelScope.launch(Dispatchers.IO) { store.saveSongEdits(snapshot) }
    }

    /** Every scanned song by id, hidden ones included (playlists may still list them). */
    fun allSongsById(): Map<Long, Song> = _allSongs.value.associateBy { it.id }

    fun songById(id: Long?): Song? = id?.let { target -> _allSongs.value.firstOrNull { it.id == target } }

    fun toggleLike(song: Song) {
        val next = _liked.value.toMutableSet().apply { if (!add(song.id)) remove(song.id) }
        _liked.value = next
        viewModelScope.launch(Dispatchers.IO) { store.saveLiked(next) }
    }

    /** Songs to hide as soon as they stop being the current song. */
    private val pendingHide = mutableSetOf<Long>()

    private val _notice = MutableStateFlow<String?>(null)

    /** One-off message for the snackbar. */
    val notice: StateFlow<String?> = _notice.asStateFlow()

    fun clearNotice() {
        _notice.value = null
    }

    /**
     * Hides a song. The song that's playing keeps playing and is hidden once the next song starts,
     * so playback isn't cut off.
     */
    fun hideSong(song: Song) {
        if (song.id == _player.value.currentSongId) {
            pendingHide += song.id
            _notice.value = str(R.string.player_hide_after_song, song.title)
            return
        }
        applyHide(setOf(song.id))
    }

    private fun applyHide(ids: Set<Long>) {
        val next = _hidden.value + ids
        _hidden.value = next
        viewModelScope.launch(Dispatchers.IO) { store.saveHidden(next) }
    }

    /** Takes back a "hide after this song" before it happens. */
    fun cancelPendingHide() {
        pendingHide.clear()
        _notice.value = null
    }

    fun unhideSong(song: Song) {
        val next = _hidden.value - song.id
        _hidden.value = next
        viewModelScope.launch(Dispatchers.IO) { store.saveHidden(next) }
    }

    fun play(queue: List<Song>, startIndex: Int, from: SongGroup? = null) {
        val c = controller ?: return
        if (queue.isEmpty()) return
        playingFrom = from
        _player.update {
            it.copy(
                playingFromKind = playingFromKind(from),
                playingFromTitle = playingFromTitle(from),
                playingFromPlaylistId = from?.playlistId,
            )
        }
        c.setMediaItems(queue.map { it.toMediaItem() }, startIndex.coerceIn(0, queue.lastIndex), 0L)
        c.prepare()
        c.play()
    }

    fun playGroup(group: SongGroup, startIndex: Int = 0) = play(group.songs, startIndex, group)

    fun shuffle(queue: List<Song>, from: SongGroup? = null) {
        val c = controller ?: return
        if (queue.isEmpty()) return
        c.shuffleModeEnabled = true
        play(queue, queue.indices.random(), from)
    }

    /** Adds songs after the current song and any songs already queued. */
    fun addToQueue(songs: List<Song>) {
        val c = controller ?: return
        if (songs.isEmpty()) return
        if (c.mediaItemCount == 0) {
            play(songs, 0)
            return
        }
        val insertAt = (_queue.value.queued.maxOfOrNull { it.index } ?: c.currentMediaItemIndex) + 1
        c.addMediaItems(insertAt.coerceAtMost(c.mediaItemCount), songs.map { it.toMediaItem(queued = true) })
    }

    /** Plays these songs right after the current one. */
    fun playNext(songs: List<Song>) {
        val c = controller ?: return
        if (songs.isEmpty()) return
        if (c.mediaItemCount == 0) {
            play(songs, 0)
            return
        }
        c.addMediaItems(c.currentMediaItemIndex + 1, songs.map { it.toMediaItem(queued = true) })
    }

    fun removeFromQueue(indices: Collection<Int>) {
        val c = controller ?: return
        indices.sortedDescending().forEach { if (it in 0 until c.mediaItemCount && it != c.currentMediaItemIndex) c.removeMediaItem(it) }
    }

    fun clearQueue() = removeFromQueue(_queue.value.queued.map { it.index })

    /** Moves the given up-next entries into the "next in queue" section. */
    fun promoteToQueue(entries: List<QueueEntry>) {
        val c = controller ?: return
        val songs = entries.map { it.song }
        removeFromQueue(entries.map { it.index })
        val insertAt = (_queue.value.queued.maxOfOrNull { it.index }?.let { it + 1 } ?: (c.currentMediaItemIndex + 1))
        c.addMediaItems(insertAt.coerceAtMost(c.mediaItemCount), songs.map { it.toMediaItem(queued = true) })
    }

    fun moveQueueItem(from: Int, to: Int) {
        val c = controller ?: return
        if (from == to || from !in 0 until c.mediaItemCount || to !in 0 until c.mediaItemCount) return
        c.moveMediaItem(from, to)
    }

    // ---- Audio Enhancer ----

    val enhancer: StateFlow<EnhancerState> = EnhancerQueue.state

    private val _openEnhancer = MutableStateFlow(false)
    /** Set when the Enhancer notification is tapped; the shell opens the dashboard. */
    val openEnhancer: StateFlow<Boolean> = _openEnhancer.asStateFlow()

    fun requestEnhancer(open: Boolean) {
        _openEnhancer.value = open
    }

    fun enhance(songs: List<Song>) = EnhancerQueue.add(app, songs)
    fun enhancerResume() = EnhancerQueue.start(app)
    fun enhancerPause() = EnhancerQueue.pause(app)
    fun enhancerCancel() = EnhancerQueue.cancel(app)
    fun enhancerRetry(songId: Long? = null) = EnhancerQueue.retryFailed(app, songId)
    fun enhancerClearFinished() = EnhancerQueue.clearFinished()
    fun enhancerRemove(songId: Long) = EnhancerQueue.remove(songId)
    fun enhancerSettings(settings: EnhanceSettings) = EnhancerQueue.setSettings(settings)

    /** Previews play outside the player; the song in the player pauses first. */
    fun pausePlayback() {
        controller?.takeIf { it.isPlaying }?.pause()
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0)
            c.play()
        }
    }

    fun next() {
        controller?.seekToNext()
    }

    fun previous() {
        controller?.seekToPrevious()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
        _player.update { it.copy(positionMs = positionMs) }
    }

    fun toggleShuffle() {
        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    fun cycleRepeat() {
        controller?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    /** Pause playback after [seconds]; null cancels any timer. */
    fun setSleepTimer(seconds: Int?) {
        sleepJob?.cancel()
        sleepJob = null
        if (seconds == null) {
            _player.update { it.copy(sleepAtMillis = null, sleepAtEndOfTrack = false, sleepTotalSeconds = null) }
            return
        }
        val at = System.currentTimeMillis() + seconds * 1000L
        _player.update { it.copy(sleepAtMillis = at, sleepAtEndOfTrack = false, sleepTotalSeconds = seconds) }
        sleepJob = viewModelScope.launch {
            delay(seconds * 1000L)
            controller?.pause()
            _player.update { it.copy(sleepAtMillis = null, sleepTotalSeconds = null) }
        }
    }

    /** Speed for every song (podcasts, audiobooks, practice); pitch is kept natural by the player. */
    fun setSpeed(speed: Float) {
        store.playbackSpeed = speed
        controller?.setPlaybackSpeed(speed)
        _player.update { it.copy(speed = speed) }
    }

    fun sleepAtEndOfTrack() {
        sleepJob?.cancel()
        sleepJob = null
        _player.update { it.copy(sleepAtMillis = null, sleepAtEndOfTrack = true, sleepTotalSeconds = null) }
    }

    private fun syncFromPlayer() {
        val c = controller ?: return
        val id = c.currentMediaItem?.mediaId?.toLongOrNull()
        if (id != null && id != _player.value.currentSongId) recordPlay(id)
        if (id != _player.value.currentSongId && pendingHide.isNotEmpty()) {
            val due = pendingHide.filter { it != id }.toSet()
            if (due.isNotEmpty()) {
                pendingHide -= due
                applyHide(due)
            }
        }
        _player.update {
            it.copy(
                currentSongId = id,
                isPlaying = c.isPlaying,
                speed = c.playbackParameters.speed,
                positionMs = c.currentPosition.coerceAtLeast(0),
                durationMs = c.duration.takeIf { d -> d > 0 } ?: songById(id)?.durationMs ?: 0L,
                shuffle = c.shuffleModeEnabled,
                repeatMode = c.repeatMode,
                hasNext = c.hasNextMediaItem(),
                hasPrevious = c.hasPreviousMediaItem() || c.currentPosition > 3_000,
            )
        }
        _queue.value = buildQueue(c)
    }

    /** Walks the timeline in play order (respecting shuffle) from the current song. */
    private fun buildQueue(c: MediaController): QueueState {
        val timeline = c.currentTimeline
        val current = c.currentMediaItemIndex
        if (timeline.isEmpty || current == C.INDEX_UNSET) return QueueState()
        val byId = _allSongs.value.associateBy { it.id }
        val queued = mutableListOf<QueueEntry>()
        val upNext = mutableListOf<QueueEntry>()
        var i = timeline.getNextWindowIndex(current, Player.REPEAT_MODE_OFF, c.shuffleModeEnabled)
        var guard = 0
        while (i != C.INDEX_UNSET && guard++ < 500) {
            val item = c.getMediaItemAt(i)
            val song = item.mediaId.toLongOrNull()?.let { byId[it] }
            if (song != null) {
                val isQueued = item.mediaMetadata.extras?.getBoolean(Song.EXTRA_QUEUED) == true
                val entry = QueueEntry(i, song, isQueued)
                if (isQueued && upNext.isEmpty()) queued += entry else upNext += entry
            }
            i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, c.shuffleModeEnabled)
        }
        return QueueState(byId[c.currentMediaItem?.mediaId?.toLongOrNull()], queued, upNext)
    }

    private fun recordPlay(id: Long) {
        val next = (listOf(id) + _recentIds.value.filter { it != id }).take(MAX_RECENT)
        _recentIds.value = next
        val event = PlayEvent(id, System.currentTimeMillis())
        _plays.update { it + event }
        viewModelScope.launch(Dispatchers.IO) {
            store.saveRecent(next)
            history.append(event)
        }
    }

    override fun onCleared() {
        transfer.stop()
        hotspot.stop()
        controller?.removeListener(listener)
        MediaController.releaseFuture(controllerFuture)
        controller = null
        super.onCleared()
    }

    private companion object {
        const val MAX_RECENT = 30
    }
}
