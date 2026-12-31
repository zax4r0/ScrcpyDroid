package dev.scrcpydroid.ui.theme

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset

/**
 * True when system animations are disabled (`Settings.Global.ANIMATOR_DURATION_SCALE == 0`).
 * Shape morphs, wavy progress animations, and slide transitions degrade gracefully to static
 * shapes or crisp crossfades.
 */
val LocalReducedMotion = compositionLocalOf { false }

private fun readAnimatorScale(context: Context): Float =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)

/** Tracks the system animator duration scale live while the app is open. */
@Composable
internal fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    var reduced by remember(context) { mutableStateOf(readAnimatorScale(context) == 0f) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = readAnimatorScale(context) == 0f
            }
        }
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        context.contentResolver.registerContentObserver(uri, false, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return reduced
}

/**
 * Material shared-axis X transition with expressive spring physics.
 * Automatically mirrors direction in RTL and degrades to a short crossfade under reduced motion.
 */
fun expressiveSharedAxisTransition(
    forward: Boolean,
    reducedMotion: Boolean,
    rtl: Boolean = false,
): ContentTransform {
    if (reducedMotion) {
        return fadeIn(tween(140)) togetherWith fadeOut(tween(140))
    }
    val sign = (if (forward) 1 else -1) * (if (rtl) -1 else 1)
    val slide = spring(
        dampingRatio = 0.9f,
        stiffness = Spring.StiffnessMediumLow,
        visibilityThreshold = IntOffset.VisibilityThreshold,
    )
    return (
        slideInHorizontally(slide) { width -> sign * width / 5 } +
            fadeIn(tween(durationMillis = 220, delayMillis = 70, easing = LinearOutSlowInEasing))
        ) togetherWith (
        slideOutHorizontally(slide) { width -> -sign * width / 5 } +
            fadeOut(tween(durationMillis = 90, easing = FastOutLinearInEasing))
        )
}
