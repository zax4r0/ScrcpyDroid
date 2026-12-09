package dev.scrcpydroid.core.adb

import android.os.Build
import android.util.Log
import dadb.AdbStream
import dev.scrcpydroid.core.adb.usb.UsbAdbManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.runInterruptible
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
    private val pairingManager: AdbPairingManager,
    private val usb: UsbAdbManager
) {
    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private var dadb: DeviceAdb? = null
    val currentDadb: DeviceAdb? get() = dadb

    private var currentDeviceId: String = ""
    val deviceId: String get() = currentDeviceId
    var serial: String = ""
        private set

    suspend fun connect(host: String, port: Int, usbDeviceName: String? = null): Result<DeviceAdb> = withContext(Dispatchers.IO) {
        try {
            _connectionState.value = ConnectionState.Connecting
            disconnectInternal()

            val address = if (usbDeviceName == null) "$host:$port" else "USB target"
            val dadbInstance = if (usbDeviceName != null) {
                runInterruptible { usb.open(usbDeviceName) }
            } else connectNetwork(host, port)
            dadb = dadbInstance

            val deviceName = try {
                val shellResponse = runInterruptible { dadbInstance.shell("getprop ro.product.model") }
                shellResponse.output.trim().ifEmpty { address }
            } catch (error: CancellationException) {
                throw error
            } catch (_: IOException) {
                address
            }

            serial = readIdentity(dadbInstance, "getprop ro.serialno")
            val androidId = readIdentity(dadbInstance, "settings get secure android_id")
                .takeIf { it.matches(Regex("[0-9a-fA-F]{16}")) }.orEmpty()
            val devId = androidId.ifBlank { serial }
            currentDeviceId = devId

            _connectionState.value = ConnectionState.Connected(deviceName, devId)
            Result.success(dadbInstance)
        } catch (e: Exception) {
            disconnectInternal()
            if (e is CancellationException) throw e
            val errorMessage = e.message ?: "Failed to connect to $host:$port"
            _connectionState.value = ConnectionState.Error(errorMessage)
            Result.failure(e)
        }
    }

    private suspend fun connectNetwork(host: String, port: Int): DeviceAdb {
        val manager = pairingManager.newConnectionManager().apply {
            setApi(Build.VERSION.SDK_INT)
            setTimeout(5, TimeUnit.SECONDS)
            setThrowOnUnauthorised(true)
        }
        try {
            if (!runInterruptible { manager.connect(host, port) }) {
                throw IOException("ADB connection timed out")
            }
            Log.i("AdbConnection", "Negotiated ADB payload: ${manager.adbConnection?.maxData} bytes")
            return DeviceAdb(manager)
        } catch (error: Exception) {
            runCatching { manager.close() }
            throw error
        }
    }

    private suspend fun readIdentity(device: DeviceAdb, command: String): String {
        val response = try {
            runInterruptible { device.shell(command) }
        } catch (_: IOException) {
            return ""
        }
        return response.takeIf { it.exitCode == 0 }?.output?.trim()?.takeIf {
            it.isNotBlank() && it != "null" && it != "unknown" && it.none(Char::isWhitespace)
        }.orEmpty()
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
            runInterruptible {
                current.push(
                    source = source,
                    remotePath = remotePath,
                    mode = 420,
                    lastModifiedMs = System.currentTimeMillis()
                )
            }
        }
    }

    suspend fun executeShell(command: String): AdbStream = withContext(Dispatchers.IO) {
        val current = dadb ?: throw IllegalStateException("ADB connection not established")
        runInterruptible { current.open("shell:$command") }
    }

    suspend fun openStream(destination: String): AdbStream = withContext(Dispatchers.IO) {
        val current = dadb ?: throw IllegalStateException("ADB connection not established")
        runInterruptible { current.open(destination) }
    }
}
