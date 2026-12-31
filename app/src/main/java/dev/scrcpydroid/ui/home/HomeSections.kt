package dev.scrcpydroid.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.scrcpydroid.core.adb.usb.UsbTarget
import dev.scrcpydroid.core.discovery.DiscoveredDevice
import dev.scrcpydroid.core.discovery.SavedDeviceItem
import dev.scrcpydroid.core.ota.AppReleaseInfo
import dev.scrcpydroid.core.ota.DownloadProgress
import dev.scrcpydroid.core.ota.OtaTransfer
import dev.scrcpydroid.core.ota.UpdateCheckResult
import dev.scrcpydroid.ui.components.ExpressiveCard
import dev.scrcpydroid.ui.components.ExpressiveIconBadge
import dev.scrcpydroid.ui.components.ExpressiveLoadingSpinner
import dev.scrcpydroid.ui.components.ExpressiveStatus
import dev.scrcpydroid.ui.components.IconWell
import dev.scrcpydroid.ui.components.OtaProgressContent
import dev.scrcpydroid.ui.components.StatusShape
import dev.scrcpydroid.ui.components.otaActionLabel
import dev.scrcpydroid.ui.components.otaCanCancel
import dev.scrcpydroid.ui.theme.AppSpacing
import dev.scrcpydroid.ui.theme.AppTheme
import dev.scrcpydroid.ui.theme.connectedItemShape

/**
 * Scrollable Devices hub listing quick actions, USB targets, pairing requests, saved devices,
 * and unsaved nearby devices with tonal connected geometry.
 */
@Composable
fun DevicesHubContent(
    uiState: HomeUiState,
    otaTransfer: OtaTransfer?,
    listState: LazyListState,
    bottomPadding: Dp,
    onOpenDirectConnect: () -> Unit,
    onOpenPairing: () -> Unit,
    onConnectUsb: (UsbTarget) -> Unit,
    onConnectSaved: (SavedDeviceItem) -> Unit,
    onManageSaved: (SavedDeviceItem) -> Unit,
    onConnectDiscovered: (DiscoveredDevice) -> Unit,
    onStartScan: () -> Unit,
    onUpdateAction: (AppReleaseInfo) -> Unit,
    onCancelUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = AppSpacing.ScreenHorizontal,
            end = AppSpacing.ScreenHorizontal,
            top = AppSpacing.ScreenTop,
            bottom = bottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.ConnectedGap),
    ) {
        if (uiState.isConnecting) {
            item(key = "connecting_banner", contentType = "banner") {
                ConnectingBanner(label = uiState.connectingLabel)
                Spacer(Modifier.height(AppSpacing.ItemGap))
            }
        }
        val release = otaTransfer?.release ?: (uiState.updateResult as? UpdateCheckResult.Available)?.info
        if (release != null && !uiState.updateBannerDismissed) {
            item(key = "ota_banner", contentType = "banner") {
                OtaUpdateBanner(release, otaTransfer?.progress, { onUpdateAction(release) }, onCancelUpdate, onDismissUpdate)
                Spacer(Modifier.height(AppSpacing.ItemGap))
            }
        }
        item(key = "quick_actions", contentType = "actions") {
            QuickActionsRow(!uiState.isConnecting, onOpenDirectConnect, onOpenPairing)
        }
        if (uiState.usbTargets.isNotEmpty()) {
            item(key = "usb_header", contentType = "header") {
                SectionLabel("USB Cable", "${uiState.usbTargets.size} plugged in", Modifier.padding(top = AppSpacing.SectionGap))
            }
            itemsIndexed(uiState.usbTargets, key = { _, t -> "usb_${t.deviceName}" }, contentType = { _, _ -> "usb_card" }) { i, target ->
                UsbTargetCard(target, !uiState.isConnecting, connectedItemShape(i, uiState.usbTargets.size)) { onConnectUsb(target) }
            }
        }
        if (uiState.pairingServices.isNotEmpty()) {
            item(key = "pairing_header", contentType = "header") {
                SectionLabel("Ready to Pair", modifier = Modifier.padding(top = AppSpacing.SectionGap))
            }
            itemsIndexed(uiState.pairingServices, key = { _, d -> "pair_${d.host}:${d.port}" }, contentType = { _, _ -> "discovered_card" }) { i, d ->
                DiscoveredDeviceCard(d, !uiState.isConnecting, connectedItemShape(i, uiState.pairingServices.size)) { onConnectDiscovered(d) }
            }
        }
        if (uiState.savedDevices.isNotEmpty()) {
            item(key = "saved_header", contentType = "header") {
                SectionLabel("Saved Devices", "${uiState.savedDevices.size}", Modifier.padding(top = AppSpacing.SectionGap))
            }
            itemsIndexed(uiState.savedDevices, key = { _, s -> "saved_${s.connection.uniqueKey}" }, contentType = { _, _ -> "saved_card" }) { i, s ->
                SavedDeviceCard(s, !uiState.isConnecting, connectedItemShape(i, uiState.savedDevices.size), { onConnectSaved(s) }, { onManageSaved(s) })
            }
        }
        item(key = "nearby_header", contentType = "header") {
            NearbyHeaderRow(isScanning = uiState.isScanning, onStartScan = onStartScan)
        }
        if (uiState.unsavedNearby.isEmpty()) {
            item(key = "nearby_empty", contentType = "empty") {
                NearbyEmptyCard(uiState.savedDevices.isNotEmpty(), uiState.isScanning)
            }
        } else {
            itemsIndexed(uiState.unsavedNearby, key = { _, d -> "nearby_${d.host}:${d.port}" }, contentType = { _, _ -> "discovered_card" }) { i, d ->
                DiscoveredDeviceCard(d, !uiState.isConnecting, connectedItemShape(i, uiState.unsavedNearby.size)) { onConnectDiscovered(d) }
            }
        }
    }
}

