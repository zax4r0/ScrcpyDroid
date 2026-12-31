package dev.scrcpydroid.core.decoder

import android.media.MediaCodec
import android.util.Log
import android.view.Surface
import dev.scrcpydroid.core.scrcpy.VideoPacket
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decodes incoming scrcpy H.264/H.265 video packets onto a [Surface] via [MediaCodec].
 * Tracks a session generation counter so overlapping stop/start calls cannot tear down a
 * newer decoder instance.
 */
@Singleton
class VideoDecoder @Inject constructor() {

    companion object {
        private const val TAG = "VideoDecoder"
        private const val DEQUEUE_TIMEOUT_US = 10_000L // 10ms for reliable non-busy dequeue
    }

    private var codec: MediaCodec? = null
    private var decodeJob: Job? = null
    private val isRunning = AtomicBoolean(false)
    private var lastConfigData: ByteArray? = null

    private val _videoSize = MutableStateFlow<Pair<Int, Int>?>(null)
    val videoSize: StateFlow<Pair<Int, Int>?> = _videoSize.asStateFlow()
    private val _renderedFps = MutableStateFlow<Int?>(null)
    val renderedFps = _renderedFps.asStateFlow()

    // Session counter: bumped on every start(). Loops from an older session compare against it
    // so they can never shut down a newer decoder session after a quick stop() -> start().
    @Volatile
    private var generation = 0

    private fun isSessionActive(gen: Int): Boolean = isRunning.get() && generation == gen
    private var currentSurface: Surface? = null

    fun updateSurface(newSurface: Surface): Boolean {
        synchronized(this) {
            val c = codec ?: return false
            if (!isRunning.get()) return false
            return try {
                c.setOutputSurface(newSurface)
                currentSurface = newSurface
                Log.d(TAG, "setOutputSurface succeeded")
                true
            } catch (e: Exception) {
                Log.w(TAG, "setOutputSurface failed, will restart decoder", e)
                false
            }
        }
    }

    fun onSurfaceDestroyed() {
        // The output surface is gone (app backgrounded / view detached). Keeping the codec alive
        // against an abandoned surface leaves it in an error state on many vendor decoders, so
        // release it now and rebuild cleanly from cached SPS/PPS + a fresh IDR when the surface returns.
        stop()
    }

    fun clearConfig() {
        synchronized(this) {
            lastConfigData = null
        }
    }

    fun start(
        surface: Surface,
        codecMime: String,
        width: Int,
        height: Int,
        packetFlow: Flow<VideoPacket>,
        initialConfig: ByteArray? = null,
        preferredFps: Int = 0,
        requestKeyFrame: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        if (initialConfig != null) {
            synchronized(this) {
                lastConfigData = initialConfig
            }
        }

        synchronized(this) {
            if (isRunning.get() && currentSurface === surface && codec != null) {
                Log.d(TAG, "Decoder already running on this surface")
                return
            }
        }

        val previous = decodeJob
        stop()

        _videoSize.value = width to height

        val gen: Int
        synchronized(this) {
            gen = ++generation
            currentSurface = surface
            isRunning.set(true)
        }
        decodeJob = CoroutineScope(Dispatchers.Default).launch {
            try {
                previous?.join()
                coroutineScope {
                    runDecoder(gen, surface, codecMime, width, height, packetFlow, initialConfig, preferredFps, requestKeyFrame)
                }
            } catch (e: CancellationException) {
                // Expected when decoding is stopped
            } catch (e: Exception) {
                Log.e(TAG, "Error in video decoding loop", e)
                if (generation == gen) onFailure(e)
            }
        }
    }

