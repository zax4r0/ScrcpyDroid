package dev.scrcpydroid.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.scrcpydroid.core.adb.usb.UsbTarget
import dev.scrcpydroid.core.discovery.DiscoveredDevice
import dev.scrcpydroid.core.discovery.SavedDeviceItem
import dev.scrcpydroid.core.ota.AppReleaseInfo
import dev.scrcpydroid.core.ota.DownloadProgress
import dev.scrcpydroid.core.ota.UpdateCheckResult
import dev.scrcpydroid.data.model.DeviceConnection
import dev.scrcpydroid.data.model.DeviceSettings
import dev.scrcpydroid.ui.components.ExpressiveCard
import dev.scrcpydroid.ui.components.ExpressiveIconBadge
import dev.scrcpydroid.ui.components.ExpressiveLoadingSpinner
import dev.scrcpydroid.ui.components.ExpressiveStatus
import dev.scrcpydroid.ui.components.OtaProgressContent
import dev.scrcpydroid.ui.components.SinglePaneMaxWidth
import dev.scrcpydroid.ui.components.StatusShape
import dev.scrcpydroid.ui.components.otaActionLabel
import dev.scrcpydroid.ui.components.otaCanCancel
import dev.scrcpydroid.ui.settings.SettingsContent
import dev.scrcpydroid.ui.settings.resolutionToLabel
import dev.scrcpydroid.ui.theme.AppTheme
import dev.scrcpydroid.ui.theme.LocalReducedMotion
import dev.scrcpydroid.ui.theme.expressiveSharedAxisTransition

enum class HomeTab(val label: String, val icon: ImageVector) {
    DEVICES("Devices", Icons.Rounded.Devices),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

@Composable
fun HomeScreen(
    onNavigateToMirror: (host: String, port: Int, usbDeviceName: String?) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val otaTransfer by viewModel.otaTransfer.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(HomeTab.DEVICES) }

    // Hoisted scroll states so tab switches and returning from Mirror preserve scroll position
    val devicesListState = rememberLazyListState()
    val settingsScrollState = rememberScrollState()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    var showDirectConnectSheet by rememberSaveable { mutableStateOf(false) }
    var managingDevice by remember { mutableStateOf<SavedDeviceItem?>(null) }

    val reducedMotion = LocalReducedMotion.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    LaunchedEffect(Unit) {
        viewModel.navigationEvent.collect { event ->
            when (event) {
                is HomeNavigationEvent.NavigateToMirror -> {
                    onNavigateToMirror(event.host, event.port, event.usbDeviceName)
                }
            }
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearError()
        }
    }

