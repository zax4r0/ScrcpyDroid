package dev.scrcpydroid.core.decoder

import dev.scrcpydroid.core.scrcpy.VideoPacket

internal class VideoContinuity {
    private var sequence = 0L
    private var needsKeyFrame = true

    fun shouldDecode(packet: VideoPacket, nowNanos: Long): Boolean {
        if (sequence != 0L && packet.sequence != sequence + 1L) needsKeyFrame = true
        sequence = packet.sequence
        if (packet.isConfig) return true
        if (nowNanos - packet.receivedAtNanos > MAX_QUEUE_AGE_NANOS) {
            needsKeyFrame = true
            return false
        }
        if (packet.isKeyFrame) needsKeyFrame = false
        return !needsKeyFrame
    }

    fun inputDropped() {
        needsKeyFrame = true
    }

    private companion object {
        const val MAX_QUEUE_AGE_NANOS = 175_000_000L
    }
}
