package dev.scrcpydroid.core.adb.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.scrcpydroid.core.adb.AdbKeyManager
import dev.scrcpydroid.core.adb.DeviceAdb
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class UsbTarget(val deviceName: String, val label: String)

@Singleton
class UsbAdbManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keys: AdbKeyManager
) {
    private val manager = context.getSystemService(UsbManager::class.java)
    private val _targets = MutableStateFlow<List<UsbTarget>>(emptyList())
    val targets = _targets.asStateFlow()

    init {
        val changes = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh()
        }
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(context, changes, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        refresh()
    }

    fun refresh() {
        _targets.value = manager?.deviceList?.values.orEmpty()
            .filter { adbEndpoints(it) != null }
            .sortedBy { it.deviceName }
            .map { UsbTarget(it.deviceName, it.productName?.trim()?.takeIf(String::isNotEmpty) ?: "Android device") }
    }

    fun isAttached(name: String): Boolean = manager?.deviceList?.containsKey(name) == true

    fun serial(name: String): String? {
        val device = manager?.deviceList?.get(name) ?: return null
        return runCatching { device.serialNumber }.getOrNull()
    }

    suspend fun requestPermission(name: String) {
        val usb = manager ?: throw IOException("This phone does not support USB host mode")
        val device = usb.deviceList[name] ?: throw IOException("USB cable disconnected")
        if (usb.hasPermission(device)) return

        val action = "${context.packageName}.USB_PERMISSION.${UUID.randomUUID()}"
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(action).setPackage(context.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT
        )
        val granted = withTimeoutOrNull(60_000) {
            suspendCancellableCoroutine { continuation ->
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        if (intent.action != action) return
                        runCatching { context.unregisterReceiver(this) }
                        continuation.resume(usb.deviceList[name]?.let(usb::hasPermission) == true)
                    }
                }
                ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
                continuation.invokeOnCancellation {
                    intent.cancel()
                    runCatching { context.unregisterReceiver(receiver) }
                }
                try {
                    usb.requestPermission(device, intent)
                } catch (error: Exception) {
                    intent.cancel()
                    runCatching { context.unregisterReceiver(receiver) }
                    continuation.resumeWithException(error)
                }
            }
        }
        if (granted != true) throw IOException("USB access was not granted on this phone")
    }

    fun open(name: String): DeviceAdb {
        val usb = manager ?: throw IOException("This phone does not support USB host mode")
        val device = usb.deviceList[name] ?: throw IOException("USB cable disconnected")
        if (!usb.hasPermission(device)) throw IOException("Grant USB access from the Connect screen")
        val endpoints = adbEndpoints(device) ?: throw IOException("Enable USB debugging on the target phone")
        val connection = usb.openDevice(device) ?: throw IOException("Could not open the USB device")
        if (!connection.claimInterface(endpoints.intf, true)) {
            connection.close()
            throw IOException("Could not claim the target’s USB Debugging interface")
        }
        val socket = UsbAdbSocket(connection, endpoints) { isAttached(name) }
        try {
            val adb = UsbAdbConnection(socket, keys.getOrCreateKeyPair())
            socket.authorized = true
            return DeviceAdb(adb::open) {
                socket.close()
                adb.close()
            }
        } catch (error: Exception) {
            socket.close()
            if (error is SocketTimeoutException) {
                throw IOException("Allow USB debugging on the target phone, then try again", error)
            }
            throw error
        }
    }
}

private data class AdbEndpoints(val intf: UsbInterface, val input: UsbEndpoint, val output: UsbEndpoint)

private fun adbEndpoints(device: UsbDevice): AdbEndpoints? {
    for (index in 0 until device.interfaceCount) {
        val intf = device.getInterface(index)
        if (intf.interfaceClass != 0xff || intf.interfaceSubclass != 0x42 || intf.interfaceProtocol != 1) continue
        val bulk = (0 until intf.endpointCount).map(intf::getEndpoint)
            .filter { it.type == UsbConstants.USB_ENDPOINT_XFER_BULK }
        val input = bulk.firstOrNull { it.direction == UsbConstants.USB_DIR_IN } ?: continue
        val output = bulk.firstOrNull { it.direction == UsbConstants.USB_DIR_OUT && it.maxPacketSize > 0 } ?: continue
        return AdbEndpoints(intf, input, output)
    }
    return null
}

private class UsbAdbSocket(
    private val device: UsbDeviceConnection,
    private val endpoints: AdbEndpoints,
    private val attached: () -> Boolean
) : Socket() {
    private val closed = AtomicBoolean(false)
    private val authorizationDeadline = System.nanoTime() + 45_000_000_000L
    @Volatile var authorized = false

    private val bulk = object : AdbUsbBulk {
        override val maxOutputPacketSize = endpoints.output.maxPacketSize

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            while (!closed.get()) {
                if (Thread.currentThread().isInterrupted) throw IOException("USB read cancelled")
                if (!authorized && System.nanoTime() >= authorizationDeadline) throw SocketTimeoutException()
                val count = device.bulkTransfer(endpoints.input, buffer, offset, length, 300)
                if (count > 0) return count
                if (!attached()) return -1
            }
            return -1
        }

        override fun write(buffer: ByteArray, offset: Int, length: Int): Int {
            if (closed.get()) throw IOException("USB cable disconnected")
            return device.bulkTransfer(endpoints.output, buffer, offset, length, 2_000)
        }
    }
    private val input = AdbUsbInput(bulk)
    private val output = AdbUsbOutput(bulk)
    override fun getInputStream() = input
    override fun getOutputStream() = output
    override fun isClosed() = closed.get()
    override fun close() {
        if (closed.compareAndSet(false, true)) {
            try {
                device.releaseInterface(endpoints.intf)
            } finally {
                device.close()
            }
        }
    }
}
