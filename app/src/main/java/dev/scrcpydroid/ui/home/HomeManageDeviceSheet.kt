package dev.scrcpydroid.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.scrcpydroid.core.discovery.SavedDeviceItem
import dev.scrcpydroid.data.model.DeviceSettings
import dev.scrcpydroid.ui.theme.AppSpacing
import dev.scrcpydroid.ui.theme.AppTheme

/** Bottom sheet to edit a saved device's nickname, endpoint, and optional per-device stream profile. */
@Composable
internal fun ManageDeviceSheet(
    item: SavedDeviceItem,
    onSave: (customName: String, host: String, portText: String, settings: DeviceSettings) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val connection = item.connection
    val existing = connection.customSettings ?: DeviceSettings()
    var customName by remember(connection.uniqueKey) { mutableStateOf(connection.customName.ifBlank { connection.deviceName }) }
    var host by remember(connection.uniqueKey) { mutableStateOf(item.activeHost) }
    var portText by remember(connection.uniqueKey) {
        mutableStateOf(if (item.activePort in 1..65535) item.activePort.toString() else "5555")
    }
    var useCustom by remember(connection.uniqueKey) { mutableStateOf(!existing.useGlobalSettings) }
    var maxSize by remember(connection.uniqueKey) { mutableIntStateOf(existing.maxSize ?: 1920) }
    var videoBitRate by remember(connection.uniqueKey) { mutableIntStateOf(existing.videoBitRate ?: 8_000_000) }
    var maxFps by remember(connection.uniqueKey) { mutableIntStateOf(existing.maxFps ?: 60) }
    var videoCodec by remember(connection.uniqueKey) { mutableStateOf(existing.videoCodec ?: "h264") }
    var audioEnabled by remember(connection.uniqueKey) { mutableStateOf(existing.audioEnabled ?: true) }
    var turnScreenOff by remember(connection.uniqueKey) { mutableStateOf(existing.turnScreenOffOnConnect ?: false) }
    var stayAwake by remember(connection.uniqueKey) { mutableStateOf(existing.stayAwake ?: true) }
    var confirmDelete by remember { mutableStateOf(false) }

    ExpressiveSheet(onDismiss = onDismiss, scrollable = true) {
        SheetHeader(
            icon = Icons.Rounded.Tune,
            polygon = MaterialShapes.Cookie12Sided,
            title = "Manage Device",
            subtitle = connection.deviceName.ifBlank { item.activeEndpointLabel },
            active = useCustom,
            monoSubtitle = true,
        )
        OutlinedTextField(
            value = customName,
            onValueChange = { customName = it },
            label = { Text("Nickname") },
            placeholder = { Text(connection.deviceName.ifBlank { "My Android" }) },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            colors = sheetTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        HostPortFields(
            host = host,
            port = portText,
            portLabel = "Port",
            onHostChange = { host = it },
            onPortChange = { portText = it.filter(Char::isDigit).take(5) },
        )
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.CardPadding, vertical = AppSpacing.ItemGap),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Custom Stream Profile", style = MaterialTheme.typography.bodyLargeEmphasized)
                    Text(
                        text = if (useCustom) "Overrides global video & audio settings" else "Using global settings",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = useCustom, onCheckedChange = { useCustom = it })
            }
        }
        if (useCustom) {
            CustomProfileControls(
                maxSize = maxSize,
                maxFps = maxFps,
                videoBitRate = videoBitRate,
                videoCodec = videoCodec,
                audioEnabled = audioEnabled,
                turnScreenOff = turnScreenOff,
                stayAwake = stayAwake,
                onMaxSize = { maxSize = it },
                onMaxFps = { maxFps = it },
                onBitRate = { videoBitRate = it },
                onCodec = { videoCodec = it },
                onAudio = { audioEnabled = it },
                onScreenOff = { turnScreenOff = it },
                onStayAwake = { stayAwake = it },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap),
        ) {
            OutlinedButton(
                onClick = { confirmDelete = true },
                shape = CircleShape,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.heightIn(min = AppSpacing.TouchTargetMin),
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(AppSpacing.LabelToValue))
                Text("Forget", style = MaterialTheme.typography.labelLargeEmphasized)
            }
            Button(
                onClick = {
                    onSave(
                        customName,
                        host,
                        portText,
                        DeviceSettings(
                            useGlobalSettings = !useCustom,
                            maxSize = if (useCustom) maxSize else null,
                            videoBitRate = if (useCustom) videoBitRate else null,
                            maxFps = if (useCustom) maxFps else null,
                            videoCodec = if (useCustom) videoCodec else null,
                            audioEnabled = if (useCustom) audioEnabled else null,
                            turnScreenOffOnConnect = if (useCustom) turnScreenOff else null,
                            stayAwake = if (useCustom) stayAwake else null,
                        ),
                    )
                },
                shape = CircleShape,
                modifier = Modifier.weight(1f).heightIn(min = AppSpacing.TouchTargetMin),
            ) {
                Text("Save Changes", style = MaterialTheme.typography.labelLargeEmphasized)
            }
        }
    }

    if (confirmDelete) {
        ForgetDeviceDialog(
            deviceName = connection.displayName,
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun ForgetDeviceDialog(
    deviceName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Forget Device?", style = MaterialTheme.typography.titleLargeEmphasized) },
        text = {
            Text(
                text = "Remove $deviceName and its custom stream profile from Saved Devices?",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) { Text("Forget", style = MaterialTheme.typography.labelLargeEmphasized) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = CircleShape) {
                Text("Cancel", style = MaterialTheme.typography.labelLargeEmphasized)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomProfileControls(
    maxSize: Int, maxFps: Int, videoBitRate: Int, videoCodec: String,
    audioEnabled: Boolean, turnScreenOff: Boolean, stayAwake: Boolean,
    onMaxSize: (Int) -> Unit, onMaxFps: (Int) -> Unit, onBitRate: (Int) -> Unit,
    onCodec: (String) -> Unit, onAudio: (Boolean) -> Unit, onScreenOff: (Boolean) -> Unit,
    onStayAwake: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap)) {
        Text("Resolution", style = MaterialTheme.typography.titleSmallEmphasized)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap)) {
            listOf(1280 to "720p", 1920 to "1080p", 2560 to "1440p", 0 to "Native").forEach { (res, label) ->
                FilterChip(selected = maxSize == res, onClick = { onMaxSize(res) }, label = { Text(label, style = AppTheme.text.mono) }, shape = CircleShape)
            }
        }
        Text("Frame Rate Cap", style = MaterialTheme.typography.titleSmallEmphasized)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap)) {
            listOf(30, 60, 90, 120).forEach { fps ->
                FilterChip(selected = maxFps == fps, onClick = { onMaxFps(fps) }, label = { Text("$fps FPS", style = AppTheme.text.mono) }, shape = CircleShape)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Bitrate", style = MaterialTheme.typography.titleSmallEmphasized)
            Text("${videoBitRate / 1_000_000} Mbps", style = AppTheme.text.metric, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = (videoBitRate / 1_000_000).toFloat().coerceIn(1f, 20f), onValueChange = { onBitRate(it.toInt() * 1_000_000) }, valueRange = 1f..20f, steps = 18)
        Text("Codec", style = MaterialTheme.typography.titleSmallEmphasized)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap)) {
            listOf("h264" to "H.264", "h265" to "H.265").forEach { (id, label) ->
                FilterChip(selected = videoCodec.equals(id, ignoreCase = true), onClick = { onCodec(id) }, label = { Text(label, style = AppTheme.text.mono) }, shape = CircleShape)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        ProfileSwitchRow("Forward Audio", audioEnabled, onAudio)
        ProfileSwitchRow("Screen Off on Connect", turnScreenOff, onScreenOff)
        ProfileSwitchRow("Stay Awake", stayAwake, onStayAwake)
    }
}

@Composable
private fun ProfileSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMediumEmphasized)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
