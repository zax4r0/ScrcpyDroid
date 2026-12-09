package dev.scrcpydroid.target

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.IBinder
import androidx.core.app.NotificationCompat
import dev.scrcpydroid.R
import java.net.Inet4Address

class TargetStatusService : Service() {
    private val connectivity by lazy { getSystemService(ConnectivityManager::class.java) }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val addresses = mutableMapOf<Network, List<String>>()
    private var registered = false
    private var lastStatus = ""

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
            addresses[network] = properties.linkAddresses.mapNotNull {
                (it.address as? Inet4Address)?.takeUnless { address -> address.isLinkLocalAddress }?.hostAddress
            }
            showStatus()
        }

        override fun onLost(network: Network) {
            addresses.remove(network)
            showStatus()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, "Target Wi-Fi changes", NotificationManager.IMPORTANCE_DEFAULT)
        )
        if (!registered) {
            startForeground(ID, notification("Watching for Wi-Fi changes…", alert = false))
            connectivity.registerNetworkCallback(
                NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),
                callback
            )
            registered = true
        }
        return START_NOT_STICKY
    }

    private fun showStatus() {
        val ips = addresses.values.flatten().distinct().sorted()
        val status = if (ips.isEmpty()) "No Wi-Fi IPv4 address" else "Wi-Fi IP: ${ips.joinToString()}"
        if (status == lastStatus) return
        notifications.notify(ID, notification(status, alert = lastStatus.isNotEmpty()))
        lastStatus = status
    }

    private fun notification(status: String, alert: Boolean) = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle("ScrcpyDroid Target")
        .setContentText(status)
        .setSilent(!alert)
        .setOngoing(true)
        .setContentIntent(
            PendingIntent.getActivity(this, 0, Intent(this, TargetStatusActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        )
        .addAction(
            0, "Stop watching",
            PendingIntent.getService(
                this, 0, Intent(this, TargetStatusService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    override fun onDestroy() {
        if (registered) connectivity.unregisterNetworkCallback(callback)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL = "target_wifi"
        private const val ID = 43
        private const val STOP = "dev.scrcpydroid.STOP_TARGET_STATUS"
    }
}
