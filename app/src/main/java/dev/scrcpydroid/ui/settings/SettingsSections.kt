package dev.scrcpydroid.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Brightness4
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.scrcpydroid.core.ota.DownloadProgress
import dev.scrcpydroid.core.ota.OtaTransfer
import dev.scrcpydroid.core.ota.UpdateCheckResult
import dev.scrcpydroid.ui.components.ConnectedGroup
import dev.scrcpydroid.ui.components.ExpressiveCard
import dev.scrcpydroid.ui.components.ExpressiveStatus
import dev.scrcpydroid.ui.components.IconWell
import dev.scrcpydroid.ui.components.OtaProgressContent
import dev.scrcpydroid.ui.components.SettingsCategory
import dev.scrcpydroid.ui.components.SettingsItem
import dev.scrcpydroid.ui.components.SettingsSwitch
import dev.scrcpydroid.ui.components.StatusShape
import dev.scrcpydroid.ui.theme.AppSpacing
import dev.scrcpydroid.ui.theme.AppTheme
import dev.scrcpydroid.ui.theme.connectedItemShape

/** Theme, dynamic color, and AMOLED black preferences grouped as a tonal connected surface. */
@Composable
internal fun AppearanceSection(
    uiState: SettingsUiState,
    onDynamicColorChange: (Boolean) -> Unit,
    onThemeClick: () -> Unit,
    onAmoledBlackChange: (Boolean) -> Unit,
) {
    SettingsCategory("Appearance", isFirst = true)
    val hasDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val count = if (hasDynamic) 3 else 2
    var index = 0
    val themeSummary = when (uiState.darkThemeMode) { "dark" -> "Dark"; "light" -> "Light"; else -> "Follow system" }
    val themePill = when (uiState.darkThemeMode) { "dark" -> "Dark"; "light" -> "Light"; else -> "System" }

    ConnectedGroup {
        if (hasDynamic) {
            SettingsSwitch(
                title = "Dynamic Color", icon = Icons.Rounded.Palette, checked = uiState.dynamicColor,
                summary = "Adapt palette to wallpaper while keeping status colors fixed",
                shape = connectedItemShape(index++, count), onCheckedChange = onDynamicColorChange,
            )
        }
        SettingsItem(
            title = "Theme", icon = Icons.Rounded.Brightness4, summary = themeSummary,
            shape = connectedItemShape(index++, count), onClick = onThemeClick,
            trailing = { ValuePill(text = themePill) },
        )
        SettingsSwitch(
            title = "AMOLED Black", icon = Icons.Rounded.Contrast, checked = uiState.amoledBlack,
            summary = "Use pure black surfaces when dark theme is active",
            enabled = uiState.darkThemeMode != "light",
            shape = connectedItemShape(index, count), onCheckedChange = onAmoledBlackChange,
        )
    }
}

/** Global video encoding preferences (resolution, bitrate, frame rate, codec). */
@Composable
internal fun StreamQualitySection(
    uiState: SettingsUiState,
    onResolutionClick: () -> Unit,
    onBitRateChange: (Int) -> Unit,
    onFpsClick: () -> Unit,
    onCodecClick: () -> Unit,
) {
    SettingsCategory("Stream Quality")
    val isHevc = uiState.videoCodec.equals("h265", ignoreCase = true)
    ConnectedGroup {
        SettingsItem(
            title = "Resolution", icon = Icons.Rounded.HighQuality,
            summary = "Maximum capture dimension for global sessions",
            shape = connectedItemShape(0, 4), onClick = onResolutionClick,
            trailing = { ValuePill(text = resolutionToLabel(uiState.maxSize), mono = true) },
        )
        ExpressiveCard(shape = connectedItemShape(1, 4)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.RowPaddingVertical),
                ) {
                    IconWell(icon = Icons.Rounded.Speed, active = true)
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.LabelToValue)) {
                        Text("Video Bitrate", style = MaterialTheme.typography.bodyLargeEmphasized)
                        Text("Higher bitrate sharpens output on fast Wi-Fi or USB", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text("${uiState.videoBitRate / 1_000_000} Mbps", style = AppTheme.text.metric, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = (uiState.videoBitRate / 1_000_000).toFloat().coerceIn(1f, 20f),
                onValueChange = { mbps -> onBitRateChange(mbps.toInt() * 1_000_000) },
                valueRange = 1f..20f, steps = 18, modifier = Modifier.fillMaxWidth(),
            )
        }
        SettingsItem(
            title = "Frame Rate Cap", icon = Icons.Rounded.SlowMotionVideo, summary = "Target maximum capture FPS",
            shape = connectedItemShape(2, 4), onClick = onFpsClick,
            trailing = { ValuePill(text = "${uiState.maxFps} FPS", mono = true) },
        )
        SettingsItem(
            title = "Video Codec", icon = Icons.Rounded.Movie,
            summary = if (isHevc) "H.265 (HEVC) — higher efficiency at lower bitrates" else "H.264 (AVC) — widest hardware decoder compatibility",
            shape = connectedItemShape(3, 4), onClick = onCodecClick,
            trailing = { ValuePill(text = if (isHevc) "H.265" else "H.264", mono = true) },
        )
    }
}

