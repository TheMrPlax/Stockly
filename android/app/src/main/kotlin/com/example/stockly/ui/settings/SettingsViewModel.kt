package com.example.stockly.ui.settings

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import com.example.stockly.data.AppSettings
import com.example.stockly.data.ConnectionMode
import com.example.stockly.data.DeveloperModeUnlocker
import com.example.stockly.data.Esp32Probe
import com.example.stockly.data.LogEntry
import com.example.stockly.data.SensorSample
import com.example.stockly.data.ServerHealth
import com.example.stockly.data.SettingsStore
import com.example.stockly.data.SimulationState
import com.example.stockly.data.StocklyRepository
import com.example.stockly.notifications.NotificationKind
import com.example.stockly.notifications.StocklyNotificationHelper
import com.example.stockly.service.StocklyMonitorService
import kotlinx.coroutines.flow.StateFlow
import java.net.Inet4Address

data class AppInfo(val versionName: String, val versionCode: Long, val buildType: String, val androidVersion: String, val device: String)

/** Settings + Developer Mode state. Business logic stays in the repository / stores. */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SettingsStore.getInstance(application)
    private val repository = StocklyRepository.getInstance(application)
    private val notifications = StocklyNotificationHelper(application)
    private val unlocker = DeveloperModeUnlocker()

    val settings: StateFlow<AppSettings> = store.settings
    val simulation: StateFlow<SimulationState> = repository.simulation
    val logs: StateFlow<List<LogEntry>> = repository.logs
    val sensorSamples: StateFlow<List<SensorSample>> = repository.sensorSamples
    val lastMessageAt: StateFlow<Long?> = repository.lastMessageAt
    val serverHealth: StateFlow<ServerHealth?> = repository.serverHealth
    val esp32Probe: StateFlow<Esp32Probe?> = repository.esp32Probe
    val liveInventory = repository.liveInventory
    val liveConnectionState = repository.liveConnectionState

    val appInfo: AppInfo = readAppInfo(application)

    fun update(transform: (AppSettings) -> AppSettings) = store.update(transform)

    fun setDefaultThreshold(value: Int) = repository.updateThreshold(value)
    fun setConnectionMode(mode: ConnectionMode) = store.update { it.copy(connectionMode = mode) }
    fun setEsp32Host(host: String) = store.update { it.copy(esp32Host = host.trim()) }
    fun reconnect() = repository.reconnect()
    fun restoreDefaults() {
        store.restoreDefaults()
        repository.log("Config", "Settings restored to defaults")
    }

    /** Returns the message to show for this tap on the build number, or null. */
    fun onBuildNumberTapped(): String? {
        return when (val r = unlocker.tap(System.currentTimeMillis(), store.current.developerMode)) {
            is DeveloperModeUnlocker.Result.Progress ->
                if (r.remaining == 1) "1 more tap to enable Developer Mode" else "${r.remaining} more taps to enable Developer Mode"
            DeveloperModeUnlocker.Result.Unlocked -> {
                store.update { it.copy(developerMode = true) }
                repository.log("Dev", "Developer Mode enabled")
                "Developer Mode enabled"
            }
            DeveloperModeUnlocker.Result.AlreadyUnlocked -> "Developer Mode is already enabled"
            DeveloperModeUnlocker.Result.None -> null
        }
    }

    fun disableDeveloperMode() {
        repository.setSimulationEnabled(false)
        store.update { it.copy(developerMode = false) }
        repository.log("Dev", "Developer Mode disabled")
    }

    // ---- Diagnostics ---------------------------------------------------------------------------
    val monitoringServiceRunning: Boolean get() = StocklyMonitorService.isRunning
    fun refreshDiagnostics() {
        repository.fetchServerHealth()
        repository.probeEsp32Now()
    }
    fun clearLogs() = repository.clearLogs()

    fun deviceIpAddresses(): List<String> {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val props = cm.getLinkProperties(cm.activeNetwork) ?: return emptyList()
        return props.linkAddresses.mapNotNull { la ->
            (la.address as? Inet4Address)?.hostAddress?.let { "$it (${props.interfaceName ?: "active"})" }
        }
    }

    // ---- Simulation ----------------------------------------------------------------------------
    fun setSimulationEnabled(enabled: Boolean) = repository.setSimulationEnabled(enabled)
    fun updateSimulation(transform: (SimulationState) -> SimulationState) = repository.updateSimulation(transform)
    fun resetSimulation() = repository.resetSimulation()
    fun simulateLevel(level: String) = repository.updateSimulation { it.copy(quantity = it.quantityFor(level)) }
    fun simulateRestock() = repository.updateSimulation { it.copy(quantity = it.maxCapacity) }

    // ---- Notification tests (reuse the existing helper) ----------------------------------------
    fun testChannel(channelId: String) = notifications.sendTestNotificationForChannel(channelId)
    fun testCriticalAlert() = notifications.sendTestNotificationForChannel(StocklyNotificationHelper.CHANNEL_CRITICAL_ALERTS)
    fun previewUrgentSound() = notifications.previewSound(NotificationKind.CRITICAL)
    fun previewRestockSound() = notifications.previewSound(NotificationKind.RESTOCKED)
    fun testVibration() = notifications.testVibration()

    private fun readAppInfo(context: Context): AppInfo {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION") pm.getPackageInfo(context.packageName, 0)
        }
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return AppInfo(
            versionName = info.versionName ?: "—",
            versionCode = code,
            buildType = if (debuggable) "debug" else "release",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            device = "${Build.MANUFACTURER} ${Build.MODEL}",
        )
    }
}
