package com.chandra.offlinebeats.ui

import android.util.Size
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.chandra.offlinebeats.R
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chandra.offlinebeats.data.QrBuild
import com.chandra.offlinebeats.data.QrMatch
import com.chandra.offlinebeats.data.QrPayload
import com.chandra.offlinebeats.data.QrShare
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

// ═════════════════════════════════ Show a QR code ═════════════════════════════════

/** A QR code for one song or one playlist, to scan with OfflineBeats on another phone. */
@Composable
fun QrShareScreen(vm: MusicViewModel, nav: Navigator, songId: Long?, playlistId: Long?) {
    val context = LocalContext.current
    val data by vm.playlistData.collectAsStateWithLifecycle()
    val songs by vm.exportableSongs.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme

    val playlist = playlistId?.let { id -> data.playlists.firstOrNull { it.id == id } }
    val song = songId?.let(vm::songById)
    val title = playlist?.name ?: song?.title ?: ""
    val list = remember(playlist, song, songs) {
        when {
            playlist != null -> {
                val byId = songs.associateBy { it.id }
                playlist.songIds.mapNotNull(byId::get)
            }
            song != null -> listOf(song)
            else -> emptyList()
        }
    }
    val build by produceState<QrBuild?>(null, list) {
        if (list.isEmpty()) return@produceState
        value = withContext(Dispatchers.Default) {
            val items = withContext(Dispatchers.IO) { list.map { QrShare.itemFor(context, it) } }
            QrShare.build(QrPayload(isPlaylist = playlist != null, name = title, items = items))
        }
    }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.share_qr_title), onBack = nav::back)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    if (playlist != null) stringResource(R.string.share_qr_playlist_songs, list.size) else song?.artist.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(20.dp))
                when (val b = build) {
                    null -> Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
                        if (list.isEmpty()) Text(stringResource(R.string.share_qr_nothing), color = scheme.onSurfaceVariant)
                        else CircularProgressIndicator(color = scheme.primary)
                    }
                    is QrBuild.Ok -> {
                        // Always black on white so any camera can read it, in light or dark theme.
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color.White)
                                .padding(14.dp),
                        ) {
                            Image(b.bitmap.asImageBitmap(), stringResource(R.string.share_qr_cd_code_for, title), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            stringResource(R.string.share_qr_how_to_scan),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                    is QrBuild.TooLarge -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.AutoMirrored.Rounded.HelpOutline, null, tint = scheme.primary, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.share_qr_too_large, b.songCount, b.maxSongs),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.share_qr_details_only),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                OutlinedButton(
                    onClick = {
                        nav.push(
                            if (playlist != null) Route.Export(playlistIds = listOf(playlist.id))
                            else Route.Export(songIds = list.map { it.id })
                        )
                    },
                    border = BorderStroke(1.dp, scheme.primary),
                    enabled = list.isNotEmpty(),
                ) {
                    Icon(Icons.Rounded.Inventory2, null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.share_qr_send_as_pack), color = scheme.primary)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

// ═════════════════════════════════ Scan a QR code ═════════════════════════════════