    private suspend fun CoroutineScope.runDecoder(
        gen: Int,
        surface: Surface,
        codecMime: String,
        width: Int,
        height: Int,
        packetFlow: Flow<VideoPacket>,
        initialConfig: ByteArray?,
        preferredFps: Int,
        requestKeyFrame: () -> Unit
    ) {
        var outputJob: Job? = null
        var mediaCodec: MediaCodec? = null
        var isConfigured = false
        val bufferInfo = MediaCodec.BufferInfo()

        try {
            // If cached config is available, configure MediaCodec immediately!
            val cachedConfig = synchronized(this@VideoDecoder) { lastConfigData } ?: initialConfig
            if (cachedConfig != null) {
                val activeSurface = synchronized(this@VideoDecoder) { currentSurface } ?: surface
                val newCodec = createAndConfigureVideoCodec(codecMime, width, height, activeSurface, cachedConfig, preferredFps)
                if (newCodec != null) {
                    mediaCodec = newCodec
                    synchronized(this@VideoDecoder) {
                        if (!isSessionActive(gen)) throw CancellationException("Decoder stopped")
                        codec = newCodec
                    }
                    isConfigured = true

                    outputJob = launch(Dispatchers.Default) {
                        drainOutput(gen, newCodec, bufferInfo)
                    }
                    Log.d(TAG, "MediaCodec pre-configured with cached SPS/PPS")
                } else {
                    Log.w(TAG, "Pre-configuration failed")
                    isConfigured = false
                }
            }

            val continuity = VideoContinuity()

            packetFlow.collect { packet ->
                if (!isSessionActive(gen)) throw CancellationException("Decoder stopped")
                if (!continuity.shouldDecode(packet, System.nanoTime())) {
                    requestKeyFrame()
                    return@collect
                }

                if (packet.isConfig) {
                    synchronized(this@VideoDecoder) {
                        lastConfigData = packet.data
                    }
                }

                if (!isConfigured) {
                    val configData = if (packet.isConfig) packet.data else (synchronized(this@VideoDecoder) { lastConfigData } ?: initialConfig)
                    val activeSurface = synchronized(this@VideoDecoder) { currentSurface } ?: surface
                    val newCodec = createAndConfigureVideoCodec(codecMime, width, height, activeSurface, configData, preferredFps)
                    if (newCodec != null) {
                        mediaCodec = newCodec
                        synchronized(this@VideoDecoder) {
                            if (!isSessionActive(gen)) throw CancellationException("Decoder stopped")
                            codec = newCodec
                        }
                        isConfigured = true

                        // Launch output rendering loop
                        outputJob = launch(Dispatchers.Default) {
                            drainOutput(gen, newCodec, bufferInfo)
                        }
                    } else {
                        throw IllegalStateException("Could not configure video decoder")
                    }

                    if (packet.isConfig) {
                        return@collect
                    }
                }

                val currentCodec = mediaCodec ?: return@collect
                if (!feedInput(gen, currentCodec, packet)) {
                    continuity.inputDropped()
                    requestKeyFrame()
                }
            }
        } finally {
            synchronized(this@VideoDecoder) {
                if (generation == gen) {
                    isRunning.set(false)
                    if (codec === mediaCodec) {
                        codec = null
                    }
                }
            }
            withContext(NonCancellable) { outputJob?.cancelAndJoin() }
            try { mediaCodec?.stop() } catch (_: Exception) {}
            try { mediaCodec?.release() } catch (_: Exception) {}
        }
    }

    private fun feedInput(gen: Int, mediaCodec: MediaCodec, packet: VideoPacket): Boolean {
        repeat(3) {
            if (!isSessionActive(gen)) return false
            val index = mediaCodec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
            if (index >= 0) {
                val buffer = mediaCodec.getInputBuffer(index) ?: error("Video input buffer unavailable")
                buffer.clear()
                buffer.put(packet.data)
                val flags = when {
                    packet.isConfig -> MediaCodec.BUFFER_FLAG_CODEC_CONFIG
                    packet.isKeyFrame -> MediaCodec.BUFFER_FLAG_KEY_FRAME
                    else -> 0
                }
                mediaCodec.queueInputBuffer(index, 0, packet.data.size, packet.pts, flags)
                return true
            }
        }
        return false
    }

    private fun drainOutput(gen: Int, mediaCodec: MediaCodec, bufferInfo: MediaCodec.BufferInfo) {
        var sampleStart = System.nanoTime()
        var frames = 0
        while (isSessionActive(gen)) {
            var latest = -1
            try {
                var outputIndex = mediaCodec.dequeueOutputBuffer(bufferInfo, DEQUEUE_TIMEOUT_US)
                while (isSessionActive(gen)) {
                    when {
                        outputIndex >= 0 -> {
                            // Intermediate frames have already been decoded. Avoid building a
                            // presentation backlog when several frames become ready at once.
                            if (latest >= 0) mediaCodec.releaseOutputBuffer(latest, false)
                            latest = outputIndex
                        }
                        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            extractOutputDimensions(mediaCodec.outputFormat)?.let { _videoSize.value = it }
                        }
                        else -> break
                    }
                    outputIndex = mediaCodec.dequeueOutputBuffer(bufferInfo, 0L)
                }
                if (latest >= 0) {
                    val surface = synchronized(this) { currentSurface }
                    val render = isSessionActive(gen) && surface?.isValid == true
                    mediaCodec.releaseOutputBuffer(latest, render)
                    if (render) frames++
                }
                val now = System.nanoTime()
                if (isSessionActive(gen) && now - sampleStart >= 1_000_000_000L) {
                    _renderedFps.value = ((frames * 1_000_000_000L) / (now - sampleStart)).toInt()
                    frames = 0
                    sampleStart = now
                }
            } catch (error: Exception) {
                if (isSessionActive(gen)) throw error
                return
            }
        }
    }

    /**
     * Stops the current decoder session, invalidates in-flight loops, and clears the FPS readout.
     */
    @Synchronized
    fun stop() {
        generation++
        _renderedFps.value = null
        isRunning.set(false)
        currentSurface = null
        decodeJob?.cancel()
        codec = null
    }
}