/** Active mirroring session behavior toggles. */
@Composable
internal fun DeviceSessionSection(
    uiState: SettingsUiState,
    onStayAwakeChange: (Boolean) -> Unit,
    onAudioEnabledChange: (Boolean) -> Unit,
    onClipboardSyncChange: (Boolean) -> Unit,
    onShowTouchesChange: (Boolean) -> Unit,
) {
    SettingsCategory("Device & Session")
    ConnectedGroup {
        SettingsSwitch("Stay Awake", Icons.Rounded.BrightnessHigh, uiState.stayAwake, "Prevent the remote phone from sleeping during a session", shape = connectedItemShape(0, 4), onCheckedChange = onStayAwakeChange)
        SettingsSwitch("Forward Audio", Icons.AutoMirrored.Rounded.VolumeUp, uiState.audioEnabled, "Stream remote audio to this device", shape = connectedItemShape(1, 4), onCheckedChange = onAudioEnabledChange)
        SettingsSwitch("Clipboard Sync", Icons.Rounded.ContentPaste, uiState.clipboardSync, "Sync copied text bidirectionally between devices", shape = connectedItemShape(2, 4), onCheckedChange = onClipboardSyncChange)
        SettingsSwitch("Show Touches", Icons.Rounded.TouchApp, uiState.showTouches, "Display visual touch indicators on the remote screen", shape = connectedItemShape(3, 4), onCheckedChange = onShowTouchesChange)
    }
}

/** Target wake, screen-off, lock, and silence automations. */
@Composable
internal fun AutomationPrivacySection(
    uiState: SettingsUiState,
    onAutoWakeChange: (Boolean) -> Unit,
    onTurnScreenOffChange: (Boolean) -> Unit,
    onLockOnDisconnectChange: (Boolean) -> Unit,
    onDndOnDisconnectChange: (Boolean) -> Unit,
) {
    SettingsCategory("Automation & Privacy")
    ConnectedGroup {
        SettingsSwitch("Wake Target for Mirroring", Icons.Rounded.WbSunny, uiState.autoWakeOnConnect, "Wake Android for capture while keeping its physical screen dark", shape = connectedItemShape(0, 4), onCheckedChange = onAutoWakeChange)
        SettingsSwitch("Screen Off on Connect", Icons.Rounded.VisibilityOff, uiState.turnScreenOffOnConnect, "Turn off the target physical display during mirroring", shape = connectedItemShape(1, 4), onCheckedChange = onTurnScreenOffChange)
        SettingsSwitch("Lock on Disconnect", Icons.Rounded.Lock, uiState.lockOnDisconnect, "Sleep and lock the target phone when you disconnect", shape = connectedItemShape(2, 4), onCheckedChange = onLockOnDisconnectChange)
        SettingsSwitch("Silence on Disconnect", Icons.Rounded.DoNotDisturbOn, uiState.dndOnDisconnect, "Enable Do Not Disturb and mute media when a session ends", shape = connectedItemShape(3, 4), onCheckedChange = onDndOnDisconnectChange)
    }
}

