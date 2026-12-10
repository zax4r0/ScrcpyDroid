package dev.scrcpydroid.data

import dev.scrcpydroid.core.scrcpy.ScrcpyOptions
import dev.scrcpydroid.core.scrcpy.VideoCodec
import dev.scrcpydroid.data.model.DeviceConnection
import dev.scrcpydroid.data.model.DeviceSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamSettingsTest {
    private val profile = DeviceConnection(
        id = "android-id", host = "192.168.1.8", port = 5555, adbSerial = "serial",
        customSettings = DeviceSettings(
            useGlobalSettings = false, maxSize = 2560, videoBitRate = 16_000_000,
            maxFps = 90, videoCodec = "h265", audioEnabled = false,
            devicePassword = "test-pin", stayAwake = false
        )
    )

    @Test fun sameAuthenticatedPhoneUsesSameSettingsOverUsbAndWifi() {
        val global = ScrcpyOptions(maxFps = 120, showTouches = true, clipboardSync = false)
        val usb = findStreamProfile(listOf(profile), "", 0, "android-id", "serial")
        val wifi = findStreamProfile(listOf(profile), profile.host, profile.port, "android-id", "serial")
        val options = applyDeviceSettings(global, usb?.customSettings)

        assertEquals(options, applyDeviceSettings(global, wifi?.customSettings))
        assertEquals(VideoCodec.H265, options.videoCodec)
        assertEquals("test-pin", options.devicePassword)
        val args = options.toServerArgs().split(' ').toSet()
        assertTrue(
            args.containsAll(listOf(
                "max_size=2560", "max_fps=90", "video_bit_rate=16000000",
                "video_codec=h265", "video_codec_options=frame-rate=90",
                "audio=false", "stay_awake=false", "show_touches=true", "clipboard_autosync=false", "cleanup=true"
            ))
        )
    }

    @Test fun usesLegacySerialProfilesButDoesNotTrustAnIpReusedByAnotherPhone() {
        val legacy = profile.copy(id = "serial", adbSerial = "")
        assertEquals(legacy, findStreamProfile(listOf(legacy), "", 0, "android-id", "serial"))
        assertNull(findStreamProfile(listOf(profile), profile.host, profile.port, "other-id", "other-serial"))
    }

    @Test fun globalOptionsStayIntactWhenNoDeviceOverrideIsSet() {
        val global = ScrcpyOptions(maxFps = 120, maxSize = 0, videoBitRate = 20_000_000)
        assertSame(global, applyDeviceSettings(global, null))
        assertSame(global, applyDeviceSettings(global, DeviceSettings()))
        assertTrue(global.toServerArgs().contains("max_fps=120"))
        assertTrue(global.toServerArgs().contains("screen_off_timeout=${Int.MAX_VALUE}"))
        assertTrue(!global.copy(stayAwake = false).toServerArgs().contains("screen_off_timeout"))
        assertTrue(global.copy(turnScreenOffOnConnect = true).toServerArgs().contains("screen_off_timeout"))
        assertTrue(global.toServerArgs().contains("power_on=false"))
        assertTrue(global.keepPhysicalDisplayOff)
        assertTrue(!global.copy(autoWakeOnConnect = false).keepPhysicalDisplayOff)
        assertTrue(global.copy(autoWakeOnConnect = false, turnScreenOffOnConnect = true).keepPhysicalDisplayOff)
    }
}
