package dev.scrcpydroid.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.scrcpydroid.core.ota.AppReleaseInfo
import dev.scrcpydroid.core.ota.DownloadProgress
import dev.scrcpydroid.ui.components.ChoiceDialog
import dev.scrcpydroid.ui.components.ExpressiveIconBadge
import dev.scrcpydroid.ui.components.OtaProgressContent
import dev.scrcpydroid.ui.components.otaActionLabel
import dev.scrcpydroid.ui.components.otaCanCancel
import dev.scrcpydroid.ui.theme.AppSpacing
import dev.scrcpydroid.ui.theme.AppTheme

/** Hosts the single-choice picker dialogs for theme, resolution, FPS, and video codec. */
@Composable
internal fun SettingsChoiceDialogs(
    uiState: SettingsUiState,
    showThemeDialog: Boolean,
    showResolutionDialog: Boolean,
    showFpsDialog: Boolean,
    showCodecDialog: Boolean,
    onDismissTheme: () -> Unit,
    onDismissResolution: () -> Unit,
    onDismissFps: () -> Unit,
    onDismissCodec: () -> Unit,
    onSelectTheme: (String) -> Unit,
    onSelectResolution: (Int) -> Unit,
    onSelectFps: (Int) -> Unit,
    onSelectCodec: (String) -> Unit,
) {
    if (showThemeDialog) {
        val modes = listOf("system" to "Follow System", "dark" to "Dark Theme", "light" to "Light Theme")
        ChoiceDialog(
            title = "Theme",
            choices = modes.map { it.second },
            selected = modes.indexOfFirst { it.first == uiState.darkThemeMode }.coerceAtLeast(0),
            onDismiss = onDismissTheme,
            onSelect = { idx -> onSelectTheme(modes[idx].first) },
        )
    }
    if (showResolutionDialog) {
        val options = listOf(1280 to "720p (1280px)", 1920 to "1080p (1920px)", 2560 to "1440p (2560px)", 0 to "Native")
        ChoiceDialog(
            title = "Resolution",
            choices = options.map { it.second },
            selected = options.indexOfFirst { it.first == uiState.maxSize }.coerceAtLeast(1),
            onDismiss = onDismissResolution,
            onSelect = { idx -> onSelectResolution(options[idx].first) },
        )
    }
    if (showFpsDialog) {
        val fpsOptions = listOf(30, 60, 90, 120)
        ChoiceDialog(
            title = "Frame Rate Cap",
            choices = fpsOptions.map { "$it FPS" },
            selected = fpsOptions.indexOf(uiState.maxFps).coerceAtLeast(1),
            onDismiss = onDismissFps,
            onSelect = { idx -> onSelectFps(fpsOptions[idx]) },
        )
    }
    if (showCodecDialog) {
        val codecs = listOf(
            "h264" to "H.264 (AVC) — Maximum compatibility",
            "h265" to "H.265 (HEVC) — Higher efficiency",
        )
        ChoiceDialog(
            title = "Video Codec",
            choices = codecs.map { it.second },
            selected = codecs.indexOfFirst { it.first.equals(uiState.videoCodec, ignoreCase = true) }.coerceAtLeast(0),
            onDismiss = onDismissCodec,
            onSelect = { idx -> onSelectCodec(codecs[idx].first) },
        )
    }
}

/** Release notes and transfer progress dialog for OTA updates. */
@Composable
internal fun OtaUpdateDialog(
    updateInfo: AppReleaseInfo,
    progress: DownloadProgress?,
    onAction: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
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
                verticalArrangement = Arrangement.spacedBy(AppSpacing.LabelToValue),
            ) {
                Text(
                    text = if (updateInfo.isPrerelease) {
                        "Pre-release v${updateInfo.versionName}"
                    } else {
                        "Update v${updateInfo.versionName}"
                    },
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
                            modifier = Modifier.padding(horizontal = AppSpacing.ItemGap, vertical = AppSpacing.LabelToValue),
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
                verticalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap),
            ) {
                if (updateInfo.releaseTitle.isNotBlank()) {
                    Text(
                        text = updateInfo.releaseTitle,
                        style = MaterialTheme.typography.titleSmallEmphasized,
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = updateInfo.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(AppSpacing.RowPaddingVertical),
                    )
                }
                OtaProgressContent(progress)
            }
        },
        confirmButton = {
            otaActionLabel(progress)?.let { label ->
                Button(onClick = onAction, shape = CircleShape) {
                    Text(label, style = MaterialTheme.typography.labelLargeEmphasized)
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.LabelToValue)) {
                if (otaCanCancel(progress)) {
                    TextButton(onClick = onCancel, shape = CircleShape) {
                        Text("Cancel Download", style = MaterialTheme.typography.labelLargeEmphasized)
                    }
                }
                TextButton(onClick = onDismiss, shape = CircleShape) {
                    Text("Close", style = MaterialTheme.typography.labelLargeEmphasized)
                }
            }
        },
    )
}

/** App version, protocol info, and GitHub repository dialog. */
@Composable
internal fun AboutDialog(
    appVersion: String,
    otaRepo: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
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
                    text = "v$appVersion • Scrcpy v3.1",
                    style = AppTheme.text.mono,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap)) {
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
                        text = "github.com/$otaRepo",
                        style = AppTheme.text.mono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/$otaRepo"))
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
            TextButton(onClick = onDismiss, shape = CircleShape) {
                Text("Close", style = MaterialTheme.typography.labelLargeEmphasized)
            }
        },
    )
}
