package dev.scrcpydroid.ui.mirror

import androidx.compose.runtime.Immutable
import dev.scrcpydroid.core.scrcpy.DeviceInfo

/**
 * Immutable UI snapshot consumed by the full-screen mirroring view.
 */
@Immutable
data class MirrorUiState(
    val deviceInfo: DeviceInfo? = null,
    val isConnected: Boolean = false,
    val showControls: Boolean = true,
    val errorMessage: String? = null,
    val fps: Int = 60,
    val renderedFps: Int? = null,
    val isDisplayPowerOn: Boolean = true,
    val videoWidth: Int = 1080,
    val videoHeight: Int = 1920
)
