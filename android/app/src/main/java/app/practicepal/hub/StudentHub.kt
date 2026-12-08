package app.practicepal.hub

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
import android.util.Log
import app.practicepal.core.DeviceClock
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

enum class StudentLink { OFF, SEARCHING, NEARBY, JOINING_WIFI, WIFI }

data class StudentHubState(
    val link: StudentLink = StudentLink.OFF,
    val teacherName: String? = null,
    /** When the current search started (monotonic), to offer the Wi-Fi fallback after 10 s. */
    val searchingSince: Long = 0,
    val error: String? = null,
)

/**
 * A student phone's link to the teacher phone. Looks for the teacher over Nearby Connections;
 * if the student scans the teacher's hotspot QR instead, joins that Wi-Fi and talks HTTP.
 * Either way it receives the class quiz and hands queued results to the [Courier].
 */
class StudentHub(
    private val context: Context,
    private val logic: StudentHubLogic,
    private val courier: Courier,
    private val clock: DeviceClock,
    private val scope: CoroutineScope,
    private val deviceName: String,
) {
    private val _state = MutableStateFlow(StudentHubState())
    val state: StateFlow<StudentHubState> = _state.asStateFlow()

    private val connections by lazy { Nearby.getConnectionsClient(context) }
    private var teacherEndpoint: String? = null
    private var pendingAck: CompletableDeferred<List<String>>? = null
    private var wifiJob: Job? = null
    private var flushJob: Job? = null
    private var wifiCallback: ConnectivityManager.NetworkCallback? = null

    fun start() {
        if (_state.value.link != StudentLink.OFF) return
        discover()
        // Retry undelivered results regularly while linked.
        flushJob = scope.launch {
            while (isActive) {
                delay(FLUSH_EVERY_MS)
                if (_state.value.link == StudentLink.NEARBY || _state.value.link == StudentLink.WIFI) courier.flush()
            }
        }
    }

    fun stop() {
        flushJob?.cancel()
        wifiJob?.cancel()
        runCatching {
            connections.stopDiscovery()
            connections.stopAllEndpoints()
        }
        releaseWifi()
        courier.link = null
        teacherEndpoint = null
        _state.value = StudentHubState()
    }

    // --- Nearby -------------------------------------------------------------------------------

    private fun discover() {
        _state.value = StudentHubState(link = StudentLink.SEARCHING, searchingSince = clock.elapsedRealtime())
        connections.startDiscovery(
            Hub.SERVICE_ID,
            discovery,
            DiscoveryOptions.Builder().setStrategy(Strategy.P2P_STAR).build(),
        ).addOnFailureListener { e ->
            Log.w(TAG, "discovery failed", e)
            _state.update { it.copy(error = e.message) }
        }
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (teacherEndpoint != null) return
            connections.requestConnection(deviceName, endpointId, lifecycle)
                .addOnFailureListener { Log.w(TAG, "request failed", it) }
        }

        override fun onEndpointLost(endpointId: String) = Unit
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            connections.acceptConnection(endpointId, payloads)
            _state.update { it.copy(teacherName = info.endpointName) }
        }

        override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) {
            if (resolution.status.statusCode != ConnectionsStatusCodes.STATUS_OK) return
            teacherEndpoint = endpointId
            connections.stopDiscovery()
            _state.update { it.copy(link = StudentLink.NEARBY, error = null) }
            courier.link = TeacherLink { events -> sendNearby(endpointId, events) }
            send(endpointId, Hub.hello(deviceName))
            scope.launch { courier.flush() }
        }

        override fun onDisconnected(endpointId: String) {
            if (endpointId != teacherEndpoint) return
            teacherEndpoint = null
            courier.link = null
            pendingAck?.complete(emptyList())
            if (_state.value.link == StudentLink.NEARBY) discover()
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val message = payload.asBytes()?.let { runCatching { JSONObject(String(it)) }.getOrNull() } ?: return
            StudentHubLogic.ackIds(message)?.let { ids ->
                pendingAck?.complete(ids)
                return
            }
            scope.launch {
                logic.onClassState(message)
                // A new quiz or the teacher reconnecting is a good moment to deliver results.
                courier.flush()
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    private fun send(endpointId: String, message: JSONObject) {
        connections.sendPayload(endpointId, Payload.fromBytes(message.toString().toByteArray()))
    }

    private suspend fun sendNearby(endpointId: String, events: JSONArray): List<String>? {
        val ack = CompletableDeferred<List<String>>()
        pendingAck = ack
        send(endpointId, Hub.events(events))
        return withTimeoutOrNull(ACK_TIMEOUT_MS) { ack.await() }.also { pendingAck = null }
    }

    // --- Hotspot fallback ---------------------------------------------------------------------

    /** Joins the teacher's hotspot from its QR, then talks to the hub over HTTP. */
    fun joinHotspot(info: HotspotInfo) {
        runCatching { connections.stopDiscovery() }
        _state.update { it.copy(link = StudentLink.JOINING_WIFI, error = null) }
        wifiJob?.cancel()
        wifiJob = scope.launch {
            connectWifi(info)
            var host: String? = null
            // Find which address answers, then poll it.
            while (isActive) {
                val candidates = host?.let { listOf(it) } ?: info.hosts
                var reply: JSONObject? = null
                for (h in candidates) {
                    reply = post(h, info.port, Hub.hello(deviceName))
                    if (reply != null) {
                        host = h
                        break
                    }
                }
                if (reply != null) {
                    if (_state.value.link != StudentLink.WIFI) {
                        val h = host!!
                        _state.update { it.copy(link = StudentLink.WIFI, teacherName = reply.optString("teacher"), error = null) }
                        courier.link = TeacherLink { events -> post(h, info.port, Hub.events(events))?.let(StudentHubLogic::ackIds) }
                    }
                    logic.onClassState(reply)
                    courier.flush()
                } else if (_state.value.link == StudentLink.WIFI) {
                    _state.update { it.copy(link = StudentLink.JOINING_WIFI) }
                    courier.link = null
                }
                delay(POLL_EVERY_MS)
            }
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun connectWifi(info: HotspotInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .setNetworkSpecifier(WifiNetworkSpecifier.Builder().setSsid(info.ssid).setWpa2Passphrase(info.passphrase).build())
                .build()
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    cm.bindProcessToNetwork(network)
                }

                override fun onUnavailable() {
                    _state.update { it.copy(error = "Wi-Fi not joined") }
                }
            }
            wifiCallback = callback
            cm.requestNetwork(request, callback)
        } else {
            val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
            if (!wifi.isWifiEnabled) wifi.isWifiEnabled = true
            val config = WifiConfiguration().apply {
                SSID = "\"${info.ssid}\""
                preSharedKey = "\"${info.passphrase}\""
            }
            val id = wifi.addNetwork(config)
            if (id >= 0) {
                wifi.disconnect()
                wifi.enableNetwork(id, true)
                wifi.reconnect()
            } else {
                _state.update { it.copy(error = "Wi-Fi not joined") }
            }
        }
    }

    private fun releaseWifi() {
        wifiCallback?.let { cb ->
            val cm = context.getSystemService(ConnectivityManager::class.java)
            runCatching { cm.unregisterNetworkCallback(cb) }
            cm.bindProcessToNetwork(null)
        }
        wifiCallback = null
    }

    private suspend fun post(host: String, port: Int, body: JSONObject): JSONObject? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL("http://$host:$port/hub").openConnection() as HttpURLConnection
            conn.connectTimeout = 3_000
            conn.readTimeout = 5_000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            if (conn.responseCode != 200) return@runCatching null
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        }.getOrNull()
    }

    companion object {
        private const val TAG = "StudentHub"
        const val OFFER_WIFI_AFTER_MS = 10_000L
        private const val ACK_TIMEOUT_MS = 10_000L
        private const val POLL_EVERY_MS = 3_000L
        private const val FLUSH_EVERY_MS = 15_000L
    }
}
