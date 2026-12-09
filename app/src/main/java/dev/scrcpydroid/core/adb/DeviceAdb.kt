package dev.scrcpydroid.core.adb

import dadb.AdbShellResponse
import dadb.AdbStream
import dadb.AdbSyncStream
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import okio.Source
import okio.buffer
import okio.sink
import okio.source
import java.io.File

class DeviceAdb internal constructor(private val manager: AbsAdbConnectionManager) : AutoCloseable {
    fun open(destination: String): AdbStream {
        val connection = manager.adbConnection ?: throw java.io.IOException("ADB is disconnected")
        val stream = connection.open(destination)
        return object : AdbStream {
            override val source = stream.openInputStream().source().buffer()
            override val sink = stream.openOutputStream().sink().buffer()
            override fun close() = stream.close()
        }
    }

    fun shell(command: String): AdbShellResponse {
        val marker = "__scrcpydroid_exit__"
        val quoted = command.replace("'", "'\\''")
        val output = open("shell:sh -c '$quoted'; printf '\\n$marker%d\\n' \$?").use {
            it.source.readUtf8()
        }
        val exit = output.lastIndexOf("\n$marker")
        return if (exit < 0) AdbShellResponse(output, "", -1)
        else AdbShellResponse(output.substring(0, exit), "", output.substring(exit + marker.length + 1).trim().toIntOrNull() ?: -1)
    }

    fun push(file: File, path: String) {
        file.source().use { push(it, path, 420, file.lastModified()) }
    }

    fun push(source: Source, remotePath: String, mode: Int, lastModifiedMs: Long) {
        AdbSyncStream(open("sync:")).use {
            it.send(source, remotePath, mode, lastModifiedMs)
        }
    }

    override fun close() {
        manager.adbConnection?.close()
        manager.close()
    }
}
