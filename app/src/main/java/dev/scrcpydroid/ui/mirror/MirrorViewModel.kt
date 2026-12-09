package dev.scrcpydroid.ui.mirror

import android.os.SystemClock
import android.util.Log
import android.view.Surface
import android.view.MotionEvent
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.scrcpydroid.core.clipboard.ClipboardSyncManager
import dev.scrcpydroid.core.decoder.VideoDecoder
import dev.scrcpydroid.core.relay.HostMediaRelayManager
import dev.scrcpydroid.core.relay.RelayState
import dev.scrcpydroid.core.relay.TargetCamSwapManager
import dev.scrcpydroid.core.relay.TargetSwapStatus
import dev.scrcpydroid.core.scrcpy.ControlMessageWriter
import dev.scrcpydroid.core.scrcpy.DeviceInfo
import dev.scrcpydroid.core.scrcpy.MirrorSession
import dev.scrcpydroid.core.scrcpy.ScrcpyClient
import dev.scrcpydroid.core.scrcpy.ScrcpyState
import dev.scrcpydroid.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

private data class TouchEventData(
    val action: Int,
    val pointerId: Long,
    val x: Int,
    val y: Int,
    val screenWidth: Int,
    val screenHeight: Int,
    val pressure: Float,
    val writer: ControlMessageWriter
)

data class MirrorUiState(
    val deviceInfo: DeviceInfo? = null,
    val isConnected: Boolean = false,
    val showControls: Boolean = true,
    val errorMessage: String? = null,
    val fps: Int = 60,
    val gamingMode: Boolean = false,
    val renderedFps: Int? = null,
    val isDisplayPowerOn: Boolean = true,
    val videoWidth: Int = 1080,
    val videoHeight: Int = 1920
)

