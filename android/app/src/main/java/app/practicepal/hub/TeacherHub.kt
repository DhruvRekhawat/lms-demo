package app.practicepal.hub

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import app.practicepal.core.DeviceClock
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

data class TeacherHubState(
    val running: Boolean = false,
    val nearby: NearbyStatus = NearbyStatus.OFF,
    /** Student phones connected over Nearby, by endpoint id. */
    val nearbyPhones: Map<String, String> = emptyMap(),
    /** Student phones seen over the hotspot recently, by address. */
    val wifiPhones: Set<String> = emptySet(),
    val hotspot: HotspotInfo? = null,
    val hotspotStarting: Boolean = false,
    val hotspotError: String? = null,
) {
    val phoneCount: Int get() = nearbyPhones.size + wifiPhones.size
}

enum class NearbyStatus { OFF, STARTING, ADVERTISING, FAILED }

/**
 * The teacher phone as classroom hub. Advertises over Nearby Connections (P2P_STAR); if
 * Nearby fails, or no student phone has joined within 10 seconds, it also starts a
 * local-only hotspot with a small HTTP server and shows its QR for students to scan.
 */
class TeacherHub(
    private val context: Context,
    private val logic: TeacherHubLogic,
    private val clock: DeviceClock,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(TeacherHubState())
    val state: StateFlow<TeacherHubState> = _state.asStateFlow()

    private val connections by lazy { Nearby.getConnectionsClient(context) }
    private var fallbackJob: Job? = null
    private var server: HubHttpServer? = null
    private var reservation: WifiManager.LocalOnlyHotspotReservation? = null

    fun start(advertisedName: String) {
        if (_state.value.running) return
        _state.value = TeacherHubState(running = true, nearby = NearbyStatus.STARTING)
        connections.startAdvertising(
            advertisedName,
            Hub.SERVICE_ID,
            lifecycle,
            AdvertisingOptions.Builder().setStrategy(Strategy.P2P_STAR).build(),
        ).addOnSuccessListener {
            _state.update { it.copy(nearby = NearbyStatus.ADVERTISING) }
        }.addOnFailureListener { e ->
            Log.w(TAG, "advertising failed", e)
            _state.update { it.copy(nearby = NearbyStatus.FAILED) }
            startHotspot()
        }
        fallbackJob = scope.launch {
            delay(FALLBACK_AFTER_MS)
            if (_state.value.running && _state.value.nearbyPhones.isEmpty()) startHotspot()
        }
    }

    fun stop() {
        fallbackJob?.cancel()
        runCatching {
            connections.stopAdvertising()
            connections.stopAllEndpoints()
        }
        server?.stop()
        server = null
        reservation?.close()
        reservation = null
        _state.value = TeacherHubState()
    }

    /** Pushes the class state (quiz, pinned topic) to every connected phone. HTTP phones poll. */
    fun broadcast() {
        val endpoints = _state.value.nearbyPhones.keys.toList()
        if (endpoints.isEmpty()) return
        scope.launch {
            val bytes = logic.classState().toString().toByteArray()
            connections.sendPayload(endpoints, Payload.fromBytes(bytes))
        }
    }

    // --- Nearby -------------------------------------------------------------------------------

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            // Demo: accept every student phone in range. A real deployment would confirm the token.
            connections.acceptConnection(endpointId, payloads)
            _state.update { it.copy(nearbyPhones = it.nearbyPhones + (endpointId to info.endpointName)) }
        }

        override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) {
            if (resolution.status.statusCode == ConnectionsStatusCodes.STATUS_OK) {
                scope.launch {
                    connections.sendPayload(endpointId, Payload.fromBytes(logic.classState().toString().toByteArray()))
                }
            } else {
                _state.update { it.copy(nearbyPhones = it.nearbyPhones - endpointId) }
            }
        }

        override fun onDisconnected(endpointId: String) {
            _state.update { it.copy(nearbyPhones = it.nearbyPhones - endpointId) }
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            scope.launch {
                val reply = runCatching { logic.onMessage(JSONObject(String(bytes))) }
                    .onFailure { Log.w(TAG, "bad message from $endpointId", it) }
                    .getOrNull() ?: return@launch
                connections.sendPayload(endpointId, Payload.fromBytes(reply.toString().toByteArray()))
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    // --- Hotspot fallback ---------------------------------------------------------------------

    @SuppressLint("MissingPermission")
    private fun startHotspot() {
        if (_state.value.hotspot != null || _state.value.hotspotStarting) return
        _state.update { it.copy(hotspotStarting = true, hotspotError = null) }
        startServer()
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
        try {
            wifi.startLocalOnlyHotspot(object : WifiManager.LocalOnlyHotspotCallback() {
                override fun onStarted(res: WifiManager.LocalOnlyHotspotReservation) {
                    reservation = res
                    val (ssid, pass) = credentials(res)
                    // The hotspot interface takes a moment to get its address.
                    scope.launch {
                        var hosts = emptyList<String>()
                        for (attempt in 0 until 10) {
                            hosts = localAddresses()
                            if (hosts.isNotEmpty()) break
                            delay(300)
                        }
                        _state.update {
                            it.copy(
                                hotspotStarting = false,
                                hotspot = HotspotInfo(ssid, pass, hosts.ifEmpty { listOf(DEFAULT_HOTSPOT_HOST) }, Hub.HTTP_PORT),
                            )
                        }
                    }
                }

                override fun onFailed(reason: Int) {
                    _state.update { it.copy(hotspotStarting = false, hotspotError = "hotspot failed ($reason)") }
                }
            }, Handler(Looper.getMainLooper()))
        } catch (e: Exception) {
            Log.w(TAG, "hotspot", e)
            _state.update { it.copy(hotspotStarting = false, hotspotError = e.message ?: "hotspot unavailable") }
        }
    }

    @Suppress("DEPRECATION")
    private fun credentials(res: WifiManager.LocalOnlyHotspotReservation): Pair<String, String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val config = res.softApConfiguration
            val ssid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                config.wifiSsid?.toString()?.trim('"') ?: ""
            } else {
                config.ssid ?: ""
            }
            ssid to (config.passphrase ?: "")
        } else {
            val config = res.wifiConfiguration
            (config?.SSID?.trim('"') ?: "") to (config?.preSharedKey?.trim('"') ?: "")
        }

    private fun startServer() {
        if (server != null) return
        server = HubHttpServer(logic) { address -> _state.update { it.copy(wifiPhones = it.wifiPhones + address) } }
            .also { it.start() }
    }

    private fun localAddresses(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .sortedBy { if (it.name.startsWith("ap") || it.name.startsWith("swlan") || it.name.startsWith("softap")) 0 else 1 }
            .flatMap { nif -> nif.inetAddresses.toList().filterIsInstance<Inet4Address>().map { it.hostAddress!! } }
            .distinct()
    }.getOrDefault(emptyList())

    private companion object {
        const val TAG = "TeacherHub"
        const val FALLBACK_AFTER_MS = 10_000L
        const val DEFAULT_HOTSPOT_HOST = "192.168.43.1"
    }
}
