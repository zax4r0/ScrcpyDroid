package dev.scrcpydroid

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import dev.scrcpydroid.core.ota.OtaInstaller
import dev.scrcpydroid.data.SettingsRepository
import dev.scrcpydroid.navigation.AppNavHost
import dev.scrcpydroid.ui.theme.ScrcpyDroidTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var otaInstaller: OtaInstaller

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onResume() {
        super.onResume()
        otaInstaller.refreshPermission()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) {
            val preferences = getPreferences(MODE_PRIVATE)
            if (!preferences.getBoolean("asked_for_session_notifications", false) &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                preferences.edit().putBoolean("asked_for_session_notifications", true).apply()
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            val isDynamicColor by settingsRepository.isDynamicColor().collectAsStateWithLifecycle(initialValue = true)
            val themeMode by settingsRepository.getDarkThemeMode().collectAsStateWithLifecycle(initialValue = "system")
            val amoledBlack by settingsRepository.isAmoledBlack().collectAsStateWithLifecycle(initialValue = false)
            val darkTheme = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }

            ScrcpyDroidTheme(
                darkTheme = darkTheme,
                dynamicColor = isDynamicColor,
                amoledBlack = amoledBlack,
            ) {
                val navController = rememberNavController()
                AppNavHost(navController = navController)
            }
        }
    }
}
