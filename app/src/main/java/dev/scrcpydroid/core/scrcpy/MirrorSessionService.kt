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
import dev.zax4r0.suite.ipc.SuiteBroadcaster
import dev.zax4r0.suite.ipc.SuiteContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MirrorSessionService : Service() {
    @Inject lateinit var session: MirrorSession

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var endpoint: String? = null
    private var holdRenewJob: Job? = null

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
            ACTION_STOP -> {
                stopSuiteHold()
                session.stop()
            }
            else -> publishForeground()
        }
        return START_NOT_STICKY
    }

    private fun publishForeground() {
        val type = if (Build.VERSION.SDK_INT >= 29) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        } else {
            0
        }
        ServiceCompat.startForeground(this, 42, notification(endpoint), type)
        startSuiteHold()
    }

    private fun startSuiteHold() {
        SuiteBroadcaster.acquireHold(
            this,
            SUITE_HOLD_ID,
            SuiteContract.HoldFlags.ACTIVE_STREAM,
            "Screen mirroring active",
        )
        holdRenewJob?.cancel()
        holdRenewJob = scope.launch {
            while (isActive) {
                delay(SuiteContract.RECOMMENDED_RENEW_INTERVAL_MS)
                SuiteBroadcaster.acquireHold(
                    this@MirrorSessionService,
                    SUITE_HOLD_ID,
                    SuiteContract.HoldFlags.ACTIVE_STREAM,
                    "Screen mirroring active",
                )
            }
        }
    }

    private fun stopSuiteHold() {
        holdRenewJob?.cancel()
        holdRenewJob = null
        SuiteBroadcaster.releaseHold(this, SUITE_HOLD_ID)
    }

    override fun onDestroy() {
        stopSuiteHold()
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
        private const val CHANNEL = "mirror_session"
        private const val ACTION_STOP = "dev.scrcpydroid.STOP_MIRROR_SESSION"
        private const val SUITE_HOLD_ID = "mirror-session"
    }
}
