package dev.scrcpydroid.core.discovery

import android.content.Context
import android.net.ConnectivityManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.InetAddress
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class DiscoveredDevice(
    val name: String,
    val host: String,
    val port: Int,
    val deviceId: String = "",
    val isPairing: Boolean = false,
    val serviceType: String = "",
    val discoveredAt: Long = System.currentTimeMillis()
)

@Singleton
class DeviceDiscoveryManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "DeviceDiscovery"
        const val SERVICE_TYPE_TLS_CONNECT = "_adb-tls-connect._tcp."
        const val SERVICE_TYPE_TLS_PAIRING = "_adb-tls-pairing._tcp."
        const val SERVICE_TYPE_ADB_PLAIN = "_adb._tcp."
    }

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private var multicastLock: WifiManager.MulticastLock? = null

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredDevice>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val activeListeners = ConcurrentHashMap<String, NsdManager.DiscoveryListener>()
    private val devicesMap = ConcurrentHashMap<String, DiscoveredDevice>()
    private val pendingResolutions = ConcurrentHashMap<String, Any>()

    fun startDiscovery() {
        if (_isScanning.value) return

        try {
            multicastLock = wifiManager?.createMulticastLock("scrcpydroid_multicast_lock")?.apply {
                setReferenceCounted(true)
                acquire()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to acquire multicast lock: ${e.message}")
        }

        devicesMap.clear()
        _discoveredDevices.value = emptyList()
        _isScanning.value = true

        startDiscoveryForType(SERVICE_TYPE_TLS_CONNECT)
        startDiscoveryForType(SERVICE_TYPE_TLS_PAIRING)
        startDiscoveryForType(SERVICE_TYPE_ADB_PLAIN)
    }

    private fun startDiscoveryForType(serviceType: String) {
        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                Log.e(TAG, "Discovery failed for $serviceType: code $errorCode")
            }

            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {
                Log.e(TAG, "Stop discovery failed for $serviceType: code $errorCode")
            }

            override fun onDiscoveryStarted(serviceType: String?) {
                Log.d(TAG, "Discovery started for $serviceType")
            }

            override fun onDiscoveryStopped(serviceType: String?) {
                Log.d(TAG, "Discovery stopped for $serviceType")
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (activeListeners[serviceType] !== this) return
                Log.d(TAG, "Service found: ${serviceInfo.serviceName} (${serviceInfo.serviceType})")
                resolveServiceSafely(serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                if (activeListeners[serviceType] !== this) return
                Log.d(TAG, "Service lost: ${serviceInfo.serviceName}")
                val key = serviceKey(serviceInfo.serviceName, serviceInfo.serviceType ?: serviceType)
                pendingResolutions.remove(key)
                devicesMap.remove(key)
                publishDevices()
            }
        }

        try {
            activeListeners[serviceType] = listener
            nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start discovery for $serviceType", e)
        }
    }

    private fun localAddresses(): Set<InetAddress> = buildSet {
        @Suppress("DEPRECATION")
        for (network in connectivity.allNetworks) {
            connectivity.getLinkProperties(network)?.linkAddresses?.forEach { add(it.address) }
        }
        // Also include interfaces that aren't represented by an Android Network.
        try {
            NetworkInterface.getNetworkInterfaces()?.let { interfaces ->
                for (networkInterface in interfaces) addAll(networkInterface.inetAddresses.toList())
            }
        } catch (error: java.net.SocketException) {
            Log.w(TAG, "Could not enumerate local interfaces", error)
        }
    }

    private fun publishDevices() {
        val local = localAddresses()
        _discoveredDevices.value = devicesMap.values.filterNot { isSelfAddress(it.host, local) }
    }

    @Suppress("DEPRECATION")
    private fun resolvedAddresses(service: NsdServiceInfo): List<InetAddress> =
        if (Build.VERSION.SDK_INT >= 34) service.hostAddresses else listOfNotNull(service.host)

    private fun resolveServiceSafely(serviceInfo: NsdServiceInfo) {
        val requestedKey = serviceKey(serviceInfo.serviceName, serviceInfo.serviceType.orEmpty())
        val request = Any()
        pendingResolutions[requestedKey] = request
        val resolveListener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {
                pendingResolutions.remove(requestedKey, request)
                Log.w(TAG, "Resolve failed for ${serviceInfo?.serviceName}: error $errorCode")
            }

            override fun onServiceResolved(resolvedInfo: NsdServiceInfo) {
                if (!pendingResolutions.remove(requestedKey, request)) return
                val addresses = resolvedAddresses(resolvedInfo)
                val port = resolvedInfo.port
                if (port !in 1..65535) return
                val local = localAddresses()
                if (addresses.any { isSelfAddress(it, local) }) {
                    devicesMap.remove(requestedKey)
                    publishDevices()
                    return
                }

                val host = addresses.firstOrNull { it is Inet4Address } ?: addresses.firstOrNull()
                val hostAddress = host?.hostAddress ?: return

                val isPairing = resolvedInfo.serviceType?.contains("pairing", ignoreCase = true) == true
                val cleanName = scanDeviceName(resolvedInfo.attributes, resolvedInfo.serviceName)
                val deviceId = extractDeviceId(resolvedInfo.serviceName ?: "")

                val device = DiscoveredDevice(
                    name = cleanName,
                    host = hostAddress,
                    port = port,
                    deviceId = deviceId,
                    isPairing = isPairing,
                    serviceType = resolvedInfo.serviceType ?: ""
                )

                devicesMap[requestedKey] = device
                publishDevices()
                Log.d(TAG, "Device resolved: $cleanName ($deviceId) at $hostAddress:$port (pairing=$isPairing)")
            }
        }

        try {
            nsdManager.resolveService(serviceInfo, resolveListener)
        } catch (e: Exception) {
            pendingResolutions.remove(requestedKey, request)
            Log.e(TAG, "Error initiating resolve for ${serviceInfo.serviceName}", e)
        }
    }

    private fun serviceKey(name: String, type: String): String =
        "${name.lowercase()}_${type.trimEnd('.').lowercase()}"

    private fun extractDeviceId(raw: String): String {
        if (raw.startsWith("adb-", ignoreCase = true)) {
            val trimmed = raw.removePrefix("adb-").removePrefix("ADB-")
            val parts = trimmed.split("-")
            if (parts.isNotEmpty() && parts[0].isNotBlank()) {
                return parts[0]
            }
        }
        return ""
    }

    fun stopDiscovery() {
        if (!_isScanning.value) return

        val listeners = activeListeners.toMap()
        activeListeners.clear()
        listeners.forEach { (type, listener) ->
            try {
                nsdManager.stopServiceDiscovery(listener)
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping discovery for $type: ${e.message}")
            }
        }
        pendingResolutions.clear()
        devicesMap.clear()
        _discoveredDevices.value = emptyList()

        try {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing multicast lock: ${e.message}")
        }
        multicastLock = null

        _isScanning.value = false
    }
}


internal fun isSelfAddress(address: InetAddress, local: Set<InetAddress>): Boolean =
    address.isAnyLocalAddress || address.isLoopbackAddress || address in local

private fun isSelfAddress(host: String, local: Set<InetAddress>): Boolean =
    local.any { it.hostAddress?.substringBefore('%') == host.substringBefore('%') }

internal fun scanDeviceName(attributes: Map<String, ByteArray>, instance: String): String {
    val values = attributes.mapKeys { it.key.lowercase() }
    for (key in listOf("given_name", "name", "product_model", "model")) {
        val label = values[key]?.decodeToString()?.trim()
        if (!label.isNullOrBlank() && label.none { it.isISOControl() || it == '\uFFFD' }) return label
    }
    return instance.substringBefore("._adb").trim().ifBlank { "Android device" }
}
