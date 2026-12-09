package dev.scrcpydroid.core.scrcpy

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.scrcpydroid.core.discovery.DeviceDiscoveryManager
import dev.scrcpydroid.core.relay.HostMediaRelayManager
import dev.scrcpydroid.core.target.TargetMonitorInstaller
import dev.scrcpydroid.data.ConnectionRepository
import dev.scrcpydroid.data.SettingsRepository
import dev.scrcpydroid.data.model.DeviceConnection
import io.github.muntashirakon.adb.AdbPairingRequiredException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MirrorSession @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: ScrcpyClient,
    private val discovery: DeviceDiscoveryManager,
    private val connections: ConnectionRepository,
    private val settings: SettingsRepository,
    private val relay: HostMediaRelayManager,
    private val targetMonitor: TargetMonitorInstaller
) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val operations = Mutex()
    private var target: DeviceConnection? = null
    private var retry: Job? = null
    private var initialConnection: Job? = null
    private var stopping = false
    private var monitorSetup: Job? = null
    private var monitorReady = false
    private val _monitorNotice = MutableStateFlow<String?>(null)
    val monitorNotice = _monitorNotice.asStateFlow()
    private val _status = MutableStateFlow<String?>(null)
    val status = _status.asStateFlow()
    private val _endpointChange = MutableStateFlow<String?>(null)
    val endpointChange = _endpointChange.asStateFlow()

    fun toggleRelay() {
        if (target == null) return
        val intent = Intent(context, MirrorSessionService::class.java)
            .setAction(MirrorSessionService.ACTION_TOGGLE_RELAY)
        context.startService(intent)
    }

    init {
        scope.launch {
            client.state.collect { state ->
                if (state is ScrcpyState.Error && !operations.isLocked) reconnect()
            }
        }
        scope.launch {
            discovery.discoveredDevices.collect {
                val current = target ?: return@collect
                val endpoint = discoveredEndpoint(current) ?: return@collect
                if (client.state.value is ScrcpyState.Error &&
                    (endpoint.host != current.host || endpoint.port != current.port)
                ) {
                    reconnect()
                }
            }
        }
    }

    suspend fun open(host: String, port: Int) {
        check(!stopping && initialConnection?.isActive != true) { "A connection change is already in progress" }
        val intent = Intent(context, MirrorSessionService::class.java)
        ContextCompat.startForegroundService(context, intent)
        discovery.startDiscovery()
        retry?.cancel()
        val connection = scope.async {
            operations.withLock {
                if (target != null && client.state.value is ScrcpyState.Connected &&
                    target?.let { it.host == host && it.port == port } == true
                ) return@withLock

                if (target != null) relay.stopRelay()
                monitorSetup?.cancel()
                monitorReady = false
                _monitorNotice.value = null
                target = null
                _endpointChange.value = null
                _status.value = null
                try {
                    val saved = connections.getConnection(host, port)
                    val requested = saved ?: DeviceConnection(host = host, port = port)
                    connectSavedTarget(requested)
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    client.disconnect(userRequested = false)
                    context.stopService(intent)
                    throw error
                }
            }
        }
        initialConnection = connection
        connection.await()
    }

    private fun discoveredEndpoint(device: DeviceConnection): DeviceConnection? {
        if (device.id.isBlank() || device.discoveryId.isBlank()) return null
        val endpoints = discovery.discoveredDevices.value.filter {
            !it.isPairing && it.deviceId.equals(device.discoveryId, ignoreCase = true)
        }
        val endpoint = endpoints.firstOrNull { it.host == device.host && it.port == device.port }
            ?: endpoints.firstOrNull { it.serviceType.startsWith(DeviceDiscoveryManager.SERVICE_TYPE_TLS_CONNECT.trimEnd('.')) }
            ?: endpoints.firstOrNull()
        return endpoint?.let { device.copy(host = it.host, port = it.port) }
    }

    private suspend fun connectSavedTarget(device: DeviceConnection): DeviceConnection {
        val advertised = discoveredEndpoint(device)
        if (advertised == null || advertised == device) return connect(device)
        // A working legacy endpoint can stay valid while Wireless Debugging advertises other ports.
        val first = if (device.port == 5555) device else advertised
        val fallback = if (first == device) advertised else device
        return try {
            connect(first)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            try {
                connect(fallback)
            } catch (fallbackError: CancellationException) {
                throw fallbackError
            } catch (fallbackError: Exception) {
                // Prefer the error from the endpoint the user originally saved.
                throw if (first == device) error else fallbackError
            }
        }
    }

    private suspend fun connect(device: DeviceConnection): DeviceConnection {
        val options = settings.getOptionsForDevice(device.host, device.port, device.id)
        client.connect(device.host, device.port, options, expectedDeviceId = device.id, expectedSerial = device.adbSerial)
        val observedId = discovery.discoveredDevices.value.firstOrNull {
            !it.isPairing && it.host == device.host && it.port == device.port
        }?.deviceId.orEmpty()
        val verified = device.copy(
            id = client.getDeviceId().takeUnless {
                it.isBlank() || (it == client.getDeviceSerial() && device.id.isNotBlank())
            } ?: device.id,
            adbSerial = client.getDeviceSerial().ifBlank { device.adbSerial },
            deviceName = client.getDeviceInfo()?.name.orEmpty(),
            discoveryId = device.discoveryId.ifBlank { observedId.ifBlank { client.getDeviceSerial() } }
        )
        target = verified
        try {
            connections.addConnection(verified)
        } catch (error: java.io.IOException) {
            android.util.Log.w("MirrorSession", "Could not save the new endpoint", error)
        }
        relay.onConnectionRestored(client.getDadb())
        ensureTargetMonitor()
        return verified
    }

    private fun ensureTargetMonitor() {
        if (monitorReady) return
        val adb = client.getDadb() ?: return
        monitorSetup?.cancel()
        monitorSetup = scope.launch {
            try {
                withContext(Dispatchers.IO) { targetMonitor.ensureRunning(adb) }
                monitorReady = true
                _monitorNotice.value = null
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("MirrorSession", "Target monitor setup failed", error)
                _monitorNotice.value = error.message ?: "Target monitor setup failed"
            }
        }
    }

    fun reconnect() {
        if (stopping || retry?.isActive == true || target == null) return
        retry = scope.launch {
            operations.withLock {
                val device = target ?: return@withLock
                discovery.startDiscovery()
                for (wait in listOf(0L, 500L, 1_000L, 2_000L, 4_000L, 8_000L)) {
                    _status.value = "Waiting for ${device.displayName}…"
                    delay(wait)
                    try {
                        val endpoint = connectSavedTarget(device)
                        val changed = endpoint.host != device.host || endpoint.port != device.port
                        _status.value = null
                        if (changed) _endpointChange.value = "${endpoint.host}:${endpoint.port}"
                        return@withLock
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: AdbPairingRequiredException) {
                        _status.value = "Pairing required. Pair the target again from Home."
                        return@withLock
                    } catch (_: Exception) {
                        // Discovery may resolve a new endpoint before the next attempt.
                    }
                }
                _status.value = "Target unavailable. Check Wireless Debugging, then tap to retry."
            }
        }
    }

    fun stop() {
        if (stopping) return
        stopping = true
        retry?.cancel()
        initialConnection?.cancel()
        monitorSetup?.cancel()
        scope.launch {
            try {
                operations.withLock {
                    target = null
                    _status.value = null
                    relay.stopRelay()
                    client.disconnect()
                }
            } finally {
                context.stopService(Intent(context, MirrorSessionService::class.java))
                stopping = false
            }
        }
    }
}
