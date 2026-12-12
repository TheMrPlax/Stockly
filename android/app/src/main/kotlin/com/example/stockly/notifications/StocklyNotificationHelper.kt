package com.example.stockly.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.stockly.MainActivity
import com.example.stockly.R
import com.example.stockly.data.AppSettings
import com.example.stockly.data.SettingsStore

data class ChannelStatus(
    val channelId: String,
    val name: String,
    val importance: Int,
    val isEnabled: Boolean,
    val hasSound: Boolean,
    val soundUri: String?,
    val vibrationEnabled: Boolean,
)

data class NotificationDiagnostics(
    val postNotificationsGranted: Boolean,
    val appNotificationsEnabled: Boolean,
    val channels: List<ChannelStatus>,
)

class StocklyNotificationHelper(private val context: Context) {

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Remove legacy single-channel ID if present from earlier builds
            if (manager.getNotificationChannel(LEGACY_CHANNEL_ALERTS) != null) {
                manager.deleteNotificationChannel(LEGACY_CHANNEL_ALERTS)
            }

            val notificationAudio = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build()

            val generalChannel = NotificationChannel(
                CHANNEL_GENERAL,
                "Stockly — General",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Restock confirmations and general inventory updates"
                setSound(restockSoundUri(), notificationAudio)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
            }

            val lowStockChannel = NotificationChannel(
                CHANNEL_LOW_STOCK,
                "Stockly — Low Stock",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when inventory falls below the reorder threshold"
                setSound(defaultNotificationSoundUri(), notificationAudio)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
            }

            val criticalChannel = NotificationChannel(
                CHANNEL_CRITICAL_ALERTS,
                "Stockly — Critical Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Urgent alerts for critical stock and out-of-stock events"
                setSound(urgentSoundUri(), notificationAudio)
                enableVibration(true)
                vibrationPattern = CRITICAL_VIBRATION_PATTERN
                enableLights(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
            }

            val systemChannel = NotificationChannel(
                CHANNEL_SYSTEM_ALERTS,
                "Stockly — System Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Server connection and system status alerts"
                setSound(defaultNotificationSoundUri(), notificationAudio)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
            }

            val monitorChannel = NotificationChannel(
                CHANNEL_MONITOR,
                "Stockly Background Monitor",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps local Wi-Fi connection alive for real-time stock alerts"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }

            manager.createNotificationChannels(
                listOf(
                    generalChannel,
                    lowStockChannel,
                    criticalChannel,
                    systemChannel,
                    monitorChannel,
                )
            )
        }
    }

    fun buildMonitorNotification(statusText: String): Notification {
        ensureChannels()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Stockly Monitor Active")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun updateMonitorNotification(statusText: String) {
        if (!hasNotificationPermission()) return
        val manager = NotificationManagerCompat.from(context)
        manager.notify(MONITOR_NOTIFICATION_ID, buildMonitorNotification(statusText))
    }

    /**
     * Posts an alert. User preferences (Settings → Notifications & Sound) decide whether the alert
     * category is enabled; [force] bypasses the category toggles for explicit tests.
     * With sound and vibration both enabled (default) the channel behaviour is unchanged. If the
     * user turned either off, the notification is posted silently and the enabled part (custom
     * sound or vibration pattern) is played by the app, so the preference works on every API level.
     */
    fun showAlert(notification: PendingNotification, force: Boolean = false) {
        if (!hasNotificationPermission() || !areNotificationsEnabled()) return
        val prefs = SettingsStore.getInstance(context).current
        if (!force && !isAlertAllowed(notification.kind, prefs)) return
        ensureChannels()

        val spec = specForKind(notification.kind)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notification.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, spec.channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(notification.title)
            .setContentText(notification.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notification.message))
            .setPriority(spec.priority)
            .setSound(spec.soundUri)
            .setSilent(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (spec.vibrationPattern != null) {
            builder.setVibrate(spec.vibrationPattern)
        }

        val customFeedback = !(prefs.alertSound && prefs.alertVibration)
        if (customFeedback) {
            builder.setSilent(true)
        }

        NotificationManagerCompat.from(context).notify(notification.id, builder.build())

        if (customFeedback) {
            if (prefs.alertSound) playSound(spec.soundUri)
            if (prefs.alertVibration) vibrate(spec.vibrationPattern ?: DEFAULT_VIBRATION_PATTERN)
        }
    }

