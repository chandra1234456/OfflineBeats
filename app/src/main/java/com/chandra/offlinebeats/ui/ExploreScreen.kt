package com.chandra.offlinebeats.ui

import com.chandra.offlinebeats.R
import androidx.compose.ui.res.stringResource
import com.chandra.offlinebeats.ui.theme.Brand
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chandra.offlinebeats.data.GroupKind
import com.chandra.offlinebeats.data.SongGroup

private val tileColors = listOf(
    Color(0xFF8BC34A), Color(0xFFAB47BC), Color(0xFF26A69A), Color(0xFFFF7043),
    Color(0xFF1E88E5), Color(0xFFE91E63), Color(0xFF7E57C2), Color(0xFF43A047),
)

/** Explore: search entry, "Your Top Genres" and "Browse All", all from music on the device. */
@Composable
fun ExploreScreen(vm: MusicViewModel, nav: Navigator) {
    val genres by vm.genres.collectAsStateWithLifecycle()
    val mixes by vm.mixes.collectAsStateWithLifecycle()
    val added by vm.recentlyAdded.collectAsStateWithLifecycle()
    val most by vm.mostPlayed.collectAsStateWithLifecycle()
    val liked by vm.likedGroup.collectAsStateWithLifecycle()
    val shows by vm.shows.collectAsStateWithLifecycle()
    val folders by vm.deviceFolders.collectAsStateWithLifecycle()

    data class BrowseItem(val title: String, val group: SongGroup?, val route: Route?)

    val madeForYou = stringResource(R.string.browse_made_for_you)
    val recentlyAdded = stringResource(R.string.browse_recently_added_title)
    val addedCount = stringResource(R.string.browse_song_count, added.size)
    val yourCharts = stringResource(R.string.browse_your_charts)
    val likedSongs = stringResource(R.string.browse_liked_songs)
    val podcasts = stringResource(R.string.browse_podcasts)
    val deviceFolders = stringResource(R.string.browse_device_folders)
    val foldersTitle = stringResource(R.string.browse_folders)
    val browse = buildList {
        mixes.firstOrNull()?.let { add(BrowseItem(madeForYou, it, null)) }
        if (added.isNotEmpty()) add(BrowseItem(recentlyAdded, SongGroup("added", recentlyAdded, addedCount, added, GroupKind.Added), null))
        if (most.songs.isNotEmpty()) add(BrowseItem(yourCharts, most, null))
        if (liked.songs.isNotEmpty()) add(BrowseItem(likedSongs, liked, null))
        add(BrowseItem(podcasts, SongGroup("pods", podcasts, "", shows.flatMap { it.songs }, GroupKind.Show), Route.Podcasts))
        add(BrowseItem(deviceFolders, SongGroup("dev", foldersTitle, "", folders.flatMap { it.songs }.take(1), GroupKind.Folder), Route.DeviceFolders))
        mixes.drop(1).forEach { add(BrowseItem(it.title, it, null)) }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.padding(start = 20.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                BrandTitle(stringResource(R.string.browse_search))
            }
        }
        item {
            Surface(
                onClick = { nav.push(Route.Search) },
                shape = RoundedCornerShape(8.dp),
                color = Brand.colors.searchField,
                border = if (Brand.colors.isDark) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .height(44.dp),
            ) {
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Search, null, tint = Brand.colors.searchFieldContent)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.browse_search_hint), color = Brand.colors.searchFieldContent, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        if (genres.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.browse_top_genres), Modifier.padding(top = 0.dp)) }
            items(genres.take(4).chunked(2)) { pair ->
                TileRow(pair.map { g -> Tile(g.title, g.cover) { nav.push(Route.Group(g)) } }, startColor = 0)
            }
        }

        item { SectionTitle(stringResource(R.string.browse_browse_all)) }
        itemsIndexed(browse.chunked(2)) { rowIndex, pair ->
            TileRow(
                pair.map { b ->
                    Tile(b.title, b.group?.cover) {
                        when {
                            b.route != null -> nav.push(b.route)
                            b.group != null -> nav.push(Route.Group(b.group))
                        }
                    }
                },
                startColor = rowIndex * 2 + 4,
            )
        }
    }
}

