package dev.scrcpydroid.core.ota

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadMeterTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun fallsBackToReleaseSizeWhenTheServerOmitsLength() {
        val meter = DownloadMeter.from(4_000_000, -1, 16_000_000)
        assertEquals(4_000_000L, meter.downloaded)
        assertEquals(16_000_000L, meter.total)
        assertEquals(25, meter.percent)
    }

    @Test fun staysIndeterminateUntilItHasAValidTotal() {
        val meter = DownloadMeter.from(12_000, -1, null)
        assertEquals(12_000L, meter.downloaded)
        assertNull(meter.total)
        assertNull(meter.fraction)
        assertNull(meter.percent)
    }

    @Test fun usesTheDownloaderTotalAndTracksCompletionWithoutOverflowing() {
        val meter = DownloadMeter.from(20_000_000, 20_000_000, 18_000_000)
        assertEquals(20_000_000L, meter.total)
        assertEquals(100, meter.percent)
        assertEquals(100, DownloadMeter.from(20_000_001, 20_000_000, null).percent)
    }

    @Test fun calculatesTheExpectedSha256() {
        val apk = files.newFile("download.apk").apply { writeText("abc") }
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", apkSha256(apk))
    }
}
