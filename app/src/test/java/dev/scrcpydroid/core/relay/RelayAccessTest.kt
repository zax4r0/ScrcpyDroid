package dev.scrcpydroid.core.relay

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayAccessTest {
    private val path = "/live/session-secret"
    private val base = "rtsp://192.168.0.10:8554"

    @Test fun validRelayUrlSupportsPlaybackAndBothTracks() {
        assertTrue(isRelayRequestAllowed("DESCRIBE", "$base$path", path))
        assertTrue(isRelayRequestAllowed("SETUP", "$base$path/trackID=0", path))
        assertTrue(isRelayRequestAllowed("SETUP", "$base$path/trackID=1", path))
        assertTrue(isRelayRequestAllowed("PLAY", "$base$path/", path))
    }

    @Test fun clientsCannotStartPlaybackWithoutTheSessionPath() {
        assertTrue(isRelayRequestAllowed("OPTIONS", "*", path))
        assertFalse(isRelayRequestAllowed("PLAY", "*", path))
        assertFalse(isRelayRequestAllowed("DESCRIBE", "$base/live", path))
        assertFalse(isRelayRequestAllowed("SETUP", "$base/live/old-secret/trackID=0", path))
        assertFalse(isRelayRequestAllowed("PLAY", "$base${path}extra", path))
    }
}
