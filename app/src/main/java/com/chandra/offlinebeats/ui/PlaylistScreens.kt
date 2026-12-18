package com.chandra.offlinebeats.ui

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.SwapVert
import com.chandra.offlinebeats.R
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Inventory2
import com.chandra.offlinebeats.ui.theme.Brand
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** "Create New": full-screen gradient, title field, privacy, Cancel / Create. */
@Composable
fun CreatePlaylistDialog(onCreate: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val scheme = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(Brand.colors.stageGradient)),
            contentAlignment = Alignment.Center,
        ) {
            Column(Modifier.padding(horizontal = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.browse_new_playlist_title), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(16.dp))
                TextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    placeholder = { Text(stringResource(R.string.browse_playlist_title_hint)) },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = scheme.primary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(20.dp))
                Text(stringResource(R.string.browse_privacy), style = MaterialTheme.typography.labelLarge, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(shape = RoundedCornerShape(4.dp), color = Color.Transparent, border = androidx.compose.foundation.BorderStroke(1.dp, scheme.primary)) {
                        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Lock, null, tint = scheme.primary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.browse_private_on_device), style = MaterialTheme.typography.labelMedium, color = scheme.primary)
                        }
                    }
                }
                Spacer(Modifier.height(28.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = Brand.colors.quietButton, contentColor = Brand.colors.onQuietButton),
                    ) { Text(stringResource(R.string.browse_cancel)) }
                    Button(
                        onClick = { onCreate(name) },
                        enabled = name.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = Color.White),
                    ) { Text(stringResource(R.string.browse_create)) }
                }
            }
        }
    }
}

