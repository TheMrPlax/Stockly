package com.example.stockly

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stockly.data.AppearanceMode
import com.example.stockly.data.SettingsStore
import com.example.stockly.notifications.StocklyNotificationHelper
import com.example.stockly.service.StocklyMonitorService
import com.example.stockly.ui.main.MainScreen
import com.example.stockly.ui.theme.GraphiteColors
import com.example.stockly.ui.theme.MidnightColors
import com.example.stockly.ui.theme.StocklyTheme

class MainActivity : ComponentActivity() {

    /** True when the system animator duration scale is 0 (Settings → Accessibility → Remove animations). */
    private var systemAnimationsOff by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        systemAnimationsOff = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        StocklyMonitorService.start(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        StocklyNotificationHelper(this).ensureChannels()
        ensureNotificationPermissionAndStartService()

        enableEdgeToEdge()
        val settingsStore = SettingsStore.getInstance(this)
        setContent {
            val settings by settingsStore.settings.collectAsStateWithLifecycle()
            StocklyTheme(
                colors = if (settings.appearance == AppearanceMode.GRAPHITE) GraphiteColors else MidnightColors,
                glassEnabled = settings.glassEffects,
                // Android's "Remove animations" also counts as reduce motion.
                reduceMotion = settings.reduceMotion || systemAnimationsOff,
            ) {
                MainScreen()
            }
        }
    }

    private fun ensureNotificationPermissionAndStartService() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                StocklyMonitorService.start(this)
            } else {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            StocklyMonitorService.start(this)
        }
    }
}
