package dev.scrcpydroid.core.scrcpy

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SessionTransitionsTest {
    @Test fun reconnectPressedDuringDisconnectRunsAfterCleanup() = runBlocking {
        val transitions = SessionTransitions(this)
        val cleanupStarted = CompletableDeferred<Unit>()
        val finishCleanup = CompletableDeferred<Unit>()
        val events = mutableListOf<String>()
        transitions.stop {
            cleanupStarted.complete(Unit)
            finishCleanup.await()
            events.add("disconnected")
        }
        cleanupStarted.await()

        val reconnect = async {
            transitions.open { events.add("reconnected") }
        }
        yield()
        assertFalse(reconnect.isCompleted)
        finishCleanup.complete(Unit)
        reconnect.await()

        assertEquals(listOf("disconnected", "reconnected"), events)
    }
}
