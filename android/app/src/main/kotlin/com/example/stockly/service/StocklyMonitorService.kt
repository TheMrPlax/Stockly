package com.example.stockly.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.stockly.data.InventoryHub
import com.example.stockly.data.StocklyRepository
import com.example.stockly.notifications.StocklyNotificationHelper

/**
 * Foreground service (dataSync) that keeps the local Wi-Fi WebSocket connection alive
 * when the app is backgrounded or closed, ensuring stock threshold notifications arrive
 * without relying on cloud services or Firebase.
 */
class StocklyMonitorService : Service() {

    private lateinit var notificationHelper: StocklyNotificationHelper
    private lateinit var repository: StocklyRepository

    override fun onCreate() {
        super.onCreate()
        notificationHelper = StocklyNotificationHelper(this)
        repository = StocklyRepository.getInstance(this)
        // Starts inventory sync (live shelf → saved product) and stock alerts for manual products.
        InventoryHub.getInstance(this)
        isRunning = true
        repository.log("Service", "Monitoring service started")
    }

    override fun onDestroy() {
        isRunning = false
        repository.log("Service", "Monitoring service stopped", isError = true)
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val config = repository.serverConfig.value
        val notification = notificationHelper.buildMonitorNotification("Monitoring ${config.displayAddress}")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                StocklyNotificationHelper.MONITOR_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(StocklyNotificationHelper.MONITOR_NOTIFICATION_ID, notification)
        }

        repository.connect()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        /** True while the foreground monitor is alive in this process (diagnostics only). */
        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, StocklyMonitorService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
