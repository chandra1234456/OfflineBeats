package com.chandra.offlinebeats.ui

import android.content.Intent
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.rounded.Copyright
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chandra.offlinebeats.R
import com.chandra.offlinebeats.data.QrShare
import com.chandra.offlinebeats.data.ReceivedPack
import com.chandra.offlinebeats.data.TransferInvite
import com.chandra.offlinebeats.data.TransferState
import com.chandra.offlinebeats.data.formatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Runtime permissions Nearby Connections needs on this Android version (no internet involved). */
fun nearbyPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE,
        Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.NEARBY_WIFI_DEVICES,
    )
    Build.VERSION.SDK_INT >= 31 -> arrayOf(
        Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE,
        Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.ACCESS_FINE_LOCATION,
    )
    Build.VERSION.SDK_INT >= 29 -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    else -> arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)
}

internal fun hasAll(context: Context, perms: Array<String>) =
    perms.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

/** Which radios are on. Nearby needs Bluetooth; Location too on Android 12 and older; Wi-Fi makes it fast. */
internal data class Radios(val bluetooth: Boolean, val wifi: Boolean, val location: Boolean) {
    val ready get() = bluetooth && location
}

internal fun locationNeeded() = Build.VERSION.SDK_INT <= 32

@android.annotation.SuppressLint("MissingPermission")
internal fun readRadios(context: Context): Radios {
    val bt = runCatching {
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as android.bluetooth.BluetoothManager).adapter?.isEnabled == true
    }.getOrDefault(false)
    val wifi = runCatching {
        (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager).isWifiEnabled
    }.getOrDefault(false)
    val loc = !locationNeeded() || runCatching {
        androidx.core.location.LocationManagerCompat.isLocationEnabled(
            context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager,
        )
    }.getOrDefault(true)
    return Radios(bt, wifi, loc)
}

/**
 * Asks for the Nearby permissions, then makes sure Bluetooth (and Location on older Android) are on
 * before starting, with a button for each one that is off. Runs [onReady] once everything is ready.
 */
@Composable
private fun NearbyPermissionGate(onReady: () -> Unit, content: @Composable (granted: Boolean, ask: () -> Unit) -> Unit) {
    val context = LocalContext.current
    val perms = remember { nearbyPermissions() }
    var granted by remember { mutableStateOf(hasAll(context, perms)) }
    var radios by remember { mutableStateOf(readRadios(context)) }
    var started by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        granted = result.values.all { it }
    }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(perms) }
    // Settings change outside the app: look again every second while this screen is open.
    LaunchedEffect(Unit) {
        while (true) {
            radios = readRadios(context)
            delay(1000)
        }
    }
    LaunchedEffect(granted, radios.ready) {
        if (granted && radios.ready && !started) {
            started = true
            onReady()
        }
    }
    if (granted && !radios.ready) {
        // Turned off (before or during a transfer): ask again, then start over automatically.
        started = false
        RadiosNeeded(radios)
        return
    }
    content(granted) { launcher.launch(perms) }
}

/** "Turn these on": one row per setting that is off, each with a button that opens it. */
@Composable
private fun RadiosNeeded(r: Radios) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val openBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.PhoneAndroid, null, tint = scheme.primary, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.nx_radios_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.nx_radios_body), color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        RadioRow(stringResource(R.string.nx_radio_bluetooth), r.bluetooth, required = true) {
            runCatching { openBluetooth.launch(Intent(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                .onFailure { runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) } }
        }
        if (locationNeeded()) {
            RadioRow(stringResource(R.string.nx_radio_location), r.location, required = true) {
                runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
            }
        }
        RadioRow(stringResource(R.string.nx_radio_wifi), r.wifi, required = false) {
            val panel = if (Build.VERSION.SDK_INT >= 29) Intent(android.provider.Settings.Panel.ACTION_WIFI)
            else Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)
            runCatching { context.startActivity(panel) }
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.nx_radios_auto), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun RadioRow(label: String, on: Boolean, required: Boolean, onTurnOn: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (on) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, null,
            tint = if (on) scheme.primary else if (required) scheme.error else scheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(if (on) R.string.nx_radio_on else if (required) R.string.nx_radio_needed else R.string.nx_radio_faster),
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            )
        }
        if (!on) TextButton(onClick = onTurnOn) { Text(stringResource(R.string.nx_radio_turn_on), color = scheme.primary) }
    }
}

