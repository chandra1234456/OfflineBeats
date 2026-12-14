package com.chandra.offlinebeats.data

import android.content.Context
import android.os.Build
import android.util.Base64
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Pairing invitation carried in the sender's QR code. Only a temporary session id, a one-time token
 * and the package details: no address, no account, nothing that works after the session ends.
 */
data class TransferInvite(
    val sessionId: String,
    val token: String,
    val senderName: String,
    val fileName: String,
    val songs: Int,
    val playlists: Int,
    val bytes: Long,
    val withAudio: Boolean,
    val expiresAt: Long,
) {
    fun encode(): String {
        val json = JSONObject()
            .put("s", sessionId).put("t", token).put("n", senderName).put("f", fileName)
            .put("c", songs).put("p", playlists).put("b", bytes).put("a", withAudio).put("e", expiresAt)
        return PREFIX + Base64.encodeToString(json.toString().toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    val expired: Boolean get() = System.currentTimeMillis() > expiresAt

    companion object {
        const val PREFIX = "OBNX1:"

        fun decode(text: String): TransferInvite? = runCatching {
            if (!text.startsWith(PREFIX)) return null
            val o = JSONObject(String(Base64.decode(text.removePrefix(PREFIX), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)))
            TransferInvite(
                sessionId = o.getString("s"), token = o.getString("t"), senderName = o.optString("n"),
                fileName = o.optString("f"), songs = o.optInt("c"), playlists = o.optInt("p"), bytes = o.optLong("b"),
                withAudio = o.optBoolean("a", true), expiresAt = o.getLong("e"),
            ).takeIf { it.sessionId.length in 6..32 && it.token.length in 16..64 }
        }.getOrNull()
    }
}

/** Where a transfer is. Both phones show the same steps. */
sealed interface TransferState {
    data object Idle : TransferState
    /** Sender: QR shown, waiting for a phone to scan it. */
    data class Waiting(val invite: TransferInvite) : TransferState
    /** Receiver: looking for the sender's phone. */
    data object Searching : TransferState
    /** Sender: a phone asks to connect; [digits] should match on both screens. */
    data class Approve(val peerName: String, val digits: String) : TransferState
    /** Receiver: waiting for the sender to tap Allow. */
    data class AwaitingApproval(val digits: String) : TransferState
    data class Transferring(val sent: Long, val total: Long, val sending: Boolean) : TransferState
    data object Verifying : TransferState
    /** Receiver: the pack is safely stored in the app's inbox. */
    data class Received(val pack: ReceivedPack) : TransferState
    /** Sender: the other phone confirmed it got everything. */
    data class Sent(val peerName: String) : TransferState
    data class Failed(val reason: Reason) : TransferState
    data object Expired : TransferState

    enum class Reason { Unavailable, Rejected, NotFound, Disconnected, Corrupt, Storage, Cancelled }
}

/**
 * Phone-to-phone transfer with Google Nearby Connections (Bluetooth + Wi-Fi Direct, no internet,
 * no server). The sender advertises a temporary session; the receiver finds it from the QR code,
 * the sender approves, then one .songpack file is sent and checked with SHA-256.
 */
class NearbyTransfer(context: Context, private val scope: CoroutineScope, private val inbox: TransferInbox) {
    private val app = context.applicationContext
    private val client: ConnectionsClient by lazy { Nearby.getConnectionsClient(app) }

    private val _state = MutableStateFlow<TransferState>(TransferState.Idle)
    val state: StateFlow<TransferState> = _state.asStateFlow()

    private var invite: TransferInvite? = null
    private var file: File? = null
    private var peerId: String? = null
    private var peerName = ""
    private var expiry: Job? = null

    // Receiver side
    private var header: JSONObject? = null
    private var incoming: Payload? = null

    // ═══ Sender ═══

    /** Starts a session for [pack]; the QR code shows [TransferState.Waiting.invite]. */
    fun startSending(pack: File, songs: Int, playlists: Int, withAudio: Boolean, deviceName: String) {
        stop()
        val inv = TransferInvite(
            sessionId = randomHex(4), token = randomHex(12), senderName = deviceName.take(40),
            fileName = pack.name, songs = songs, playlists = playlists, bytes = pack.length(),
            withAudio = withAudio, expiresAt = System.currentTimeMillis() + SESSION_MS,
        )
        invite = inv
        file = pack
        val options = AdvertisingOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()
        client.startAdvertising("$NAME_PREFIX${inv.sessionId}|${inv.senderName}", SERVICE_ID, senderLifecycle, options)
            .addOnSuccessListener { _state.value = TransferState.Waiting(inv) }
            .addOnFailureListener { fail(TransferState.Reason.Unavailable) }
        expiry = scope.launch {
            delay(SESSION_MS)
            if (_state.value is TransferState.Waiting || _state.value is TransferState.Approve) {
                client.stopAdvertising()
                peerId?.let { client.rejectConnection(it) }
                invite = null
                _state.value = TransferState.Expired
            }
        }
    }

    /** The sender taps Allow (or Decline) for the phone that scanned the code. */
    fun answer(allow: Boolean) {
        val id = peerId ?: return
        if (allow) {
            client.acceptConnection(id, senderPayloads).addOnFailureListener { fail(TransferState.Reason.Disconnected) }
            _state.value = TransferState.Transferring(0, file?.length() ?: 0, sending = true)
        } else {
            client.rejectConnection(id)
            peerId = null
            invite?.let { _state.value = TransferState.Waiting(it) }
        }
    }

    private val senderLifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            val inv = invite
            // "<token>|<receiver name>": only the phone that scanned this session's QR code gets in.
            val token = info.endpointName.substringBefore('|')
            if (inv == null || inv.expired || peerId != null || token != inv.token) {
                client.rejectConnection(endpointId)
                return
            }
            peerId = endpointId
            peerName = info.endpointName.substringAfter('|', "").take(40)
            _state.value = TransferState.Approve(peerName, info.authenticationDigits)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (endpointId != peerId) return
            if (!result.status.isSuccess) {
                peerId = null
                invite?.takeIf { !it.expired }?.let { _state.value = TransferState.Waiting(it) } ?: fail(TransferState.Reason.Rejected)
                return
            }
            client.stopAdvertising()
            expiry?.cancel()
            sendPack(endpointId)
        }

        override fun onDisconnected(endpointId: String) {
            if (endpointId == peerId && _state.value !is TransferState.Sent) fail(TransferState.Reason.Disconnected)
        }
    }

    private fun sendPack(endpointId: String) {
        val f = file ?: return fail(TransferState.Reason.Storage)
        scope.launch(Dispatchers.IO) {
            runCatching {
                val inv = invite!!
                val head = JSONObject()
                    .put("name", f.name).put("size", f.length()).put("sha256", sha256(f))
                    .put("songs", inv.songs).put("playlists", inv.playlists).put("from", inv.senderName).put("audio", inv.withAudio)
                client.sendPayload(endpointId, Payload.fromBytes(head.toString().toByteArray()))
                client.sendPayload(endpointId, Payload.fromFile(f))
            }.onFailure { fail(TransferState.Reason.Storage) }
        }
    }

    private val senderPayloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            // The receiver answers "ok" once the file is verified and stored.
            if (payload.type == Payload.Type.BYTES && payload.asBytes()?.decodeToString() == ACK_OK) {
                _state.value = TransferState.Sent(peerName)
                scope.launch { delay(500); client.disconnectFromEndpoint(endpointId) }
            } else if (payload.type == Payload.Type.BYTES) {
                fail(TransferState.Reason.Corrupt)
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            val total = file?.length() ?: return
            if (update.totalBytes != total) return // the small header
            when (update.status) {
                PayloadTransferUpdate.Status.IN_PROGRESS -> _state.value = TransferState.Transferring(update.bytesTransferred, total, sending = true)
                PayloadTransferUpdate.Status.SUCCESS -> _state.value = TransferState.Verifying
                PayloadTransferUpdate.Status.FAILURE -> fail(TransferState.Reason.Disconnected)
                PayloadTransferUpdate.Status.CANCELED -> fail(TransferState.Reason.Cancelled)
            }
        }
    }

    // ═══ Receiver ═══

    fun startReceiving(inv: TransferInvite, deviceName: String) {
        stop()
        if (inv.expired) {
            _state.value = TransferState.Expired
            return
        }
        invite = inv
        _state.value = TransferState.Searching
        val options = DiscoveryOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()
        val discovery = object : EndpointDiscoveryCallback() {
            override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
                if (info.serviceId != SERVICE_ID || !info.endpointName.startsWith("$NAME_PREFIX${inv.sessionId}|") || peerId != null) return
                peerId = endpointId
                client.stopDiscovery()
                client.requestConnection("${inv.token}|${deviceName.take(40)}", endpointId, receiverLifecycle)
                    .addOnFailureListener { peerId = null; fail(TransferState.Reason.Disconnected) }
            }

            override fun onEndpointLost(endpointId: String) {}
        }
        client.startDiscovery(SERVICE_ID, discovery, options).addOnFailureListener { fail(TransferState.Reason.Unavailable) }
        expiry = scope.launch {
            delay(SEARCH_MS)
            if (_state.value is TransferState.Searching) {
                client.stopDiscovery()
                fail(TransferState.Reason.NotFound)
            }
        }
    }

    private val receiverLifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            // The receiver already said yes by tapping Connect; now the sender must allow it.
            client.acceptConnection(endpointId, receiverPayloads)
            _state.value = TransferState.AwaitingApproval(info.authenticationDigits)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            expiry?.cancel()
            if (result.status.isSuccess) _state.value = TransferState.Transferring(0, invite?.bytes ?: 0, sending = false)
            else fail(TransferState.Reason.Rejected)
        }

        override fun onDisconnected(endpointId: String) {
            if (_state.value !is TransferState.Received) fail(TransferState.Reason.Disconnected)
        }
    }

    private val receiverPayloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> header = runCatching { JSONObject(payload.asBytes()!!.decodeToString()) }.getOrNull()
                Payload.Type.FILE -> incoming = payload
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            val file = incoming?.takeIf { it.id == update.payloadId } ?: return
            when (update.status) {
                PayloadTransferUpdate.Status.IN_PROGRESS ->
                    _state.value = TransferState.Transferring(update.bytesTransferred, update.totalBytes, sending = false)
                PayloadTransferUpdate.Status.SUCCESS -> finishReceive(endpointId, file)
                PayloadTransferUpdate.Status.FAILURE -> { discard(file); fail(TransferState.Reason.Disconnected) }
                PayloadTransferUpdate.Status.CANCELED -> { discard(file); fail(TransferState.Reason.Cancelled) }
            }
        }
    }

    /** Copies the received file into the inbox, checks size and SHA-256, and tells the sender. */
    private fun finishReceive(endpointId: String, payload: Payload) {
        _state.value = TransferState.Verifying
        val head = header
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                val h = head ?: error("no header")
                val stored = payload.asFile()!!.asParcelFileDescriptor().use { pfd ->
                    FileInputStream(pfd.fileDescriptor).use { input ->
                        inbox.store(
                            input = input,
                            fileName = h.getString("name"),
                            expectedSize = h.getLong("size"),
                            expectedSha256 = h.getString("sha256"),
                            from = h.optString("from"),
                            songs = h.optInt("songs"),
                            playlists = h.optInt("playlists"),
                            withAudio = h.optBoolean("audio", true),
                        )
                    }
                }
                stored ?: throw CorruptTransfer()
            }
            discard(payload)
            result.onSuccess { pack ->
                client.sendPayload(endpointId, Payload.fromBytes(ACK_OK.encodeToByteArray()))
                _state.value = TransferState.Received(pack)
                delay(1500)
                client.disconnectFromEndpoint(endpointId)
            }.onFailure {
                client.sendPayload(endpointId, Payload.fromBytes(ACK_BAD.encodeToByteArray()))
                fail(if (it is CorruptTransfer) TransferState.Reason.Corrupt else TransferState.Reason.Storage)
            }
        }
    }

    /** Nearby saves incoming files in its own folder; remove that copy once ours is stored. */
    private fun discard(payload: Payload) {
        runCatching {
            val f = payload.asFile() ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                f.asUri()?.let { app.contentResolver.delete(it, null, null) }
            } else {
                @Suppress("DEPRECATION")
                f.asJavaFile()?.delete()
            }
        }
    }

    // ═══ Shared ═══

    private fun fail(reason: TransferState.Reason) {
        if (_state.value is TransferState.Received || _state.value is TransferState.Sent) return
        _state.value = TransferState.Failed(reason)
        cleanupConnections()
    }

    private fun cleanupConnections() {
        expiry?.cancel()
        runCatching {
            client.stopAdvertising()
            client.stopDiscovery()
            client.stopAllEndpoints()
        }
        peerId = null
        header = null
        incoming?.let(::discard)
        incoming = null
    }

    /** Ends any session: stops radios, forgets the token. The sender's temporary pack is the caller's. */
    fun stop() {
        if (_state.value != TransferState.Idle) cleanupConnections()
        invite = null
        file = null
        _state.value = TransferState.Idle
    }

    private class CorruptTransfer : Exception()

    companion object {
        const val SERVICE_ID = "com.chandra.offlinebeats.transfer"
        private const val NAME_PREFIX = "OB|"
        private const val ACK_OK = "ok"
        private const val ACK_BAD = "bad"
        /** Unused sessions expire after 10 minutes. */
        const val SESSION_MS = 10 * 60_000L
        private const val SEARCH_MS = 60_000L

        private val random = SecureRandom()
        private fun randomHex(bytes: Int) = ByteArray(bytes).also(random::nextBytes).joinToString("") { "%02x".format(it) }

        fun sha256(file: File): String = file.inputStream().use { input ->
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