/** OTA update channel, status card, and app version row. */
@Composable
internal fun UpdatesAboutSection(
    uiState: SettingsUiState,
    otaTransfer: OtaTransfer?,
    onIncludePrereleasesChange: (Boolean) -> Unit,
    onCheckOrDetails: () -> Unit,
    onAboutClick: () -> Unit,
) {
    SettingsCategory("Updates & About")
    val updateStatus = resolveUpdateStatus(uiState.updateResult, otaTransfer?.progress)
    ConnectedGroup {
        SettingsSwitch(
            title = "Include Pre-releases", icon = Icons.Rounded.NewReleases, checked = uiState.includePrereleases,
            summary = "Receive beta and preview OTA builds from GitHub Releases",
            shape = connectedItemShape(0, 3), onCheckedChange = onIncludePrereleasesChange,
        )
        ExpressiveCard(
            shape = connectedItemShape(1, 3),
            isActive = otaTransfer != null || uiState.updateResult is UpdateCheckResult.Available,
            onClick = onCheckOrDetails,
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.RowPaddingVertical)) {
                StatusShape(status = updateStatus, size = 34.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.LabelToValue)) {
                    Text("OTA Updates", style = MaterialTheme.typography.titleSmallEmphasized)
                    Text(
                        text = updateSummaryText(uiState, otaTransfer),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.updateResult is UpdateCheckResult.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(onClick = onCheckOrDetails, enabled = uiState.updateResult !is UpdateCheckResult.Checking, shape = CircleShape) {
                    Text(if (otaTransfer != null) "Details" else "Check", style = MaterialTheme.typography.labelLargeEmphasized)
                }
            }
            otaTransfer?.let { OtaProgressContent(it.progress) }
        }
        SettingsItem(
            title = "About ScrcpyDroid", icon = Icons.Rounded.Info,
            summary = "v${uiState.appVersion} • Scrcpy Protocol v3.1",
            shape = connectedItemShape(2, 3), onClick = onAboutClick,
            trailing = { ValuePill(text = "v${uiState.appVersion}", mono = true) },
        )
    }
}

private fun updateSummaryText(uiState: SettingsUiState, otaTransfer: OtaTransfer?): String = when {
    otaTransfer != null -> "v${otaTransfer.release.versionName}"
    uiState.updateResult is UpdateCheckResult.Checking -> "Checking github.com/${uiState.otaRepo}…"
    uiState.updateResult is UpdateCheckResult.Available -> {
        val info = uiState.updateResult.info
        if (info.isPrerelease) "Pre-release v${info.versionName} available" else "Update v${info.versionName} available"
    }
    uiState.updateResult is UpdateCheckResult.UpToDate -> "Up to date (v${uiState.appVersion})"
    uiState.updateResult is UpdateCheckResult.Error -> uiState.updateResult.message
    else -> "Check github.com/${uiState.otaRepo} for updates"
}

private fun resolveUpdateStatus(result: UpdateCheckResult, progress: DownloadProgress?): ExpressiveStatus = when {
    progress is DownloadProgress.Failed -> ExpressiveStatus.Error
    progress is DownloadProgress.Downloading ||
        progress is DownloadProgress.Queued ||
        progress is DownloadProgress.Verifying ||
        progress is DownloadProgress.Installing -> ExpressiveStatus.Running
    progress is DownloadProgress.Ready || progress is DownloadProgress.Installed -> ExpressiveStatus.Success
    progress is DownloadProgress.NeedsPermission || progress is DownloadProgress.NeedsConfirmation -> ExpressiveStatus.Warning
    result is UpdateCheckResult.Checking -> ExpressiveStatus.Running
    result is UpdateCheckResult.Available -> ExpressiveStatus.Warning
    result is UpdateCheckResult.UpToDate -> ExpressiveStatus.Success
    result is UpdateCheckResult.Error -> ExpressiveStatus.Error
    else -> ExpressiveStatus.Idle
}