// ═════════════════════════════════ Send ═════════════════════════════════

/** Sender: shows a one-time QR code, asks to approve the phone that scans it, then sends. */
@Composable
fun NearbySendScreen(vm: MusicViewModel, nav: Navigator) {
    val state by vm.transferState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    DisposableEffect(Unit) { onDispose { vm.stopTransfer() } }
    BackHandler { nav.back() }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.nx_send_title), onBack = nav::back)
            NearbyPermissionGate(onReady = vm::startSending) { granted, ask ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (!granted) {
                        PermissionNeeded(ask)
                        return@Column
                    }
                    when (val s = state) {
                        TransferState.Idle -> Spinner(stringResource(R.string.nx_starting))
                        is TransferState.Waiting -> WaitingForScan(s.invite)
                        is TransferState.Approve -> {
                            WaitingForScan(null)
                            ApproveDialog(s.peerName, s.digits, onAllow = { vm.answerTransfer(true) }, onDecline = { vm.answerTransfer(false) })
                        }
                        is TransferState.Transferring -> Progress(s.sent, s.total, sending = true)
                        TransferState.Verifying -> Spinner(stringResource(R.string.nx_waiting_confirm))
                        is TransferState.Sent -> Outcome(
                            ok = true,
                            title = stringResource(R.string.nx_sent_title),
                            body = stringResource(R.string.nx_sent_body, s.peerName.ifBlank { stringResource(R.string.nx_other_phone) }),
                            action = stringResource(R.string.share_done), onAction = nav::back,
                        )
                        TransferState.Expired -> Outcome(
                            ok = false, icon = Icons.Rounded.TimerOff,
                            title = stringResource(R.string.nx_expired_title), body = stringResource(R.string.nx_expired_body),
                            action = stringResource(R.string.nx_new_code), onAction = vm::startSending,
                        )
                        is TransferState.Failed -> Outcome(
                            ok = false, title = stringResource(R.string.nx_failed_title), body = reasonText(s.reason),
                            action = stringResource(R.string.nx_try_again), onAction = vm::startSending,
                        )
                        else -> Spinner("")
                    }
                }
            }
        }
    }
}

/** "Share only music you own…": shown wherever songs leave the phone (export, nearby send). */
@Composable
fun RightsNote(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Copyright, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.share_rights_note), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

