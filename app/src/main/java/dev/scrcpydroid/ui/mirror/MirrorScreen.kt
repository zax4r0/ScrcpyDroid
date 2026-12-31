package dev.scrcpydroid.ui.mirror

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.scrcpydroid.ui.components.ExpressiveIconBadge
import dev.scrcpydroid.ui.components.ExpressiveLoadingSpinner
import dev.scrcpydroid.ui.components.TouchInterceptor
import dev.scrcpydroid.ui.components.VideoSurface
import dev.scrcpydroid.ui.theme.AppTheme
import kotlinx.coroutines.delay

@Composable
fun MirrorScreen(
    onNavigateBack: () -> Unit,
    viewModel: MirrorViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val targetMonitorNotice by viewModel.targetMonitorNotice.collectAsStateWithLifecycle()
    val audioNotice by viewModel.audioNotice.collectAsStateWithLifecycle()
    val reconnectStatus by viewModel.reconnectStatus.collectAsStateWithLifecycle()
    var showDisconnectDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    LaunchedEffect(audioNotice) {
        audioNotice?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    LaunchedEffect(targetMonitorNotice) {
        targetMonitorNotice?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }

    val view = LocalView.current
    val activity = context as? Activity
    val activityManager = remember(context) {
        context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    }

    var isPinned by remember {
        mutableStateOf(
            activityManager?.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
        )
    }

    // Forward Android back gesture directly to the controlled remote device
    BackHandler(enabled = true) {
        viewModel.pressBack()
    }

    val menuScrollState = rememberScrollState()

    // Auto-hide controls after 4.5 seconds of inactivity (pause while scrolling toolbar)
    LaunchedEffect(uiState.showControls, menuScrollState.isScrollInProgress) {
        if (uiState.showControls && !menuScrollState.isScrollInProgress) {
            delay(4500)
            viewModel.setShowControls(false)
        }
    }

    // Keep pinning state updated when resumed
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isPinned = activityManager?.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val configuration = LocalConfiguration.current

    // Synchronize remote orientation whenever the controller's display orientation updates
    LaunchedEffect(configuration.orientation, configuration.screenWidthDp, configuration.screenHeightDp) {
        val currentRotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity?.display?.rotation ?: android.view.Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            activity?.windowManager?.defaultDisplay?.rotation ?: android.view.Surface.ROTATION_0
        }
        viewModel.syncRotation(currentRotation)
    }

    DisposableEffect(context) {
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {}
            override fun onDisplayRemoved(displayId: Int) {}
            override fun onDisplayChanged(displayId: Int) {
                val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    activity?.display
                } else {
                    @Suppress("DEPRECATION")
                    activity?.windowManager?.defaultDisplay
                }
                if (currentDisplay != null && currentDisplay.displayId == displayId) {
                    viewModel.syncRotation(currentDisplay.rotation)
                }
            }
        }

        displayManager?.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))

        val initialRotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity?.display?.rotation ?: android.view.Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            activity?.windowManager?.defaultDisplay?.rotation ?: android.view.Surface.ROTATION_0
        }
        viewModel.syncRotation(initialRotation)

        onDispose {
            displayManager?.unregisterDisplayListener(displayListener)
        }
    }

    // Hide system bars for immersive mirroring
    DisposableEffect(view) {
        val window = activity?.window
        if (window != null) {
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
            insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        onDispose {
            runCatching { activity?.stopLockTask() }
            val disposeWindow = activity?.window
            if (disposeWindow != null) {
                val insetsController = WindowCompat.getInsetsController(disposeWindow, view)
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        val remoteWidth = uiState.videoWidth
        val remoteHeight = uiState.videoHeight

        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            val containerWidthPx = with(density) { maxWidth.toPx() }
            val containerHeightPx = with(density) { maxHeight.toPx() }

            val remoteAspect = remoteWidth.toFloat() / remoteHeight.toFloat()
            val containerAspect = containerWidthPx / containerHeightPx

            val (videoWidthPx, videoHeightPx) = if (remoteAspect > containerAspect) {
                containerWidthPx to (containerWidthPx / remoteAspect)
            } else {
                (containerHeightPx * remoteAspect) to containerHeightPx
            }

            val videoWidthDp = with(density) { videoWidthPx.toDp() }
            val videoHeightDp = with(density) { videoHeightPx.toDp() }

            val offsetX = (containerWidthPx - videoWidthPx) / 2f
            val offsetY = (containerHeightPx - videoHeightPx) / 2f

            var dragStartY by remember { mutableStateOf<Float?>(null) }
            var notificationTriggered by remember { mutableStateOf(false) }

            TouchInterceptor(
                modifier = Modifier.fillMaxSize(),
                onTouchEvent = { action, pointerId, localX, localY, pressure ->
                    val clampedX = (localX - offsetX).coerceIn(0f, videoWidthPx)
                    val clampedY = (localY - offsetY).coerceIn(0f, videoHeightPx)
                    val scaledX = (clampedX / videoWidthPx) * remoteWidth
                    val scaledY = (clampedY / videoHeightPx) * remoteHeight

                    when (action) {
                        0 -> {
                            dragStartY = localY
                            notificationTriggered = false
                        }
                        2 -> {
                            val start = dragStartY
                            if (start != null && start < (containerHeightPx * 0.15f) && !notificationTriggered) {
                                if (localY - start > 50f) {
                                    viewModel.expandNotificationPanel()
                                    notificationTriggered = true
                                }
                            }
                        }
                        1, 3 -> {
                            dragStartY = null
                            notificationTriggered = false
                        }
                    }

                    viewModel.onTouchEvent(
                        action = action,
                        pointerId = pointerId,
                        x = scaledX,
                        y = scaledY,
                        pressure = pressure,
                    )
                },
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    VideoSurface(
                        modifier = Modifier.size(videoWidthDp, videoHeightDp),
                        preferredFps = uiState.fps,
                        onSurfaceAvailable = viewModel::startDecoding,
                        onSurfaceDestroyed = viewModel::onSurfaceDestroyed,
                    )
                }
            }
        }

        // Compact pill trigger to reveal controls when hidden
        if (!uiState.showControls) {
            FilledTonalIconButton(
                onClick = { viewModel.setShowControls(true) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(20.dp)
                    .size(48.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.88f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Show Controls",
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Top Floating Status Pill
        AnimatedVisibility(
            visible = uiState.showControls,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Surface(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(top = 12.dp, start = 16.dp, end = 16.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                tonalElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = uiState.deviceInfo?.name?.ifBlank { "Android Device" } ?: "Android Device",
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Text(
                            text = "${remoteWidth}×${remoteHeight}",
                            style = AppTheme.text.packageId,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = uiState.renderedFps?.let { "$it/${uiState.fps} FPS" } ?: "${uiState.fps} FPS",
                            style = AppTheme.text.packageId,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        // Bottom Floating Control Pill (only reliable, working controls)
        AnimatedVisibility(
            visible = uiState.showControls,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Surface(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp, start = 16.dp, end = 16.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.94f),
                tonalElevation = 8.dp,
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(menuScrollState)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToolbarButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        description = "Back",
                        onClick = viewModel::pressBack,
                    )
                    ToolbarButton(
                        icon = Icons.Rounded.Home,
                        description = "Home",
                        onClick = viewModel::pressHome,
                    )
                    ToolbarButton(
                        icon = Icons.Rounded.Apps,
                        description = "Recents",
                        onClick = viewModel::pressAppSwitch,
                    )
                    ToolbarButton(
                        icon = Icons.Rounded.Notifications,
                        description = "Notifications",
                        onClick = viewModel::expandNotificationPanel,
                    )
                    ToolbarButton(
                        icon = Icons.Rounded.PushPin,
                        description = if (isPinned) "Unpin App" else "Pin App",
                        active = isPinned,
                        onClick = {
                            val currentlyPinned = activityManager?.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
                            if (currentlyPinned) {
                                runCatching {
                                    activity?.stopLockTask()
                                    isPinned = false
                                }
                            } else {
                                runCatching {
                                    activity?.startLockTask()
                                    isPinned = true
                                }
                            }
                        },
                    )
                    ToolbarButton(
                        icon = if (uiState.isDisplayPowerOn) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        description = if (uiState.isDisplayPowerOn) "Turn Remote Screen Off" else "Turn Remote Screen On",
                        active = !uiState.isDisplayPowerOn,
                        onClick = viewModel::toggleDisplayPower,
                    )
                    ToolbarButton(
                        icon = Icons.Rounded.ScreenRotation,
                        description = "Rotate",
                        onClick = viewModel::rotateDevice,
                    )
                    FilledIconButton(
                        onClick = { showDisconnectDialog = true },
                        modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = "Disconnect",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Reconnection Pill Overlay
        if (!uiState.isConnected || uiState.errorMessage != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 16.dp)
                    .clickable { viewModel.autoReconnect() },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.96f),
                tonalElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ExpressiveLoadingSpinner(size = 20.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = reconnectStatus ?: uiState.errorMessage ?: "Connecting…",
                        style = MaterialTheme.typography.bodyMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }

    if (showDisconnectDialog) {
        AlertDialog(
            onDismissRequest = { showDisconnectDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = {
                ExpressiveIconBadge(
                    icon = Icons.Rounded.PowerSettingsNew,
                    isActive = true,
                    activePolygon = MaterialShapes.Burst,
                    activeContainerColor = MaterialTheme.colorScheme.errorContainer,
                    activeContentColor = MaterialTheme.colorScheme.onErrorContainer,
                    size = 48.dp,
                    iconSize = 24.dp,
                )
            },
            title = {
                Text(
                    text = "Disconnect Session",
                    style = MaterialTheme.typography.titleLargeEmphasized,
                )
            },
            text = {
                Text(
                    text = "End the mirroring session with this device?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDisconnectDialog = false
                        runCatching { activity?.stopLockTask() }
                        viewModel.disconnect()
                        onNavigateBack()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Disconnect", style = MaterialTheme.typography.labelLargeEmphasized)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectDialog = false }, shape = CircleShape) {
                    Text("Cancel", style = MaterialTheme.typography.labelLargeEmphasized)
                }
            },
        )
    }
}

@Composable
private fun ToolbarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    FilledIconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (active) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            contentColor = if (active) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.size(20.dp),
        )
    }
}
