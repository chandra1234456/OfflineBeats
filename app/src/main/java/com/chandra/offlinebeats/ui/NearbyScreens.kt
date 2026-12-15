package com.chandra.offlinebeats.ui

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

private fun hasAll(context: Context, perms: Array<String>) =
    perms.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

/** Asks for the Nearby permissions once, then runs [onReady]; shows why when refused. */
@Composable
private fun NearbyPermissionGate(onReady: () -> Unit, content: @Composable (granted: Boolean, ask: () -> Unit) -> Unit) {
    val context = LocalContext.current
    val perms = remember { nearbyPermissions() }
    var granted by remember { mutableStateOf(hasAll(context, perms)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        granted = result.values.all { it }
        if (granted) onReady()
    }
    LaunchedEffect(Unit) { if (granted) onReady() else launcher.launch(perms) }
    content(granted) { launcher.launch(perms) }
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
        value = invite?.let { withContext(Dispatchers.Default) { QrShare.render(it.encode(), 720) } }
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
        if (b != null) Image(b.asImageBitmap(), stringResource(R.string.nx_qr_cd), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        else CircularProgressIndicator(color = scheme.primary)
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
private fun PackCard(name: String, songs: Int, playlists: Int, bytes: Long, withAudio: Boolean, from: String?) {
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
private fun Spinner(text: String) {
    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Progress(sent: Long, total: Long, sending: Boolean) {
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
private fun Outcome(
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
        Icon(icon, null, tint = if (ok) scheme.primary else scheme.error, modifier = Modifier.size(64.dp))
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
private fun PermissionNeeded(ask: () -> Unit) {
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