@Composable
fun PlaylistDetailScreen(vm: MusicViewModel, nav: Navigator, id: Long, currentSongId: Long?, isPlaying: Boolean) {
    val data by vm.playlistData.collectAsStateWithLifecycle()
    // Re-read songs so the page updates when the library changes.
    val songs by vm.songs.collectAsStateWithLifecycle()
    val playlist = data.playlists.firstOrNull { it.id == id }
    if (playlist == null) {
        CenterMessage { Text(stringResource(R.string.browse_playlist_deleted)) }
        return
    }
    val group = remember(playlist, songs) { vm.playlistGroup(playlist) }
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var move by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }

    GroupDetailScreen(
        group = group,
        nav = nav,
        currentSongId = currentSongId,
        isPlaying = isPlaying,
        onPlay = vm::playGroup,
        onShuffle = { vm.shuffle(it.songs, it) },
        emptyText = stringResource(R.string.browse_playlist_empty),
        headerActions = {
            IconButton(onClick = { nav.push(Route.PickSongs(id)) }) { Icon(Icons.Rounded.Add, stringResource(R.string.browse_add_songs)) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.browse_cd_playlist_options)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.browse_add_songs)) }, leadingIcon = { Icon(Icons.Rounded.Add, null) }, onClick = { menu = false; nav.push(Route.PickSongs(id)) })
                    if (playlist.songIds.size > 1) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.feat_reorder)) }, leadingIcon = { Icon(Icons.Rounded.SwapVert, null) }, onClick = { menu = false; nav.push(Route.ReorderPlaylist(id)) })
                    }
                    DropdownMenuItem(text = { Text(stringResource(R.string.browse_rename)) }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menu = false; rename = true })
                    DropdownMenuItem(text = { Text(stringResource(R.string.browse_export_playlist)) }, leadingIcon = { Icon(Icons.Rounded.Inventory2, null) }, onClick = { menu = false; nav.push(Route.Export(playlistIds = listOf(id))) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.browse_show_qr)) }, leadingIcon = { Icon(Icons.Rounded.QrCode2, null) }, onClick = { menu = false; nav.push(Route.QrShare(playlistId = id)) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.browse_move_to_folder)) }, leadingIcon = { Icon(Icons.Rounded.Folder, null) }, onClick = { menu = false; move = true })
                    DropdownMenuItem(text = { Text(stringResource(R.string.browse_delete_playlist)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; delete = true })
                }
            }
        },
        footer = {
            item {
                TextButton(onClick = { nav.push(Route.PickSongs(id)) }, modifier = Modifier.padding(start = 12.dp, top = 8.dp)) {
                    Icon(Icons.Rounded.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.browse_add_songs))
                }
            }
        },
    )

    if (rename) {
        NameDialog(stringResource(R.string.browse_rename_playlist), playlist.name, stringResource(R.string.browse_playlist_name), stringResource(R.string.browse_save), { vm.renamePlaylist(id, it); rename = false }, { rename = false })
    }
    if (move) {
        AlertDialog(
            onDismissRequest = { move = false },
            title = { Text(stringResource(R.string.browse_move_to_folder)) },
            text = {
                Column {
                    FolderChoice(stringResource(R.string.browse_no_folder), playlist.folderId == null) { vm.movePlaylistToFolder(id, null); move = false }
                    data.folders.forEach { f ->
                        FolderChoice(f.name, playlist.folderId == f.id) { vm.movePlaylistToFolder(id, f.id); move = false }
                    }
                    if (data.folders.isEmpty()) {
                        Text(stringResource(R.string.browse_create_folders_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { move = false }) { Text(stringResource(R.string.browse_close)) } },
        )
    }
    if (delete) {
        AlertDialog(
            onDismissRequest = { delete = false },
            title = { Text(stringResource(R.string.browse_delete_playlist_confirm, playlist.name)) },
            text = { Text(stringResource(R.string.browse_delete_playlist_body)) },
            confirmButton = {
                TextButton(onClick = { delete = false; nav.back(); vm.deletePlaylist(id) }) { Text(stringResource(R.string.browse_delete)) }
            },
            dismissButton = { TextButton(onClick = { delete = false }) { Text(stringResource(R.string.browse_cancel)) } },
        )
    }
}

/** "Reorder songs": each row moves up or down one place; changes are saved at once. */
@Composable
fun ReorderPlaylistScreen(vm: MusicViewModel, nav: Navigator, id: Long) {
    val data by vm.playlistData.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    val playlist = data.playlists.firstOrNull { it.id == id }
    val byId = remember(songs) { vm.allSongsById() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        TopBar(stringResource(R.string.feat_reorder), onBack = nav::back)
        if (playlist == null) return@Column
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(playlist.songIds, key = { i, sid -> "$i-$sid" }) { i, sid ->
                val song = byId[sid]
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AlbumArt(song, Modifier.size(48.dp), corner = 6.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(song?.title ?: "—", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                        Text(song?.artist.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { vm.movePlaylistSong(id, i, i - 1) }, enabled = i > 0) {
                        Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.feat_move_up))
                    }
                    IconButton(onClick = { vm.movePlaylistSong(id, i, i + 1) }, enabled = i < playlist.songIds.lastIndex) {
                        Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.feat_move_down))
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderChoice(name: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text(name)
    }
}

/** A playlist folder ("Moods"): its playlists, plus "Add New Playlist" into it. */
@Composable
fun FolderDetailScreen(vm: MusicViewModel, nav: Navigator, id: Long) {
    val data by vm.playlistData.collectAsStateWithLifecycle()
    val folder = data.folders.firstOrNull { it.id == id }
    if (folder == null) {
        CenterMessage { Text(stringResource(R.string.browse_folder_deleted)) }
        return
    }
    val playlists = data.playlists.filter { it.folderId == id }.sortedByDescending { it.updatedAt }
    var creating by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopBar(folder.name, onBack = nav::back) {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.browse_cd_folder_options)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.browse_rename_folder)) }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menu = false; rename = true })
                    DropdownMenuItem(text = { Text(stringResource(R.string.browse_delete_folder)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; delete = true })
                }
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item { SortLabel(stringResource(R.string.browse_recently_played)) }
            item {
                ListRow(title = stringResource(R.string.browse_add_new_playlist), onClick = { creating = true }, leading = { TealCircleIcon(Icons.Rounded.Add) })
            }
            if (playlists.isEmpty()) {
                item { Hint(stringResource(R.string.browse_folder_no_playlists)) }
            }
            items(playlists, key = { it.id }) { p ->
                val group = vm.playlistGroup(p)
                ListRow(
                    title = p.name,
                    subtitle = group.subtitle,
                    onClick = { nav.push(Route.PlaylistDetail(p.id)) },
                    leading = { PlaylistCover(group) },
                )
            }
        }
    }

    if (creating) {
        CreatePlaylistDialog(
            onCreate = { name -> creating = false; nav.push(Route.PlaylistDetail(vm.createPlaylist(name, folderId = id))) },
            onDismiss = { creating = false },
        )
    }
    if (rename) {
        NameDialog(stringResource(R.string.browse_rename_folder), folder.name, stringResource(R.string.browse_folder_name), stringResource(R.string.browse_save), { vm.renameFolder(id, it); rename = false }, { rename = false })
    }
    if (delete) {
        AlertDialog(
            onDismissRequest = { delete = false },
            title = { Text(stringResource(R.string.browse_delete_folder_confirm, folder.name)) },
            text = { Text(stringResource(R.string.browse_delete_folder_body)) },
            confirmButton = { TextButton(onClick = { delete = false; nav.back(); vm.deleteFolder(id) }) { Text(stringResource(R.string.browse_delete)) } },
            dismissButton = { TextButton(onClick = { delete = false }) { Text(stringResource(R.string.browse_cancel)) } },
        )
    }
}

