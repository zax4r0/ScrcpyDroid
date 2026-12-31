package dev.scrcpydroid.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.scrcpydroid.core.discovery.SavedDeviceItem
import dev.scrcpydroid.ui.settings.SettingsContent
import dev.scrcpydroid.ui.theme.AppSpacing
import dev.scrcpydroid.ui.theme.AppTheme
import dev.scrcpydroid.ui.theme.LocalReducedMotion
import dev.scrcpydroid.ui.theme.expressiveSharedAxisTransition

/** Top-level destinations hosted inside [HomeScreen]'s navigation bar. */
enum class HomeTab(val label: String, val icon: ImageVector) {
    DEVICES("Devices", Icons.Rounded.Devices),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

/**
 * Primary hub screen combining device discovery/management and global settings inside a single
 * Material 3 Expressive scaffold with preserved per-tab scroll state.
 */
@Composable
fun HomeScreen(
    onNavigateToMirror: (host: String, port: Int, usbDeviceName: String?) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val otaTransfer by viewModel.otaTransfer.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(HomeTab.DEVICES) }

    // Hoist scroll states above AnimatedContent so tab switches preserve scroll offsets.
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
            HomeTopBar(
                currentTab = currentTab,
                savedCount = uiState.savedDevices.size,
                onlineCount = onlineCount,
                isScanning = uiState.isScanning,
                scrollBehavior = scrollBehavior,
                onToggleScan = {
                    if (uiState.isScanning) viewModel.stopDiscovery() else viewModel.startDiscovery()
                },
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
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
        val bottomClearance = innerPadding.calculateBottomPadding() + AppSpacing.ScreenBottom
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentAlignment = Alignment.TopCenter,
        ) {
            AnimatedContent(
                targetState = currentTab,
                modifier = Modifier
                    .widthIn(max = AppSpacing.SinglePaneMaxWidth)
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
                        bottomPadding = bottomClearance,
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
                    HomeTab.SETTINGS -> SettingsContent(
                        scrollState = settingsScrollState,
                        bottomPadding = bottomClearance,
                    )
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
private fun HomeTopBar(
    currentTab: HomeTab,
    savedCount: Int,
    onlineCount: Int,
    isScanning: Boolean,
    scrollBehavior: androidx.compose.material3.TopAppBarScrollBehavior,
    onToggleScan: () -> Unit,
) {
    TopAppBar(
        scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        title = {
            Column {
                Text(
                    text = if (currentTab == HomeTab.DEVICES) "ScrcpyDroid" else "Settings",
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (currentTab == HomeTab.DEVICES) {
                    val summary = buildString {
                        if (savedCount > 0) {
                            append("$savedCount saved")
                            if (isScanning) append(" • Scanning Wi-Fi")
                        } else {
                            append(if (isScanning) "Scanning Wi-Fi & USB…" else "Wireless & USB Android mirror")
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
                Row(
                    modifier = Modifier.padding(end = AppSpacing.InlineGap),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap),
                ) {
                    if (onlineCount > 0) {
                        Surface(
                            shape = CircleShape,
                            color = AppTheme.status.successContainer,
                            contentColor = AppTheme.status.onSuccessContainer,
                        ) {
                            Text(
                                text = "$onlineCount Ready",
                                style = MaterialTheme.typography.labelSmallEmphasized,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = AppSpacing.ItemGap, vertical = 4.dp),
                            )
                        }
                    }
                    FilledTonalIconButton(
                        onClick = onToggleScan,
                        modifier = Modifier.size(AppSpacing.TouchTargetMin),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (isScanning) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = if (isScanning) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Radar,
                            contentDescription = if (isScanning) "Stop scanning" else "Scan for devices",
                        )
                    }
                }
            }
        },
        windowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Horizontal + WindowInsetsSides.Top
        ),
    )
}
