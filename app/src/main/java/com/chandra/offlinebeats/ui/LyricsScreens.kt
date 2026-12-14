package com.chandra.offlinebeats.ui

import android.content.ClipData
import androidx.compose.ui.res.stringResource
import com.chandra.offlinebeats.R
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chandra.offlinebeats.data.AppLanguage
import com.chandra.offlinebeats.data.CardFont
import com.chandra.offlinebeats.data.CardShape
import com.chandra.offlinebeats.data.CardSpec
import com.chandra.offlinebeats.data.CardStyle
import com.chandra.offlinebeats.data.LyricImage
import com.chandra.offlinebeats.ui.theme.Brand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// ═════════════════════════════════ Edit lyrics ═════════════════════════════════

/** Type or paste lyrics for each language; the player shows the one matching the app language. */
@Composable
fun EditLyricsScreen(vm: MusicViewModel, nav: Navigator, songId: Long) {
    val song = vm.songById(songId)
    val langTag by vm.languageTag.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val saved = remember(songId) { vm.savedLyrics(songId) }
    val drafts = remember(songId) { mutableStateMapOf<AppLanguage, String>().apply { putAll(saved) } }
    var lang by remember(songId) { mutableStateOf(AppLanguage.resolve(langTag)) }
    val embedded by produceState<String?>(null, songId) { value = song?.let { vm.embeddedLyrics(it) } }
    val changed = AppLanguage.entries.any { (drafts[it] ?: "").trim() != (saved[it] ?: "").trim() }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.player_lyrics), onBack = nav::back) {
                TextButton(
                    onClick = {
                        AppLanguage.entries.forEach { l ->
                            val text = drafts[l].orEmpty()
                            if (text.trim() != saved[l].orEmpty().trim()) vm.saveLyrics(songId, l, text)
                        }
                        nav.back()
                    },
                    enabled = changed,
                ) { Text(stringResource(R.string.player_save), color = if (changed) scheme.primary else scheme.onSurfaceVariant) }
            }
            if (song == null) {
                CenterMessage { Text(stringResource(R.string.player_song_missing)) }
                return@Column
            }
            Text(
                "${song.title} · ${song.artist}",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
                maxLines = 1,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppLanguage.entries.forEach { l ->
                    val has = drafts[l].orEmpty().isNotBlank()
                    Pill(if (has) "${l.nativeName} •" else l.nativeName, lang == l) { lang = l }
                }
            }
            OutlinedTextField(
                value = drafts[lang].orEmpty(),
                onValueChange = { drafts[lang] = it },
                placeholder = { Text(stringResource(R.string.player_lyrics_placeholder, lang.nativeName)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                textStyle = MaterialTheme.typography.bodyLarge,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = scheme.primary),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                embedded?.let { text ->
                    TextButton(onClick = { drafts[lang] = text }) { Text(stringResource(R.string.player_use_file_lyrics), color = scheme.primary) }
                }
                Spacer(Modifier.weight(1f))
                if (drafts[lang].orEmpty().isNotEmpty()) {
                    TextButton(onClick = { drafts[lang] = "" }) { Text(stringResource(R.string.player_clear), color = scheme.error) }
                }
            }
            Text(
                stringResource(R.string.player_lyrics_saved_note),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
            )
        }
    }
}

// ═════════════════════════════════ Lyric image ═════════════════════════════════

