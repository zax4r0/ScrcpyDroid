package dev.scrcpydroid.core.adb

import dadb.AdbStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okio.source
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data class Connected(val deviceName: String, val deviceId: String = "") : ConnectionState
    data class Error(val message: String) : ConnectionState
}

@Singleton
class AdbConnectionManager @Inject constructor(
    private val pairingManager: AdbPairingManager
) {
    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private var dadb: DeviceAdb? = null
    val currentDadb: DeviceAdb? get() = dadb

    private var currentDeviceId: String = ""
    val deviceId: String get() = currentDeviceId
    var serial: String = ""
        private set

    suspend fun connect(host: String, port: Int): Result<DeviceAdb> = withContext(Dispatchers.IO) {
        try {
            _connectionState.value = ConnectionState.Connecting
            disconnectInternal()

            val manager = pairingManager.newConnectionManager().apply {
                setTimeout(5, TimeUnit.SECONDS)
                setThrowOnUnauthorised(true)
            }
            val dadbInstance = DeviceAdb(manager)
            dadb = dadbInstance
            if (!manager.connect(host, port)) throw IOException("ADB connection timed out")

            val deviceName = try {
                val shellResponse = dadbInstance.shell("getprop ro.product.model")
                shellResponse.output.trim().ifEmpty { "$host:$port" }
            } catch (_: Exception) {
                "$host:$port"
            }

            serial = readIdentity(dadbInstance, "getprop ro.serialno")
            val androidId = readIdentity(dadbInstance, "settings get secure android_id")
                .takeIf { it.matches(Regex("[0-9a-fA-F]{16}")) }.orEmpty()
            val devId = androidId.ifBlank { serial }
            currentDeviceId = devId

            _connectionState.value = ConnectionState.Connected(deviceName, devId)
            Result.success(dadbInstance)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val errorMessage = e.message ?: "Failed to connect to $host:$port"
            _connectionState.value = ConnectionState.Error(errorMessage)
            disconnectInternal()
            Result.failure(e)
        }
    }

    private fun readIdentity(device: DeviceAdb, command: String): String {
        return runCatching { device.shell(command) }.getOrNull()
            ?.takeIf { it.exitCode == 0 }
            ?.output?.trim()
            ?.takeIf { it.isNotBlank() && it != "null" && it != "unknown" && it.none(Char::isWhitespace) }
            .orEmpty()
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        disconnectInternal()
        _connectionState.value = ConnectionState.Disconnected
    }

    private fun disconnectInternal() {
        try {
            dadb?.close()
        } catch (_: Exception) {
        } finally {
            dadb = null
            serial = ""
            currentDeviceId = ""
        }
    }

    suspend fun pushFile(inputStream: InputStream, remotePath: String): Unit = withContext(Dispatchers.IO) {
        val current = dadb ?: throw IllegalStateException("ADB connection not established")
        inputStream.source().use { source ->
            current.push(
                source = source,
                remotePath = remotePath,
                mode = 420,
                lastModifiedMs = System.currentTimeMillis()
            )
        }
    }

    suspend fun executeShell(command: String): AdbStream = withContext(Dispatchers.IO) {
        val current = dadb ?: throw IllegalStateException("ADB connection not established")
        current.open("shell:$command")
    }

    suspend fun openStream(destination: String): AdbStream = withContext(Dispatchers.IO) {
        val current = dadb ?: throw IllegalStateException("ADB connection not established")
        current.open(destination)
    }
}