@Composable
private fun WaitingForScan(invite: TransferInvite?) {
    val scheme = MaterialTheme.colorScheme
    val qr by produceState<Bitmap?>(null, invite) {
        value = invite?.let { withContext(Dispatchers.Default) { QrShare.render(it.encode(), 720, forLogo = true) } }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(invite) { while (true) { now = System.currentTimeMillis(); delay(1000) } }

    Text(stringResource(R.string.nx_scan_this), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    Spacer(Modifier.height(6.dp))
    Text(stringResource(R.string.nx_scan_hint), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
    Spacer(Modifier.height(20.dp))
    Box(
        Modifier
            .size(260.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        val b = qr
        AnimatedVisibility(b != null, enter = fadeIn(tween(400)) + scaleIn(tween(400), initialScale = 0.85f)) {
            if (b != null) Box(contentAlignment = Alignment.Center) {
                Image(b.asImageBitmap(), stringResource(R.string.nx_qr_cd), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                // App logo in the middle (the code uses high error correction, so it still scans).
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF151515)),
                    contentAlignment = Alignment.Center,
                ) { LogoMark(Modifier.size(40.dp)) }
            }
        }
        if (b == null) CircularProgressIndicator(color = scheme.primary)
    }
    if (invite != null) {
        Spacer(Modifier.height(14.dp))
        val left = ((invite.expiresAt - now) / 1000).coerceAtLeast(0)
        Text(
            stringResource(R.string.nx_expires_in, "%d:%02d".format(left / 60, left % 60)),
            style = MaterialTheme.typography.labelLarge,
            color = scheme.primary,
        )
        Spacer(Modifier.height(16.dp))
        RightsNote()
        Spacer(Modifier.height(20.dp))
        PackCard(invite.fileName, invite.songs, invite.playlists, invite.bytes, invite.withAudio, from = null)
        Spacer(Modifier.height(20.dp))
        TransferChecklist()
    }
}

/** What both people need for a successful transfer, shown under the QR code. */
@Composable
fun TransferChecklist(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    @Composable
    fun Section(title: String, lines: List<Int>) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = scheme.primary, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        lines.forEachIndexed { i, res ->
            Row(Modifier.padding(vertical = 3.dp)) {
                Text("${i + 1}.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.width(22.dp))
                Text(stringResource(res), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.nx_steps_title), style = MaterialTheme.typography.titleMedium)
        Section(stringResource(R.string.nx_steps_both), listOf(R.string.nx_step_both_1, R.string.nx_step_both_2, R.string.nx_step_both_3))
        Section(stringResource(R.string.nx_steps_friend), listOf(R.string.nx_step_friend_1, R.string.nx_step_friend_2, R.string.nx_step_friend_3))
        Section(stringResource(R.string.nx_steps_you), listOf(R.string.nx_step_you_1, R.string.nx_step_you_2))
    }
}

@Composable
private fun ApproveDialog(peer: String, digits: String, onAllow: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        icon = { Icon(Icons.Rounded.PhoneAndroid, null) },
        title = { Text(stringResource(R.string.nx_approve_title, peer.ifBlank { stringResource(R.string.nx_other_phone) })) },
        text = {
            Column {
                Text(stringResource(R.string.nx_approve_body))
                Spacer(Modifier.height(12.dp))
                Text(digits, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, letterSpacing = 6.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        },
        confirmButton = { TextButton(onClick = onAllow) { Text(stringResource(R.string.nx_allow)) } },
        dismissButton = { TextButton(onClick = onDecline) { Text(stringResource(R.string.nx_decline)) } },
    )
}

// ═════════════════════════════════ Receive ═════════════════════════════════

/** Receiver: after scanning, shows who is sending what and connects only when the user taps Connect. */
@Composable
fun NearbyReceiveScreen(vm: MusicViewModel, nav: Navigator, inviteText: String) {
    val invite = remember(inviteText) { TransferInvite.decode(inviteText) }
    val state by vm.transferState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    var confirmed by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { vm.stopTransfer() } }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.nx_receive_title), onBack = nav::back)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (invite == null) {
                    Outcome(false, title = stringResource(R.string.nx_bad_code), body = stringResource(R.string.share_qr_not_ours), action = stringResource(R.string.share_done), onAction = nav::back)
                    return@Column
                }
                if (!confirmed) {
                    Text(stringResource(R.string.nx_offer_title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(20.dp))
                    PackCard(invite.fileName, invite.songs, invite.playlists, invite.bytes, invite.withAudio, from = invite.senderName)
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.nx_offer_note), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(24.dp))
                    if (invite.expired) {
                        Outcome(false, icon = Icons.Rounded.TimerOff, title = stringResource(R.string.nx_expired_title), body = stringResource(R.string.nx_expired_receiver), action = stringResource(R.string.share_done), onAction = nav::back)
                    } else {
                        TealButton(stringResource(R.string.nx_connect), { confirmed = true }, Modifier.fillMaxWidth())
                        TextButton(onClick = nav::back) { Text(stringResource(R.string.nx_decline)) }
                    }
                    return@Column
                }
                NearbyPermissionGate(onReady = { vm.startReceiving(invite) }) { granted, ask ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (!granted) {
                            PermissionNeeded(ask)
                            return@Column
                        }
                        when (val s = state) {
                            TransferState.Idle, TransferState.Searching -> Spinner(stringResource(R.string.nx_searching, invite.senderName))
                            is TransferState.AwaitingApproval -> {
                                Spinner(stringResource(R.string.nx_awaiting_approval))
                                Spacer(Modifier.height(12.dp))
                                Text(stringResource(R.string.nx_code_should_match), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                Text(s.digits, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, letterSpacing = 6.sp)
                            }
                            is TransferState.Transferring -> Progress(s.sent, s.total, sending = false)
                            TransferState.Verifying -> Spinner(stringResource(R.string.nx_verifying))
                            is TransferState.Received -> Outcome(
                                ok = true,
                                title = stringResource(R.string.nx_received_title),
                                body = stringResource(R.string.nx_received_body),
                                action = stringResource(R.string.nx_review_import),
                                // Leave this screen first so "back" from the import returns to where the user was.
                                onAction = { val pack = s.pack; nav.back(); vm.openReceived(pack) },
                                secondary = stringResource(R.string.nx_later), onSecondary = nav::back,
                            )
                            TransferState.Expired -> Outcome(false, icon = Icons.Rounded.TimerOff, title = stringResource(R.string.nx_expired_title), body = stringResource(R.string.nx_expired_receiver), action = stringResource(R.string.share_done), onAction = nav::back)
                            is TransferState.Failed -> Outcome(
                                ok = false, title = stringResource(R.string.nx_failed_title), body = reasonText(s.reason),
                                action = stringResource(R.string.nx_try_again), onAction = { vm.startReceiving(invite) },
                            )
                            else -> Spinner("")
                        }
                    }
                }
            }
        }
    }
}

