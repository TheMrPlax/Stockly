package com.example.stockly.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

enum class AppearanceMode(val label: String) { MIDNIGHT("Midnight"), GRAPHITE("Graphite") }

enum class MeasurementUnit(val label: String, val symbol: String) {
    GRAMS("Grams", "g"),
    KILOGRAMS("Kilograms", "kg"),
    OUNCES("Ounces", "oz"),
    POUNDS("Pounds", "lb");

    fun format(grams: Number): String {
        val g = grams.toDouble()
        return when (this) {
            GRAMS -> String.format(Locale.US, "%,d g", Math.round(g))
            KILOGRAMS -> String.format(Locale.US, "%.2f kg", g / 1000.0)
            OUNCES -> String.format(Locale.US, "%.1f oz", g / 28.349523125)
            POUNDS -> String.format(Locale.US, "%.2f lb", g / 453.59237)
        }
    }
}

/**
 * How the app obtains telemetry.
 * - AUTOMATIC: laptop server over Wi-Fi (WebSocket, auto-reconnect) and, if an ESP32 address is
 *   set, a periodic reachability probe of the ESP32 for diagnostics.
 * - SERVER: laptop server only.
 * - DIRECT: probe the ESP32 directly; the server link is closed. Streaming inventory directly
 *   from the ESP32 needs firmware support and is not available yet.
 */
enum class ConnectionMode(val label: String) { AUTOMATIC("Automatic"), SERVER("Server"), DIRECT("Direct") }

data class AppSettings(
    val appearance: AppearanceMode = AppearanceMode.MIDNIGHT,
    val glassEffects: Boolean = true,
    val reduceMotion: Boolean = false,
    val defaultThreshold: Int = 3,
    val measurementUnit: MeasurementUnit = MeasurementUnit.GRAMS,
    val connectionMode: ConnectionMode = ConnectionMode.AUTOMATIC,
    val esp32Host: String = "",
    val notificationsEnabled: Boolean = true,
    val lowStockAlerts: Boolean = true,
    val criticalAlerts: Boolean = true,
    val outOfStockAlerts: Boolean = true,
    val restockAlerts: Boolean = true,
    val connectionAlerts: Boolean = true,
    val alertSound: Boolean = true,
    val alertVibration: Boolean = true,
    val developerMode: Boolean = false,
)

/** SharedPreferences-backed settings (same file as [ServerConfigStore]); exposed as a StateFlow. */
class SettingsStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("stockly_prefs", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    val current: AppSettings get() = _settings.value

    fun update(transform: (AppSettings) -> AppSettings) {
        _settings.update { old -> transform(old).also { if (it != old) write(it) } }
    }

    /** Restores every preference except developer mode (so the user stays where they are). */
    fun restoreDefaults() = update { AppSettings(developerMode = it.developerMode) }

    private fun read(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            appearance = enumOr(prefs.getString(K_APPEARANCE, null), d.appearance),
            glassEffects = prefs.getBoolean(K_GLASS, d.glassEffects),
            reduceMotion = prefs.getBoolean(K_MOTION, d.reduceMotion),
            defaultThreshold = prefs.getInt(K_THRESHOLD, d.defaultThreshold),
            measurementUnit = enumOr(prefs.getString(K_UNIT, null), d.measurementUnit),
            connectionMode = enumOr(prefs.getString(K_CONN_MODE, null), d.connectionMode),
            esp32Host = prefs.getString(K_ESP32, d.esp32Host) ?: "",
            notificationsEnabled = prefs.getBoolean(K_NOTIF, d.notificationsEnabled),
            lowStockAlerts = prefs.getBoolean(K_LOW, d.lowStockAlerts),
            criticalAlerts = prefs.getBoolean(K_CRIT, d.criticalAlerts),
            outOfStockAlerts = prefs.getBoolean(K_OUT, d.outOfStockAlerts),
            restockAlerts = prefs.getBoolean(K_RESTOCK, d.restockAlerts),
            connectionAlerts = prefs.getBoolean(K_CONN_ALERT, d.connectionAlerts),
            alertSound = prefs.getBoolean(K_SOUND, d.alertSound),
            alertVibration = prefs.getBoolean(K_VIBRATE, d.alertVibration),
            developerMode = prefs.getBoolean(K_DEV, d.developerMode),
        )
    }

    private fun write(s: AppSettings) {
        prefs.edit()
            .putString(K_APPEARANCE, s.appearance.name)
            .putBoolean(K_GLASS, s.glassEffects)
            .putBoolean(K_MOTION, s.reduceMotion)
            .putInt(K_THRESHOLD, s.defaultThreshold)
            .putString(K_UNIT, s.measurementUnit.name)
            .putString(K_CONN_MODE, s.connectionMode.name)
            .putString(K_ESP32, s.esp32Host.trim())
            .putBoolean(K_NOTIF, s.notificationsEnabled)
            .putBoolean(K_LOW, s.lowStockAlerts)
            .putBoolean(K_CRIT, s.criticalAlerts)
            .putBoolean(K_OUT, s.outOfStockAlerts)
            .putBoolean(K_RESTOCK, s.restockAlerts)
            .putBoolean(K_CONN_ALERT, s.connectionAlerts)
            .putBoolean(K_SOUND, s.alertSound)
            .putBoolean(K_VIBRATE, s.alertVibration)
            .putBoolean(K_DEV, s.developerMode)
            .apply()
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        name?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: fallback

    companion object {
        private const val K_APPEARANCE = "appearance"
        private const val K_GLASS = "glass_effects"
        private const val K_MOTION = "reduce_motion"
        private const val K_THRESHOLD = "default_threshold"
        private const val K_UNIT = "measurement_unit"
        private const val K_CONN_MODE = "connection_mode"
        private const val K_ESP32 = "esp32_host"
        private const val K_NOTIF = "notifications_enabled"
        private const val K_LOW = "alert_low_stock"
        private const val K_CRIT = "alert_critical"
        private const val K_OUT = "alert_out_of_stock"
        private const val K_RESTOCK = "alert_restock"
        private const val K_CONN_ALERT = "alert_connection"
        private const val K_SOUND = "alert_sound"
        private const val K_VIBRATE = "alert_vibration"
        private const val K_DEV = "developer_mode"

        @Volatile private var instance: SettingsStore? = null

        fun getInstance(context: Context): SettingsStore =
            instance ?: synchronized(this) { instance ?: SettingsStore(context).also { instance = it } }
    }
}

/** Counts taps on the build number; unlocks developer mode on the 7th tap. Pure, unit-testable. */
class DeveloperModeUnlocker(private val requiredTaps: Int = 7, private val windowMillis: Long = 3_000L) {
    private var count = 0
    private var lastTapAt = 0L

    sealed interface Result {
        data object None : Result
        data class Progress(val remaining: Int) : Result
        data object Unlocked : Result
        data object AlreadyUnlocked : Result
    }

    fun tap(nowMillis: Long, alreadyUnlocked: Boolean): Result {
        if (alreadyUnlocked) return Result.AlreadyUnlocked
        count = if (nowMillis - lastTapAt > windowMillis) 1 else count + 1
        lastTapAt = nowMillis
        val remaining = requiredTaps - count
        return when {
            remaining <= 0 -> { count = 0; Result.Unlocked }
            count >= 3 -> Result.Progress(remaining)
            else -> Result.None
        }
    }
}
