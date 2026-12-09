package dev.scrcpydroid.core.discovery

import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceDiscoveryTest {
    @Test fun excludesLocalAndLoopbackAddresses() {
        val local = setOf(InetAddress.getByName("192.168.1.5"), InetAddress.getByName("fe80::1"))
        assertTrue(isSelfAddress(InetAddress.getByName("192.168.1.5"), local))
        assertTrue(isSelfAddress(InetAddress.getByName("fe80::1"), local))
        assertTrue(isSelfAddress(InetAddress.getByName("127.0.0.2"), local))
        assertTrue(isSelfAddress(InetAddress.getByName("::1"), local))
        assertFalse(isSelfAddress(InetAddress.getByName("192.168.1.6"), local))
    }

    @Test fun prefersAdvertisedNameThenModelThenInstance() {
        val attributes = mapOf("given_name" to "My Pixel".toByteArray(), "product_model" to "Pixel 8".toByteArray())
        assertEquals("My Pixel", scanDeviceName(attributes, "adb-123-abc"))
        assertEquals("Pixel 8", scanDeviceName(attributes - "given_name", "adb-123-abc"))
        assertEquals("Pixel 7", scanDeviceName(mapOf("name" to "Pixel 7".toByteArray()), "adb-123-abc"))
        assertEquals("adb-123-abc", scanDeviceName(emptyMap(), "adb-123-abc._adb-tls-connect._tcp"))
    }
}
