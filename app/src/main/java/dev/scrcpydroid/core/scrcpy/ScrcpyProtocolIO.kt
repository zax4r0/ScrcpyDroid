package dev.scrcpydroid.core.scrcpy

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import okio.BufferedSource
import java.io.IOException

private const val TAG = "ScrcpyClient"

private const val CONTROL_TYPE_CLIPBOARD = 0
private const val CONTROL_TYPE_ACK_CLIPBOARD = 1
private const val CONTROL_TYPE_UHID_OUTPUT = 2
private const val MAX_CLIPBOARD_BYTES = 262_144

/**
 * Thrown when the connected ADB endpoint does not match the saved target device identity.
 */
internal class DeviceIdentityException(message: String) : IOException(message)

/**
 * Verifies that the connected ADB endpoint's [deviceId] and [serial] match the saved target
 * expectations before pushing or starting the scrcpy server.
 */
internal fun verifyDeviceIdentity(expectedId: String, expectedSerial: String, deviceId: String, serial: String) {
    if (expectedId.isBlank() && expectedSerial.isBlank()) return
    if (expectedId.isNotBlank() && (expectedId == deviceId || expectedId == serial)) return
    if (expectedSerial.isNotBlank() && expectedSerial == serial &&
        (deviceId == serial || expectedId == expectedSerial || expectedId.isBlank())
    ) return
    if (deviceId.isBlank() || (deviceId == serial && expectedSerial.isBlank())) {
        throw DeviceIdentityException("Could not verify this saved device. Try connecting again.")
    }
    throw DeviceIdentityException("The endpoint belongs to a different device")
}

/**
 * Builds the remote shell cleanup commands executed during disconnect.
 * Returns an empty list when no cleanup should run (for example, involuntary drops).
 */
internal fun buildDisconnectCleanupCommands(
    userRequested: Boolean,
    options: ScrcpyOptions?
): List<String> {
    if (!userRequested) return emptyList()
    val cmds = mutableListOf("settings put system accelerometer_rotation 1")
    if (options != null && (options.dndOnDisconnect || options.lockOnDisconnect)) {
        if (options.dndOnDisconnect) {
            cmds.add("cmd notification set_dnd none")
            cmds.add("for s in 0 1 2 3 4 5; do cmd media_session volume --stream \$s --set 0; done")
        }
        if (options.lockOnDisconnect) {
            cmds.add("input keyevent 223")
        }
    }
    return cmds
}

/**
 * Reads and dispatches a single device-to-client control message from [source].
 * Unknown or unused message types are skipped so stream framing stays aligned.
 */
internal suspend fun readControlMessage(
    source: BufferedSource,
    onClipboard: suspend (String) -> Unit
) {
    val type = source.readByte().toInt() and 0xFF
    when (type) {
        CONTROL_TYPE_CLIPBOARD -> {
            val length = source.readInt()
            if (length in 1..MAX_CLIPBOARD_BYTES) {
                val textBytes = source.readByteArray(length.toLong())
                val text = String(textBytes, Charsets.UTF_8)
                Log.d(TAG, "Received remote clipboard (${text.length} chars)")
                onClipboard(text)
            } else if (length > MAX_CLIPBOARD_BYTES) {
                // Skip oversized payloads to preserve framing without risking an OOM allocation.
                source.skip(length.toLong())
            }
        }
        CONTROL_TYPE_ACK_CLIPBOARD -> {
            source.readLong()
        }
        CONTROL_TYPE_UHID_OUTPUT -> {
            source.readShort()
            val length = source.readShort().toInt() and 0xFFFF
            source.skip(length.toLong())
        }
        else -> {
            Log.w(TAG, "Unknown control message type received: $type")
        }
    }
}

/**
 * Retries opening a socket stream while the freshly launched scrcpy server binds its listener.
 * Re-throws [CancellationException] immediately so cancelled connects tear down promptly.
 */
internal suspend fun <T> openStreamWithRetry(
    attempts: Int = 10,
    delayMs: Long = 200L,
    label: String = "Video",
    open: suspend () -> T
): T {
    var lastError: Exception? = null
    for (attempt in 1..attempts) {
        delay(delayMs)
        try {
            return open().also { Log.d(TAG, "$label stream opened on attempt $attempt") }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            lastError = e
        }
    }
    throw lastError ?: IOException("Failed to open $label stream to scrcpy server")
}

/**
 * Executes a best-effort teardown action, suppressing non-cancellation cleanup errors.
 */
internal inline fun runCleanupQuietly(action: () -> Unit) {
    try {
        action()
    } catch (_: Exception) {}
}

/**
 * Closes a nullable [AutoCloseable] stream quietly during disconnect teardown.
 */
internal fun closeQuietly(stream: AutoCloseable?) = runCleanupQuietly { stream?.close() }
