package dev.scrcpydroid.ui.components

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.scrcpydroid.core.ota.DownloadProgress

internal fun otaActionLabel(progress: DownloadProgress?): String? = when (progress) {
    null -> "Download update"
    is DownloadProgress.Failed -> "Retry download"
    is DownloadProgress.Ready -> "Install update"
    DownloadProgress.NeedsPermission -> "Allow installs"
    is DownloadProgress.NeedsConfirmation -> "Confirm update"
    else -> null
}

internal fun otaCanCancel(progress: DownloadProgress?): Boolean = when (progress) {
    DownloadProgress.Queued, is DownloadProgress.Downloading -> true
    else -> false
}

@Composable
internal fun OtaProgressContent(progress: DownloadProgress?) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (progress) {
            DownloadProgress.Queued -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Waiting to download…", style = MaterialTheme.typography.bodySmall)
            }
            is DownloadProgress.Downloading -> {
                val meter = progress.meter
                val fraction = meter.fraction
                if (fraction == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())

                val downloaded = Formatter.formatFileSize(context, meter.downloaded)
                val total = meter.total?.let { Formatter.formatFileSize(context, it) }
                val bytes = if (total == null) "$downloaded downloaded"
                    else "$downloaded / $total · ${meter.percent}%"
                Text(
                    if (progress.paused) "Download paused. $bytes" else bytes,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            DownloadProgress.Verifying -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Verifying update…", style = MaterialTheme.typography.bodySmall)
            }
            is DownloadProgress.Ready -> Text(
                progress.message ?: "Download verified. Ready to install.",
                style = MaterialTheme.typography.bodySmall
            )
            DownloadProgress.NeedsPermission -> Text(
                "Allow ScrcpyDroid to install updates in Android Settings.",
                style = MaterialTheme.typography.bodySmall
            )
            DownloadProgress.Installing -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Installing update…", style = MaterialTheme.typography.bodySmall)
            }
            is DownloadProgress.NeedsConfirmation -> Text(
                "Android needs your confirmation to install.",
                style = MaterialTheme.typography.bodySmall
            )
            DownloadProgress.Installed -> Text("Update installed.", style = MaterialTheme.typography.bodySmall)
            is DownloadProgress.Failed -> Text(
                progress.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error
            )
            null -> Unit
        }
    }
}
