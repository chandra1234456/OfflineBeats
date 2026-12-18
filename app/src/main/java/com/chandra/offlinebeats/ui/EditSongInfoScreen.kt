package com.chandra.offlinebeats.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.chandra.offlinebeats.R
import com.chandra.offlinebeats.data.SongEdit

/**
 * "Edit song info": fix a wrong title, artist or album. Saved in the app only; the audio file is
 * not rewritten, so nothing can be damaged and "Reset" brings back the file's own tags.
 */
@Composable
fun EditSongInfoScreen(vm: MusicViewModel, nav: Navigator, songId: Long) {
    val song = vm.songById(songId) ?: vm.allSongsById()[songId]
    val scheme = MaterialTheme.colorScheme
    var title by rememberSaveable(songId) { mutableStateOf(song?.title.orEmpty()) }
    var artist by rememberSaveable(songId) { mutableStateOf(song?.artist.orEmpty()) }
    var album by rememberSaveable(songId) { mutableStateOf(song?.album.orEmpty()) }
    val changed = song != null && (title.trim() != song.title || artist.trim() != song.artist || album.trim() != song.album)

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.feat_edit_info), onBack = nav::back) {
                TextButton(
                    onClick = { vm.editSongInfo(songId, SongEdit(title, artist, album)); nav.back() },
                    enabled = changed && title.isNotBlank(),
                ) { Text(stringResource(R.string.player_save), color = if (changed) scheme.primary else scheme.onSurfaceVariant) }
            }
            if (song == null) {
                CenterMessage { Text(stringResource(R.string.player_song_missing)) }
                return@Column
            }
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AlbumArt(song, Modifier.size(140.dp).padding(vertical = 8.dp))
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.feat_field_title)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(artist, { artist = it }, label = { Text(stringResource(R.string.feat_field_artist)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(album, { album = it }, label = { Text(stringResource(R.string.feat_field_album)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.feat_edit_info_note), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                if (vm.isSongEdited(songId)) {
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(onClick = { vm.editSongInfo(songId, null); nav.back() }) {
                        Text(stringResource(R.string.feat_edit_reset))
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
