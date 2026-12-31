package dev.scrcpydroid.core.ota

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OtaVersionComparisonTest {

    @Test fun comparesStandardSemVer() {
        assertTrue(isVersionNewer("1.1.0", "1.0.25"))
        assertTrue(isVersionNewer("v1.0.26", "1.0.25"))
        assertFalse(isVersionNewer("1.0.25", "1.0.25"))
        assertFalse(isVersionNewer("1.0.24", "1.0.25"))
    }

    @Test fun stableIsNewerThanPreReleaseOfSameVersion() {
        assertTrue(isVersionNewer("1.1.0", "1.1.0-beta.2"))
        assertFalse(isVersionNewer("1.1.0-beta.2", "1.1.0"))
    }

    @Test fun comparesPreReleaseNumbers() {
        assertTrue(isVersionNewer("1.1.0-pre.2", "1.1.0-pre.1"))
        assertTrue(isVersionNewer("1.1.0-beta.10", "1.1.0-beta.2"))
        assertFalse(isVersionNewer("1.1.0-beta.1", "1.1.0-beta.2"))
    }
}
