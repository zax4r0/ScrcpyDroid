package dev.scrcpydroid.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import dev.scrcpydroid.ui.components.ExpressiveIconBadge
import dev.scrcpydroid.ui.components.ExpressiveStatus
import dev.scrcpydroid.ui.components.StatusShape
import dev.scrcpydroid.ui.theme.AppSpacing
import dev.scrcpydroid.ui.theme.AppTheme

/** Bottom sheet for connecting to or saving a device by explicit IP address and port. */
@Composable
internal fun DirectConnectSheet(
    isConnecting: Boolean,
    onConnect: (host: String, port: String, nickname: String) -> Unit,
    onSaveOnly: (host: String, port: String, nickname: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("5555") }
    var nickname by rememberSaveable { mutableStateOf("") }
    val canSubmit = host.trim().isNotBlank() && (port.trim().toIntOrNull() in 1..65535)

    ExpressiveSheet(onDismiss = onDismiss) {
        SheetHeader(
            icon = Icons.Rounded.AddLink,
            polygon = MaterialShapes.Cookie9Sided,
            title = "Direct Connection",
            subtitle = "Connect immediately or save for 1-tap access",
        )
        HostPortFields(
            host = host,
            port = port,
            portLabel = "Port",
            onHostChange = { host = it },
            onPortChange = { port = it.filter(Char::isDigit).take(5) },
            nextAction = ImeAction.Next,
        )
        OutlinedTextField(
            value = nickname,
            onValueChange = { nickname = it },
            label = { Text("Nickname (optional)") },
            placeholder = { Text("e.g. Pixel 9, Work Phone") },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            colors = sheetTextFieldColors(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                focusManager.clearFocus()
                if (canSubmit && !isConnecting) onConnect(host, port, nickname)
            }),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap),
        ) {
            OutlinedButton(
                onClick = { onSaveOnly(host, port, nickname) },
                enabled = canSubmit,
                shape = CircleShape,
                modifier = Modifier.weight(1f).heightIn(min = AppSpacing.TouchTargetMin),
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save Only", style = MaterialTheme.typography.labelLargeEmphasized)
            }
            Button(
                onClick = {
                    focusManager.clearFocus()
                    onConnect(host, port, nickname)
                },
                enabled = canSubmit && !isConnecting,
                shape = CircleShape,
                modifier = Modifier.weight(1.2f).heightIn(min = AppSpacing.TouchTargetMin),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("Connect", style = MaterialTheme.typography.labelLargeEmphasized)
            }
        }
    }
}

/** Bottom sheet for pairing with a target phone via Wireless Debugging 6-digit code. */
@Composable
internal fun WirelessPairingSheet(
    host: String,
    port: String,
    code: String,
    status: PairingStatus,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onPair: () -> Unit,
    onDismiss: () -> Unit,
) {
    val canPair = status !is PairingStatus.Pairing &&
        host.isNotBlank() &&
        (port.toIntOrNull() in 1..65535) &&
        code.length == 6

    ExpressiveSheet(onDismiss = onDismiss) {
        SheetHeader(
            icon = Icons.Rounded.Link,
            polygon = MaterialShapes.SoftBurst,
            title = "Wireless Pairing",
            subtitle = "Developer Options → Wireless Debugging → Pair with code",
        )
        HostPortFields(
            host = host,
            port = port,
            portLabel = "Pair Port",
            onHostChange = onHostChange,
            onPortChange = { onPortChange(it.filter(Char::isDigit).take(5)) },
            portWeight = 1.2f,
            nextAction = ImeAction.Next,
        )
        OutlinedTextField(
            value = code,
            onValueChange = onCodeChange,
            label = { Text("6-Digit Pairing Code") },
            textStyle = AppTheme.text.metric,
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            colors = sheetTextFieldColors(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        PairingStatusRow(status)
        Button(
            onClick = if (status is PairingStatus.Success) onDismiss else onPair,
            enabled = status is PairingStatus.Success || canPair,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppSpacing.TouchTargetMin),
        ) {
            Text(
                text = if (status is PairingStatus.Success) "Done" else "Pair Device",
                style = MaterialTheme.typography.labelLargeEmphasized,
            )
        }
    }
}

/** Shared modal bottom sheet container with Expressive top corners and safe-area padding. */
@Composable
internal fun ExpressiveSheet(
    onDismiss: () -> Unit,
    scrollable: Boolean = false,
    content: @Composable () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.ScreenHorizontalWide)
                .padding(bottom = AppSpacing.ScreenBottom),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.RowPaddingVertical),
        ) { content() }
    }
}

/** Shared modal sheet header featuring an expressive polygon icon badge. */
@Composable
internal fun SheetHeader(
    icon: ImageVector,
    polygon: RoundedPolygon,
    title: String,
    subtitle: String,
    active: Boolean = true,
    monoSubtitle: Boolean = false,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap)) {
        ExpressiveIconBadge(icon = icon, isActive = active, activePolygon = polygon, size = 44.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLargeEmphasized)
            Text(
                text = subtitle,
                style = if (monoSubtitle) AppTheme.text.mono else MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Shared host/port input row using monospace styling for network endpoints. */
@Composable
internal fun HostPortFields(
    host: String,
    port: String,
    portLabel: String,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    portWeight: Float = 1f,
    nextAction: ImeAction = ImeAction.Default,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap)) {
        OutlinedTextField(
            value = host,
            onValueChange = onHostChange,
            label = { Text("IP Address") },
            placeholder = { Text("192.168.1.42", style = AppTheme.text.mono) },
            textStyle = AppTheme.text.mono,
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            colors = sheetTextFieldColors(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = nextAction),
            modifier = Modifier.weight(2f),
        )
        OutlinedTextField(
            value = port,
            onValueChange = onPortChange,
            label = { Text(portLabel) },
            placeholder = { Text("5555", style = AppTheme.text.mono) },
            textStyle = AppTheme.text.mono,
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            colors = sheetTextFieldColors(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = nextAction),
            modifier = Modifier.weight(portWeight),
        )
    }
}

@Composable
private fun PairingStatusRow(status: PairingStatus) {
    when (status) {
        PairingStatus.Pairing -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap)) {
            StatusShape(status = ExpressiveStatus.Running, size = 24.dp)
            Text("Pairing with target device…", style = MaterialTheme.typography.bodySmall)
        }
        is PairingStatus.Success -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap)) {
            StatusShape(status = ExpressiveStatus.Success, size = 24.dp)
            Text(status.message, style = MaterialTheme.typography.bodySmall, color = AppTheme.status.success)
        }
        is PairingStatus.Error -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap)) {
            StatusShape(status = ExpressiveStatus.Error, size = 24.dp)
            Text(status.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        PairingStatus.Idle -> Unit
    }
}

@Composable
internal fun sheetTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
)
