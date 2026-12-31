package dev.scrcpydroid.core.decoder

import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Build
import android.util.Log
import android.view.Surface
import java.nio.ByteBuffer

private const val TAG = "VideoDecoder"

/**
 * Extracts display dimensions from a decoder [MediaFormat], honoring optional crop rectangles
 * reported by hardware decoders. Returns `null` if required dimension keys are missing or invalid.
 */
internal fun extractOutputDimensions(format: MediaFormat): Pair<Int, Int>? = try {
    val width = format.getInteger(MediaFormat.KEY_WIDTH)
    val height = format.getInteger(MediaFormat.KEY_HEIGHT)
    val cropLeft = if (format.containsKey("crop-left")) format.getInteger("crop-left") else 0
    val cropRight = if (format.containsKey("crop-right")) format.getInteger("crop-right") else width - 1
    val cropTop = if (format.containsKey("crop-top")) format.getInteger("crop-top") else 0
    val cropBottom = if (format.containsKey("crop-bottom")) format.getInteger("crop-bottom") else height - 1

    val actualWidth = (cropRight - cropLeft + 1).coerceAtLeast(1)
    val actualHeight = (cropBottom - cropTop + 1).coerceAtLeast(1)

    Log.i(TAG, "Decoder output format changed: ${actualWidth}x${actualHeight} (raw: ${width}x${height})")
    actualWidth to actualHeight
} catch (e: Exception) {
    Log.w(TAG, "Failed reading dimensions from outputFormat: ${e.message}")
    null
}

/**
 * Creates, configures, and starts a low-latency [MediaCodec] decoder bound to [surface].
 * Retries up to 3 times with a short backoff because vendor BufferQueueProducers can temporarily
 * fail with error -22 while releasing the previous surface binding.
 */
internal fun createAndConfigureVideoCodec(
    codecMime: String,
    width: Int,
    height: Int,
    surface: Surface,
    configData: ByteArray?,
    preferredFps: Int
): MediaCodec? {
    val format = MediaFormat.createVideoFormat(codecMime, width, height)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        format.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
    }
    format.setInteger(MediaFormat.KEY_PRIORITY, 0)
    if (preferredFps > 0) format.setFloat(MediaFormat.KEY_OPERATING_RATE, preferredFps.toFloat())
    if (configData != null) {
        setupCodecSpecificData(format, codecMime, configData)
    }

    for (attempt in 1..3) {
        var c: MediaCodec? = null
        try {
            c = MediaCodec.createDecoderByType(codecMime)
            c.configure(format, surface, null, 0)
            c.start()
            return c
        } catch (e: Exception) {
            Log.w(TAG, "Configure attempt $attempt failed: ${e.message}")
            // Some decoders reject explicit operating rates; relax to auto before retrying.
            if (preferredFps > 0) format.setFloat(MediaFormat.KEY_OPERATING_RATE, -1f)
            try { c?.stop() } catch (_: Exception) {}
            try { c?.release() } catch (_: Exception) {}
            if (attempt < 3) {
                try { Thread.sleep(60) } catch (_: Exception) {}
            }
        }
    }
    return null
}

/**
 * Populates MediaCodec codec-specific data (`csd-0` / `csd-1`) buffers from an Annex-B config
 * packet. H.264/AVC expects SPS and PPS split across `csd-0` and `csd-1`, while HEVC accepts
 * the combined parameter sets in `csd-0`.
 */
internal fun setupCodecSpecificData(format: MediaFormat, mimeType: String, data: ByteArray) {
    if (mimeType.contains("avc", ignoreCase = true) || mimeType.contains("h264", ignoreCase = true)) {
        val spsPps = splitH264Config(data)
        if (spsPps != null) {
            format.setByteBuffer("csd-0", ByteBuffer.wrap(spsPps.first))
            format.setByteBuffer("csd-1", ByteBuffer.wrap(spsPps.second))
        } else {
            format.setByteBuffer("csd-0", ByteBuffer.wrap(data))
        }
    } else {
        format.setByteBuffer("csd-0", ByteBuffer.wrap(data))
    }
}

/**
 * Splits an Annex-B H.264 config packet containing 4-byte `00 00 00 01` start codes into
 * `(SPS, PPS)`. Returns `null` if fewer than two start codes are present.
 */
internal fun splitH264Config(data: ByteArray): Pair<ByteArray, ByteArray>? {
    val indices = mutableListOf<Int>()
    var i = 0
    while (i <= data.size - 4) {
        if (data[i] == 0.toByte() &&
            data[i + 1] == 0.toByte() &&
            data[i + 2] == 0.toByte() &&
            data[i + 3] == 1.toByte()
        ) {
            indices.add(i)
            i += 4
        } else {
            i++
        }
    }

    if (indices.size >= 2) {
        val sps = data.copyOfRange(indices[0], indices[1])
        val pps = data.copyOfRange(indices[1], data.size)
        return Pair(sps, pps)
    }
    return null
}
