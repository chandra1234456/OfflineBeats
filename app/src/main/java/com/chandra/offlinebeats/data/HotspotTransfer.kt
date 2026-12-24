package com.chandra.offlinebeats.data

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Fast phone-to-phone transfer over a private Wi-Fi hotspot ("beta", separate from Nearby).
 *
 * Sender: Android creates a local-only hotspot (no mobile data is shared, nothing goes to the
 * internet), the app serves ONE .songpack on that network and shows a QR code with the hotspot
 * name, password, address and a one-time key. Receiver: joins that Wi-Fi, proves it has the key,
 * downloads the pack, checks size + SHA-256, and keeps it in the transfer inbox for review.
 *
 * The connection is a plain socket between the two phones; only the holder of the key gets the
 * file, the hotspot password is new each time, and everything closes after one transfer or 10 min.
 */
class HotspotTransfer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val inbox: TransferInbox,
) {
    private val _state = MutableStateFlow<HotspotState>(HotspotState.Idle)
    val state: StateFlow<HotspotState> = _state.asStateFlow()

    private val wifi get() = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val connectivity get() = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val main = Handler(Looper.getMainLooper())

    private var job: Job? = null
    private var reservation: WifiManager.LocalOnlyHotspotReservation? = null
    private var server: ServerSocket? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var legacyNetworkId: Int? = null

    // ═════════════════════ Sender ═════════════════════

    @SuppressLint("MissingPermission")
    fun startSending(file: File, songs: Int, playlists: Int, withAudio: Boolean, sender: String) {
        stop()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            _state.value = HotspotState.Failed(HotspotError.TooOld)
            return
        }
        _state.value = HotspotState.Starting
        job = scope.launch(Dispatchers.IO) {
            val sha = sha256(file)
            withContext(Dispatchers.Main) {
                runCatching {
                    wifi.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
                        override fun onStarted(res: WifiManager.LocalOnlyHotspotReservation) {
                            reservation = res
                            val creds = credentials(res)
                            if (creds == null) {
                                fail(HotspotError.HotspotFailed)
                                return
                            }
                            job = scope.launch(Dispatchers.IO) {
                                serve(file, sha, songs, playlists, withAudio, sender, creds.first, creds.second)
                            }
                        }

                        override fun onFailed(reason: Int) {
                            // ERROR_INCOMPATIBLE_MODE: the normal mobile hotspot is on.
                            fail(if (reason == ERROR_INCOMPATIBLE_MODE) HotspotError.TetheringOn else HotspotError.HotspotFailed)
                        }

                        override fun onStopped() {
                            if (_state.value is HotspotState.Waiting) fail(HotspotError.HotspotFailed)
                        }
                    }, main)
                }.onFailure { fail(if (it is SecurityException) HotspotError.Permission else HotspotError.HotspotFailed) }
            }
        }
    }

    /** Hotspot name and password, read the way each Android version allows. */
    @Suppress("DEPRECATION")
    private fun credentials(res: WifiManager.LocalOnlyHotspotReservation): Pair<String, String>? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val c = res.softApConfiguration
            val ssid = if (Build.VERSION.SDK_INT >= 33) c.wifiSsid?.toString()?.trim('"') else c.ssid
            val pass = c.passphrase
            if (ssid.isNullOrBlank() || pass.isNullOrBlank()) null else ssid to pass
        } else {
            val c = res.wifiConfiguration ?: return@runCatching null
            val ssid = c.SSID?.trim('"')
            val pass = c.preSharedKey?.trim('"')
            if (ssid.isNullOrBlank() || pass.isNullOrBlank()) null else ssid to pass
        }
    }.getOrNull()

    private suspend fun serve(
        file: File, sha: String, songs: Int, playlists: Int, withAudio: Boolean,
        sender: String, ssid: String, pass: String,
    ) {
        try {
            val socket = ServerSocket(0).also { server = it }
            // The hotspot's own address can take a moment to appear.
            var hosts = hotspotAddresses()
            var tries = 0
            while (hosts.isEmpty() && tries++ < 20) {
                delay(250)
                hosts = hotspotAddresses()
            }
            val key = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
            val expiresAt = System.currentTimeMillis() + EXPIRY_MS
            val invite = HotspotInvite(
                ssid, pass, hosts, socket.localPort, key,
                file.name, file.length(), sha, songs, playlists, withAudio, sender, expiresAt,
            )
            _state.value = HotspotState.Waiting(invite)

            var wrongTries = 0
            while (scope.isActive && server != null) {
                val left = expiresAt - System.currentTimeMillis()
                if (left <= 0) {
                    fail(HotspotError.Expired)
                    return
                }
                socket.soTimeout = left.toInt().coerceAtMost(30_000)
                val client = try {
                    socket.accept()
                } catch (_: SocketTimeoutException) {
                    continue
                }
                client.use { c ->
                    c.soTimeout = 15_000
                    val input = c.getInputStream()
                    val out = c.getOutputStream()
                    val hello = readLine(input)
                    if (hello == null || !hello.startsWith("$PROTOCOL ") || !constantEquals(hello.removePrefix("$PROTOCOL "), key)) {
                        writeLine(out, "NO")
                        if (++wrongTries > 20) { fail(HotspotError.Interrupted); return }
                        return@use
                    }
                    writeLine(out, "OK ${file.length()}")
                    val total = file.length()
                    var sent = 0L
                    _state.value = HotspotState.Sending(0, total)
                    file.inputStream().use { src ->
                        val buf = ByteArray(64 * 1024)
                        var lastUi = 0L
                        while (true) {
                            val r = src.read(buf)
                            if (r < 0) break
                            out.write(buf, 0, r)
                            sent += r
                            val now = System.currentTimeMillis()
                            if (now - lastUi > 150) {
                                _state.value = HotspotState.Sending(sent, total)
                                lastUi = now
                            }
                        }
                    }
                    out.flush()
                    c.soTimeout = 60_000
                    val ack = readLine(input)
                    if (ack == "DONE") {
                        _state.value = HotspotState.Sent
                        closeAll()
                        return
                    } else {
                        fail(HotspotError.Interrupted)
                        return
                    }
                }
            }
        } catch (e: Exception) {
            if (_state.value !is HotspotState.Sent && _state.value !is HotspotState.Idle) fail(HotspotError.Interrupted)
        }
    }

    /** IPv4 addresses of this phone's hotspot interface(s); the receiver tries each. */
    private fun hotspotAddresses(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .sortedBy { n ->
                val name = n.name.lowercase()
                when {
                    name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("softap") -> 0
                    name.startsWith("wlan") && name != "wlan0" -> 1
                    name.startsWith("wlan") -> 2
                    else -> 3
                }
            }
            .flatMap { n -> n.inetAddresses.toList().filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress } }
            .map { it.hostAddress.orEmpty() }
            .filter { it.isNotBlank() }
            .distinct()
    }.getOrDefault(emptyList())

    // ═════════════════════ Receiver ═════════════════════

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun startReceiving(invite: HotspotInvite) {
        stop()
        if (System.currentTimeMillis() > invite.expiresAt) {
            _state.value = HotspotState.Failed(HotspotError.Expired)
            return
        }
        _state.value = HotspotState.Joining
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+: ask the system to join this one network for the app (the user confirms).
            val specifier = WifiNetworkSpecifier.Builder()
                .setSsid(invite.ssid)
                .setWpa2Passphrase(invite.password)
                .build()
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .setNetworkSpecifier(specifier)
                .build()
            val cb = object : ConnectivityManager.NetworkCallback() {
                private var started = false
                override fun onAvailable(network: Network) {
                    if (started) return
                    started = true
                    job = scope.launch(Dispatchers.IO) { download(network, invite) }
                }

                override fun onUnavailable() {
                    fail(HotspotError.JoinFailed)
                }
            }
            networkCallback = cb
            runCatching { connectivity.requestNetwork(request, cb, JOIN_TIMEOUT_MS.toInt()) }
                .onFailure { fail(HotspotError.JoinFailed) }
        } else {
            // Android 8–9: add the network, switch to it, then wait until it is connected.
            job = scope.launch(Dispatchers.IO) {
                try {
                    if (!wifi.isWifiEnabled) wifi.isWifiEnabled = true
                    val conf = WifiConfiguration().apply {
                        SSID = "\"${invite.ssid}\""
                        preSharedKey = "\"${invite.password}\""
                    }
                    val id = wifi.addNetwork(conf)
                    if (id == -1) { fail(HotspotError.JoinFailed); return@launch }
                    legacyNetworkId = id
                    wifi.disconnect()
                    wifi.enableNetwork(id, true)
                    wifi.reconnect()
                    val deadline = System.currentTimeMillis() + JOIN_TIMEOUT_MS
                    var network: Network? = null
                    while (network == null && System.currentTimeMillis() < deadline) {
                        delay(500)
                        val onIt = wifi.connectionInfo?.ssid?.trim('"') == invite.ssid
                        if (onIt) network = connectivity.allNetworks.firstOrNull { n ->
                            connectivity.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                        }
                    }
                    if (network == null) fail(HotspotError.JoinFailed) else download(network, invite)
                } catch (_: SecurityException) {
                    fail(HotspotError.Permission)
                }
            }
        }
    }

    private suspend fun download(network: Network, invite: HotspotInvite) {
        val gateway = runCatching {
            connectivity.getLinkProperties(network)?.routes
                ?.mapNotNull { it.gateway as? Inet4Address }
                ?.map { it.hostAddress.orEmpty() }
                ?.filter { it.isNotBlank() && it != "0.0.0.0" }
        }.getOrNull().orEmpty()
        val hosts = (invite.hosts + gateway).distinct()
        _state.value = HotspotState.Connecting
        var socket: Socket? = null
        for (host in hosts) {
            // The DHCP address may take a moment: try each address a few times.
            for (attempt in 0 until 3) {
                socket = runCatching {
                    network.socketFactory.createSocket().apply {
                        connect(InetSocketAddress(host, invite.port), 5_000)
                    }
                }.getOrNull()
                if (socket != null) break
                delay(700)
            }
            if (socket != null) break
        }
        if (socket == null) {
            fail(HotspotError.ConnectFailed)
            return
        }
        try {
            socket.use { s ->
                s.soTimeout = 30_000
                val input = s.getInputStream()
                val out = s.getOutputStream()
                writeLine(out, "$PROTOCOL ${invite.key}")
                val reply = readLine(input)
                if (reply == null || !reply.startsWith("OK ")) {
                    fail(HotspotError.BadCode)
                    return
                }
                val size = reply.removePrefix("OK ").trim().toLongOrNull() ?: -1
                if (size != invite.size) {
                    fail(HotspotError.Corrupt)
                    return
                }
                _state.value = HotspotState.Receiving(0, size)
                val counted = object : FilterInputStream(Limited(input, size)) {
                    var got = 0L
                    var lastUi = 0L
                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        val r = super.read(b, off, len)
                        if (r > 0) {
                            got += r
                            val now = System.currentTimeMillis()
                            if (now - lastUi > 150) {
                                _state.value = HotspotState.Receiving(got, size)
                                lastUi = now
                            }
                        }
                        return r
                    }
                }
                _state.value = HotspotState.Receiving(0, size)
                val pack = try {
                    inbox.store(counted, invite.fileName, invite.size, invite.sha256, invite.sender, invite.songs, invite.playlists, invite.withAudio)
                } catch (_: java.io.IOException) {
                    fail(if (inboxFull()) HotspotError.Storage else HotspotError.Interrupted)
                    return
                }
                if (pack == null) {
                    fail(HotspotError.Corrupt)
                    return
                }
                runCatching { writeLine(out, "DONE") }
                _state.value = HotspotState.Received(pack)
            }
        } catch (_: Exception) {
            fail(HotspotError.Interrupted)
        } finally {
            leaveNetwork()
        }
    }

    private fun inboxFull(): Boolean = runCatching { context.filesDir.usableSpace < 20L * 1024 * 1024 }.getOrDefault(false)

    // ═════════════════════ Shared ═════════════════════

    fun stop() {
        job?.cancel()
        job = null
        closeAll()
        leaveNetwork()
        _state.value = HotspotState.Idle
    }

    private fun fail(error: HotspotError) {
        closeAll()
        leaveNetwork()
        _state.value = HotspotState.Failed(error)
    }

    private fun closeAll() {
        runCatching { server?.close() }
        server = null
        runCatching { reservation?.close() }
        reservation = null
    }

    @Suppress("DEPRECATION")
    private fun leaveNetwork() {
        networkCallback?.let { runCatching { connectivity.unregisterNetworkCallback(it) } }
        networkCallback = null
        legacyNetworkId?.let { id ->
            runCatching {
                wifi.removeNetwork(id)
                wifi.reconnect()
            }
        }
        legacyNetworkId = null
    }

    /** Reads at most [limit] bytes, so the inbox stops exactly at the end of the pack. */
    private class Limited(input: InputStream, private var left: Long) : FilterInputStream(input) {
        override fun read(): Int = if (left <= 0) -1 else super.read().also { if (it >= 0) left-- }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left <= 0) return -1
            val r = super.read(b, off, minOf(len.toLong(), left).toInt())
            if (r > 0) left -= r
            return r
        }
    }

    companion object {
        const val PREFIX = "OBHS1:"
        private const val PROTOCOL = "OBHS1"
        private const val EXPIRY_MS = 10 * 60 * 1000L
        private const val JOIN_TIMEOUT_MS = 60_000L

        private fun readLine(input: InputStream): String? {
            val sb = StringBuilder()
            while (sb.length < 512) {
                val b = input.read()
                if (b < 0) return if (sb.isEmpty()) null else sb.toString()
                if (b == '\n'.code) return sb.toString()
                sb.append(b.toChar())
            }
            return null
        }

        private fun writeLine(out: OutputStream, line: String) {
            out.write("$line\n".toByteArray())
            out.flush()
        }

        private fun constantEquals(a: String, b: String): Boolean =
            MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

        fun sha256(file: File): String = file.inputStream().use { input ->
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(64 * 1024)
            while (true) {
                val r = input.read(buf)
                if (r < 0) break
                md.update(buf, 0, r)
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

/** Everything the receiver needs, carried in the QR code. Valid for one transfer, 10 minutes. */
data class HotspotInvite(
    val ssid: String,
    val password: String,
    val hosts: List<String>,
    val port: Int,
    val key: String,
    val fileName: String,
    val size: Long,
    val sha256: String,
    val songs: Int,
    val playlists: Int,
    val withAudio: Boolean,
    val sender: String,
    val expiresAt: Long,
) {
    fun encode(): String {
        val o = JSONObject()
            .put("s", ssid).put("p", password).put("h", JSONArray(hosts)).put("o", port).put("k", key)
            .put("f", fileName).put("z", size).put("x", sha256).put("n", songs).put("l", playlists)
            .put("a", withAudio).put("from", sender).put("e", expiresAt)
        return HotspotTransfer.PREFIX + Base64.encodeToString(o.toString().toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    companion object {
        fun decode(text: String): HotspotInvite? = runCatching {
            if (!text.startsWith(HotspotTransfer.PREFIX)) return null
            val json = String(Base64.decode(text.removePrefix(HotspotTransfer.PREFIX), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))
            val o = JSONObject(json)
            val h = o.getJSONArray("h")
            HotspotInvite(
                o.getString("s"), o.getString("p"), (0 until h.length()).map { h.getString(it) }, o.getInt("o"), o.getString("k"),
                o.getString("f"), o.getLong("z"), o.getString("x"), o.optInt("n"), o.optInt("l"),
                o.optBoolean("a", true), o.optString("from"), o.getLong("e"),
            )
        }.getOrNull()
    }
}

sealed interface HotspotState {
    data object Idle : HotspotState
    // Sender
    data object Starting : HotspotState
    data class Waiting(val invite: HotspotInvite) : HotspotState
    data class Sending(val sent: Long, val total: Long) : HotspotState
    data object Sent : HotspotState
    // Receiver
    data object Joining : HotspotState
    data object Connecting : HotspotState
    data class Receiving(val got: Long, val total: Long) : HotspotState
    data class Received(val pack: ReceivedPack) : HotspotState
    // Either
    data class Failed(val error: HotspotError) : HotspotState
}

enum class HotspotError { TooOld, Permission, TetheringOn, HotspotFailed, JoinFailed, ConnectFailed, BadCode, Corrupt, Storage, Expired, Interrupted }
