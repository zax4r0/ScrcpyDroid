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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.scrcpydroid.ui.components.TouchInterceptor
import dev.scrcpydroid.ui.components.VideoSurface
import kotlinx.coroutines.delay

/**
 * Full-screen immersive mirroring view that hosts the decoded [VideoSurface], forwards touch
 * gestures and back presses to the target device, and displays auto-hiding floating controls.
 */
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
        mutableStateOf(activityManager?.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE)
    }

    // Forward Android back gesture directly to the controlled remote device.
    BackHandler(enabled = true) { viewModel.pressBack() }

    val menuScrollState = rememberScrollState()
    LaunchedEffect(uiState.showControls, menuScrollState.isScrollInProgress) {
        if (uiState.showControls && !menuScrollState.isScrollInProgress) {
            delay(4500)
            viewModel.setShowControls(false)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isPinned = activityManager?.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    MirrorDisplayEffects(activity = activity, context = context, onRotation = viewModel::syncRotation)

    // Hide system bars for immersive mirroring and clear lock-task mode on exit.
    DisposableEffect(view) {
        activity?.window?.let { window ->
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
            insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        onDispose {
            runCatching { activity?.stopLockTask() }
            activity?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        MirrorVideoViewport(
            remoteWidth = uiState.videoWidth,
            remoteHeight = uiState.videoHeight,
            preferredFps = uiState.fps,
            onExpandNotifications = viewModel::expandNotificationPanel,
            onTouchEvent = viewModel::onTouchEvent,
            onSurfaceAvailable = viewModel::startDecoding,
            onSurfaceDestroyed = viewModel::onSurfaceDestroyed,
        )

        if (!uiState.showControls) {
            MirrorControlsTrigger(
                onClick = { viewModel.setShowControls(true) },
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }

        MirrorStatusPill(
            visible = uiState.showControls,
            deviceName = uiState.deviceInfo?.name?.ifBlank { "Android Device" } ?: "Android Device",
            remoteWidth = uiState.videoWidth,
            remoteHeight = uiState.videoHeight,
            renderedFps = uiState.renderedFps,
            targetFps = uiState.fps,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        MirrorToolbar(
            visible = uiState.showControls,
            scrollState = menuScrollState,
            isPinned = isPinned,
            isDisplayPowerOn = uiState.isDisplayPowerOn,
            onBack = viewModel::pressBack,
            onHome = viewModel::pressHome,
            onRecents = viewModel::pressAppSwitch,
            onNotifications = viewModel::expandNotificationPanel,
            onTogglePin = {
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
            onToggleDisplayPower = viewModel::toggleDisplayPower,
            onRotate = viewModel::rotateDevice,
            onDisconnectClick = { showDisconnectDialog = true },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        if (!uiState.isConnected || uiState.errorMessage != null) {
            ReconnectPill(
                statusText = reconnectStatus ?: uiState.errorMessage ?: "Connecting…",
                onClick = { viewModel.autoReconnect() },
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }

    if (showDisconnectDialog) {
        DisconnectSessionDialog(
            onConfirm = {
                showDisconnectDialog = false
                runCatching { activity?.stopLockTask() }
                viewModel.disconnect()
                onNavigateBack()
            },
            onDismiss = { showDisconnectDialog = false },
        )
    }
}

@Composable
private fun MirrorDisplayEffects(
    activity: Activity?,
    context: Context,
    onRotation: (Int) -> Unit,
) {
    val configuration = LocalConfiguration.current
    LaunchedEffect(configuration.orientation, configuration.screenWidthDp, configuration.screenHeightDp) {
        onRotation(currentDisplayRotation(activity))
    }

    DisposableEffect(context) {
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                val display = currentDisplay(activity)
                if (display != null && display.displayId == displayId) {
                    onRotation(display.rotation)
                }
            }
        }
        displayManager?.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        onRotation(currentDisplayRotation(activity))
        onDispose { displayManager?.unregisterDisplayListener(listener) }
    }
}

private fun currentDisplay(activity: Activity?): android.view.Display? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity?.display
    } else {
        @Suppress("DEPRECATION") // Fallback required below API 30 where Activity.display does not exist.
        activity?.windowManager?.defaultDisplay
    }

private fun currentDisplayRotation(activity: Activity?): Int =
    currentDisplay(activity)?.rotation ?: android.view.Surface.ROTATION_0

@Composable
private fun MirrorVideoViewport(
    remoteWidth: Int,
    remoteHeight: Int,
    preferredFps: Int,
    onExpandNotifications: () -> Unit,
    onTouchEvent: (action: Int, pointerId: Long, x: Float, y: Float, pressure: Float) -> Unit,
    onSurfaceAvailable: (android.view.Surface) -> Unit,
    onSurfaceDestroyed: () -> Unit,
) {
    val density = LocalDensity.current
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
        val offsetX = (containerWidthPx - videoWidthPx) / 2f
        val offsetY = (containerHeightPx - videoHeightPx) / 2f

        var dragStartY by remember { mutableStateOf<Float?>(null) }
        var notificationTriggered by remember { mutableStateOf(false) }

        TouchInterceptor(
            modifier = Modifier.fillMaxSize(),
            onTouchEvent = { action, pointerId, localX, localY, pressure ->
                val scaledX = ((localX - offsetX).coerceIn(0f, videoWidthPx) / videoWidthPx) * remoteWidth
                val scaledY = ((localY - offsetY).coerceIn(0f, videoHeightPx) / videoHeightPx) * remoteHeight

                when (action) {
                    0 -> {
                        dragStartY = localY
                        notificationTriggered = false
                    }
                    2 -> {
                        val start = dragStartY
                        if (start != null && start < (containerHeightPx * 0.15f) && !notificationTriggered) {
                            if (localY - start > 50f) {
                                onExpandNotifications()
                                notificationTriggered = true
                            }
                        }
                    }
                    1, 3 -> {
                        dragStartY = null
                        notificationTriggered = false
                    }
                }
                onTouchEvent(action, pointerId, scaledX, scaledY, pressure)
            },
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                VideoSurface(
                    modifier = Modifier.size(
                        with(density) { videoWidthPx.toDp() },
                        with(density) { videoHeightPx.toDp() },
                    ),
                    preferredFps = preferredFps,
                    onSurfaceAvailable = onSurfaceAvailable,
                    onSurfaceDestroyed = onSurfaceDestroyed,
                )
            }
        }
    }
}
