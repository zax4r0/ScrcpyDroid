package dev.scrcpydroid.core.scrcpy

data class ScrcpyOptions(
    val maxSize: Int = 1920,
    val videoBitRate: Int = 8_000_000,
    val maxFps: Int = 60,
    val videoCodec: VideoCodec = VideoCodec.H264,
    val audioEnabled: Boolean = true,
    val audioCodec: String = "raw",
    val audioDup: Boolean = false,
    val controlEnabled: Boolean = true,
    val stayAwake: Boolean = true,
    val showTouches: Boolean = false,
    val powerOffOnClose: Boolean = false,
    val dndOnDisconnect: Boolean = true,
    val lockOnDisconnect: Boolean = true,
    val turnScreenOffOnConnect: Boolean = false,
    val autoWakeOnConnect: Boolean = true,
    val clipboardSync: Boolean = true,
    val autoUnlockOnConnect: Boolean = true,
    val devicePassword: String = "",
    val gamingMode: Boolean = false
) {
    companion object {
        const val SCRCPY_VERSION = "3.1"
        const val SERVER_PATH = "/data/local/tmp/scrcpydroid-server-3.1.jar"

        fun buildUnlockCommand(password: String?): String {
            val wakeAndBouncer = "input keyevent 224 ; sleep 0.15 ; wm dismiss-keyguard ; sleep 0.15 ; input keyevent 82 ; sleep 0.2 ; input swipe 500 1600 500 600 150"
            val pwd = password?.trim()
            return if (pwd.isNullOrEmpty()) {
                wakeAndBouncer
            } else {
                val escaped = pwd.replace(" ", "%s").replace("'", "'\\''")
                "$wakeAndBouncer ; sleep 0.25 ; input text '$escaped' ; sleep 0.15 ; input keyevent 66"
            }
        }
    }

    fun forDisplay(refreshRates: List<Float>): ScrcpyOptions {
        if (!gamingMode) return this
        val refresh = refreshRates.maxOrNull() ?: 120f
        val targetFps = when {
            refresh >= 119f -> 120
            refresh >= 89f -> 90
            refresh >= 59f -> 60
            else -> 30
        }
        return copy(
            maxSize = if (maxSize > 0) minOf(1280, maxSize) else 1280,
            videoBitRate = minOf(4_000_000, videoBitRate),
            maxFps = targetFps,
            videoCodec = VideoCodec.H264
        )
    }

    fun toServerArgs(sessionId: String = "-1"): String = buildString {
        append(SCRCPY_VERSION)
        append(" tunnel_forward=true")
        append(" video=true")
        append(" audio=$audioEnabled")
        if (audioEnabled) {
            append(" audio_codec=$audioCodec")
            append(" audio_dup=$audioDup")
        }
        append(" control=$controlEnabled")
        append(" cleanup=false")
        append(" max_size=$maxSize")
        append(" video_bit_rate=$videoBitRate")
        append(" max_fps=$maxFps")
        append(" video_codec=${videoCodec.id}")
        if (gamingMode) append(" video_codec_options=frame-rate=$maxFps,max-bframes=0,latency=1,i-frame-interval=1")
        append(" send_dummy_byte=true")
        append(" send_device_meta=true")
        append(" send_frame_meta=true")
        append(" send_codec_meta=true")
        append(" stay_awake=$stayAwake")
        append(" show_touches=$showTouches")
        append(" power_off_on_close=$powerOffOnClose")
        append(" clipboard_autosync=$clipboardSync")
        append(" scid=$sessionId")
    }
}

enum class VideoCodec(val id: String, val mimeType: String) {
    H264("h264", "video/avc"),
    H265("h265", "video/hevc")
}
