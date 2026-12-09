package dev.scrcpydroid.core.scrcpy

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import dagger.hilt.android.AndroidEntryPoint
import dev.scrcpydroid.MainActivity
import dev.scrcpydroid.R
import dev.scrcpydroid.core.relay.HostMediaRelayManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MirrorSessionService : Service() {
    @Inject lateinit var session: MirrorSession

    @Inject lateinit var relay: HostMediaRelayManager
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var endpoint: String? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Mirroring session", NotificationManager.IMPORTANCE_LOW)
        )
        scope.launch {
            session.endpointChange.collect { address ->
                endpoint = address
                getSystemService(NotificationManager::class.java).notify(42, notification(endpoint))
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> session.stop()
            ACTION_TOGGLE_RELAY -> {
                if (relay.relayState.value.isStreaming) {
                    relay.stopRelay()
                    publishForeground(withRelay = false)
                } else {
                    try {
                        publishForeground(withRelay = true)
                        relay.startRelay()
                    } catch (error: SecurityException) {
                        relay.reportError("Open ScrcpyDroid and grant camera and microphone access to start the relay")
                    }
                }
            }
            else -> publishForeground(withRelay = relay.relayState.value.isStreaming)
        }
        return START_NOT_STICKY
    }

    private fun publishForeground(withRelay: Boolean) {
        var type = 0
        if (Build.VERSION.SDK_INT >= 29) type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        if (withRelay && Build.VERSION.SDK_INT >= 30) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        ServiceCompat.startForeground(this, 42, notification(endpoint), type)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(endpoint: String?): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, MirrorSessionService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("ScrcpyDroid mirroring session")
            .setContentText(endpoint?.let { "Target moved to $it" } ?: "Connection stays active when you switch apps")
            .setContentIntent(open)
            .addAction(0, "Disconnect", stop)
            .setOngoing(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_TOGGLE_RELAY = "dev.scrcpydroid.TOGGLE_RELAY"
        private const val CHANNEL = "mirror_session"
        private const val ACTION_STOP = "dev.scrcpydroid.STOP_MIRROR_SESSION"
    }
}
