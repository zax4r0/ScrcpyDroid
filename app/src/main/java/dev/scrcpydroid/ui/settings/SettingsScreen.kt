package dev.scrcpydroid.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.scrcpydroid.core.ota.DownloadProgress
import dev.scrcpydroid.core.ota.UpdateCheckResult
import dev.scrcpydroid.ui.components.ChoiceDialog
import dev.scrcpydroid.ui.components.ExpressiveCard
import dev.scrcpydroid.ui.components.ExpressiveIconBadge
import dev.scrcpydroid.ui.components.ExpressiveStatus
import dev.scrcpydroid.ui.components.OtaProgressContent
import dev.scrcpydroid.ui.components.SettingsCategory
import dev.scrcpydroid.ui.components.SettingsItem
import dev.scrcpydroid.ui.components.SettingsSwitch
import dev.scrcpydroid.ui.components.SinglePaneMaxWidth
import dev.scrcpydroid.ui.components.StatusShape
import dev.scrcpydroid.ui.components.otaActionLabel
import dev.scrcpydroid.ui.components.otaCanCancel
import dev.scrcpydroid.ui.theme.AppTheme

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                windowInsets = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Top
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            SettingsContent(
                viewModel = viewModel,
                modifier = Modifier
                    .widthIn(max = SinglePaneMaxWidth)
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        }
    }
}

