package dev.scrcpydroid.ui.mirror

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.scrcpydroid.ui.components.ExpressiveLoadingSpinner
import dev.scrcpydroid.ui.theme.AppSpacing
import dev.scrcpydroid.ui.theme.AppTheme

/** Compact floating button to reveal the mirror controls overlay when auto-hidden. */
@Composable
fun MirrorControlsTrigger(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = modifier
            .navigationBarsPadding()
            .padding(AppSpacing.HeroToContent)
            .size(AppSpacing.TouchTargetMin),
        shape = CircleShape,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.88f),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = "Show Controls",
            modifier = Modifier.size(AppSpacing.IconWellGlyph),
        )
    }
}

/** Top floating status pill showing target device name, resolution, and FPS telemetry. */
@Composable
fun MirrorStatusPill(
    visible: Boolean,
    deviceName: String,
    remoteWidth: Int,
    remoteHeight: Int,
    renderedFps: Int?,
    targetFps: Int,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = modifier,
    ) {
        Surface(
            modifier = Modifier
                .statusBarsPadding()
                .padding(
                    top = AppSpacing.ItemGap,
                    start = AppSpacing.ScreenHorizontal,
                    end = AppSpacing.ScreenHorizontal,
                ),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
            tonalElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = AppSpacing.CardPadding, vertical = AppSpacing.ItemGap),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap),
            ) {
                Text(
                    text = deviceName,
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
                        modifier = Modifier.padding(horizontal = AppSpacing.InlineGap, vertical = 2.dp),
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = renderedFps?.let { "$it/$targetFps FPS" } ?: "$targetFps FPS",
                        style = AppTheme.text.packageId,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = AppSpacing.InlineGap, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

/** Bottom floating capsule toolbar containing reliable remote navigation and power controls. */
@Composable
fun MirrorToolbar(
    visible: Boolean,
    scrollState: ScrollState,
    isPinned: Boolean,
    isDisplayPowerOn: Boolean,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onRecents: () -> Unit,
    onNotifications: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleDisplayPower: () -> Unit,
    onRotate: () -> Unit,
    onDisconnectClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it },
        exit = fadeOut() + slideOutVertically { it },
        modifier = modifier,
    ) {
        Surface(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(
                    bottom = AppSpacing.ScreenBottom,
                    start = AppSpacing.ScreenHorizontal,
                    end = AppSpacing.ScreenHorizontal,
                ),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.94f),
            tonalElevation = 8.dp,
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(scrollState)
                    .padding(horizontal = AppSpacing.ItemGap, vertical = AppSpacing.InlineGap),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToolbarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
                ToolbarButton(Icons.Rounded.Home, "Home", onClick = onHome)
                ToolbarButton(Icons.Rounded.Apps, "Recents", onClick = onRecents)
                ToolbarButton(Icons.Rounded.Notifications, "Notifications", onClick = onNotifications)
                ToolbarButton(
                    icon = Icons.Rounded.PushPin,
                    description = if (isPinned) "Unpin App" else "Pin App",
                    active = isPinned,
                    onClick = onTogglePin,
                )
                ToolbarButton(
                    icon = if (isDisplayPowerOn) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    description = if (isDisplayPowerOn) "Turn Remote Screen Off" else "Turn Remote Screen On",
                    active = !isDisplayPowerOn,
                    onClick = onToggleDisplayPower,
                )
                ToolbarButton(Icons.Rounded.ScreenRotation, "Rotate", onClick = onRotate)
                FilledIconButton(
                    onClick = onDisconnectClick,
                    modifier = Modifier.size(AppSpacing.TouchTargetMin),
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
}

/** Tappable reconnection indicator shown when the video stream is paused or recovering. */
@Composable
fun ReconnectPill(
    statusText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .statusBarsPadding()
            .padding(top = AppSpacing.CardPadding)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.96f),
        tonalElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.CardPadding, vertical = AppSpacing.ItemGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExpressiveLoadingSpinner(size = 20.dp)
            Spacer(modifier = Modifier.width(AppSpacing.InlineGap))
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ToolbarButton(
    icon: ImageVector,
    description: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    FilledIconButton(
        onClick = onClick,
        modifier = Modifier.size(AppSpacing.TouchTargetMin),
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
