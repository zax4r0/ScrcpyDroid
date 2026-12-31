package dev.scrcpydroid.core.discovery

import dev.scrcpydroid.data.model.DeviceConnection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test fun overviewDeduplicatesSavedOnlineDeviceFromUnsavedNearby() {
        val saved = DeviceConnection(
            id = "id-1",
            host = "192.168.1.8",
            port = 37000,
            deviceName = "Pixel 8",
            customName = "My Pixel",
            discoveryId = "dev123",
        )
        val liveRotated = DiscoveredDevice(
            name = "adb-dev123-xyz",
            host = "192.168.1.8",
            port = 41234,
            deviceId = "dev123",
        )
        val otherPhone = DiscoveredDevice(
            name = "Galaxy S24",
            host = "192.168.1.15",
            port = 42000,
            deviceId = "other999",
        )
        val pairing = DiscoveredDevice(
            name = "adb-other999-pair",
            host = "192.168.1.15",
            port = 39000,
            deviceId = "other999",
            isPairing = true,
        )

        val overview = resolveDevicesOverview(listOf(liveRotated, otherPhone, pairing), listOf(saved))
        assertEquals(1, overview.savedDevices.size)
        assertTrue(overview.savedDevices.single().isOnline)
        assertEquals(41234, overview.savedDevices.single().activePort)

        assertEquals(1, overview.unsavedNearby.size)
        assertEquals("192.168.1.15", overview.unsavedNearby.single().host)

        assertEquals(1, overview.pairingServices.size)
        assertEquals(39000, overview.pairingServices.single().port)
    }

    private fun endpoint(port: Int, pairing: Boolean = false) =
        DiscoveredDevice("adb-123", "192.168.1.8", port, isPairing = pairing)
}