// ═════════════════════════════════ Received packs prompt ═════════════════════════════════

/**
 * Shown on Home while a received pack waits for review, including after the app was closed and
 * reopened. Opening it goes to the normal import preview; nothing is imported automatically.
 */
@Composable
fun ReceivedPacksBanner(vm: MusicViewModel) {
    val packs by vm.receivedPacks.collectAsStateWithLifecycle()
    val importState by vm.importState.collectAsStateWithLifecycle()
    val pack = packs.firstOrNull() ?: return
    if (importState !is ImportState.Idle) return
    var confirmDelete by remember { mutableStateOf<ReceivedPack?>(null) }
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = scheme.primaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable { vm.openReceived(pack) },
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Inventory2, null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (packs.size > 1) stringResource(R.string.nx_banner_many, packs.size) else stringResource(R.string.nx_banner_one, pack.from.ifBlank { stringResource(R.string.nx_other_phone) }),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onPrimaryContainer,
                )
                Text(
                    stringResource(R.string.nx_pack_line, pack.songs, pack.playlists, formatSize(pack.sizeBytes)),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
                Text(stringResource(R.string.nx_review_import), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
            }
            IconButton(onClick = { confirmDelete = pack }) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.nx_delete_pack), tint = scheme.onPrimaryContainer)
            }
        }
    }
    confirmDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.nx_delete_pack)) },
            text = { Text(stringResource(R.string.nx_delete_pack_body)) },
            confirmButton = { TextButton(onClick = { vm.deleteReceived(p); confirmDelete = null }) { Text(stringResource(R.string.nx_delete), color = scheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.nx_keep)) } },
        )
    }
}

/** One line in the import summary about the received package file. */
@Composable
fun ReceivedCleanupNote(status: ReceivedCleanup, onDelete: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var confirm by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(14.dp), color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(
                    when (status) {
                        ReceivedCleanup.Removed -> R.string.nx_cleanup_removed
                        ReceivedCleanup.RemoveFailed -> R.string.nx_cleanup_failed
                        ReceivedCleanup.Kept -> R.string.nx_cleanup_kept
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (status != ReceivedCleanup.Removed) {
                TextButton(onClick = { confirm = true }) { Text(stringResource(R.string.nx_delete_pack), color = scheme.error) }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.nx_delete_pack)) },
            text = { Text(stringResource(R.string.nx_delete_pack_body)) },
            confirmButton = { TextButton(onClick = { onDelete(); confirm = false }) { Text(stringResource(R.string.nx_delete), color = scheme.error) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.nx_keep)) } },
        )
    }
}

