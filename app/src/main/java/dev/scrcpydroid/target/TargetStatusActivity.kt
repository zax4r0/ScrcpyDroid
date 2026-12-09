package dev.scrcpydroid.target

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.scrcpydroid.ui.theme.ScrcpyDroidTheme

class TargetStatusActivity : ComponentActivity() {
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startWatching()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ScrcpyDroidTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("ScrcpyDroid Target", style = MaterialTheme.typography.headlineMedium)
                        Text("Get a notification on this device when its Wi-Fi address changes. Keep Wireless Debugging enabled for mirroring.")
                        Button(onClick = {
                            if (Build.VERSION.SDK_INT >= 33 &&
                                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                startWatching()
                            }
                        }) { Text("Watch Wi-Fi changes") }
                        Button(onClick = { stopService(Intent(this@TargetStatusActivity, TargetStatusService::class.java)) }) {
                            Text("Stop watching")
                        }
                        Button(onClick = { startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }) {
                            Text("Open Developer Options")
                        }
                    }
                }
            }
        }
    }

    private fun startWatching() {
        ContextCompat.startForegroundService(this, Intent(this, TargetStatusService::class.java))
    }
}
