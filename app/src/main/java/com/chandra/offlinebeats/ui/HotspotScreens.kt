package com.chandra.offlinebeats.ui

import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chandra.offlinebeats.R
import com.chandra.offlinebeats.data.HotspotError
import com.chandra.offlinebeats.data.HotspotInvite
import com.chandra.offlinebeats.data.HotspotState
import com.chandra.offlinebeats.data.QrShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// Fast transfer (beta): the sender's phone makes a private Wi-Fi hotspot and serves one songpack;
// the receiver scans the QR code, joins that Wi-Fi and downloads it. No internet, no Bluetooth.

/**
 * Permissions, then the settings each side needs: Location on Android 12 and older (Android
 * requires it for hotspots and for joining by name), and Wi-Fi on for the receiver.
 */
@Composable
private fun HotspotGate(receiver: Boolean, onReady: () -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val perms = remember { nearbyPermissions() }
    var granted by remember { mutableStateOf(hasAll(context, perms)) }
    var radios by remember { mutableStateOf(readRadios(context)) }
    var started by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        granted = result.values.all { it }
    }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(perms) }
    LaunchedEffect(Unit) {
        while (true) {
            radios = readRadios(context)
            delay(1000)
        }
    }
    val ready = radios.location && (!receiver || radios.wifi)
    LaunchedEffect(granted, ready) {
        if (granted && ready && !started) {
            started = true
            onReady()
        }
    }
    when {
        !granted -> PermissionNeeded { launcher.launch(perms) }
        !ready && !started -> {
            val scheme = MaterialTheme.colorScheme
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Wifi, null, tint = scheme.primary, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.hs_settings_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                if (receiver) {
                    RadioRow(stringResource(R.string.nx_radio_wifi), radios.wifi, required = true) {
                        val panel = if (Build.VERSION.SDK_INT >= 29) Intent(android.provider.Settings.Panel.ACTION_WIFI)
                        else Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)
                        runCatching { context.startActivity(panel) }
                    }
                }
                if (locationNeeded()) {
                    RadioRow(stringResource(R.string.nx_radio_location), radios.location, required = true) {
                        runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.nx_radios_auto), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
        else -> content()
    }
}

@Composable
private fun errorText(e: HotspotError): String = stringResource(
    when (e) {
        HotspotError.TooOld -> R.string.hs_err_too_old
        HotspotError.Permission -> R.string.hs_err_permission
        HotspotError.TetheringOn -> R.string.hs_err_tethering
        HotspotError.HotspotFailed -> R.string.hs_err_hotspot
        HotspotError.JoinFailed -> R.string.hs_err_join
        HotspotError.ConnectFailed -> R.string.hs_err_connect
        HotspotError.BadCode -> R.string.hs_err_bad_code
        HotspotError.Corrupt -> R.string.nx_err_corrupt
        HotspotError.Storage -> R.string.nx_err_storage
        HotspotError.Expired -> R.string.nx_expired_body
        HotspotError.Interrupted -> R.string.hs_err_interrupted
    }
)

// ═════════════════════════════════ Send ═════════════════════════════════

@Composable
fun HotspotSendScreen(vm: MusicViewModel, nav: Navigator) {
    val state by vm.hotspotState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    DisposableEffect(Unit) { onDispose { vm.stopHotspot() } }
    BackHandler { nav.back() }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.hs_send_title), onBack = nav::back)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HotspotGate(receiver = false, onReady = vm::startHotspotSending) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        when (val s = state) {
                            HotspotState.Idle, HotspotState.Starting -> Spinner(stringResource(R.string.hs_starting))
                            is HotspotState.Waiting -> HotspotQr(s.invite)
                            is HotspotState.Sending -> Progress(s.sent, s.total, sending = true)
                            HotspotState.Sent -> Outcome(
                                ok = true, title = stringResource(R.string.nx_sent_title),
                                body = stringResource(R.string.hs_sent_body),
                                action = stringResource(R.string.share_done), onAction = nav::back,
                            )
                            is HotspotState.Failed -> Outcome(
                                ok = false,
                                icon = if (s.error == HotspotError.Expired) Icons.Rounded.TimerOff else androidx.compose.material.icons.Icons.Rounded.Wifi,
                                title = stringResource(R.string.nx_failed_title), body = errorText(s.error),
                                action = stringResource(R.string.nx_try_again), onAction = vm::startHotspotSending,
                            )
                            else -> Spinner("")
                        }
                    }
                }
            }
        }
    }
}

