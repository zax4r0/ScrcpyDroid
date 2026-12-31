package dev.scrcpydroid.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.scrcpydroid.core.adb.usb.UsbTarget
import dev.scrcpydroid.core.discovery.DiscoveredDevice
import dev.scrcpydroid.core.discovery.SavedDeviceItem
import dev.scrcpydroid.ui.components.ExpressiveCard
import dev.scrcpydroid.ui.components.ExpressiveStatus
import dev.scrcpydroid.ui.components.IconWell
import dev.scrcpydroid.ui.components.StatusShape
import dev.scrcpydroid.ui.settings.resolutionToLabel
import dev.scrcpydroid.ui.theme.AppSpacing
import dev.scrcpydroid.ui.theme.AppTheme

/** Connected-group card for an attached USB debugging target. */
@Composable
internal fun UsbTargetCard(
    target: UsbTarget,
    enabled: Boolean,
    shape: Shape,
    onConnect: () -> Unit,
) {
    ExpressiveCard(
        isActive = true,
        shape = shape,
        onClick = if (enabled) onConnect else null,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.RowPaddingVertical),
        ) {
            IconWell(icon = Icons.Rounded.Usb, active = true)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = target.label,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "USB Debugging ready",
                    style = AppTheme.text.mono,
                    color = AppTheme.status.success,
                )
            }
            Button(
                onClick = onConnect,
                enabled = enabled,
                shape = CircleShape,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(AppSpacing.LabelToValue))
                Text("Mirror", style = MaterialTheme.typography.labelLargeEmphasized)
            }
        }
    }
}

/** Connected-group card for a saved device with live online status and custom profile summary. */
@Composable
internal fun SavedDeviceCard(
    item: SavedDeviceItem,
    enabled: Boolean,
    shape: Shape,
    onConnect: () -> Unit,
    onManage: () -> Unit,
) {
    val connection = item.connection
    val customSettings = connection.customSettings?.takeIf { !it.useGlobalSettings }

    ExpressiveCard(
        isActive = item.isOnline,
        shape = shape,
        onClick = if (enabled && item.hasActiveEndpoint) onConnect else onManage,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.RowPaddingVertical),
        ) {
            IconWell(icon = Icons.Rounded.Smartphone, active = item.isOnline)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.LabelToValue),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap),
                ) {
                    Text(
                        text = connection.displayName,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (item.isOnline) {
                        Surface(
                            shape = CircleShape,
                            color = AppTheme.status.successContainer,
                            contentColor = AppTheme.status.onSuccessContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = AppSpacing.InlineGap, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.LabelToValue),
                            ) {
                                StatusShape(status = ExpressiveStatus.Success, size = 14.dp)
                                Text("Online", style = MaterialTheme.typography.labelSmallEmphasized)
                            }
                        }
                    }
                }

                Text(
                    text = item.activeEndpointLabel,
                    style = AppTheme.text.mono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (connection.deviceName.isNotBlank() && connection.deviceName != connection.displayName) {
                    Text(
                        text = connection.deviceName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val profileLabel = if (customSettings != null) {
                val parts = buildList {
                    customSettings.maxSize?.let { add(resolutionToLabel(it)) }
                    customSettings.maxFps?.let { add("${it}fps") }
                    customSettings.videoCodec?.let { add(it.uppercase()) }
                }
                if (parts.isEmpty()) "Custom profile" else parts.joinToString(" • ")
            } else {
                "Global settings"
            }

            Surface(
                shape = CircleShape,
                color = if (customSettings != null) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                contentColor = if (customSettings != null) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            ) {
                Text(
                    text = profileLabel,
                    style = if (customSettings != null) AppTheme.text.packageId else MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = AppSpacing.ItemGap, vertical = AppSpacing.LabelToValue),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap),
            ) {
                FilledTonalIconButton(
                    onClick = onManage,
                    modifier = Modifier.size(AppSpacing.TouchTargetMin),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Manage ${connection.displayName}",
                        modifier = Modifier.size(20.dp),
                    )
                }

                if (item.hasActiveEndpoint) {
                    Button(
                        onClick = onConnect,
                        enabled = enabled,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Rounded.Cast, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Connect", style = MaterialTheme.typography.labelLargeEmphasized)
                    }
                }
            }
        }
    }
}

/** Connected-group card for an unsaved mDNS-discovered device or pairing advertisement. */
@Composable
internal fun DiscoveredDeviceCard(
    device: DiscoveredDevice,
    enabled: Boolean,
    shape: Shape,
    onClick: () -> Unit,
) {
    ExpressiveCard(
        isActive = device.isPairing,
        shape = shape,
        onClick = if (enabled) onClick else null,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.RowPaddingVertical),
        ) {
            IconWell(
                icon = if (device.isPairing) Icons.Rounded.Link else Icons.Rounded.Smartphone,
                active = true,
                containerColor = if (device.isPairing) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                contentColor = if (device.isPairing) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                },
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.bodyLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${device.host}:${device.port}",
                    style = AppTheme.text.mono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FilledTonalButton(
                onClick = onClick,
                enabled = enabled,
                shape = CircleShape,
            ) {
                Text(
                    text = if (device.isPairing) "Pair" else "Connect",
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
            }
        }
    }
}
