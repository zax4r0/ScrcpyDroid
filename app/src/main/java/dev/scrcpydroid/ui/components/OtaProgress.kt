package dev.scrcpydroid.ui.components

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.scrcpydroid.core.ota.DownloadProgress
import dev.scrcpydroid.ui.theme.AppTheme

internal fun otaActionLabel(progress: DownloadProgress?): String? = when (progress) {
    null -> "Download Update"
    is DownloadProgress.Failed -> "Retry Download"
    is DownloadProgress.Ready -> "Install Update"
    DownloadProgress.NeedsPermission -> "Allow Installs"
    is DownloadProgress.NeedsConfirmation -> "Confirm Install"
    else -> null
}

internal fun otaCanCancel(progress: DownloadProgress?): Boolean = when (progress) {
    DownloadProgress.Queued, is DownloadProgress.Downloading -> true
    else -> false
}

@Composable
internal fun OtaProgressContent(progress: DownloadProgress?) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (progress) {
            DownloadProgress.Queued -> {
                WavyBusyProgress()
                Text(
                    text = "Waiting to download…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is DownloadProgress.Downloading -> {
                val meter = progress.meter
                val fraction = meter.fraction
                if (fraction == null) {
                    WavyBusyProgress()
                } else {
                    WavyDownloadProgress(progress = fraction)
                }

                val downloaded = Formatter.formatFileSize(context, meter.downloaded)
                val total = meter.total?.let { Formatter.formatFileSize(context, it) }
                val bytes = if (total == null) {
                    "$downloaded downloaded"
                } else {
                    "$downloaded / $total • ${meter.percent}%"
                }
                Text(
                    text = if (progress.paused) "Paused • $bytes" else bytes,
                    style = AppTheme.text.mono,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            DownloadProgress.Verifying -> {
                WavyBusyProgress()
                Text(
                    text = "Verifying APK signature & checksum…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is DownloadProgress.Ready -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatusShape(status = ExpressiveStatus.Success, size = 22.dp)
                    Text(
                        text = progress.message ?: "Verified and ready to install.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            DownloadProgress.NeedsPermission -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatusShape(status = ExpressiveStatus.Warning, size = 22.dp)
                    Text(
                        text = "Allow ScrcpyDroid to install updates in Android Settings.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            DownloadProgress.Installing -> {
                WavyBusyProgress()
                Text(
                    text = "Installing update…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is DownloadProgress.NeedsConfirmation -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatusShape(status = ExpressiveStatus.Warning, size = 22.dp)
                    Text(
                        text = "Confirm installation in the Android prompt.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            DownloadProgress.Installed -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatusShape(status = ExpressiveStatus.Success, size = 22.dp)
                    Text(
                        text = "Update installed.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            is DownloadProgress.Failed -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatusShape(status = ExpressiveStatus.Error, size = 22.dp)
                    Text(
                        text = progress.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            null -> Unit
        }
    }
}