/** "Add to Playlist": New Playlist button, search, list of playlists. */
@Composable
fun AddToPlaylistScreen(vm: MusicViewModel, nav: Navigator, songIds: List<Long>) {
    val data by vm.playlistData.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var added by remember { mutableStateOf<String?>(null) }
    val scheme = MaterialTheme.colorScheme
    val list = data.playlists
        .filter { query.isBlank() || it.name.contains(query, true) }
        .sortedByDescending { it.updatedAt }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.browse_add_to_playlist), onBack = nav::back)
            Button(
                onClick = { creating = true },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = Color.White),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 12.dp)
                    .height(48.dp),
            ) { Text(stringResource(R.string.browse_new_playlist_title), modifier = Modifier.padding(horizontal = 16.dp)) }
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.browse_find_playlist)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = scheme.surfaceContainerHigh,
                    unfocusedContainerColor = scheme.surfaceContainerHigh,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            )
            added?.let {
                Text(
                    stringResource(R.string.browse_added_to, it),
                    color = scheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                if (list.isEmpty()) item { Hint(if (data.playlists.isEmpty()) stringResource(R.string.browse_no_playlists_create) else stringResource(R.string.browse_no_playlist_match, query)) }
                items(list, key = { it.id }) { p ->
                    val group = vm.playlistGroup(p)
                    val already = songIds.all { it in p.songIds }
                    ListRow(
                        title = p.name,
                        subtitle = if (already) stringResource(R.string.browse_already_added, group.subtitle) else group.subtitle,
                        onClick = {
                            vm.addToPlaylist(p.id, songIds)
                            added = p.name
                            nav.back()
                        },
                        leading = { PlaylistCover(group) },
                    )
                }
            }
        }
    }

    if (creating) {
        CreatePlaylistDialog(
            onCreate = { name ->
                creating = false
                vm.createPlaylist(name, songIds = songIds)
                nav.back()
            },
            onDismiss = { creating = false },
        )
    }
}

/** Pick songs (with search) to add to a playlist. */
@Composable
fun PickSongsScreen(vm: MusicViewModel, nav: Navigator, playlistId: Long) {
    val songs by vm.songs.collectAsStateWithLifecycle()
    val data by vm.playlistData.collectAsStateWithLifecycle()
    val playlist = data.playlists.firstOrNull { it.id == playlistId }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    val scheme = MaterialTheme.colorScheme
    val list = songs.filter {
        query.isBlank() || it.title.contains(query, true) || it.artist.contains(query, true) || it.album.contains(query, true)
    }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.browse_add_to_named, playlist?.name ?: stringResource(R.string.browse_playlist_fallback)), onBack = nav::back) {
                TextButton(
                    onClick = { vm.addToPlaylist(playlistId, selected.toList()); nav.back() },
                    enabled = selected.isNotEmpty(),
                ) { Text(stringResource(R.string.browse_add_count, selected.size)) }
            }
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.browse_search_songs)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = scheme.surfaceContainerHigh,
                    unfocusedContainerColor = scheme.surfaceContainerHigh,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.fillMaxSize()) {
                items(list, key = { it.id }) { song ->
                    val inPlaylist = playlist?.songIds?.contains(song.id) == true
                    val checked = song.id in selected || inPlaylist
                    ListRow(
                        title = song.title,
                        subtitle = if (inPlaylist) stringResource(R.string.browse_in_playlist, song.artist) else song.artist,
                        onClick = {
                            if (!inPlaylist) selected = if (song.id in selected) selected - song.id else selected + song.id
                        },
                        leading = { AlbumArt(song, Modifier.size(48.dp), corner = 6.dp) },
                        trailing = {
                            Icon(
                                if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (checked) scheme.primary else scheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 16.dp),
                            )
                        },
                    )
                }
            }
        }
    }
}
