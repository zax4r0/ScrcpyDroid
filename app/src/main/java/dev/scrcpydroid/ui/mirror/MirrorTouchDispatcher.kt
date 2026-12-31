package dev.scrcpydroid.ui.mirror

import android.view.MotionEvent
import dev.scrcpydroid.core.scrcpy.ControlMessageWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.io.IOException

private data class TouchEventData(
    val action: Int,
    val pointerId: Long,
    val x: Int,
    val y: Int,
    val screenWidth: Int,
    val screenHeight: Int,
    val pressure: Float,
    val writer: ControlMessageWriter
)

/**
 * Serializes touch events onto a background IO coroutine and coalesces consecutive move samples
 * per pointer to avoid flooding the scrcpy control socket during fast drags.
 */
internal class MirrorTouchDispatcher(
    private val currentWriter: () -> ControlMessageWriter?,
    private val onConnectionFailure: (Throwable) -> Unit
) {
    private val touchEvents = ArrayDeque<TouchEventData>()
    private val touchAvailable = Channel<Unit>(Channel.CONFLATED)

    /**
     * Launches the single-threaded consumer loop bound to [scope].
     * Must be called once during ViewModel initialization.
     */
    fun start(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            for (signal in touchAvailable) {
                while (true) {
                    val touch = synchronized(touchEvents) { touchEvents.removeFirstOrNull() } ?: break
                    // Drop events queued against a superseded socket after reconnect.
                    if (touch.writer !== currentWriter()) continue
                    try {
                        touch.writer.injectTouchEvent(
                            action = touch.action,
                            pointerId = touch.pointerId,
                            x = touch.x,
                            y = touch.y,
                            screenWidth = touch.screenWidth,
                            screenHeight = touch.screenHeight,
                            pressure = touch.pressure
                        )
                    } catch (error: IOException) {
                        if (touch.writer === currentWriter()) onConnectionFailure(error)
                    }
                }
            }
        }
    }

    /**
     * Translates an Android [MotionEvent] action and queues it for transmission against the
     * current remote video dimensions.
     */
    fun enqueue(
        action: Int,
        pointerId: Long,
        x: Float,
        y: Float,
        pressure: Float,
        screenWidth: Int,
        screenHeight: Int
    ) {
        val scrcpyAction = when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> ControlMessageWriter.ACTION_DOWN
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> ControlMessageWriter.ACTION_UP
            MotionEvent.ACTION_MOVE -> ControlMessageWriter.ACTION_MOVE
            else -> return
        }

        val writer = currentWriter() ?: return
        val touch = TouchEventData(
            action = scrcpyAction,
            pointerId = pointerId,
            x = x.toInt().coerceIn(0, screenWidth),
            y = y.toInt().coerceIn(0, screenHeight),
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            pressure = if (scrcpyAction == ControlMessageWriter.ACTION_UP) 0f else pressure.coerceIn(0f, 1f),
            writer = writer
        )
        synchronized(touchEvents) {
            var replaced = false
            // Coalesce trailing move events for the same pointer without reordering across down/up boundaries.
            if (touch.action == ControlMessageWriter.ACTION_MOVE) {
                for (index in touchEvents.lastIndex downTo 0) {
                    val previous = touchEvents[index]
                    if (previous.action != ControlMessageWriter.ACTION_MOVE || previous.writer !== writer) break
                    if (previous.pointerId == touch.pointerId) {
                        touchEvents[index] = touch
                        replaced = true
                        break
                    }
                }
            }
            if (!replaced) touchEvents.addLast(touch)
        }
        touchAvailable.trySend(Unit)
    }
}
