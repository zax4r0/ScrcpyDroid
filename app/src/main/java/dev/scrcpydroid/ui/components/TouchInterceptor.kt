package dev.scrcpydroid.ui.components

import android.view.MotionEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInteropFilter

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TouchInterceptor(
    modifier: Modifier = Modifier,
    onTouchEvent: (action: Int, pointerId: Long, x: Float, y: Float, pressure: Float) -> Unit,
    content: @Composable () -> Unit
) {
    val currentOnTouchEvent by rememberUpdatedState(onTouchEvent)

    Box(
        modifier = modifier.pointerInteropFilter { motionEvent ->
            val action = motionEvent.actionMasked
            fun forward(index: Int, pointerAction: Int) {
                currentOnTouchEvent(
                    pointerAction,
                    motionEvent.getPointerId(index).toLong(),
                    motionEvent.getX(index),
                    motionEvent.getY(index),
                    motionEvent.getPressure(index)
                )
            }
            when (action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN ->
                    forward(motionEvent.actionIndex, action)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                    forward(motionEvent.actionIndex, action)
                MotionEvent.ACTION_MOVE, MotionEvent.ACTION_CANCEL ->
                    for (index in 0 until motionEvent.pointerCount) forward(index, action)
                else -> return@pointerInteropFilter false
            }
            true
        }
    ) {
        content()
    }
}
