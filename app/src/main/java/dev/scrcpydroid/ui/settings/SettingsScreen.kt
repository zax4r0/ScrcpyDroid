package dev.scrcpydroid.ui.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.scrcpydroid.core.ota.UpdateCheckResult
import dev.scrcpydroid.ui.theme.AppSpacing
import dev.scrcpydroid.ui.theme.AppTheme

/** Standalone settings destination with a pinned top app bar and back navigation. */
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
                    IconButton(onClick = onNavigateBack, modifier = Modifier.size(AppSpacing.TouchTargetMin)) {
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
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentAlignment = Alignment.TopCenter,
        ) {
            SettingsContent(
                viewModel = viewModel,
                bottomPadding = innerPadding.calculateBottomPadding() + AppSpacing.ScreenBottom,
                modifier = Modifier
                    .widthIn(max = AppSpacing.SinglePaneMaxWidth)
                    .fillMaxSize(),
            )
        }
    }
}

/**
 * Scrollable settings body reusable inside both [SettingsScreen] and the home navigation tab.
 * Pass [bottomPadding] equal to `innerPadding.calculateBottomPadding() + AppSpacing.ScreenBottom`
 * so the final item clears navigation bars and gesture handles.
 */
@Composable
fun SettingsContent(
    viewModel: SettingsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    bottomPadding: Dp = AppSpacing.ScreenBottom,
) {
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
            .padding(
                start = AppSpacing.ScreenHorizontal,
                end = AppSpacing.ScreenHorizontal,
                top = AppSpacing.ScreenTop,
                bottom = bottomPadding,
            ),
    ) {
        AppearanceSection(
            uiState = uiState,
            onDynamicColorChange = viewModel::setDynamicColor,
            onThemeClick = { showThemeDialog = true },
            onAmoledBlackChange = viewModel::setAmoledBlack,
        )

        StreamQualitySection(
            uiState = uiState,
            onResolutionClick = { showResolutionDialog = true },
            onBitRateChange = viewModel::setVideoBitRate,
            onFpsClick = { showFpsDialog = true },
            onCodecClick = { showCodecDialog = true },
        )

        DeviceSessionSection(
            uiState = uiState,
            onStayAwakeChange = viewModel::setStayAwake,
            onAudioEnabledChange = viewModel::setAudioEnabled,
            onClipboardSyncChange = viewModel::setClipboardSync,
            onShowTouchesChange = viewModel::setShowTouches,
        )

        AutomationPrivacySection(
            uiState = uiState,
            onAutoWakeChange = viewModel::setAutoWakeOnConnect,
            onTurnScreenOffChange = viewModel::setTurnScreenOffOnConnect,
            onLockOnDisconnectChange = viewModel::setLockOnDisconnect,
            onDndOnDisconnectChange = viewModel::setDndOnDisconnect,
        )

        UpdatesAboutSection(
            uiState = uiState,
            otaTransfer = otaTransfer,
            onIncludePrereleasesChange = viewModel::setIncludePrereleases,
            onCheckOrDetails = {
                if (otaTransfer != null) showTransferDetails = true
                else viewModel.checkForUpdates()
            },
            onAboutClick = { showAboutDialog = true },
        )

        Spacer(modifier = Modifier.height(AppSpacing.InlineGap))
    }

    SettingsChoiceDialogs(
        uiState = uiState,
        showThemeDialog = showThemeDialog,
        showResolutionDialog = showResolutionDialog,
        showFpsDialog = showFpsDialog,
        showCodecDialog = showCodecDialog,
        onDismissTheme = { showThemeDialog = false },
        onDismissResolution = { showResolutionDialog = false },
        onDismissFps = { showFpsDialog = false },
        onDismissCodec = { showCodecDialog = false },
        onSelectTheme = viewModel::setDarkThemeMode,
        onSelectResolution = viewModel::setMaxSize,
        onSelectFps = viewModel::setMaxFps,
        onSelectCodec = viewModel::setVideoCodec,
    )

    val offered = (uiState.updateResult as? UpdateCheckResult.Available)?.info
    val updateInfo = if (showTransferDetails || offered != null) otaTransfer?.release ?: offered else null
    if (updateInfo != null) {
        OtaUpdateDialog(
            updateInfo = updateInfo,
            progress = otaTransfer?.progress,
            onAction = { viewModel.updateAction(updateInfo) },
            onCancel = viewModel::cancelUpdate,
            onDismiss = {
                showTransferDetails = false
                viewModel.clearUpdateResult()
            },
        )
    }

    if (showAboutDialog) {
        AboutDialog(
            appVersion = uiState.appVersion,
            otaRepo = uiState.otaRepo,
            onDismiss = { showAboutDialog = false },
        )
    }
}

/** Compact borderless pill used to display the current selected value in settings rows. */
@Composable
internal fun ValuePill(text: String, mono: Boolean = false) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = text,
            style = if (mono) AppTheme.text.mono else MaterialTheme.typography.labelMediumEmphasized,
            modifier = Modifier.padding(horizontal = AppSpacing.ItemGap, vertical = AppSpacing.LabelToValue),
        )
    }
}

/** Formats a pixel dimension cap into a compact human-readable label. */
internal fun resolutionToLabel(maxSize: Int): String = when (maxSize) {
    1280 -> "720p"
    1920 -> "1080p"
    2560 -> "1440p"
    0 -> "Native"
    else -> "${maxSize}p"
}
