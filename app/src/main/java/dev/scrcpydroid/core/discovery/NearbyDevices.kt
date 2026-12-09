package dev.scrcpydroid.core.discovery

import dev.scrcpydroid.data.model.DeviceConnection

internal fun nearbyDevices(
    services: List<DiscoveredDevice>,
    savedConnections: List<DeviceConnection>
): List<DiscoveredDevice> = services.groupBy { it.host }.values.flatMap { endpoints ->
    val connect = endpoints.filterNot { it.isPairing }
    val pairing = endpoints.filter { it.isPairing }.maxByOrNull { it.discoveredAt }
    val saved = savedConnections.firstOrNull { connection ->
        connect.any { service ->
            (connection.host == service.host && connection.port == service.port) ||
                (service.deviceId.isNotBlank() && service.deviceId.equals(connection.discoveryId, ignoreCase = true))
        }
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