@Composable
fun QrScanScreen(vm: MusicViewModel, nav: Navigator) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var payload by remember { mutableStateOf<QrPayload?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var hasCamera by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCamera = it }
    var leaving by remember { mutableStateOf(false) }
    val onText: (String) -> Unit = { text ->
        if (text.startsWith(com.chandra.offlinebeats.data.HotspotTransfer.PREFIX)) {
            // Beta fast transfer: join the sender's private Wi-Fi and download.
            if (!leaving) {
                leaving = true
                nav.back()
                nav.push(Route.HotspotReceive(text))
            }
        } else if (text.startsWith(com.chandra.offlinebeats.data.TransferInvite.PREFIX)) {
            // A transfer invitation from "Send to a nearby phone": go to the receive screen (once).
            if (!leaving) {
                leaving = true
                nav.back()
                nav.push(Route.NearbyReceive(text))
            }
        } else {
            val p = QrShare.decode(text)
            if (p != null && p.items.isNotEmpty()) payload = p else message = context.getString(R.string.share_qr_not_ours)
        }
    }
    // While the photo picker is open (or a picture is being read) the camera stops analysing,
    // so slower phones stay responsive.
    var picking by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) { picking = false; return@rememberLauncherForActivityResult }
        reading = true
        scope.launch {
            val text = withContext(Dispatchers.IO) { QrShare.decodeImage(context, uri) }
            reading = false
            picking = false
            if (text == null) message = context.getString(R.string.share_qr_none_in_image) else onText(text)
        }
    }
    LaunchedEffect(Unit) { if (!hasCamera) askCamera.launch(Manifest.permission.CAMERA) }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(if (payload == null) stringResource(R.string.share_qr_scan_title) else stringResource(R.string.share_qr_shared_with_you), onBack = {
                if (payload != null) payload = null else nav.back()
            })
            val p = payload
            if (p != null) {
                QrResult(vm, nav, p)
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.Black)
                            .border(2.dp, scheme.primary, RoundedCornerShape(24.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (hasCamera && !picking) {
                            CameraScanner(onText)
                        } else if (hasCamera) {
                            CircularProgressIndicator(color = scheme.primary)
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                                Icon(Icons.Rounded.QrCodeScanner, null, tint = Color.White, modifier = Modifier.size(48.dp))
                                Spacer(Modifier.height(10.dp))
                                Text(stringResource(R.string.share_qr_camera_needed), color = Color.White, textAlign = TextAlign.Center)
                                TextButton(onClick = { askCamera.launch(Manifest.permission.CAMERA) }) { Text(stringResource(R.string.share_qr_allow_camera), color = scheme.primary) }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.share_qr_point_at_code), textAlign = TextAlign.Center, color = scheme.onSurfaceVariant)
                    message?.let {
                        Spacer(Modifier.height(10.dp))
                        Text(it, color = scheme.error, textAlign = TextAlign.Center)
                    }
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = {
                            if (!picking) {
                                message = null
                                picking = true
                                pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        },
                        enabled = !reading,
                        border = BorderStroke(1.dp, scheme.primary),
                    ) {
                        if (reading) CircularProgressIndicator(Modifier.size(18.dp), color = scheme.primary, strokeWidth = 2.dp)
                        else Icon(Icons.Rounded.Image, null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (reading) R.string.feat_reading_picture else R.string.share_qr_scan_photo), color = scheme.primary)
                    }
                }
            }
        }
    }
}

/** CameraX preview + ZXing on each frame; reports the first code it reads. */
@Composable
private fun CameraScanner(onText: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val found = remember { AtomicBoolean(false) }
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }

    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            val p = runCatching { future.get() }.getOrNull() ?: return@addListener
            provider = p
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val reader = MultiFormatReader().apply { setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE))) }
            // Small frames (about 640×480) are plenty for a QR code and much cheaper to decode.
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                        .build(),
                )
                .build()
            var lastScan = 0L
            analysis.setAnalyzer(executor) { image ->
                try {
                    // At most ~6 decodes a second: leaves the CPU free for taps and scrolling.
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (!found.get() && now - lastScan >= 160) {
                        lastScan = now
                        val plane = image.planes[0]
                        val buffer = plane.buffer
                        val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
                        val source = PlanarYUVLuminanceSource(
                            bytes, plane.rowStride, image.height, 0, 0, image.width, image.height, false,
                        )
                        val text = runCatching { reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text }.getOrNull()
                        if (text != null && found.compareAndSet(false, true)) {
                            ContextCompat.getMainExecutor(context).execute {
                                onText(text)
                                // Allow another try if that code wasn't ours.
                                found.set(false)
                            }
                        }
                    }
                } finally {
                    reader.reset()
                    image.close()
                }
            }
            runCatching {
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            provider?.unbindAll()
            executor.shutdown()
        }
    }
    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
}

