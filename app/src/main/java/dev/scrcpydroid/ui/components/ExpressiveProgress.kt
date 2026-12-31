package dev.scrcpydroid.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.scrcpydroid.ui.theme.LocalReducedMotion
import dev.scrcpydroid.ui.theme.PolygonShape

/** Material 3 Expressive wavy progress bar for determinate downloads. Stops waving under reduced motion. */
@Composable
fun WavyDownloadProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.primaryContainer,
) {
    val reduced = LocalReducedMotion.current
    LinearWavyProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth(),
        color = color,
        trackColor = trackColor,
        waveSpeed = if (reduced) 0.dp else 20.dp,
    )
}

/** Material 3 Expressive indeterminate wavy progress bar. Flat when animations are disabled. */
@Composable
fun WavyBusyProgress(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.primaryContainer,
) {
    val reduced = LocalReducedMotion.current
    LinearWavyProgressIndicator(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        color = color,
        trackColor = trackColor,
        amplitude = if (reduced) 0f else 1f,
    )
}

/** Material 3 Expressive morphing polygon loading spinner (falls back to static cookie under reduced motion). */
@Composable
fun ExpressiveLoadingSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    if (LocalReducedMotion.current) {
        Box(
            modifier
                .size(size)
                .clip(PolygonShape(MaterialShapes.Cookie9Sided))
                .background(color)
        )
    } else {
        LoadingIndicator(
            modifier = modifier.size(size),
            color = color,
        )
    }
}
