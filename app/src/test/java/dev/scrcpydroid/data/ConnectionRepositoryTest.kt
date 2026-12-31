package dev.scrcpydroid.data

import dev.scrcpydroid.data.model.DeviceConnection
import dev.scrcpydroid.data.model.DeviceSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionRepositoryTest {

    @Test fun upsertMergesByIdWhenPortRotatesAndPreservesProfile() {
        val initial = listOf(
            DeviceConnection(
                id = "android-id-1",
                host = "192.168.1.10",
                port = 39001,
                deviceName = "Pixel 8",
                customName = "My Pixel",
                customSettings = DeviceSettings(useGlobalSettings = false, maxFps = 120),
                discoveryId = "abc123",
                adbSerial = "SER123",
                lastConnected = 100L,
            )
        )

        val updated = upsertConnection(
            initial,
            DeviceConnection(
                id = "android-id-1",
                host = "192.168.1.10",
                port = 44555,
                deviceName = "Pixel 8",
                lastConnected = 200L,
            )
        )

        assertEquals(1, updated.size)
        val merged = updated.single()
        assertEquals(44555, merged.port)
        assertEquals("My Pixel", merged.customName)
        assertEquals(120, merged.customSettings?.maxFps)
        assertEquals("SER123", merged.adbSerial)
        assertEquals("abc123", merged.discoveryId)
    }

    @Test fun usbReconnectPreservesSavedWifiEndpoint() {
        val initial = listOf(
            DeviceConnection(
                id = "android-id-1",
                host = "192.168.1.10",
                port = 5555,
                deviceName = "Pixel 8",
                customName = "Work Phone",
                adbSerial = "SER123",
                lastConnected = 100L,
            )
        )

        val updated = upsertConnection(
            initial,
            DeviceConnection(
                id = "android-id-1",
                host = "",
                port = 0,
                deviceName = "Pixel 8",
                adbSerial = "SER123",
                lastConnected = 200L,
            )
        )

        assertEquals(1, updated.size)
        assertEquals("192.168.1.10", updated.single().host)
        assertEquals(5555, updated.single().port)
        assertEquals("Work Phone", updated.single().customName)
    }

    @Test fun doesNotMergeTwoDifferentVerifiedDevicesAtSameIpPort() {
        val first = DeviceConnection(id = "id-a", host = "192.168.1.10", port = 5555, deviceName = "Phone A")
        val second = DeviceConnection(id = "id-b", host = "192.168.1.10", port = 5555, deviceName = "Phone B")

        val list = upsertConnection(listOf(first), second)
        assertEquals(2, list.size)
    }

    @Test fun editAndRemoveSavedConnectionOperateCleanly() {
        val target = DeviceConnection(id = "id-a", host = "192.168.1.10", port = 5555, deviceName = "Phone A")
        val edited = editSavedConnection(
            current = listOf(target),
            originalKey = target.uniqueKey,
            customName = "Desk Phone",
            host = "192.168.1.25",
            port = 5556,
            customSettings = DeviceSettings(useGlobalSettings = false, maxSize = 1280),
        )

        assertEquals("Desk Phone", edited.single().customName)
        assertEquals("192.168.1.25", edited.single().host)
        assertEquals(5556, edited.single().port)
        assertEquals(1280, edited.single().customSettings?.maxSize)

        val afterRemove = removeSavedConnection(edited, edited.single())
        assertTrue(afterRemove.isEmpty())
    }
}