// ═════════════════════════════════ Pieces ═════════════════════════════════

@Composable
internal fun PackCard(name: String, songs: Int, playlists: Int, bytes: Long, withAudio: Boolean, from: String?) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Inventory2, null, tint = scheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2)
            }
            Spacer(Modifier.height(12.dp))
            if (from != null) SummaryRow(stringResource(R.string.nx_from), from.ifBlank { stringResource(R.string.nx_other_phone) })
            SummaryRow(stringResource(R.string.share_total_songs), "$songs")
            SummaryRow(stringResource(R.string.share_playlists), "$playlists")
            SummaryRow(stringResource(R.string.nx_audio_files), stringResource(if (withAudio) R.string.nx_included else R.string.nx_details_only))
            SummaryRow(stringResource(R.string.nx_size), formatSize(bytes))
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun Spinner(text: String) {
    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        PulseLogo()
        Spacer(Modifier.height(20.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}

/** App logo with rings spreading out like a radio signal: "looking for the other phone". */
@Composable
private fun PulseLogo() {
    val accent = MaterialTheme.colorScheme.primary
    val t = rememberInfiniteTransition(label = "pulse")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "phase")
    Box(Modifier.size(160.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val maxR = size.minDimension / 2
            repeat(3) { k ->
                val p = (phase + k / 3f) % 1f
                drawCircle(accent.copy(alpha = (1f - p) * 0.45f), radius = maxR * (0.35f + 0.65f * p), style = Stroke(width = 3.dp.toPx()))
            }
        }
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(accent.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) { LogoMark(Modifier.size(52.dp)) }
    }
}

@Composable
internal fun Progress(sent: Long, total: Long, sending: Boolean) {
    val fraction = if (total > 0) (sent.toFloat() / total).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(if (sending) R.string.nx_sending else R.string.nx_receiving), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(20.dp))
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
        Spacer(Modifier.height(10.dp))
        Text("${(fraction * 100).toInt()}%  ·  ${formatSize(sent)} / ${formatSize(total)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.nx_keep_close), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun Outcome(
    ok: Boolean,
    title: String,
    body: String,
    action: String,
    onAction: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // Pops in with a small bounce.
        val pop = remember { Animatable(0.4f) }
        LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f)) }
        Icon(icon, null, tint = if (ok) scheme.primary else scheme.error, modifier = Modifier.size(64.dp).scale(pop.value))
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        TealButton(action, onAction, Modifier.fillMaxWidth())
        if (secondary != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onSecondary, border = BorderStroke(1.dp, scheme.primary), modifier = Modifier.fillMaxWidth()) {
                Text(secondary, color = scheme.primary)
            }
        }
    }
}

@Composable
internal fun PermissionNeeded(ask: () -> Unit) {
    Outcome(
        ok = false,
        icon = Icons.Rounded.PhoneAndroid,
        title = stringResource(R.string.nx_perm_title),
        body = stringResource(R.string.nx_perm_body),
        action = stringResource(R.string.nx_perm_allow),
        onAction = ask,
    )
}

@Composable
private fun reasonText(r: TransferState.Reason): String = stringResource(
    when (r) {
        TransferState.Reason.Unavailable -> R.string.nx_err_unavailable
        TransferState.Reason.Rejected -> R.string.nx_err_rejected
        TransferState.Reason.NotFound -> R.string.nx_err_not_found
        TransferState.Reason.Disconnected -> R.string.nx_err_disconnected
        TransferState.Reason.Corrupt -> R.string.nx_err_corrupt
        TransferState.Reason.Storage -> R.string.nx_err_storage
        TransferState.Reason.Cancelled -> R.string.nx_err_cancelled
    }
)
