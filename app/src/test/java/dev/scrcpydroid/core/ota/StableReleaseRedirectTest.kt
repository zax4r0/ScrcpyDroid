package dev.scrcpydroid.core.ota

import java.net.URL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StableReleaseRedirectTest {
    private val repo = "zax4r0/ScrcpyDroid"
    private val latest = URL("https://github.com/$repo/releases/latest")

    @Test fun readsStableTagFromAbsoluteOrRelativeRedirect() {
        assertEquals("1.0.20", stableVersionFromRedirect(latest, "https://github.com/$repo/releases/tag/v1.0.20", repo))
        assertEquals("1.0.20", stableVersionFromRedirect(latest, "/$repo/releases/tag/v1.0.20", repo))
    }

    @Test fun rejectsRedirectsOutsideTheStableReleasePath() {
        assertNull(stableVersionFromRedirect(latest, "https://example.org/$repo/releases/tag/v1.0.20", repo))
        assertNull(stableVersionFromRedirect(latest, "/$repo/releases/tag/v1.0.20-beta", repo))
        assertNull(stableVersionFromRedirect(latest, "/another/ScrcpyDroid/releases/tag/v1.0.20", repo))
    }
}
