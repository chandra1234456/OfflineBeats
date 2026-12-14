package com.chandra.offlinebeats.ui

import com.chandra.offlinebeats.R
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chandra.offlinebeats.data.GroupKind
import com.chandra.offlinebeats.data.SongGroup
import com.chandra.offlinebeats.data.formatDuration

private val chips = listOf(
    R.string.browse_chip_songs, R.string.browse_folders, R.string.browse_chip_playlists,
    R.string.browse_chip_artists, R.string.browse_chip_albums, R.string.browse_chip_podcasts_shows,
)

@Composable
fun LibraryScreen(
    vm: MusicViewModel,
    nav: Navigator,
    currentSongId: Long?,
    isPlaying: Boolean,
) {
    val songs by vm.songs.collectAsStateWithLifecycle()
    val albums by vm.albums.collectAsStateWithLifecycle()
    val artists by vm.artists.collectAsStateWithLifecycle()
    val shows by vm.shows.collectAsStateWithLifecycle()
    val liked by vm.likedGroup.collectAsStateWithLifecycle()
    val data by vm.playlistData.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    var chip by rememberSaveable { mutableIntStateOf(0) }
    var newestFirst by rememberSaveable { mutableStateOf(true) }
    var creatingPlaylist by remember { mutableStateOf(false) }
    var creatingFolder by remember { mutableStateOf(false) }

    val openGroup: (SongGroup) -> Unit = { nav.push(Route.Group(it)) }
    val yourLiked = stringResource(R.string.browse_your_liked_songs)
    val addNewPlaylist = stringResource(R.string.browse_add_new_playlist)
    val allSongsTitle = stringResource(R.string.browse_all_songs)
    val allSongsCount = stringResource(R.string.browse_song_count, songs.size)

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.padding(start = 20.dp, end = 8.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrandTitle(stringResource(R.string.browse_your_library), Modifier.weight(1f))
            IconButton(onClick = { nav.push(Route.Search) }) { Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.browse_search)) }
            IconButton(onClick = { nav.push(Route.QrScan) }) { Icon(Icons.Rounded.QrCodeScanner, contentDescription = stringResource(R.string.browse_cd_scan_qr)) }
            IconButton(onClick = { nav.push(Route.Export()) }) { Icon(Icons.Rounded.Inventory2, contentDescription = stringResource(R.string.browse_cd_export_import)) }
            IconButton(onClick = { creatingPlaylist = true }) { Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.browse_cd_new_playlist)) }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(chips) { i, label -> Pill(stringResource(label), chip == i) { chip = i } }
        }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            when (chip) {
                // Songs
                0 -> {
                    val sorted = if (newestFirst) songs.sortedByDescending { it.dateAdded } else songs
                    val all = SongGroup("all", allSongsTitle, allSongsCount, sorted, GroupKind.Library)
                    likedRow(liked.subtitle, title = yourLiked) { openGroup(liked) }
                    item {
                        SortRow(
                            label = if (newestFirst) stringResource(R.string.browse_recently_added) else stringResource(R.string.browse_sort_a_z),
                            onToggle = { newestFirst = !newestFirst },
                            onPlay = { vm.playGroup(all) },
                            onShuffle = { vm.shuffle(sorted, all) },
                        )
                    }
                    itemsIndexed(sorted, key = { _, s -> s.id }) { index, song ->
                        SongRow(song, song.id == currentSongId, isPlaying, onMore = { nav.push(Route.SongMenu(song.id)) }) {
                            vm.playGroup(all, index)
                        }
                    }
                }

                // Folders (of playlists)
                1 -> {
                    addRow(addNewPlaylist) { creatingPlaylist = true }
                    likedRow(yourLiked, title = yourLiked) { openGroup(liked) }
                    item {
                        ListRow(
                            title = stringResource(R.string.browse_new_folder),
                            subtitle = stringResource(R.string.browse_new_folder_subtitle),
                            onClick = { creatingFolder = true },
                            leading = { TealCircleIcon(Icons.Rounded.CreateNewFolder) },
                        )
                    }
                    item { SortLabel(stringResource(R.string.browse_recently_played)) }
                    if (data.folders.isEmpty()) {
                        item { Hint(stringResource(R.string.browse_no_folders)) }
                    }
                    items(data.folders.sortedByDescending { it.createdAt }, key = { "f${it.id}" }) { folder ->
                        val count = data.playlists.count { it.folderId == folder.id }
                        ListRow(
                            title = folder.name,
                            subtitle = stringResource(if (count == 1) R.string.browse_playlist_count_one else R.string.browse_playlist_count_other, count),
                            onClick = { nav.push(Route.FolderDetail(folder.id)) },
                            leading = { FolderTile() },
                        )
                    }
                }

                // Playlists
                2 -> {
                    addRow(addNewPlaylist) { creatingPlaylist = true }
                    likedRow(yourLiked, title = yourLiked) { openGroup(liked) }
                    item { SortLabel(stringResource(R.string.browse_recently_updated)) }
                    if (data.playlists.isEmpty()) {
                        item { Hint(stringResource(R.string.browse_no_playlists)) }
                    }
                    items(data.playlists.sortedByDescending { it.updatedAt }, key = { "p${it.id}" }) { p ->
                        val group = vm.playlistGroup(p)
                        ListRow(
                            title = p.name,
                            subtitle = group.subtitle,
                            onClick = { nav.push(Route.PlaylistDetail(p.id)) },
                            leading = { PlaylistCover(group) },
                        )
                    }
                }

                // Artists
                3 -> {
                    item { SortLabel(stringResource(R.string.browse_recently_played)) }
                    val recentArtists = recent.map { it.artist }.distinct()
                    val sorted = artists.sortedBy { a -> recentArtists.indexOf(a.title).let { if (it < 0) Int.MAX_VALUE else it } }
                    items(sorted, key = { it.key }) { artist ->
                        ListRow(
                            title = artist.title,
                            subtitle = artist.subtitle,
                            onClick = { openGroup(artist) },
                            leading = { AlbumArt(artist.cover, Modifier.size(56.dp), corner = 28.dp) },
                        )
                    }
                }

                // Albums
                4 -> {
                    likedRow(yourLiked, title = yourLiked) { openGroup(liked) }
                    item { SortLabel(stringResource(R.string.browse_sort_a_z)) }
                    items(albums, key = { it.key }) { album ->
                        ListRow(
                            title = album.title,
                            subtitle = album.subtitle,
                            onClick = { openGroup(album) },
                            leading = { AlbumArt(album.cover, Modifier.size(56.dp), corner = 6.dp) },
                        )
                    }
                }

                // Podcasts & Shows
                else -> {
                    item { SortLabel(stringResource(R.string.browse_sort_a_z)) }
                    if (shows.isEmpty()) {
                        item {
                            Hint(stringResource(R.string.browse_no_podcasts))
                        }
                    }
                    items(shows, key = { it.key }) { show ->
                        ListRow(
                            title = show.title,
                            subtitle = show.subtitle,
                            onClick = { openGroup(show) },
                            leading = { AlbumArt(show.cover, Modifier.size(56.dp), corner = 6.dp) },
                        )
                    }
                }
            }
        }
    }

    if (creatingPlaylist) {
        CreatePlaylistDialog(
            onCreate = { name ->
                creatingPlaylist = false
                val id = vm.createPlaylist(name)
                nav.push(Route.PlaylistDetail(id))
            },
            onDismiss = { creatingPlaylist = false },
        )
    }
    if (creatingFolder) {
        NameDialog(
            title = stringResource(R.string.browse_new_folder_dialog),
            placeholder = stringResource(R.string.browse_folder_name_hint),
            confirm = stringResource(R.string.browse_create),
            onConfirm = { creatingFolder = false; vm.createFolder(it) },
            onDismiss = { creatingFolder = false },
        )
    }
}

