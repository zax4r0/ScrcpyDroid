package dev.scrcpydroid.core.adb

import dadb.AdbShellResponse
import dadb.AdbStream
import dadb.AdbSyncStream
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import okio.Source
import okio.BufferedSource
import java.io.IOException
import okio.buffer
import okio.sink
import okio.source
import java.io.File

class DeviceAdb internal constructor(
    private val openStream: (String) -> AdbStream,
    private val closeTransport: () -> Unit
) : AutoCloseable {
    internal constructor(manager: AbsAdbConnectionManager) : this(
        { destination ->
            val connection = manager.adbConnection ?: throw IOException("ADB is disconnected")
            val stream = connection.open(destination)
            object : AdbStream {
                override val source = stream.openInputStream().source().buffer()
                override val sink = stream.openOutputStream().sink().buffer()
                override fun close() = stream.close()
            }
        },
        manager::close
    )

    fun open(destination: String): AdbStream = openStream(destination)

    fun shell(command: String): AdbShellResponse {
        val marker = "__scrcpydroid_exit__"
        val quoted = command.replace("'", "'\\''")
        return open("shell:sh -c '$quoted'; printf '\\n$marker%d\\n' \$?").use {
            readShellResponse(it.source, marker)
        }
    }

    fun push(file: File, path: String) {
        file.source().use { push(it, path, 420, file.lastModified()) }
    }

    fun push(source: Source, remotePath: String, mode: Int, lastModifiedMs: Long) {
        AdbSyncStream(open("sync:")).use {
            it.send(source, remotePath, mode, lastModifiedMs)
        }
    }

    override fun close() = closeTransport()
}


internal fun readShellResponse(source: BufferedSource, marker: String): AdbShellResponse {
    val lines = mutableListOf<String>()
    while (true) {
        val line = source.readUtf8Line() ?: throw IOException("ADB shell closed before returning an exit status")
        if (line.startsWith(marker)) {
            val exit = line.removePrefix(marker).toIntOrNull()
            if (exit != null) {
                // printf inserts a separator newline before the marker.
                return AdbShellResponse(lines.joinToString("\n"), "", exit)
            }
        }
        lines.add(line)
    }
}
