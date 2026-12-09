package dev.scrcpydroid.core.adb

import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class ShellResponseTest {
    @Test fun consumesTheExitMarkerWithoutWaitingForStreamClose() {
        val source = Buffer().writeUtf8("0123456789abcdef\n\n__exit__0\nunread")
        val response = readShellResponse(source, "__exit__")
        assertEquals("0123456789abcdef\n", response.output)
        assertEquals(0, response.exitCode)
        assertEquals("unread", source.readUtf8())
    }

    @Test(expected = IOException::class)
    fun rejectsTruncatedShellOutput() {
        readShellResponse(Buffer().writeUtf8("0123456789abc"), "__exit__")
    }
}