private fun LazyListScope.likedRow(subtitle: String, title: String, onClick: () -> Unit) {
    item {
        ListRow(
            title = title,
            subtitle = if (subtitle == title) null else subtitle,
            onClick = onClick,
            leading = { TealCircleIcon(Icons.Rounded.Favorite) },
        )
    }
}

private fun LazyListScope.addRow(text: String, onClick: () -> Unit) {
    item {
        ListRow(title = text, onClick = onClick, leading = { TealCircleIcon(Icons.Rounded.Add) })
    }
}

@Composable
fun SortLabel(text: String) {
    Row(Modifier.padding(start = 20.dp, top = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.AutoMirrored.Rounded.Sort, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 20.dp),
    )
}

/** First song's art, or a teal tile with a note when the playlist is empty. */
@Composable
fun PlaylistCover(group: SongGroup, size: androidx.compose.ui.unit.Dp = 56.dp) {
    AlbumArt(group.cover, Modifier.size(size), corner = 6.dp)
}

@Composable
private fun SortRow(label: String, onToggle: () -> Unit, onPlay: () -> Unit, onShuffle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.browse_sort_by), style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.weight(1f))
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onToggle)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Rounded.Sort, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(4.dp))
        PlayControls(onPlay = onPlay, onShuffle = onShuffle)
    }
}

/** Album / artist / folder / mix / genre / show page, like the Musium playlist screen. */
@Composable
fun GroupDetailScreen(
    group: SongGroup,
    nav: Navigator,
    currentSongId: Long?,
    isPlaying: Boolean,
    onPlay: (SongGroup, Int) -> Unit,
    onShuffle: (SongGroup) -> Unit,
    headerActions: @Composable () -> Unit = {},
    emptyText: String = stringResource(R.string.browse_nothing_here),
    footer: (LazyListScope.() -> Unit)? = null,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Box(Modifier.fillMaxWidth()) {
                IconButton(onClick = nav::back, modifier = Modifier.padding(4.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.browse_cd_back))
                }
                Text(
                    stringResource(R.string.browse_from_kind, stringResource(group.kind.labelRes).uppercase()),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(top = 4.dp),
                )
                Row(Modifier.align(Alignment.CenterEnd)) { headerActions() }
            }
        }
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(8.dp))
                if (group.kind == GroupKind.Liked) {
                    TealCircleIcon(Icons.Rounded.Favorite, size = 160.dp)
                } else {
                    AlbumArt(group.cover, Modifier.size(220.dp), corner = 8.dp)
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    group.title,
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${group.subtitle} · ${formatDuration(group.songs.sumOf { it.durationMs })}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Spacer(Modifier.weight(1f))
                if (group.songs.isNotEmpty()) {
                    PlayControls(onPlay = { onPlay(group, 0) }, onShuffle = { onShuffle(group) })
                }
            }
        }
        if (group.songs.isEmpty()) {
            item { Hint(emptyText) }
        }
        itemsIndexed(group.songs, key = { _, s -> s.id }) { index, song ->
            SongRow(
                song, song.id == currentSongId, isPlaying,
                onMore = { nav.push(Route.SongMenu(song.id, group.playlistId)) },
            ) { onPlay(group, index) }
        }
        footer?.invoke(this)
    }
}
