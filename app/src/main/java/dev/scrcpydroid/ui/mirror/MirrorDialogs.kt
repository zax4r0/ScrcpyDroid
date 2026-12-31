package dev.scrcpydroid.ui.mirror

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import dev.scrcpydroid.ui.components.ExpressiveIconBadge

/** Confirmation dialog shown before ending an active mirroring session. */
@Composable
fun DisconnectSessionDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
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
                onClick = onConfirm,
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
            TextButton(onClick = onDismiss, shape = CircleShape) {
                Text("Cancel", style = MaterialTheme.typography.labelLargeEmphasized)
            }
        },
    )
}
