package dev.scrcpydroid.ui.components

import android.content.Context
import android.os.Build
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun VideoSurface(
    modifier: Modifier = Modifier,
    preferredFps: Int = 0,
    onSurfaceAvailable: (Surface) -> Unit,
    onSurfaceDestroyed: () -> Unit
) {
    val refreshRate by rememberUpdatedState(preferredFps)
    val currentOnSurfaceAvailable by rememberUpdatedState(onSurfaceAvailable)
    val currentOnSurfaceDestroyed by rememberUpdatedState(onSurfaceDestroyed)

    AndroidView(
        modifier = modifier,
        update = { view -> view.requestRefreshRate(preferredFps) },
        factory = { context ->
            MirrorSurfaceView(context).apply {
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) {
                        clearRefreshRate()
                        requestRefreshRate(refreshRate)
                        currentOnSurfaceAvailable(holder.surface)
                    }

                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                        if (holder.surface.isValid) {
                            currentOnSurfaceAvailable(holder.surface)
                        }
                    }

                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                        clearRefreshRate()
                        currentOnSurfaceDestroyed()
                    }
                })

                if (holder.surface.isValid) {
                    requestRefreshRate(refreshRate)
                    currentOnSurfaceAvailable(holder.surface)
                }
            }
        }
    )
}


private class MirrorSurfaceView(context: Context) : SurfaceView(context) {
    private var lastRequest: Int? = null

    fun requestRefreshRate(fps: Int) {
        if (Build.VERSION.SDK_INT >= 30 && holder.surface.isValid && lastRequest != fps) {
            holder.surface.setFrameRate(fps.toFloat(), Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
            lastRequest = fps
        }
    }

    fun clearRefreshRate() {
        lastRequest = null
    }
}