    LaunchedEffect(uiState.successMessage) {
        uiState.successMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSuccess()
        }
    }

    val onlineCount = remember(uiState.savedDevices, uiState.unsavedNearby, uiState.usbTargets) {
        uiState.savedDevices.count { it.isOnline } + uiState.unsavedNearby.size + uiState.usbTargets.size
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = if (currentTab == HomeTab.DEVICES) "ScrcpyDroid" else "Settings",
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (currentTab == HomeTab.DEVICES && onlineCount > 0) {
                                Surface(
                                    shape = CircleShape,
                                    color = AppTheme.status.successContainer,
                                    contentColor = AppTheme.status.onSuccessContainer,
                                ) {
                                    Text(
                                        text = "$onlineCount Ready",
                                        style = MaterialTheme.typography.labelSmallEmphasized,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                        if (currentTab == HomeTab.DEVICES) {
                            val summary = buildString {
                                if (uiState.savedDevices.isNotEmpty()) {
                                    append("${uiState.savedDevices.size} saved")
                                    if (uiState.isScanning) append(" • Scanning Wi-Fi")
                                } else {
                                    append(if (uiState.isScanning) "Scanning Wi-Fi & USB…" else "Wireless & USB Android mirror")
                                }
                            }
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    if (currentTab == HomeTab.DEVICES) {
                        FilledTonalIconButton(
                            onClick = {
                                if (uiState.isScanning) viewModel.stopDiscovery() else viewModel.startDiscovery()
                            },
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(48.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (uiState.isScanning) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                contentColor = if (uiState.isScanning) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Radar,
                                contentDescription = if (uiState.isScanning) "Stop scanning" else "Scan for devices",
                            )
                        }
                    }
                },
                windowInsets = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Top
                ),
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                HomeTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = {
                            Text(
                                text = tab.label,
                                style = if (selected) {
                                    MaterialTheme.typography.labelLargeEmphasized
                                } else {
                                    MaterialTheme.typography.labelMedium
                                },
                            )
                        },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            AnimatedContent(
                targetState = currentTab,
                modifier = Modifier
                    .widthIn(max = SinglePaneMaxWidth)
                    .fillMaxSize(),
                transitionSpec = {
                    expressiveSharedAxisTransition(
                        forward = targetState.ordinal > initialState.ordinal,
                        reducedMotion = reducedMotion,
                        rtl = isRtl,
                    )
                },
                label = "homeTabTransition",
            ) { tab ->
                when (tab) {
                    HomeTab.DEVICES -> DevicesHubContent(
                        uiState = uiState,
                        otaTransfer = otaTransfer,
                        listState = devicesListState,
                        onOpenDirectConnect = { showDirectConnectSheet = true },
                        onOpenPairing = { viewModel.openPairingSheet() },
                        onConnectUsb = viewModel::onConnectUsb,
                        onConnectSaved = viewModel::onConnectSaved,
                        onManageSaved = { managingDevice = it },
                        onConnectDiscovered = viewModel::onConnectDiscovered,
                        onStartScan = viewModel::startDiscovery,
                        onUpdateAction = viewModel::updateAction,
                        onCancelUpdate = viewModel::cancelUpdate,
                        onDismissUpdate = viewModel::dismissUpdateBanner,
                    )
                    HomeTab.SETTINGS -> SettingsContent(scrollState = settingsScrollState)
                }
            }
        }
    }

    if (showDirectConnectSheet) {
        DirectConnectSheet(
            isConnecting = uiState.isConnecting,
            onConnect = { host, port, nickname ->
                showDirectConnectSheet = false
                viewModel.onConnectDirect(host, port, nickname)
            },
            onSaveOnly = { host, port, nickname ->
                showDirectConnectSheet = false
                viewModel.onSaveDirectDevice(host, port, nickname)
            },
            onDismiss = { showDirectConnectSheet = false },
        )
    }

    if (uiState.showPairingSheet) {
        WirelessPairingSheet(
            host = uiState.pairingHost,
            port = uiState.pairingPort,
            code = uiState.pairingCode,
            status = uiState.pairingStatus,
            onHostChange = viewModel::onPairingHostChange,
            onPortChange = viewModel::onPairingPortChange,
            onCodeChange = viewModel::onPairingCodeChange,
            onPair = viewModel::executePairing,
            onDismiss = viewModel::closePairingSheet,
        )
    }

    managingDevice?.let { item ->
        ManageDeviceSheet(
            item = item,
            onSave = { customName, host, portText, settings ->
                viewModel.onSaveDeviceEdits(
                    originalKey = item.connection.uniqueKey,
                    customName = customName,
                    host = host,
                    portText = portText,
                    settings = settings,
                )
                managingDevice = null
            },
            onDelete = {
                viewModel.onDeleteConnection(item.connection)
                managingDevice = null
            },
            onDismiss = { managingDevice = null },
        )
    }
}