    private fun isAlertAllowed(kind: NotificationKind, prefs: AppSettings): Boolean {
        if (!prefs.notificationsEnabled) return false
        return when (kind) {
            NotificationKind.LOW_STOCK -> prefs.lowStockAlerts
            NotificationKind.CRITICAL -> prefs.criticalAlerts
            NotificationKind.OUT_OF_STOCK -> prefs.outOfStockAlerts
            NotificationKind.RESTOCKED -> prefs.restockAlerts
            NotificationKind.SERVER_DISCONNECTED -> prefs.connectionAlerts
        }
    }

    /** Plays one of Stockly's alert sounds without posting a notification (developer tools). */
    fun previewSound(kind: NotificationKind) = playSound(specForKind(kind).soundUri)

    /** Runs the critical-alert vibration pattern (developer tools). */
    fun testVibration() = vibrate(CRITICAL_VIBRATION_PATTERN)

    private fun playSound(uri: Uri) {
        runCatching {
            RingtoneManager.getRingtone(context, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .build()
                play()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrate(pattern: LongArray) {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator == null || !vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } else {
            vibrator.vibrate(pattern, -1)
        }
    }

    fun sendTestNotificationForChannel(channelId: String) {
        val pending = when (channelId) {
            CHANNEL_GENERAL -> PendingNotification(
                id = TEST_ID_GENERAL,
                title = "Test: Stockly — General",
                message = "Inventory restocked confirmation sound test.",
                kind = NotificationKind.RESTOCKED,
            )
            CHANNEL_LOW_STOCK -> PendingNotification(
                id = TEST_ID_LOW_STOCK,
                title = "Test: Stockly — Low Stock",
                message = "Low stock default Android notification sound test.",
                kind = NotificationKind.LOW_STOCK,
            )
            CHANNEL_CRITICAL_ALERTS -> PendingNotification(
                id = TEST_ID_CRITICAL,
                title = "Test: Stockly — Critical Alerts",
                message = "Out of stock / critical urgent alert sound & vibration test.",
                kind = NotificationKind.OUT_OF_STOCK,
            )
            CHANNEL_SYSTEM_ALERTS -> PendingNotification(
                id = TEST_ID_SYSTEM,
                title = "Test: Stockly — System Alerts",
                message = "Server disconnected notification sound test.",
                kind = NotificationKind.SERVER_DISCONNECTED,
            )
            else -> return
        }
        showAlert(pending, force = true)
    }

    fun getDiagnostics(): NotificationDiagnostics {
        ensureChannels()
        val permGranted = hasNotificationPermission()
        val appEnabled = areNotificationsEnabled()

        val channels = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ALERT_CHANNEL_IDS.mapNotNull { id ->
                manager.getNotificationChannel(id)?.let { ch ->
                    ChannelStatus(
                        channelId = ch.id,
                        name = ch.name.toString(),
                        importance = ch.importance,
                        isEnabled = ch.importance != NotificationManager.IMPORTANCE_NONE,
                        hasSound = ch.sound != null,
                        soundUri = ch.sound?.toString(),
                        vibrationEnabled = ch.shouldVibrate(),
                    )
                }
            }
        } else {
            listOf(
                ChannelStatus(CHANNEL_GENERAL, "Stockly — General", 3, true, true, restockSoundUri().toString(), false),
                ChannelStatus(CHANNEL_LOW_STOCK, "Stockly — Low Stock", 3, true, true, defaultNotificationSoundUri().toString(), true),
                ChannelStatus(CHANNEL_CRITICAL_ALERTS, "Stockly — Critical Alerts", 4, true, true, urgentSoundUri().toString(), true),
                ChannelStatus(CHANNEL_SYSTEM_ALERTS, "Stockly — System Alerts", 4, true, true, defaultNotificationSoundUri().toString(), true),
            )
        }

        return NotificationDiagnostics(
            postNotificationsGranted = permGranted,
            appNotificationsEnabled = appEnabled,
            channels = channels,
        )
    }

    fun openAppNotificationSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun openChannelSettings(channelId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } else {
            openAppNotificationSettings()
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun areNotificationsEnabled(): Boolean {
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun specForKind(kind: NotificationKind): NotificationSpec {
        return when (kind) {
            NotificationKind.RESTOCKED -> NotificationSpec(
                channelId = CHANNEL_GENERAL,
                soundUri = restockSoundUri(),
                priority = NotificationCompat.PRIORITY_DEFAULT,
                vibrationPattern = null,
            )
            NotificationKind.LOW_STOCK -> NotificationSpec(
                channelId = CHANNEL_LOW_STOCK,
                soundUri = defaultNotificationSoundUri(),
                priority = NotificationCompat.PRIORITY_DEFAULT,
                vibrationPattern = null,
            )
            NotificationKind.CRITICAL, NotificationKind.OUT_OF_STOCK -> NotificationSpec(
                channelId = CHANNEL_CRITICAL_ALERTS,
                soundUri = urgentSoundUri(),
                priority = NotificationCompat.PRIORITY_HIGH,
                vibrationPattern = CRITICAL_VIBRATION_PATTERN,
            )
            NotificationKind.SERVER_DISCONNECTED -> NotificationSpec(
                channelId = CHANNEL_SYSTEM_ALERTS,
                soundUri = defaultNotificationSoundUri(),
                priority = NotificationCompat.PRIORITY_HIGH,
                vibrationPattern = null,
            )
        }
    }

    private fun defaultNotificationSoundUri(): Uri {
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: Settings.System.DEFAULT_NOTIFICATION_URI
    }

    private fun urgentSoundUri(): Uri {
        return Uri.parse("android.resource://${context.packageName}/${R.raw.stockly_urgent_alert}")
    }

    private fun restockSoundUri(): Uri {
        return Uri.parse("android.resource://${context.packageName}/${R.raw.stockly_restock_chime}")
    }

    private data class NotificationSpec(
        val channelId: String,
        val soundUri: Uri,
        val priority: Int,
        val vibrationPattern: LongArray?,
    )

    companion object {
        private const val LEGACY_CHANNEL_ALERTS = "stockly_alerts"

        const val CHANNEL_GENERAL = "stockly_general"
        const val CHANNEL_LOW_STOCK = "stockly_low_stock"
        const val CHANNEL_CRITICAL_ALERTS = "stockly_critical_alerts"
        const val CHANNEL_SYSTEM_ALERTS = "stockly_system_alerts"
        const val CHANNEL_MONITOR = "stockly_monitor_service"

        val ALERT_CHANNEL_IDS = listOf(
            CHANNEL_GENERAL,
            CHANNEL_LOW_STOCK,
            CHANNEL_CRITICAL_ALERTS,
            CHANNEL_SYSTEM_ALERTS,
        )

        val CRITICAL_VIBRATION_PATTERN = longArrayOf(0L, 300L, 150L, 300L, 150L, 450L)
        private val DEFAULT_VIBRATION_PATTERN = longArrayOf(0L, 250L)

        const val MONITOR_NOTIFICATION_ID = 9001
        const val TEST_ID_GENERAL = 2001
        const val TEST_ID_LOW_STOCK = 2002
        const val TEST_ID_CRITICAL = 2003
        const val TEST_ID_SYSTEM = 2004
    }
}
