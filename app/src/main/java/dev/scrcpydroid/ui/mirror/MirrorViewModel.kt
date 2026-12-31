package dev.scrcpydroid.ui.mirror

import android.os.SystemClock
import android.util.Log
import android.view.Surface
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.scrcpydroid.core.clipboard.ClipboardSyncManager
import dev.scrcpydroid.core.decoder.VideoDecoder
import dev.scrcpydroid.core.scrcpy.ControlMessageWriter
import dev.scrcpydroid.core.scrcpy.MirrorSession
import dev.scrcpydroid.core.scrcpy.ScrcpyClient
import dev.scrcpydroid.core.scrcpy.ScrcpyState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

/**
 * Coordinates the active mirroring session, video decoder lifecycle, clipboard sync, and
 * remote input/control dispatch for the mirror screen.
 */
@HiltViewModel
class MirrorViewModel @Inject constructor(
    private val scrcpyClient: ScrcpyClient,
    private val mirrorSession: MirrorSession,
    private val videoDecoder: VideoDecoder,
    private val clipboardSyncManager: ClipboardSyncManager,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    companion object {
        private const val TAG = "MirrorViewModel"
    }

    private val _uiState = MutableStateFlow(MirrorUiState())
    val uiState: StateFlow<MirrorUiState> = _uiState.asStateFlow()

    val host: String? = savedStateHandle.get<String>("host")?.takeIf { it.isNotBlank() }
    private val usbDeviceName: String? = savedStateHandle["usbDeviceName"]
    val port: Int = savedStateHandle["port"] ?: 5555
    private var lastAttachedSurface: Surface? = null
    val reconnectStatus = mirrorSession.status
    val targetMonitorNotice = mirrorSession.monitorNotice
    val audioNotice = scrcpyClient.audioNotice

    private val touchDispatcher = MirrorTouchDispatcher(
        currentWriter = scrcpyClient::getControlWriter,
        onConnectionFailure = ::handleConnectionFailure
    )

    init {
        touchDispatcher.start(viewModelScope)

        // Start clipboard synchronization with remote device
        clipboardSyncManager.start(viewModelScope)

        // Observe dynamic decoded video dimensions (supports live screen rotation and resolution changes)
        viewModelScope.launch {
            videoDecoder.videoSize.collect { size ->
                if (size != null) {
                    Log.i(TAG, "Decoded stream dimensions updated: ${size.first}x${size.second}")
                    _uiState.update { current ->
                        current.copy(
                            videoWidth = size.first,
                            videoHeight = size.second,
                            deviceInfo = current.deviceInfo?.copy(
                                width = size.first,
                                height = size.second
                            )
                        )
                    }
                }
            }
        }

        viewModelScope.launch {
            videoDecoder.renderedFps.collect { fps ->
                _uiState.update { it.copy(renderedFps = fps) }
            }
        }

        // Collect ScrcpyClient state
        viewModelScope.launch {
            scrcpyClient.state.collect { state ->
                when (state) {
                    is ScrcpyState.Connected -> {
                        _uiState.update {
                            it.copy(
                                deviceInfo = state.deviceInfo,
                                isConnected = true,
                                errorMessage = null,
                                fps = scrcpyClient.getLastOptions()?.maxFps ?: it.fps,
                                isDisplayPowerOn = scrcpyClient.getLastOptions()?.keepPhysicalDisplayOff != true
                            )
                        }
                        lastAttachedSurface?.takeIf { it.isValid }?.let {
                            videoDecoder.stop()
                            videoDecoder.clearConfig()
                            startDecoding(it)
                        }
                    }
                    is ScrcpyState.Streaming -> {
                        val info = scrcpyClient.getDeviceInfo()
                        _uiState.update {
                            it.copy(
                                deviceInfo = info ?: it.deviceInfo,
                                isConnected = true,
                                errorMessage = null
                            )
                        }
                    }
                    is ScrcpyState.Error -> {
                        _uiState.update {
                            it.copy(
                                isConnected = false,
                                errorMessage = state.message
                            )
                        }
                    }
                    is ScrcpyState.Disconnected -> {
                        _uiState.update {
                            it.copy(isConnected = false)
                        }
                    }
                    else -> {}
                }
            }
        }

        // Auto-connect if not already connected
        if ((host != null || usbDeviceName != null) && scrcpyClient.state.value is ScrcpyState.Disconnected) {
            autoConnect()
        } else {
            val info = scrcpyClient.getDeviceInfo()
            if (info != null) {
                _uiState.update {
                    it.copy(
                        deviceInfo = info,
                        isConnected = true,
                        fps = scrcpyClient.getLastOptions()?.maxFps ?: it.fps,
                        isDisplayPowerOn = scrcpyClient.getLastOptions()?.keepPhysicalDisplayOff != true
                    )
                }
            }
        }
    }

    private fun autoConnect() {
        viewModelScope.launch {
            try {
                if (usbDeviceName != null) mirrorSession.openUsb(usbDeviceName)
                else host?.let { mirrorSession.open(it, port) }
            } catch (e: Exception) {
                Log.e(TAG, "Failed resuming mirror connection", e)
                _uiState.update {
                    it.copy(
                        isConnected = false,
                        errorMessage = e.message ?: "Failed to resume mirroring"
                    )
                }
            }
        }
    }

    fun autoReconnect() {
        val surface = lastAttachedSurface
        if (scrcpyClient.state.value is ScrcpyState.Connected && surface?.isValid == true) {
            _uiState.update { it.copy(errorMessage = null) }
            videoDecoder.stop()
            startDecoding(surface)
        } else {
            mirrorSession.reconnect()
        }
    }

    private fun handleConnectionFailure(e: Throwable) {
        if (e is IOException) {
            Log.w(TAG, "Socket failure detected: ${e.message}")
            scrcpyClient.reportStreamFailure("Control", e)
        }
    }

    fun startDecoding(surface: Surface) {
        lastAttachedSurface = surface
        val info = scrcpyClient.getDeviceInfo() ?: _uiState.value.deviceInfo
        val codecMime = info?.codec?.mimeType ?: "video/avc"
        val width = info?.width ?: 1080
        val height = info?.height ?: 1920
        val packetFlow = scrcpyClient.getVideoPacketFlow()
        val initialConfig = scrcpyClient.getLastConfigPacket()?.data
        val options = scrcpyClient.getLastOptions()
        videoDecoder.start(
            surface, codecMime, width, height, packetFlow, initialConfig,
            preferredFps = options?.maxFps ?: 0,
            requestKeyFrame = ::resetVideo
        ) {
            _uiState.update { state -> state.copy(errorMessage = "Video decoder failed. Tap to restart video.") }
        }

        // Request a fresh IDR keyframe and config packet from scrcpy server
        resetVideo()
    }

    fun onSurfaceDestroyed() {
        lastAttachedSurface = null
        videoDecoder.onSurfaceDestroyed()
    }

    fun stopDecoding() {
        videoDecoder.stop()
    }

    private var lastResetVideoTime = 0L

    @Synchronized
    fun resetVideo() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastResetVideoTime < 300) {
            return
        }
        lastResetVideoTime = now

        viewModelScope.launch(Dispatchers.IO) {
            try {
                scrcpyClient.getControlWriter()?.resetVideo()
                Log.d(TAG, "Sent resetVideo to scrcpy server")
            } catch (e: Exception) {
                Log.w(TAG, "Failed resetVideo", e)
                handleConnectionFailure(e)
            }
        }
    }

    /**
     * Forwards a touch gesture sample to the remote control socket using the active video bounds.
     */
    fun onTouchEvent(action: Int, pointerId: Long, x: Float, y: Float, pressure: Float) {
        val state = _uiState.value
        touchDispatcher.enqueue(
            action = action,
            pointerId = pointerId,
            x = x,
            y = y,
            pressure = pressure,
            screenWidth = state.videoWidth,
            screenHeight = state.videoHeight
        )
    }

    private fun launchControl(label: String, block: ControlMessageWriter.() -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                scrcpyClient.getControlWriter()?.block()
            } catch (e: Exception) {
                Log.e(TAG, "Failed $label", e)
                handleConnectionFailure(e)
            }
        }
    }

    fun pressBack() = launchControl("pressBack") { pressBack() }

    fun pressHome() = launchControl("pressHome") { pressHome() }

    fun pressAppSwitch() = launchControl("pressAppSwitch") { pressAppSwitch() }

    fun rotateDevice() = launchControl("rotateDevice") { rotateDevice() }

    private var lastSyncedRotation = -1

    fun syncRotation(rotation: Int) {
        if (rotation == lastSyncedRotation) return
        lastSyncedRotation = rotation

        viewModelScope.launch(Dispatchers.IO) {
            try {
                scrcpyClient.setRemoteRotation(rotation)
            } catch (e: Exception) {
                Log.w(TAG, "Failed syncing rotation: ${e.message}")
            }
        }
    }

    fun expandNotificationPanel() = launchControl("expandNotificationPanel") { expandNotificationPanel() }

    fun collapsePanels() = launchControl("collapsePanels") { collapsePanels() }

    fun setDisplayPower(on: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                scrcpyClient.getControlWriter()?.setDisplayPower(on)
                _uiState.update { it.copy(isDisplayPowerOn = on) }
            } catch (e: Exception) {
                Log.e(TAG, "Failed setDisplayPower", e)
                handleConnectionFailure(e)
            }
        }
    }

    fun toggleDisplayPower() {
        val next = !_uiState.value.isDisplayPowerOn
        setDisplayPower(next)
    }

    fun toggleControls() {
        _uiState.update { it.copy(showControls = !it.showControls) }
    }

    fun setShowControls(show: Boolean) {
        _uiState.update { it.copy(showControls = show) }
    }

    fun onAppResumed() {
        clipboardSyncManager.onResumeOrFocus()
        if (scrcpyClient.state.value is ScrcpyState.Connected) resetVideo()
    }

    fun disconnect() {
        clipboardSyncManager.stop()
        videoDecoder.stop()
        videoDecoder.clearConfig()
        mirrorSession.stop()
    }

    override fun onCleared() {
        super.onCleared()
        clipboardSyncManager.stop()
        videoDecoder.stop()
    }
}