@Composable
private fun QrResult(vm: MusicViewModel, nav: Navigator, payload: QrPayload) {
    val context = LocalContext.current
    val device by vm.deviceSongs.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    var created by remember { mutableStateOf(false) }
    // A received songpack opens the import screen; this list refreshes when it finishes.
    val pickPack = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.openPack(uri) }
    val matches by produceState<List<QrMatch>?>(null, payload, device) {
        value = withContext(Dispatchers.IO) { QrShare.match(context, payload.items, device) }
    }

    val list = matches
    if (list == null) {
        CenterMessage { CircularProgressIndicator(color = scheme.primary) }
        return
    }
    val found = list.mapNotNull { it.song }
    val missing = list.count { it.song == null }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = scheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(if (payload.isPlaylist) stringResource(R.string.share_qr_kind_playlist) else stringResource(R.string.share_qr_kind_song), style = MaterialTheme.typography.labelMedium, color = scheme.primary)
                    Text(payload.name, style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.share_qr_found_on_phone, found.size, list.size) +
                            if (missing > 0) " · " + stringResource(R.string.share_qr_n_missing, missing) else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    when {
                        payload.isPlaylist && created -> Text(stringResource(R.string.share_qr_playlist_created), color = scheme.primary)
                        payload.isPlaylist -> TealButton(
                            if (missing == 0) stringResource(R.string.share_qr_create_playlist) else stringResource(R.string.share_qr_create_playlist_n, found.size),
                            onClick = {
                                vm.createPlaylist(payload.name, null, found.map { it.id })
                                created = true
                            },
                            enabled = found.isNotEmpty(),
                        )
                        found.isNotEmpty() -> TealButton(stringResource(R.string.share_qr_play), { vm.play(found, 0); nav.push(Route.NowPlaying) })
                    }
                }
            }
        }
        if (missing > 0) {
            item { GetAudioCard(missing, onOpenPack = { pickPack.launch(arrayOf("*/*")) }) }
        }
        items(list) { m ->
            QrMatchRow(m)
        }
    }
}

@Composable
private fun QrMatchRow(m: QrMatch) {
    val scheme = MaterialTheme.colorScheme
    val (icon, label, tint) = when {
        m.song != null && m.exact -> Triple(Icons.Rounded.CheckCircle, stringResource(R.string.share_qr_on_this_phone), scheme.primary)
        m.song != null -> Triple(Icons.Rounded.CheckCircle, stringResource(R.string.share_qr_similar_version), scheme.primary)
        else -> Triple(Icons.Rounded.RemoveCircleOutline, stringResource(R.string.share_qr_missing), scheme.onSurfaceVariant)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(m.song?.title ?: m.item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(m.song?.artist ?: m.item.artist, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

/**
 * A QR code carries song details only — never the audio (a QR code holds about 3 KB; a song is
 * megabytes, and OfflineBeats has no internet access). This explains how to get the missing files.
 */
@Composable
private fun GetAudioCard(missing: Int, onOpenPack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = scheme.primary.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                if (missing == 1) stringResource(R.string.share_qr_one_not_on_phone) else stringResource(R.string.share_qr_n_not_on_phone, missing),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.share_qr_get_audio_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            listOf(
                stringResource(R.string.share_qr_step_1),
                stringResource(R.string.share_qr_step_2),
                stringResource(R.string.share_qr_step_3),
            ).forEachIndexed { i, step ->
                Row(Modifier.padding(vertical = 4.dp)) {
                    Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = scheme.primary, modifier = Modifier.width(22.dp))
                    Text(step, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                }
            }
            Spacer(Modifier.height(12.dp))
            TealButton(stringResource(R.string.share_qr_open_received), onOpenPack)
        }
    }
}