@Composable
private fun DevicesHubContent(
    uiState: HomeUiState,
    otaTransfer: dev.scrcpydroid.core.ota.OtaTransfer?,
    listState: LazyListState,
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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Connecting banner if active
        if (uiState.isConnecting) {
            item(key = "connecting_banner") {
                ExpressiveCard(isActive = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ExpressiveLoadingSpinner(size = 36.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Connecting…",
                                style = MaterialTheme.typography.titleSmallEmphasized,
                            )
                            uiState.connectingLabel?.let { label ->
                                Text(
                                    text = label,
                                    style = AppTheme.text.mono,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. OTA Update Banner
        val release = otaTransfer?.release ?: (uiState.updateResult as? UpdateCheckResult.Available)?.info
        if (release != null && !uiState.updateBannerDismissed) {
            item(key = "ota_banner") {
                OtaUpdateBanner(
                    info = release,
                    progress = otaTransfer?.progress,
                    onAction = { onUpdateAction(release) },
                    onCancel = onCancelUpdate,
                    onDismiss = onDismissUpdate,
                )
            }
        }

        // 3. Clean Quick Actions Row
        item(key = "quick_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onOpenDirectConnect,
                    enabled = !uiState.isConnecting,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddLink,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Direct IP", style = MaterialTheme.typography.labelLargeEmphasized)
                }

                FilledTonalButton(
                    onClick = onOpenPairing,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Pair Code", style = MaterialTheme.typography.labelLargeEmphasized)
                }
            }
        }

        // 4. USB Cable Targets (shown automatically when plugged in)
        if (uiState.usbTargets.isNotEmpty()) {
            item(key = "usb_header") {
                SectionLabel(title = "USB Cable", badge = "${uiState.usbTargets.size} plugged in")
            }
            items(uiState.usbTargets, key = { "usb_${it.deviceName}" }) { target ->
                UsbTargetCard(
                    target = target,
                    enabled = !uiState.isConnecting,
                    onConnect = { onConnectUsb(target) },
                )
            }
        }

        // 5. Pairing Requests (shown automatically when a phone has pairing dialog open)
        if (uiState.pairingServices.isNotEmpty()) {
            item(key = "pairing_header") {
                SectionLabel(title = "Ready to Pair")
            }
            items(uiState.pairingServices, key = { "pair_${it.host}:${it.port}" }) { device ->
                DiscoveredDeviceCard(
                    device = device,
                    enabled = !uiState.isConnecting,
                    onClick = { onConnectDiscovered(device) },
                )
            }
        }

        // 6. Saved Devices (Single source of truth with live Online state)
        if (uiState.savedDevices.isNotEmpty()) {
            item(key = "saved_header") {
                SectionLabel(
                    title = "Saved Devices",
                    badge = "${uiState.savedDevices.size}",
                )
            }
            items(
                items = uiState.savedDevices,
                key = { "saved_${it.connection.uniqueKey}" },
            ) { item ->
                SavedDeviceCard(
                    item = item,
                    enabled = !uiState.isConnecting,
                    onConnect = { onConnectSaved(item) },
                    onManage = { onManageSaved(item) },
                )
            }
        }

        // 7. Unsaved Nearby Devices (deduplicated from Saved Devices)
        item(key = "nearby_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Nearby on Wi-Fi",
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (uiState.isScanning) {
                        StatusShape(status = ExpressiveStatus.Running, size = 18.dp, description = "Scanning")
                    }
                }
                if (!uiState.isScanning) {
                    TextButton(onClick = onStartScan, shape = CircleShape) {
                        Text("Scan", style = MaterialTheme.typography.labelLargeEmphasized)
                    }
                }
            }
        }

        if (uiState.unsavedNearby.isEmpty()) {
            item(key = "nearby_empty") {
                ExpressiveCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ExpressiveIconBadge(
                            icon = Icons.Rounded.WifiTethering,
                            isActive = uiState.isScanning,
                            activePolygon = MaterialShapes.Cookie9Sided,
                            size = 42.dp,
                            iconSize = 20.dp,
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (uiState.savedDevices.isEmpty()) {
                                    "No devices found yet"
                                } else {
                                    "No new devices nearby"
                                },
                                style = MaterialTheme.typography.bodyLargeEmphasized,
                            )
                            Text(
                                text = "Enable Wireless Debugging on your target phone or plug in a USB cable to connect.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        } else {
            items(
                items = uiState.unsavedNearby,
                key = { "nearby_${it.host}:${it.port}" },
            ) { device ->
                DiscoveredDeviceCard(
                    device = device,
                    enabled = !uiState.isConnecting,
                    onClick = { onConnectDiscovered(device) },
                )
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SectionLabel(title: String, badge: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = MaterialTheme.colorScheme.primary,
        )
        if (badge != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmallEmphasized,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun UsbTargetCard(
    target: UsbTarget,
    enabled: Boolean,
    onConnect: () -> Unit,
) {
    ExpressiveCard(
        isActive = true,
        onClick = if (enabled) onConnect else null,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ExpressiveIconBadge(
                icon = Icons.Rounded.Usb,
                isActive = true,
                activePolygon = MaterialShapes.Clover4Leaf,
                size = 46.dp,
                iconSize = 22.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                Spacer(Modifier.width(4.dp))
                Text("Mirror", style = MaterialTheme.typography.labelLargeEmphasized)
            }
        }
    }
}

@Composable
private fun SavedDeviceCard(
    item: SavedDeviceItem,
    enabled: Boolean,
    onConnect: () -> Unit,
    onManage: () -> Unit,
) {
    val connection = item.connection
    val customSettings = connection.customSettings?.takeIf { !it.useGlobalSettings }

    ExpressiveCard(
        isActive = item.isOnline,
        onClick = if (enabled && item.hasActiveEndpoint) onConnect else onManage,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ExpressiveIconBadge(
                icon = Icons.Rounded.Smartphone,
                isActive = item.isOnline,
                activePolygon = MaterialShapes.Cookie9Sided,
                size = 46.dp,
                iconSize = 22.dp,
            )

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalIconButton(
                    onClick = onManage,
                    modifier = Modifier.size(48.dp),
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
                        Icon(
                            imageVector = Icons.Rounded.Cast,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Connect", style = MaterialTheme.typography.labelLargeEmphasized)
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveredDeviceCard(
    device: DiscoveredDevice,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    ExpressiveCard(
        isActive = device.isPairing,
        onClick = if (enabled) onClick else null,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ExpressiveIconBadge(
                icon = if (device.isPairing) Icons.Rounded.Link else Icons.Rounded.Smartphone,
                isActive = true,
                activePolygon = if (device.isPairing) MaterialShapes.SoftBurst else MaterialShapes.Cookie9Sided,
                activeContainerColor = if (device.isPairing) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                activeContentColor = if (device.isPairing) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                },
                size = 44.dp,
                iconSize = 21.dp,
            )

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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

@Composable
private fun OtaUpdateBanner(
    info: AppReleaseInfo,
    progress: DownloadProgress?,
    onAction: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    ExpressiveCard(
        isActive = true,
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ExpressiveIconBadge(
                icon = Icons.Rounded.SystemUpdate,
                isActive = true,
                activePolygon = MaterialShapes.Sunny,
                activeContainerColor = MaterialTheme.colorScheme.primary,
                activeContentColor = MaterialTheme.colorScheme.onPrimary,
                size = 42.dp,
                iconSize = 22.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (info.isPrerelease) "Pre-release Available" else "Update Available",
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "v${info.versionName}",
                    style = AppTheme.text.mono,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss update banner",
                )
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

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            otaActionLabel(progress)?.let { label ->
                Button(onClick = onAction, shape = CircleShape) {
                    Text(label, style = MaterialTheme.typography.labelLargeEmphasized)
                }
            }
            if (otaCanCancel(progress)) {
                TextButton(onClick = onCancel, shape = CircleShape) {
                    Text("Cancel", style = MaterialTheme.typography.labelLargeEmphasized)
                }
            }
        }
    }
}

@Composable
private fun DirectConnectSheet(
    isConnecting: Boolean,
    onConnect: (host: String, port: String, nickname: String) -> Unit,
    onSaveOnly: (host: String, port: String, nickname: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusManager = LocalFocusManager.current
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("5555") }
    var nickname by rememberSaveable { mutableStateOf("") }
    val canSubmit = host.trim().isNotBlank() && (port.trim().toIntOrNull() in 1..65535)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExpressiveIconBadge(
                    icon = Icons.Rounded.AddLink,
                    isActive = true,
                    activePolygon = MaterialShapes.Cookie9Sided,
                    size = 44.dp,
                )
                Column {
                    Text("Direct Connection", style = MaterialTheme.typography.titleLargeEmphasized)
                    Text(
                        text = "Connect immediately or save for 1-tap access",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("IP Address") },
                    placeholder = { Text("192.168.1.42", style = AppTheme.text.mono) },
                    textStyle = AppTheme.text.mono,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.weight(2f),
                )
                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it.filter(Char::isDigit).take(5) },
                    label = { Text("Port") },
                    placeholder = { Text("5555", style = AppTheme.text.mono) },
                    textStyle = AppTheme.text.mono,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = nickname,
                onValueChange = { nickname = it },
                label = { Text("Nickname (optional)") },
                placeholder = { Text("e.g. Pixel 9, Work Phone") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        if (canSubmit && !isConnecting) onConnect(host, port, nickname)
                    }
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { onSaveOnly(host, port, nickname) },
                    enabled = canSubmit,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Only", style = MaterialTheme.typography.labelLargeEmphasized)
                }

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        onConnect(host, port, nickname)
                    },
                    enabled = canSubmit && !isConnecting,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Connect", style = MaterialTheme.typography.labelLargeEmphasized)
                }
            }
        }
    }
}

@Composable
private fun WirelessPairingSheet(
    host: String,
    port: String,
    code: String,
    status: PairingStatus,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onPair: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val canPair = status !is PairingStatus.Pairing &&
        host.isNotBlank() &&
        (port.toIntOrNull() in 1..65535) &&
        code.length == 6

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExpressiveIconBadge(
                    icon = Icons.Rounded.Link,
                    isActive = true,
                    activePolygon = MaterialShapes.SoftBurst,
                    size = 44.dp,
                )
                Column {
                    Text("Wireless Pairing", style = MaterialTheme.typography.titleLargeEmphasized)
                    Text(
                        text = "Developer Options → Wireless Debugging → Pair with code",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = host,
                    onValueChange = onHostChange,
                    label = { Text("IP Address") },
                    textStyle = AppTheme.text.mono,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    modifier = Modifier.weight(2f),
                )
                OutlinedTextField(
                    value = port,
                    onValueChange = { onPortChange(it.filter(Char::isDigit).take(5)) },
                    label = { Text("Pair Port") },
                    textStyle = AppTheme.text.mono,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    modifier = Modifier.weight(1.2f),
                )
            }

            OutlinedTextField(
                value = code,
                onValueChange = onCodeChange,
                label = { Text("6-Digit Pairing Code") },
                textStyle = AppTheme.text.metric,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )

            when (status) {
                PairingStatus.Pairing -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StatusShape(status = ExpressiveStatus.Running, size = 24.dp)
                        Text("Pairing with target device…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                is PairingStatus.Success -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StatusShape(status = ExpressiveStatus.Success, size = 24.dp)
                        Text(
                            text = status.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = AppTheme.status.success,
                        )
                    }
                }
                is PairingStatus.Error -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StatusShape(status = ExpressiveStatus.Error, size = 24.dp)
                        Text(
                            text = status.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                PairingStatus.Idle -> Unit
            }

            Button(
                onClick = if (status is PairingStatus.Success) onDismiss else onPair,
                enabled = status is PairingStatus.Success || canPair,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = if (status is PairingStatus.Success) "Done" else "Pair Device",
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManageDeviceSheet(
    item: SavedDeviceItem,
    onSave: (customName: String, host: String, portText: String, settings: DeviceSettings) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val connection = item.connection
    val existing = connection.customSettings ?: DeviceSettings()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var customName by remember(connection.uniqueKey) {
        mutableStateOf(connection.customName.ifBlank { connection.deviceName })
    }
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ExpressiveIconBadge(
                    icon = Icons.Rounded.Tune,
                    isActive = useCustom,
                    activePolygon = MaterialShapes.Cookie12Sided,
                    size = 44.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Manage Device", style = MaterialTheme.typography.titleLargeEmphasized)
                    Text(
                        text = connection.deviceName.ifBlank { item.activeEndpointLabel },
                        style = AppTheme.text.mono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = customName,
                onValueChange = { customName = it },
                label = { Text("Nickname") },
                placeholder = { Text(connection.deviceName.ifBlank { "My Android" }) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("IP Address") },
                    textStyle = AppTheme.text.mono,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.weight(2f),
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                    label = { Text("Port") },
                    textStyle = AppTheme.text.mono,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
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
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Resolution", style = MaterialTheme.typography.titleSmallEmphasized)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1280 to "720p", 1920 to "1080p", 2560 to "1440p", 0 to "Native").forEach { (res, label) ->
                            FilterChip(
                                selected = maxSize == res,
                                onClick = { maxSize = res },
                                label = { Text(label, style = AppTheme.text.mono) },
                                shape = CircleShape,
                            )
                        }
                    }

                    Text("Frame Rate Cap", style = MaterialTheme.typography.titleSmallEmphasized)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30, 60, 90, 120).forEach { fps ->
                            FilterChip(
                                selected = maxFps == fps,
                                onClick = { maxFps = fps },
                                label = { Text("$fps FPS", style = AppTheme.text.mono) },
                                shape = CircleShape,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Bitrate", style = MaterialTheme.typography.titleSmallEmphasized)
                        Text(
                            text = "${videoBitRate / 1_000_000} Mbps",
                            style = AppTheme.text.metric,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = (videoBitRate / 1_000_000).toFloat().coerceIn(1f, 20f),
                        onValueChange = { videoBitRate = it.toInt() * 1_000_000 },
                        valueRange = 1f..20f,
                        steps = 18,
                    )

                    Text("Codec", style = MaterialTheme.typography.titleSmallEmphasized)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("h264" to "H.264", "h265" to "H.265").forEach { (id, label) ->
                            FilterChip(
                                selected = videoCodec.equals(id, ignoreCase = true),
                                onClick = { videoCodec = id },
                                label = { Text(label, style = AppTheme.text.mono) },
                                shape = CircleShape,
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    ProfileSwitchRow("Forward Audio", audioEnabled) { audioEnabled = it }
                    ProfileSwitchRow("Screen Off on Connect", turnScreenOff) { turnScreenOff = it }
                    ProfileSwitchRow("Stay Awake", stayAwake) { stayAwake = it }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    shape = CircleShape,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Forget", style = MaterialTheme.typography.labelLargeEmphasized)
                }

                Button(
                    onClick = {
                        val settings = DeviceSettings(
                            useGlobalSettings = !useCustom,
                            maxSize = if (useCustom) maxSize else null,
                            videoBitRate = if (useCustom) videoBitRate else null,
                            maxFps = if (useCustom) maxFps else null,
                            videoCodec = if (useCustom) videoCodec else null,
                            audioEnabled = if (useCustom) audioEnabled else null,
                            turnScreenOffOnConnect = if (useCustom) turnScreenOff else null,
                            stayAwake = if (useCustom) stayAwake else null,
                        )
                        onSave(customName, host, portText, settings)
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text("Save Changes", style = MaterialTheme.typography.labelLargeEmphasized)
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Forget Device?", style = MaterialTheme.typography.titleLargeEmphasized) },
            text = {
                Text(
                    text = "Remove ${connection.displayName} and its custom stream profile from Saved Devices?",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Forget", style = MaterialTheme.typography.labelLargeEmphasized)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }, shape = CircleShape) {
                    Text("Cancel", style = MaterialTheme.typography.labelLargeEmphasized)
                }
            },
        )
    }
}

@Composable
private fun ProfileSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMediumEmphasized)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