/** Pick lines, a look and a size, then share the picture to WhatsApp or anywhere else. */
@Composable
fun LyricImageScreen(vm: MusicViewModel, nav: Navigator, songId: Long) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val song = vm.songById(songId)
    val langTag by vm.languageTag.collectAsStateWithLifecycle()
    val version by vm.lyricsVersion.collectAsStateWithLifecycle()
    val accent = Brand.colors.accentGradient.let { it.first().toArgb() to it.last().toArgb() }

    val lyrics by produceState<com.chandra.offlinebeats.data.SongLyrics?>(null, songId, version) {
        value = song?.let { vm.lyricsFor(it, AppLanguage.resolve(langTag)) }
    }
    var versionKey by remember(songId) { mutableStateOf<AppLanguage?>(null) }
    val text = lyrics?.let { l -> versionKey?.let { l.saved[it] } ?: l.text }.orEmpty()
    val lines = remember(text) { text.lines().map { it.trim() }.filter { it.isNotEmpty() } }
    var picked by remember(text) { mutableStateOf(lines.take(4).indices.toSet()) }
    var custom by remember(songId) { mutableStateOf("") }
    var style by remember { mutableStateOf(CardStyle.AlbumArt) }
    var shape by remember { mutableStateOf(CardShape.Square) }
    var font by remember { mutableStateOf(CardFont.Modern) }
    var notice by remember { mutableStateOf<String?>(null) }

    val chosen = if (lines.isEmpty()) custom.trim() else picked.sorted().mapNotNull(lines::getOrNull).joinToString("\n")
    val art by produceState<Bitmap?>(null, songId) {
        value = song?.let { withContext(Dispatchers.IO) { LyricImage.loadArt(context, it) } }
    }
    val image by produceState<Bitmap?>(null, chosen, style, shape, font, art, accent) {
        if (song == null || chosen.isBlank()) { value = null; return@produceState }
        value = withContext(Dispatchers.Default) {
            LyricImage.render(CardSpec(chosen, song.title, song.artist, style, shape, font, accent), art)
        }
    }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.player_share_lyrics), onBack = nav::back)
            if (song == null) {
                CenterMessage { Text(stringResource(R.string.player_song_missing)) }
                return@Column
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
                item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 40.dp, vertical = 8.dp)
                            .heightIn(max = 420.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = image
                        if (bmp == null) {
                            Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                                if (chosen.isBlank()) Text(stringResource(R.string.player_pick_lines), color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                else CircularProgressIndicator(color = scheme.primary)
                            }
                        } else {
                            Image(
                                bmp.asImageBitmap(),
                                contentDescription = stringResource(R.string.player_cd_lyric_preview),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .heightIn(max = 420.dp),
                            )
                        }
                    }
                }
                item { OptionRow(stringResource(R.string.player_look), CardStyle.entries, style, { stringResource(it.labelRes) }) { style = it } }
                item { OptionRow(stringResource(R.string.player_info_size), CardShape.entries, shape, { stringResource(it.labelRes) }) { shape = it } }
                item { OptionRow(stringResource(R.string.player_font), CardFont.entries, font, { stringResource(it.labelRes) }) { font = it } }
                val versions = lyrics?.saved?.keys.orEmpty()
                if (versions.size > 1) {
                    item { OptionRow(stringResource(R.string.player_lyrics_language), versions.toList(), versionKey ?: lyrics?.language ?: versions.first(), { it.nativeName }) { versionKey = it } }
                }
                if (lines.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.player_no_lyrics_type),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                        OutlinedTextField(
                            value = custom,
                            onValueChange = { custom = it.take(300) },
                            placeholder = { Text(stringResource(R.string.player_line_placeholder)) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = scheme.primary),
                        )
                        TextButton(onClick = { nav.push(Route.EditLyrics(songId)) }, modifier = Modifier.padding(start = 8.dp)) {
                            Text(stringResource(R.string.player_add_lyrics), color = scheme.primary)
                        }
                    }
                } else {
                    item {
                        Text(
                            stringResource(R.string.player_tap_lines, picked.size),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp),
                        )
                    }
                    itemsIndexed(lines) { i, line ->
                        val on = i in picked
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { picked = if (on) picked - i else if (picked.size < 8) picked + i else picked }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                if (on) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = if (on) scheme.primary else scheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(line, style = MaterialTheme.typography.bodyLarge, color = if (on) scheme.onSurface else scheme.onSurfaceVariant)
                        }
                    }
                }
            }
            notice?.let {
                Text(it, color = scheme.primary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 20.dp))
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val bmp = image
                val name = "${song.title} lyrics"
                if (hasWhatsApp(context)) {
                    TealButton("WhatsApp", {
                        bmp?.let { scope.launch { shareImage(context, it, name, "com.whatsapp") } }
                    }, Modifier.weight(1f), enabled = bmp != null)
                }
                OutlinedButton(
                    onClick = { bmp?.let { scope.launch { shareImage(context, it, name, null) } } },
                    enabled = bmp != null,
                    border = BorderStroke(1.dp, scheme.primary),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                ) {
                    Icon(Icons.Rounded.Share, null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.player_share), color = scheme.primary)
                }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    OutlinedButton(
                        onClick = {
                            bmp?.let {
                                scope.launch {
                                    val ok = withContext(Dispatchers.IO) { LyricImage.saveToGallery(context, it, name) }
                                    notice = context.getString(if (ok) R.string.player_saved_gallery else R.string.player_save_failed)
                                }
                            }
                        },
                        enabled = bmp != null,
                        border = BorderStroke(1.dp, scheme.primary),
                        modifier = Modifier.height(52.dp),
                    ) { Icon(Icons.Rounded.Save, contentDescription = stringResource(R.string.player_cd_save_gallery), tint = scheme.primary) }
                }
            }
        }
    }
}

@Composable
private fun <T> OptionRow(title: String, options: List<T>, selected: T, label: @Composable (T) -> String, onPick: (T) -> Unit) {
    Column(Modifier.padding(top = 10.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, bottom = 4.dp),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { o -> Pill(label(o), o == selected) { onPick(o) } }
        }
    }
}

private fun hasWhatsApp(context: Context): Boolean = runCatching {
    context.packageManager.getPackageInfo("com.whatsapp", 0); true
}.getOrDefault(false)

private suspend fun shareImage(context: Context, bitmap: Bitmap, name: String, targetPackage: String?) {
    val file: File = withContext(Dispatchers.IO) { LyricImage.writeForSharing(context, bitmap, name) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(file.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        targetPackage?.let { setPackage(it) }
    }
    runCatching {
        context.startActivity(if (targetPackage != null) send else Intent.createChooser(send, context.getString(R.string.player_share_lyrics)))
    }.onFailure {
        // WhatsApp missing or refused: fall back to the share sheet.
        if (targetPackage != null) runCatching { context.startActivity(Intent.createChooser(send.setPackage(null), context.getString(R.string.player_share_lyrics))) }
    }
}
