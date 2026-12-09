package dev.scrcpydroid.core.scrcpy

import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.view.Display
import android.util.Log
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.scrcpydroid.core.adb.usb.UsbAdbManager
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
    private val targetMonitor: TargetMonitorInstaller,
    private val usb: UsbAdbManager
) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val transitions = SessionTransitions(scope)
    private var target: DeviceConnection? = null
    private var usbDeviceName: String? = null
    private var retry: Job? = null
    private var monitorSetup: Job? = null
    private var monitorReady = false
    private val _monitorNotice = MutableStateFlow<String?>(null)
    val monitorNotice = _monitorNotice.asStateFlow()
    private val _status = MutableStateFlow<String?>(null)
    val status = _status.asStateFlow()
    private val _endpointChange = MutableStateFlow<String?>(null)
    val endpointChange = _endpointChange.asStateFlow()

    fun toggleRelay() {
        if (client.state.value !is ScrcpyState.Connected) return
        val intent = Intent(context, MirrorSessionService::class.java)
            .setAction(MirrorSessionService.ACTION_TOGGLE_RELAY)
        context.startService(intent)
    }

    init {
        scope.launch {
            client.state.collect { state ->
                if (state is ScrcpyState.Error && !transitions.lock.isLocked) reconnect()
            }
        }
        scope.launch {
            discovery.discoveredDevices.collect {
                if (usbDeviceName != null) return@collect
                val current = target ?: return@collect
                val endpoint = discoveredEndpoint(current) ?: return@collect
                if (client.state.value is ScrcpyState.Error &&
                    (endpoint.host != current.host || endpoint.port != current.port)
                ) {
                    reconnect()
                }
            }
        }
        scope.launch {
            usb.targets.collect { targets ->
                val cable = usbDeviceName ?: return@collect
                if (transitions.isOpening || target == null || targets.any { it.deviceName == cable }) return@collect
                if (!usb.isAttached(cable)) endDetachedUsbSession()
            }
        }
    }

    suspend fun open(host: String, port: Int) = openTarget(host, port, null)

    suspend fun openUsb(name: String) {
        usb.requestPermission(name)
        openTarget("", 0, name)
    }

    private suspend fun openTarget(host: String, port: Int, cable: String?) {
        retry?.cancel()
        transitions.open establish@ {
            val intent = Intent(context, MirrorSessionService::class.java)
            ContextCompat.startForegroundService(context, intent)
            if (cable == null) discovery.startDiscovery()
            if (client.state.value is ScrcpyState.Connected && usbDeviceName == cable &&
                target?.let { it.host == host && it.port == port } == true
            ) return@establish

            if (target != null) relay.stopRelay()
            monitorSetup?.cancel()
            monitorReady = false
            _monitorNotice.value = null
            target = null
            usbDeviceName = cable
            _endpointChange.value = null
            _status.value = null
            try {
                if (cable == null) {
                    val saved = connections.getConnection(host, port)
                    connectSavedTarget(saved ?: DeviceConnection(host = host, port = port))
                } else {
                    val serial = usb.serial(cable)
                    val known = serial?.takeIf { it.isNotBlank() }?.let { id ->
                        connections.getRecentConnections().first().firstOrNull { it.adbSerial == id || it.id == id }
                    }
                    connect(known?.copy(host = "", port = 0) ?: DeviceConnection(host = "", port = 0), cable)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                usbDeviceName = null
                client.disconnect(userRequested = false)
                context.stopService(intent)
                throw error
            }
        }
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

    private suspend fun connect(device: DeviceConnection, cable: String? = null): DeviceConnection {
        val options = settings.getOptionsForDevice(device.host, device.port, device.id)
        val effective = if (options.gamingMode) {
            val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            options.forDisplay(display?.supportedModes?.map { it.refreshRate }.orEmpty())
        } else options
        client.connect(
            device.host, device.port, effective, expectedDeviceId = device.id,
            expectedSerial = device.adbSerial, usbDeviceName = cable
        )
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
        if (cable == null) {
            try {
                connections.addConnection(verified)
            } catch (error: java.io.IOException) {
                Log.w("MirrorSession", "Could not save the new endpoint", error)
            }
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
        if (transitions.isStopping || transitions.isOpening ||
            retry?.isActive == true || target == null
        ) return
        retry = scope.launch {
            transitions.lock.withLock {
                val device = target ?: return@withLock
                val cable = usbDeviceName
                if (cable != null) {
                    val unplugged = !usb.isAttached(cable)
                    _status.value = if (unplugged) "USB cable disconnected. Reconnect from the Connect screen."
                        else "Reconnecting over USB…"
                    if (!unplugged) {
                        try {
                            connect(device, cable)
                            _status.value = null
                            return@withLock
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            _status.value = error.message ?: "USB connection lost. Check the cable and tap to retry."
                        }
                    }
                    client.disconnect(userRequested = false)
                    if (unplugged) context.stopService(Intent(context, MirrorSessionService::class.java))
                    return@withLock
                }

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

    private fun endDetachedUsbSession() {
        retry?.cancel()
        monitorSetup?.cancel()
        transitions.stop {
            _status.value = "USB cable disconnected. Reconnect from the Connect screen."
            relay.stopRelay()
            try {
                client.disconnect(userRequested = false)
            } finally {
                context.stopService(Intent(context, MirrorSessionService::class.java))
            }
        }
    }

    fun stop() {
        retry?.cancel()
        monitorSetup?.cancel()
        transitions.stop {
            try {
                target = null
                usbDeviceName = null
                _status.value = null
                relay.stopRelay()
                client.disconnect()
            } finally {
                context.stopService(Intent(context, MirrorSessionService::class.java))
            }
        }
    }
}
