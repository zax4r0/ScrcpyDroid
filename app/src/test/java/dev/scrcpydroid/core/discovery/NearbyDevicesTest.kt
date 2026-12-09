package dev.scrcpydroid.core.discovery

import dev.scrcpydroid.data.model.DeviceConnection
import org.junit.Assert.assertEquals
import org.junit.Test

class NearbyDevicesTest {
    @Test fun showsOneConnectEndpointAndKeepsPairingSeparate() {
        val services = listOf(endpoint(42385), endpoint(40573), endpoint(39935, pairing = true), endpoint(5555))
        val result = nearbyDevices(services, emptyList())
        assertEquals(listOf(5555, 39935), result.map { it.port })
        assertEquals(listOf(false, true), result.map { it.isPairing })
    }

    @Test fun savedWorkingEndpointWinsOverOtherAdvertisedPorts() {
        val services = listOf(endpoint(42385), endpoint(40573), endpoint(5555))
        val saved = DeviceConnection(host = "192.168.1.8", port = 40573, customName = "Pixel")
        val result = nearbyDevices(services, listOf(saved)).single()
        assertEquals(40573, result.port)
        assertEquals("Pixel", result.name)
    }

    @Test fun otherPhonesAtDifferentAddressesRemainVisible() {
        val services = listOf(endpoint(42385), endpoint(42385).copy(host = "192.168.1.9"))
        assertEquals(2, nearbyDevices(services, emptyList()).size)
    }

    private fun endpoint(port: Int, pairing: Boolean = false) =
        DiscoveredDevice("adb-123", "192.168.1.8", port, isPairing = pairing)
}