@Composable
fun SettingsContent(
    viewModel: SettingsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val otaTransfer by viewModel.otaTransfer.collectAsStateWithLifecycle()
    var showTransferDetails by rememberSaveable { mutableStateOf(false) }

    var showThemeDialog by remember { mutableStateOf(false) }
    var showResolutionDialog by remember { mutableStateOf(false) }
    var showFpsDialog by remember { mutableStateOf(false) }
    var showCodecDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(bottom = 28.dp),
    ) {
        // Appearance
        SettingsCategory("Appearance")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SettingsSwitch(
                title = "Dynamic Color",
                icon = Icons.Rounded.Palette,
                checked = uiState.dynamicColor,
                summary = "Adapt palette to system wallpaper while keeping status colors stable",
                onCheckedChange = viewModel::setDynamicColor,
            )
        }

        SettingsItem(
            title = "Theme",
            icon = Icons.Rounded.Brightness4,
            summary = when (uiState.darkThemeMode) {
                "dark" -> "Dark"
                "light" -> "Light"
                else -> "Follow system"
            },
            onClick = { showThemeDialog = true },
            trailing = {
                ValuePill(
                    text = when (uiState.darkThemeMode) {
                        "dark" -> "Dark"
                        "light" -> "Light"
                        else -> "System"
                    }
                )
            },
        )

        SettingsSwitch(
            title = "AMOLED Black",
            icon = Icons.Rounded.Contrast,
            checked = uiState.amoledBlack,
            summary = "Use pure black surfaces when dark theme is active",
            enabled = uiState.darkThemeMode != "light",
            onCheckedChange = viewModel::setAmoledBlack,
        )

        // Stream Quality
        SettingsCategory("Stream Quality")

        SettingsItem(
            title = "Resolution",
            icon = Icons.Rounded.HighQuality,
            summary = "Maximum capture dimension for global sessions",
            onClick = { showResolutionDialog = true },
            trailing = { ValuePill(text = resolutionToLabel(uiState.maxSize), mono = true) },
        )

        ExpressiveCard(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ExpressiveIconBadge(
                        icon = Icons.Rounded.Speed,
                        isActive = true,
                        activePolygon = MaterialShapes.PuffyDiamond,
                        size = 40.dp,
                        iconSize = 20.dp,
                    )
                    Column {
                        Text(
                            text = "Video Bitrate",
                            style = MaterialTheme.typography.bodyLargeEmphasized,
                        )
                        Text(
                            text = "Higher bitrate improves sharpness on fast Wi-Fi or USB",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = "${uiState.videoBitRate / 1_000_000} Mbps",
                    style = AppTheme.text.metric,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Slider(
                value = (uiState.videoBitRate / 1_000_000).toFloat().coerceIn(1f, 20f),
                onValueChange = { mbps -> viewModel.setVideoBitRate(mbps.toInt() * 1_000_000) },
                valueRange = 1f..20f,
                steps = 18,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SettingsItem(
            title = "Frame Rate Cap",
            icon = Icons.Rounded.SlowMotionVideo,
            summary = "Target maximum capture FPS",
            onClick = { showFpsDialog = true },
            trailing = { ValuePill(text = "${uiState.maxFps} FPS", mono = true) },
        )

        SettingsItem(
            title = "Video Codec",
            icon = Icons.Rounded.Movie,
            summary = if (uiState.videoCodec.equals("h265", ignoreCase = true)) {
                "H.265 (HEVC) — higher efficiency at lower bitrates"
            } else {
                "H.264 (AVC) — widest hardware decoder compatibility"
            },
            onClick = { showCodecDialog = true },
            trailing = {
                ValuePill(
                    text = if (uiState.videoCodec.equals("h265", ignoreCase = true)) "H.265" else "H.264",
                    mono = true,
                )
            },
        )

        // Device & Session
        SettingsCategory("Device & Session")

        SettingsSwitch(
            title = "Stay Awake",
            icon = Icons.Rounded.BrightnessHigh,
            checked = uiState.stayAwake,
            summary = "Prevent the remote phone from sleeping during a mirroring session",
            onCheckedChange = viewModel::setStayAwake,
        )

        SettingsSwitch(
            title = "Forward Audio",
            icon = Icons.AutoMirrored.Rounded.VolumeUp,
            checked = uiState.audioEnabled,
            summary = "Stream remote audio to this device",
            onCheckedChange = viewModel::setAudioEnabled,
        )

        SettingsSwitch(
            title = "Clipboard Sync",
            icon = Icons.Rounded.ContentPaste,
            checked = uiState.clipboardSync,
            summary = "Sync copied text bidirectionally between devices",
            onCheckedChange = viewModel::setClipboardSync,
        )

        SettingsSwitch(
            title = "Show Touches",
            icon = Icons.Rounded.TouchApp,
            checked = uiState.showTouches,
            summary = "Display visual touch indicators on the remote screen",
            onCheckedChange = viewModel::setShowTouches,
        )

        // Automation & Privacy
        SettingsCategory("Automation & Privacy")

        SettingsSwitch(
            title = "Wake Target for Mirroring",
            icon = Icons.Rounded.WbSunny,
            checked = uiState.autoWakeOnConnect,
            summary = "Wake Android for capture while keeping its physical screen dark",
            onCheckedChange = viewModel::setAutoWakeOnConnect,
        )

        SettingsSwitch(
            title = "Screen Off on Connect",
            icon = Icons.Rounded.VisibilityOff,
            checked = uiState.turnScreenOffOnConnect,
            summary = "Turn off the target physical display during mirroring",
            onCheckedChange = viewModel::setTurnScreenOffOnConnect,
        )

        SettingsSwitch(
            title = "Lock on Disconnect",
            icon = Icons.Rounded.Lock,
            checked = uiState.lockOnDisconnect,
            summary = "Sleep and lock the target phone when you disconnect",
            onCheckedChange = viewModel::setLockOnDisconnect,
        )

        SettingsSwitch(
            title = "Silence on Disconnect",
            icon = Icons.Rounded.DoNotDisturbOn,
            checked = uiState.dndOnDisconnect,
            summary = "Enable Do Not Disturb and mute media streams when a session ends",
            onCheckedChange = viewModel::setDndOnDisconnect,
        )

        // Updates & About
        SettingsCategory("Updates & About")

        SettingsSwitch(
            title = "Include Pre-releases",
            icon = Icons.Rounded.NewReleases,
            checked = uiState.includePrereleases,
            summary = "Receive beta and preview OTA builds from GitHub Releases",
            onCheckedChange = viewModel::setIncludePrereleases,
        )

        val updateStatus = when {
            otaTransfer?.progress is DownloadProgress.Failed -> ExpressiveStatus.Error
            otaTransfer?.progress is DownloadProgress.Downloading ||
                otaTransfer?.progress is DownloadProgress.Queued ||
                otaTransfer?.progress is DownloadProgress.Verifying ||
                otaTransfer?.progress is DownloadProgress.Installing -> ExpressiveStatus.Running
            otaTransfer?.progress is DownloadProgress.Ready ||
                otaTransfer?.progress is DownloadProgress.Installed -> ExpressiveStatus.Success
            otaTransfer?.progress is DownloadProgress.NeedsPermission ||
                otaTransfer?.progress is DownloadProgress.NeedsConfirmation -> ExpressiveStatus.Warning
            uiState.updateResult is UpdateCheckResult.Checking -> ExpressiveStatus.Running
            uiState.updateResult is UpdateCheckResult.Available -> ExpressiveStatus.Warning
            uiState.updateResult is UpdateCheckResult.UpToDate -> ExpressiveStatus.Success
            uiState.updateResult is UpdateCheckResult.Error -> ExpressiveStatus.Error
            else -> ExpressiveStatus.Idle
        }

        ExpressiveCard(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            isActive = otaTransfer != null || uiState.updateResult is UpdateCheckResult.Available,
            onClick = {
                if (otaTransfer != null) showTransferDetails = true
                else viewModel.checkForUpdates()
            },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                StatusShape(status = updateStatus, size = 34.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "OTA Updates",
                        style = MaterialTheme.typography.titleSmallEmphasized,
                    )
                    Text(
                        text = when {
                            otaTransfer != null -> "v${otaTransfer!!.release.versionName}"
                            uiState.updateResult is UpdateCheckResult.Checking -> "Checking github.com/${uiState.otaRepo}…"
                            uiState.updateResult is UpdateCheckResult.Available -> {
                                val info = (uiState.updateResult as UpdateCheckResult.Available).info
                                if (info.isPrerelease) "Pre-release v${info.versionName} available"
                                else "Update v${info.versionName} available"
                            }
                            uiState.updateResult is UpdateCheckResult.UpToDate -> "Up to date (v${uiState.appVersion})"
                            uiState.updateResult is UpdateCheckResult.Error -> (uiState.updateResult as UpdateCheckResult.Error).message
                            else -> "Check github.com/${uiState.otaRepo} for updates"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.updateResult is UpdateCheckResult.Error) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                FilledTonalButton(
                    onClick = {
                        if (otaTransfer != null) showTransferDetails = true
                        else viewModel.checkForUpdates()
                    },
                    enabled = uiState.updateResult !is UpdateCheckResult.Checking,
                    shape = CircleShape,
                ) {
                    Text(
                        text = if (otaTransfer != null) "Details" else "Check",
                        style = MaterialTheme.typography.labelLargeEmphasized,
                    )
                }
            }

            otaTransfer?.let { active ->
                OtaProgressContent(active.progress)
            }
        }

        SettingsItem(
            title = "About ScrcpyDroid",
            icon = Icons.Rounded.Info,
            summary = "v${uiState.appVersion} • Scrcpy Protocol v3.1",
            onClick = { showAboutDialog = true },
            trailing = { ValuePill(text = "v${uiState.appVersion}", mono = true) },
        )

        Spacer(modifier = Modifier.height(8.dp))
    }

    // Choice dialogs
    if (showThemeDialog) {
        val modes = listOf("system" to "Follow System", "dark" to "Dark Theme", "light" to "Light Theme")
        ChoiceDialog(
            title = "Theme",
            choices = modes.map { it.second },
            selected = modes.indexOfFirst { it.first == uiState.darkThemeMode }.coerceAtLeast(0),
            onDismiss = { showThemeDialog = false },
            onSelect = { idx -> viewModel.setDarkThemeMode(modes[idx].first) },
        )
    }

    if (showResolutionDialog) {
        val options = listOf(1280 to "720p (1280px)", 1920 to "1080p (1920px)", 2560 to "1440p (2560px)", 0 to "Native")
        ChoiceDialog(
            title = "Resolution",
            choices = options.map { it.second },
            selected = options.indexOfFirst { it.first == uiState.maxSize }.coerceAtLeast(1),
            onDismiss = { showResolutionDialog = false },
            onSelect = { idx -> viewModel.setMaxSize(options[idx].first) },
        )
    }

    if (showFpsDialog) {
        val fpsOptions = listOf(30, 60, 90, 120)
        ChoiceDialog(
            title = "Frame Rate Cap",
            choices = fpsOptions.map { "$it FPS" },
            selected = fpsOptions.indexOf(uiState.maxFps).coerceAtLeast(1),
            onDismiss = { showFpsDialog = false },
            onSelect = { idx -> viewModel.setMaxFps(fpsOptions[idx]) },
        )
    }

    if (showCodecDialog) {
        val codecs = listOf("h264" to "H.264 (AVC) — Maximum compatibility", "h265" to "H.265 (HEVC) — Higher efficiency")
        ChoiceDialog(
            title = "Video Codec",
            choices = codecs.map { it.second },
            selected = codecs.indexOfFirst { it.first.equals(uiState.videoCodec, ignoreCase = true) }.coerceAtLeast(0),
            onDismiss = { showCodecDialog = false },
            onSelect = { idx -> viewModel.setVideoCodec(codecs[idx].first) },
        )
    }

    // OTA Update Dialog
    val offered = (uiState.updateResult as? UpdateCheckResult.Available)?.info
    val updateInfo = if (showTransferDetails || offered != null) otaTransfer?.release ?: offered else null
    if (updateInfo != null) {
        val progress = otaTransfer?.progress
        val dismiss = {
            showTransferDetails = false
            viewModel.clearUpdateResult()
        }
        AlertDialog(
            onDismissRequest = dismiss,
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = {
                ExpressiveIconBadge(
                    icon = if (updateInfo.isPrerelease) Icons.Rounded.NewReleases else Icons.Rounded.SystemUpdate,
                    isActive = true,
                    size = 52.dp,
                    iconSize = 26.dp,
                    activePolygon = MaterialShapes.Sunny,
                )
            },
            title = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (updateInfo.isPrerelease) "Pre-release v${updateInfo.versionName}" else "Update v${updateInfo.versionName}",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                    )
                    if (updateInfo.isPrerelease) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        ) {
                            Text(
                                text = "Pre-release Channel",
                                style = MaterialTheme.typography.labelSmallEmphasized,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (updateInfo.releaseTitle.isNotBlank()) {
                        Text(
                            text = updateInfo.releaseTitle,
                            style = MaterialTheme.typography.titleSmallEmphasized,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = updateInfo.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                    OtaProgressContent(progress)
                }
            },
            confirmButton = {
                otaActionLabel(progress)?.let { label ->
                    Button(
                        onClick = { viewModel.updateAction(updateInfo) },
                        shape = CircleShape,
                    ) {
                        Text(label, style = MaterialTheme.typography.labelLargeEmphasized)
                    }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (otaCanCancel(progress)) {
                        TextButton(onClick = viewModel::cancelUpdate, shape = CircleShape) {
                            Text("Cancel Download", style = MaterialTheme.typography.labelLargeEmphasized)
                        }
                    }
                    TextButton(onClick = dismiss, shape = CircleShape) {
                        Text("Close", style = MaterialTheme.typography.labelLargeEmphasized)
                    }
                }
            },
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = {
                ExpressiveIconBadge(
                    icon = Icons.Rounded.Info,
                    isActive = true,
                    size = 52.dp,
                    iconSize = 26.dp,
                    activePolygon = MaterialShapes.Cookie9Sided,
                )
            },
            title = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("ScrcpyDroid", style = MaterialTheme.typography.titleLargeEmphasized)
                    Text(
                        text = "v${uiState.appVersion} • Scrcpy v3.1",
                        style = AppTheme.text.mono,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Android-to-Android wireless and USB screen mirroring client built with Jetpack Compose and Material 3 Expressive.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Repository",
                            style = MaterialTheme.typography.labelMediumEmphasized,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "github.com/${uiState.otaRepo}",
                            style = AppTheme.text.mono,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAboutDialog = false
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${uiState.otaRepo}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    shape = CircleShape,
                ) {
                    Text("GitHub", style = MaterialTheme.typography.labelLargeEmphasized)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAboutDialog = false }, shape = CircleShape) {
                    Text("Close", style = MaterialTheme.typography.labelLargeEmphasized)
                }
            },
        )
    }
}

@Composable
private fun ValuePill(text: String, mono: Boolean = false) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = text,
            style = if (mono) AppTheme.text.mono else MaterialTheme.typography.labelMediumEmphasized,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

internal fun resolutionToLabel(maxSize: Int): String = when (maxSize) {
    1280 -> "720p"
    1920 -> "1080p"
    2560 -> "1440p"
    0 -> "Native"
    else -> "${maxSize}p"
}
