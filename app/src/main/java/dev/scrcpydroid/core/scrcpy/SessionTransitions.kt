package dev.scrcpydroid.core.scrcpy

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Serializes operations that own the single ADB session. Call from the main dispatcher. */
internal class SessionTransitions(private val scope: CoroutineScope) {
    val lock = Mutex()
    private var opening: Job? = null
    private var shutdown: Job? = null
    val isOpening get() = opening?.isActive == true
    val isStopping get() = shutdown?.isActive == true

    suspend fun open(action: suspend () -> Unit) {
        val pendingShutdown = shutdown
        val request = scope.async(start = CoroutineStart.LAZY) {
            pendingShutdown?.join()
            lock.withLock { action() }
        }
        opening = request
        request.await()
    }

    fun stop(action: suspend () -> Unit) {
        if (isStopping) return
        opening?.cancel()
        val request = scope.launch(start = CoroutineStart.LAZY) {
            lock.withLock { action() }
        }
        shutdown = request
        request.start()
    }
}