/** One coloured "Browse" tile: title, a tilted cover in the corner. */
data class Tile(val title: String, val cover: com.chandra.offlinebeats.data.Song?, val onClick: () -> Unit)

@Composable
private fun TileRow(tiles: List<Tile>, startColor: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        tiles.forEachIndexed { i, tile ->
            Box(
                Modifier
                    .weight(1f)
                    .aspectRatio(1.75f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(tileColors[(startColor + i) % tileColors.size])
                    .clickable(onClick = tile.onClick)
            ) {
                Text(
                    tile.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(10.dp)
                        .fillMaxWidth(0.6f),
                )
                if (tile.cover != null) {
                    AlbumArt(
                        tile.cover,
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 2.dp, bottom = 2.dp)
                            .size(56.dp)
                            .rotate(20f),
                        corner = 4.dp,
                    )
                }
            }
        }
        if (tiles.size == 1) Spacer(Modifier.weight(1f))
    }
}

/** Search: field at the top, recently played below it until you type. */
@Composable
fun SearchScreen(vm: MusicViewModel, nav: Navigator, currentSongId: Long?, isPlaying: Boolean) {
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.searchResults.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val library by vm.songs.collectAsStateWithLifecycle()
    val allSongsTitle = stringResource(R.string.core_all_songs)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.browse_cd_back)) }
            TextField(
                value = query,
                onValueChange = vm::setQuery,
                placeholder = { Text(stringResource(R.string.browse_browse_library)) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { vm.setQuery("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.browse_cd_clear_search))
                    } else Icon(Icons.Rounded.Search, null)
                },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focus),
            )
        }

        if (query.isBlank()) {
            val group = SongGroup("recent", stringResource(R.string.browse_recently_played), "", recent, GroupKind.Recent)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                item {
                    Text(
                        "⇅  " + stringResource(R.string.browse_recently_played),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp),
                    )
                }
                if (recent.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.browse_search_empty_recent),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                }
                itemsIndexed(recent, key = { _, s -> s.id }) { i, song ->
                    SongRow(song, song.id == currentSongId, isPlaying, onMore = { nav.push(Route.SongMenu(song.id)) }) {
                        vm.playGroup(group, i)
                    }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                if (results.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.browse_search_no_match, query),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                itemsIndexed(results, key = { _, s -> s.id }) { index, song ->
                    SongRow(song, song.id == currentSongId, isPlaying, onMore = { nav.push(Route.SongMenu(song.id)) }) {
                        // Play the chosen song, then carry on through the whole library after it,
                        // instead of only the other search matches.
                        val all = SongGroup("all", allSongsTitle, "", library, GroupKind.Library)
                        val start = library.indexOfFirst { it.id == song.id }
                        if (start >= 0) vm.playGroup(all, start)
                        else vm.playGroup(SongGroup("search", "“$query”", "", listOf(song), GroupKind.Library), 0)
                    }
                }
            }
        }
    }
}

/** Lists of groups opened from Explore: device folders, podcasts & shows. */
@Composable
fun GroupListScreen(title: String, groups: List<SongGroup>, folderStyle: Boolean, nav: Navigator, empty: String) {
    Column(Modifier.fillMaxSize()) {
        TopBar(title, onBack = nav::back)
        if (groups.isEmpty()) {
            CenterMessage { Text(empty, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(groups, key = { it.key }) { g ->
                    ListRow(
                        title = g.title,
                        subtitle = g.subtitle,
                        onClick = { nav.push(Route.Group(g)) },
                        leading = {
                            if (folderStyle) FolderTile() else AlbumArt(g.cover, Modifier.size(56.dp), corner = 6.dp)
                        },
                    )
                }
            }
        }
    }
}

