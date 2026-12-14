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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chandra.offlinebeats.data.GroupKind
import com.chandra.offlinebeats.data.Song
import com.chandra.offlinebeats.data.SongGroup
import com.chandra.offlinebeats.data.formatDuration
import com.chandra.offlinebeats.data.formatSize
import com.chandra.offlinebeats.ui.theme.MixColors

@Composable
fun HomeScreen(vm: MusicViewModel, nav: Navigator) {
    val onOpenGroup: (SongGroup) -> Unit = { nav.push(Route.Group(it)) }
    val profile by vm.profileName.collectAsStateWithLifecycle()
    val most by vm.mostPlayed.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val mixes by vm.mixes.collectAsStateWithLifecycle()
    val added by vm.recentlyAdded.collectAsStateWithLifecycle()
    val liked by vm.likedGroup.collectAsStateWithLifecycle()
    val scanning by vm.isScanning.collectAsStateWithLifecycle()

    val recentlyPlayedTitle = stringResource(R.string.browse_recently_played)
    val recentlyAddedTitle = stringResource(R.string.browse_recently_added)
    // Before anything has been played, "Continue Listening" suggests recent additions.
    val continueGroup = if (recent.isNotEmpty()) {
        SongGroup("recent", recentlyPlayedTitle, "", recent, GroupKind.Recent)
    } else {
        SongGroup("added", recentlyAddedTitle, "", added, GroupKind.Added)
    }
    val addedGroup = SongGroup("added", recentlyAddedTitle, "", added, GroupKind.Added)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(
                Modifier.padding(start = 20.dp, end = 8.dp, top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Brush.linearGradient(Brand.colors.accentGradient))
                        .clickable { nav.push(Route.Settings) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        profile.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "♪" },
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.browse_welcome_back), style = MaterialTheme.typography.titleMedium)
                    Text(
                        profile.ifBlank { stringResource(R.string.browse_songs_ready_offline, songs.size) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                IconButton(onClick = { nav.push(Route.Stats) }) {
                    Icon(Icons.Rounded.Leaderboard, contentDescription = stringResource(R.string.browse_cd_listening_stats))
                }
                IconButton(onClick = { nav.push(Route.Equalizer) }) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = stringResource(R.string.browse_cd_equalizer))
                }
                IconButton(onClick = { nav.push(Route.Settings) }) {
                    Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.browse_cd_settings))
                }
            }
        }
        item {
            Row(
                Modifier.padding(start = 20.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OfflineBadge()
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.browse_songs_on_device, songs.size, formatSize(songs.sumOf { it.sizeBytes })),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (scanning) {
                    Spacer(Modifier.width(8.dp))
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                }
            }
        }

        // Continue Listening: two-column grid of compact tiles.
        item { ReceivedPacksBanner(vm) }
        item { SectionTitle(stringResource(R.string.browse_continue_listening)) }
        val tiles = continueGroup.songs.take(6)
        items(tiles.chunked(2)) { pair ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEach { song ->
                    ContinueTile(song, Modifier.weight(1f)) {
                        vm.playGroup(continueGroup, continueGroup.songs.indexOf(song))
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        if (mixes.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.browse_top_mixes)) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(mixes, key = { _, m -> m.key }) { i, mix ->
                        MixCard(mix, MixColors[i % MixColors.size]) { onOpenGroup(mix) }
                    }
                }
            }
        }

        if (most.songs.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.browse_based_on_recent)) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(most.songs.take(12), key = { _, s -> s.id }) { i, song ->
                        Column(
                            Modifier
                                .width(150.dp)
                                .clickable { vm.playGroup(most, i) }
                        ) {
                            AlbumArt(song, Modifier.size(150.dp), corner = 8.dp)
                            Spacer(Modifier.height(8.dp))
                            Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                song.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (liked.songs.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.browse_your_liked_songs)) }
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenGroup(liked) }
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TealCircleIcon(Icons.Rounded.Favorite)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(stringResource(R.string.browse_liked_songs), style = MaterialTheme.typography.titleSmall)
                        Text(liked.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        item { SectionTitle(stringResource(R.string.browse_recently_added_device)) }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(added, key = { it.id }) { song ->
                    Column(
                        Modifier
                            .width(150.dp)
                            .clickable { vm.playGroup(addedGroup, added.indexOf(song)) }
                    ) {
                        AlbumArt(song, Modifier.size(150.dp), corner = 8.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            song.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueTile(song: Song, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .height(56.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArt(song, Modifier.size(56.dp), corner = 0.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            song.title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 8.dp),
        )
    }
}

@Composable
private fun MixCard(mix: SongGroup, stripColor: Color, onClick: () -> Unit) {
    Column(
        Modifier
            .width(150.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
    ) {
        Box(Modifier.size(150.dp)) {
            AlbumArt(mix.cover, Modifier.fillMaxSize(), corner = 0.dp)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
            )
            Text(
                mix.title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(10.dp),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(5.dp)
                .background(stripColor)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "${mix.subtitle} · ${formatDuration(mix.songs.sumOf { it.durationMs })}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
