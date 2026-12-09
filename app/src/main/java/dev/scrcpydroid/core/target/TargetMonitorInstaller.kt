package dev.scrcpydroid.core.target

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.scrcpydroid.core.adb.DeviceAdb
import okio.source
import java.io.IOException
import javax.inject.Inject

class TargetMonitorInstaller @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun ensureRunning(adb: DeviceAdb) {
        val installed = adb.shell("pm path $PACKAGE").output.lineSequence().any { it.startsWith("package:") }
        if (!installed) install(adb)

        val start = adb.shell("am start-foreground-service -n $PACKAGE/.TargetStatusService")
        if (start.exitCode != 0 || start.output.contains("Error")) {
            throw IOException("Target monitor could not start")
        }
    }

    private fun install(adb: DeviceAdb) {
        // Use a unique staging file so another session can't overwrite the APK mid-install.
        val directory = adb.shell("mktemp -d /data/local/tmp/scrcpydroid-target.XXXXXXXX").output.trim()
        if (!STAGING_DIRECTORY.matches(directory)) throw IOException("Target monitor staging failed")
        val path = "$directory/monitor.apk"
        try {
            context.assets.open("target-monitor.apk").source().use { source ->
                adb.push(source, path, 420, System.currentTimeMillis())
            }
            val result = adb.shell("pm install -g ${quote(path)}")
            if (result.exitCode != 0 || result.output.lineSequence().none { it.trim() == "Success" }) {
                throw IOException("Target rejected the monitor installation")
            }
        } finally {
            runCatching { adb.shell("rm -- ${quote(path)}; rmdir -- ${quote(directory)}") }
        }
    }

    private fun quote(path: String): String = "'$path'"

    private companion object {
        const val PACKAGE = "dev.scrcpydroid.target"
        val STAGING_DIRECTORY = Regex("/data/local/tmp/scrcpydroid-target\\.[A-Za-z0-9]{8}")
    }
}