/** QR code (with the app logo) plus the Wi-Fi name and password for joining by hand. */
@Composable
private fun HotspotQr(invite: HotspotInvite) {
    val scheme = MaterialTheme.colorScheme
    val qr by produceState<Bitmap?>(null, invite) {
        value = withContext(Dispatchers.Default) { QrShare.render(invite.encode(), 720, forLogo = true) }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(invite) { while (true) { now = System.currentTimeMillis(); delay(1000) } }

    Text(stringResource(R.string.nx_scan_this), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    Spacer(Modifier.height(6.dp))
    Text(stringResource(R.string.hs_scan_hint), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
    Spacer(Modifier.height(20.dp))
    Box(
        Modifier
            .size(270.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        val b = qr
        AnimatedVisibility(b != null, enter = fadeIn(tween(400)) + scaleIn(tween(400), initialScale = 0.85f)) {
            if (b != null) Box(contentAlignment = Alignment.Center) {
                Image(b.asImageBitmap(), stringResource(R.string.nx_qr_cd), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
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
    Spacer(Modifier.height(14.dp))
    val left = ((invite.expiresAt - now) / 1000).coerceAtLeast(0)
    Text(stringResource(R.string.nx_expires_in, "%d:%02d".format(left / 60, left % 60)), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
    Spacer(Modifier.height(16.dp))
    // For a receiver that can't scan (or an old phone): join this Wi-Fi by hand, then scan again.
    SelectionContainer {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(14.dp),
        ) {
            Row { Text(stringResource(R.string.hs_wifi_name), Modifier.width(110.dp), color = scheme.onSurfaceVariant); Text(invite.ssid, fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.height(4.dp))
            Row { Text(stringResource(R.string.hs_wifi_password), Modifier.width(110.dp), color = scheme.onSurfaceVariant); Text(invite.password, fontWeight = FontWeight.SemiBold) }
        }
    }
    Spacer(Modifier.height(16.dp))
    RightsNote()
    Spacer(Modifier.height(16.dp))
    PackCard(invite.fileName, invite.songs, invite.playlists, invite.size, invite.withAudio, from = null)
    Spacer(Modifier.height(16.dp))
    HotspotSteps()
}

@Composable
private fun HotspotSteps() {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.nx_steps_title), style = MaterialTheme.typography.titleMedium)
        listOf(R.string.hs_step_1, R.string.hs_step_2, R.string.hs_step_3, R.string.hs_step_4).forEachIndexed { i, res ->
            Row(Modifier.padding(top = 6.dp)) {
                Text("${i + 1}.", color = scheme.onSurfaceVariant, modifier = Modifier.width(22.dp))
                Text(stringResource(res), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

// ═════════════════════════════════ Receive ═════════════════════════════════

@Composable
fun HotspotReceiveScreen(vm: MusicViewModel, nav: Navigator, code: String) {
    val state by vm.hotspotState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val invite = remember(code) { HotspotInvite.decode(code) }
    DisposableEffect(Unit) { onDispose { vm.stopHotspot() } }
    BackHandler { nav.back() }

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            TopBar(stringResource(R.string.hs_receive_title), onBack = nav::back)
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
                PackCard(invite.fileName, invite.songs, invite.playlists, invite.size, invite.withAudio, from = invite.sender)
                Spacer(Modifier.height(8.dp))
                HotspotGate(receiver = true, onReady = { vm.startHotspotReceiving(invite) }) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        when (val s = state) {
                            HotspotState.Idle, HotspotState.Joining -> {
                                Spinner(stringResource(R.string.hs_joining, invite.ssid))
                                Spacer(Modifier.height(8.dp))
                                Text(stringResource(R.string.hs_joining_hint), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            }
                            HotspotState.Connecting -> Spinner(stringResource(R.string.hs_connecting))
                            is HotspotState.Receiving -> Progress(s.got, s.total, sending = false)
                            is HotspotState.Received -> Outcome(
                                ok = true,
                                title = stringResource(R.string.nx_received_title),
                                body = stringResource(R.string.nx_received_body),
                                action = stringResource(R.string.nx_review_import),
                                onAction = { val pack = s.pack; nav.back(); vm.openReceived(pack) },
                                secondary = stringResource(R.string.nx_later), onSecondary = nav::back,
                            )
                            is HotspotState.Failed -> Outcome(
                                ok = false,
                                icon = if (s.error == HotspotError.Expired) Icons.Rounded.TimerOff else Icons.Rounded.Wifi,
                                title = stringResource(R.string.nx_failed_title), body = errorText(s.error),
                                action = stringResource(R.string.nx_try_again), onAction = { vm.startHotspotReceiving(invite) },
                                secondary = stringResource(R.string.share_done), onSecondary = nav::back,
                            )
                            else -> Spinner("")
                        }
                    }
                }
            }
        }
    }
}