@HiltViewModel
class MirrorViewModel @Inject constructor(
    private val scrcpyClient: ScrcpyClient,
    private val mirrorSession: MirrorSession,
    private val videoDecoder: VideoDecoder,
    private val settingsRepository: SettingsRepository,
    private val clipboardSyncManager: ClipboardSyncManager,
    private val hostMediaRelayManager: HostMediaRelayManager,
    private val targetCamSwapManager: TargetCamSwapManager,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    companion object {
        private const val TAG = "MirrorViewModel"
    }

    private val _uiState = MutableStateFlow(MirrorUiState())
    val uiState: StateFlow<MirrorUiState> = _uiState.asStateFlow()

    val relayState: StateFlow<RelayState> = hostMediaRelayManager.relayState
    val targetSwapStatus: StateFlow<TargetSwapStatus> = targetCamSwapManager.status

    val host: String? = savedStateHandle.get<String>("host")?.takeIf { it.isNotBlank() }
    private val usbDeviceName: String? = savedStateHandle["usbDeviceName"]
    val port: Int = savedStateHandle["port"] ?: 5555
    private var lastAttachedSurface: Surface? = null
    val reconnectStatus = mirrorSession.status
    val targetMonitorNotice = mirrorSession.monitorNotice
    val audioNotice = scrcpyClient.audioNotice

    private val touchEvents = ArrayDeque<TouchEventData>()
    private val touchAvailable = Channel<Unit>(Channel.CONFLATED)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            for (signal in touchAvailable) {
                while (true) {
                    val touch = synchronized(touchEvents) { touchEvents.removeFirstOrNull() } ?: break
                    if (touch.writer !== scrcpyClient.getControlWriter()) continue
                    try {
                        touch.writer.injectTouchEvent(
                            action = touch.action,
                            pointerId = touch.pointerId,
                            x = touch.x,
                            y = touch.y,
                            screenWidth = touch.screenWidth,
                            screenHeight = touch.screenHeight,
                            pressure = touch.pressure
                        )
                    } catch (error: IOException) {
                        if (touch.writer === scrcpyClient.getControlWriter()) handleConnectionFailure(error)
                    }
                }
            }
        }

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
                                gamingMode = scrcpyClient.getLastOptions()?.gamingMode == true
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
            // Already connected from HomeScreen
            val info = scrcpyClient.getDeviceInfo()
            if (info != null) {
                _uiState.update { it.copy(deviceInfo = info, isConnected = true) }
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
            preferredFps = options?.takeIf { it.gamingMode }?.maxFps ?: 0,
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

    fun onTouchEvent(action: Int, pointerId: Long, x: Float, y: Float, pressure: Float) {
        val width = _uiState.value.videoWidth
        val height = _uiState.value.videoHeight

        val scrcpyAction = when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> ControlMessageWriter.ACTION_DOWN
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> ControlMessageWriter.ACTION_UP
            MotionEvent.ACTION_MOVE -> ControlMessageWriter.ACTION_MOVE
            else -> return
        }

        val writer = scrcpyClient.getControlWriter() ?: return
        val touch = TouchEventData(
            action = scrcpyAction,
            pointerId = pointerId,
            x = x.toInt().coerceIn(0, width),
            y = y.toInt().coerceIn(0, height),
            screenWidth = width,
            screenHeight = height,
            pressure = if (scrcpyAction == ControlMessageWriter.ACTION_UP) 0f else pressure.coerceIn(0f, 1f),
            writer = writer
        )
        synchronized(touchEvents) {
            var replaced = false
            if (touch.action == ControlMessageWriter.ACTION_MOVE) {
                for (index in touchEvents.lastIndex downTo 0) {
                    val previous = touchEvents[index]
                    if (previous.action != ControlMessageWriter.ACTION_MOVE || previous.writer !== writer) break
                    if (previous.pointerId == touch.pointerId) {
                        touchEvents[index] = touch
                        replaced = true
                        break
                    }
                }
            }
            if (!replaced) touchEvents.addLast(touch)
        }
        touchAvailable.trySend(Unit)
    }

    fun pressBack() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                scrcpyClient.getControlWriter()?.pressBack()
            } catch (e: Exception) {
                Log.e(TAG, "Failed pressBack", e)
                handleConnectionFailure(e)
            }
        }
    }

    fun pressHome() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                scrcpyClient.getControlWriter()?.pressHome()
            } catch (e: Exception) {
                Log.e(TAG, "Failed pressHome", e)
                handleConnectionFailure(e)
            }
        }
    }

    fun pressAppSwitch() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                scrcpyClient.getControlWriter()?.pressAppSwitch()
            } catch (e: Exception) {
                Log.e(TAG, "Failed pressAppSwitch", e)
                handleConnectionFailure(e)
            }
        }
    }

    fun rotateDevice() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                scrcpyClient.getControlWriter()?.rotateDevice()
            } catch (e: Exception) {
                Log.e(TAG, "Failed rotateDevice", e)
                handleConnectionFailure(e)
            }
        }
    }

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

    fun expandNotificationPanel() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                scrcpyClient.getControlWriter()?.expandNotificationPanel()
            } catch (e: Exception) {
                Log.e(TAG, "Failed expandNotificationPanel", e)
                handleConnectionFailure(e)
            }
        }
    }

    fun collapsePanels() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                scrcpyClient.getControlWriter()?.collapsePanels()
            } catch (e: Exception) {
                Log.e(TAG, "Failed collapsePanels", e)
                handleConnectionFailure(e)
            }
        }
    }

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

    fun unlockDevice() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val h = host
                val options = if (h != null) settingsRepository.getOptionsForDevice(h, port, scrcpyClient.getDeviceId()) else settingsRepository.getOptions().first()
                scrcpyClient.unlockDevice(options.devicePassword)
            } catch (e: Exception) {
                Log.w(TAG, "Failed manual unlockDevice", e)
                handleConnectionFailure(e)
            }
        }
    }

    fun onAppResumed() {
        clipboardSyncManager.onResumeOrFocus()
        if (scrcpyClient.state.value is ScrcpyState.Connected) resetVideo()
    }

    fun toggleHostRelay() {
        mirrorSession.toggleRelay()
    }

    fun switchRelayCamera() {
        hostMediaRelayManager.switchCamera()
    }

    fun toggleRelayMicMute() {
        hostMediaRelayManager.toggleMicMute()
    }

    fun setRelayPreviewSurface(surface: Surface?) {
        hostMediaRelayManager.setPreviewSurface(surface)
    }

    fun pushRelayStreamUrlToTarget() {
        val dadb = scrcpyClient.getDadb()
        if (dadb != null) {
            hostMediaRelayManager.pushStreamUrlToTargetDevice(dadb)
        }
    }

    fun checkTargetSwapStatus() {
        viewModelScope.launch {
            val dadb = scrcpyClient.getDadb() ?: return@launch
            targetCamSwapManager.checkTargetStatus(dadb)
        }
    }

    fun autoConfigureTargetCameraSwap(onComplete: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val dadb = scrcpyClient.getDadb()
            if (dadb == null) {
                onComplete(false, "No active ADB connection to target")
                return@launch
            }
            val url = relayState.value.lanRtspUrl
            if (url == null) {
                onComplete(false, "Start the relay on Wi-Fi first")
                return@launch
            }
            val result = targetCamSwapManager.autoDeployAndConfigure(dadb, url)
            if (result.isSuccess) {
                hostMediaRelayManager.markTargetConfigured()
                onComplete(true, "Target Camera Swap configured! All apps scoped.")
            } else {
                onComplete(false, result.exceptionOrNull()?.message ?: "Setup failed")
            }
        }
    }

    fun restartTargetApps(onComplete: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val dadb = scrcpyClient.getDadb() ?: run {
                onComplete(false, "No active ADB connection")
                return@launch
            }
            val result = targetCamSwapManager.restartTargetApps(dadb)
            if (result.isSuccess) {
                onComplete(true, "Scoped target apps restarted successfully")
            } else {
                onComplete(false, result.exceptionOrNull()?.message ?: "Failed restarting apps")
            }
        }
    }

    fun rebootTarget(soft: Boolean = true, onComplete: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val dadb = scrcpyClient.getDadb() ?: run {
                onComplete(false, "No active ADB connection")
                return@launch
            }
            val result = targetCamSwapManager.rebootTarget(dadb, soft)
            if (result.isSuccess) {
                onComplete(true, if (soft) "Soft rebooting target UI/Zygote..." else "Target phone is rebooting...")
            } else {
                onComplete(false, result.exceptionOrNull()?.message ?: "Failed to reboot target")
            }
        }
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
