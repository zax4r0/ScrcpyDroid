package dev.scrcpydroid.core.decoder

import dev.scrcpydroid.core.scrcpy.VideoPacket
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoContinuityTest {
    @Test fun waitsForAKeyFrameAfterBufferOverflow() {
        val stream = VideoContinuity()
        assertTrue(stream.shouldDecode(frame(1, key = true), 0))
        assertFalse(stream.shouldDecode(frame(3), 0))
        assertFalse(stream.shouldDecode(frame(4), 0))
        assertTrue(stream.shouldDecode(frame(5, key = true), 0))
        assertTrue(stream.shouldDecode(frame(6), 0))
    }

    @Test fun doesNotPlayFramesThatHaveBecomeStale() {
        val stream = VideoContinuity()
        assertFalse(stream.shouldDecode(frame(1, key = true), 180_000_000))
        assertTrue(stream.shouldDecode(frame(2, key = true, arrival = 180_000_000), 180_000_000))
        stream.inputDropped()
        assertFalse(stream.shouldDecode(frame(3, arrival = 180_000_000), 180_000_000))
    }

    private fun frame(sequence: Long, key: Boolean = false, arrival: Long = 0) =
        VideoPacket(0, false, key, byteArrayOf(), sequence, arrival)
}