@Composable
private fun NearbyHeaderRow(isScanning: Boolean, onStartScan: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = AppSpacing.SectionHeaderPaddingStart,
                end = AppSpacing.SectionHeaderPaddingStart,
                top = AppSpacing.SectionGap,
                bottom = AppSpacing.LabelToValue,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap)) {
            Text("Nearby on Wi-Fi", style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary)
            if (isScanning) StatusShape(status = ExpressiveStatus.Running, size = 18.dp, description = "Scanning")
        }
        if (!isScanning) {
            TextButton(onClick = onStartScan, shape = CircleShape) {
                Text("Scan", style = MaterialTheme.typography.labelLargeEmphasized)
            }
        }
    }
}

@Composable
private fun QuickActionsRow(
    enabled: Boolean,
    onOpenDirectConnect: () -> Unit,
    onOpenPairing: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap)) {
        Button(onClick = onOpenDirectConnect, enabled = enabled, shape = CircleShape, modifier = Modifier.weight(1f).heightIn(min = AppSpacing.TouchTargetMin)) {
            Icon(Icons.Rounded.AddLink, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(AppSpacing.InlineGap))
            Text("Direct IP", style = MaterialTheme.typography.labelLargeEmphasized)
        }
        FilledTonalButton(onClick = onOpenPairing, shape = CircleShape, modifier = Modifier.weight(1f).heightIn(min = AppSpacing.TouchTargetMin)) {
            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(AppSpacing.InlineGap))
            Text("Pair Code", style = MaterialTheme.typography.labelLargeEmphasized)
        }
    }
}

@Composable
private fun ConnectingBanner(label: String?) {
    ExpressiveCard(isActive = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.RowPaddingVertical),
        ) {
            ExpressiveLoadingSpinner(size = 36.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text("Connecting…", style = MaterialTheme.typography.titleSmallEmphasized)
                label?.let { Text(it, style = AppTheme.text.mono, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

@Composable
private fun NearbyEmptyCard(hasSavedDevices: Boolean, isScanning: Boolean) {
    ExpressiveCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.RowPaddingVertical),
        ) {
            IconWell(icon = Icons.Rounded.WifiTethering, active = isScanning)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.LabelToValue)) {
                Text(if (hasSavedDevices) "No new devices nearby" else "No devices found yet", style = MaterialTheme.typography.bodyLargeEmphasized)
                Text(
                    text = "Enable Wireless Debugging on your target phone or plug in a USB cable to connect.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun SectionLabel(title: String, badge: String? = null, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = AppSpacing.SectionHeaderPaddingStart, bottom = AppSpacing.SectionHeaderPaddingBottom),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary)
        if (badge != null) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurfaceVariant) {
                Text(badge, style = MaterialTheme.typography.labelSmallEmphasized, modifier = Modifier.padding(horizontal = AppSpacing.InlineGap, vertical = 2.dp))
            }
        }
    }
}

/** Tonal OTA update availability banner shown at the top of the Devices tab. */
@Composable
internal fun OtaUpdateBanner(
    info: AppReleaseInfo,
    progress: DownloadProgress?,
    onAction: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    ExpressiveCard(isActive = true, containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap)) {
            ExpressiveIconBadge(
                icon = Icons.Rounded.SystemUpdate,
                isActive = true,
                activePolygon = MaterialShapes.Sunny,
                activeContainerColor = MaterialTheme.colorScheme.primary,
                activeContentColor = MaterialTheme.colorScheme.onPrimary,
                size = 42.dp,
                iconSize = AppSpacing.IconWellGlyph,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (info.isPrerelease) "Pre-release Available" else "Update Available", style = MaterialTheme.typography.titleSmallEmphasized)
                Text("v${info.versionName}", style = AppTheme.text.mono, color = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(AppSpacing.TouchTargetMin)) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss update banner")
            }
        }
        if (info.releaseNotes.isNotBlank()) {
            Text(
                text = info.releaseNotes.take(140) + if (info.releaseNotes.length > 140) "…" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OtaProgressContent(progress)
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap)) {
            otaActionLabel(progress)?.let { label ->
                Button(onClick = onAction, shape = CircleShape) { Text(label, style = MaterialTheme.typography.labelLargeEmphasized) }
            }
            if (otaCanCancel(progress)) {
                TextButton(onClick = onCancel, shape = CircleShape) { Text("Cancel", style = MaterialTheme.typography.labelLargeEmphasized) }
            }
        }
    }
}
