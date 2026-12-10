package dev.scrcpydroid.core.ota

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class OtaInstallReceiver : BroadcastReceiver() {
    @Inject lateinit var installer: OtaInstaller

    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                installer.onInstallStatus(intent)
            } finally {
                result.finish()
            }
        }
    }
}
