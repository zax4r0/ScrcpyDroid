package dev.scrcpydroid.core.scrcpy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class GamingOptionsTest {
    @Test fun targetsTheControllerRefreshRateAndBoundsEncodingLoad() {
        val options = ScrcpyOptions(gamingMode = true, videoCodec = VideoCodec.H265, videoBitRate = 20_000_000)
        val fast = options.forDisplay(listOf(60f, 120f))
        assertEquals(120, fast.maxFps)
        assertEquals(1280, fast.maxSize)
        assertEquals(4_000_000, fast.videoBitRate)
        assertEquals(VideoCodec.H264, fast.videoCodec)
        assertEquals(90, options.forDisplay(listOf(60f, 90f)).maxFps)
        assertEquals(60, options.forDisplay(listOf(60f)).maxFps)
        assertTrue(fast.toServerArgs("0000002a").contains("max-bframes=0"))
        assertTrue(fast.toServerArgs("0000002a").endsWith("scid=0000002a"))
    }

    @Test fun leavesNormalSessionSettingsIntact() {
        val options = ScrcpyOptions(maxFps = 90, videoBitRate = 20_000_000)
        assertSame(options, options.forDisplay(listOf(60f)))
    }
}
