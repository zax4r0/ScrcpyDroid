package dev.scrcpydroid.core.discovery

import dev.scrcpydroid.data.model.DeviceConnection

data class SavedDeviceItem(
    val connection: DeviceConnection,
    val liveWireless: DiscoveredDevice? = null,
) {
    val isOnline: Boolean get() = liveWireless != null
    val activeHost: String get() = liveWireless?.host ?: connection.host
    val activePort: Int get() = liveWireless?.port ?: connection.port
    val hasActiveEndpoint: Boolean get() = activeHost.isNotBlank() && activePort in 1..65535
    val activeEndpointLabel: String
        get() = if (hasActiveEndpoint) "$activeHost:$activePort" else "USB device"
}

data class DevicesOverview(
    val savedDevices: List<SavedDeviceItem> = emptyList(),
    val unsavedNearby: List<DiscoveredDevice> = emptyList(),
    val pairingServices: List<DiscoveredDevice> = emptyList(),
)

internal fun nearbyDevices(
    services: List<DiscoveredDevice>,
    savedConnections: List<DeviceConnection>
): List<DiscoveredDevice> = services.groupBy { it.host }.values.flatMap { endpoints ->
    val connect = endpoints.filterNot { it.isPairing }
    val pairing = endpoints.filter { it.isPairing }.maxByOrNull { it.discoveredAt }
    val saved = savedConnections.firstOrNull { connection ->
        connect.any { service -> serviceMatchesSaved(service, connection) }
    }

    val selected = connect.firstOrNull { it.host == saved?.host && it.port == saved.port }
        ?: connect.firstOrNull { it.port == 5555 }
        ?: connect.maxByOrNull { it.discoveredAt }

    val advertisedName = endpoints.firstOrNull {
        it.name.isNotBlank() && !it.name.startsWith("adb-", ignoreCase = true) &&
            !it.name.startsWith("studio-", ignoreCase = true)
    }?.name
    val name = saved?.customName?.takeIf { it.isNotBlank() }
        ?: advertisedName
        ?: saved?.deviceName?.takeIf { it.isNotBlank() }

    listOfNotNull(selected, pairing).map { service ->
        if (name == null) service else service.copy(name = name)
    }
}

/**
 * Unifies discovered mDNS endpoints and saved devices into a single, duplicate-free view:
 * - Each saved device is annotated with its live wireless endpoint if currently online on Wi-Fi.
 * - Unsaved nearby connect endpoints exclude anything already matched to a saved device.
 * - Pairing endpoints are separated so the user can pair in 1 tap.
 */
internal fun resolveDevicesOverview(
    services: List<DiscoveredDevice>,
    savedConnections: List<DeviceConnection>,
): DevicesOverview {
    val normalized = nearbyDevices(services, savedConnections)
    val connectEndpoints = normalized.filterNot { it.isPairing }
    val pairingServices = normalized.filter { it.isPairing }

    val matchedEndpoints = mutableSetOf<DiscoveredDevice>()
    val savedItems = savedConnections.map { connection ->
        val live = connectEndpoints.firstOrNull { service ->
            service !in matchedEndpoints && serviceMatchesSaved(service, connection)
        }
        if (live != null) matchedEndpoints.add(live)
        SavedDeviceItem(connection = connection, liveWireless = live)
    }.sortedWith(
        compareByDescending<SavedDeviceItem> { it.isOnline }
            .thenByDescending { it.connection.lastConnected }
    )

    val unsavedNearby = connectEndpoints.filterNot { it in matchedEndpoints }
    return DevicesOverview(
        savedDevices = savedItems,
        unsavedNearby = unsavedNearby,
        pairingServices = pairingServices,
    )
}

private fun serviceMatchesSaved(service: DiscoveredDevice, saved: DeviceConnection): Boolean {
    if (service.deviceId.isNotBlank()) {
        if (saved.discoveryId.isNotBlank() && service.deviceId.equals(saved.discoveryId, ignoreCase = true)) {
            return true
        }
        if (saved.adbSerial.isNotBlank() && service.deviceId.equals(saved.adbSerial, ignoreCase = true)) {
            return true
        }
        if (saved.id.isNotBlank() && service.deviceId.equals(saved.id, ignoreCase = true)) {
            return true
        }
    }
    return saved.hasNetworkEndpoint && saved.host == service.host && saved.port == service.port
}
