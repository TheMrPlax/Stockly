package com.example.stockly.ui.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.stockly.data.ActivityEntry
import com.example.stockly.data.AppSettings
import com.example.stockly.data.InventoryHub
import com.example.stockly.data.InventorySnapshot
import com.example.stockly.data.ConnectionState
import com.example.stockly.data.SettingsStore
import com.example.stockly.data.SimulationState
import com.example.stockly.data.InventoryState
import com.example.stockly.data.ServerConfig
import com.example.stockly.data.StockEvent
import com.example.stockly.data.StocklyRepository
import com.example.stockly.notifications.NotificationDiagnostics
import com.example.stockly.notifications.StocklyNotificationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainScreenViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = StocklyRepository.getInstance(application)
    private val hub = InventoryHub.getInstance(application)
    private val notificationHelper = StocklyNotificationHelper(application)

    val inventory: StateFlow<InventoryState> = repository.inventory
    val connectionState: StateFlow<ConnectionState> = repository.connectionState
    val serverConfig: StateFlow<ServerConfig> = repository.serverConfig
    val events: StateFlow<List<StockEvent>> = repository.events
    val lastError: StateFlow<String?> = repository.lastError
    val hasReceivedData: StateFlow<Boolean> = repository.hasReceivedData
    val simulation: StateFlow<SimulationState> = repository.simulation
    val settings: StateFlow<AppSettings> = SettingsStore.getInstance(application).settings

    /** Products merged with the live shelf — the one source every screen reads inventory from. */
    val snapshot: StateFlow<InventorySnapshot> = hub.snapshot
    /** Persistent history of stock alerts and product changes. */
    val activity: StateFlow<List<ActivityEntry>> = hub.activity

    private val _notificationDiagnostics = MutableStateFlow(notificationHelper.getDiagnostics())
    val notificationDiagnostics: StateFlow<NotificationDiagnostics> = _notificationDiagnostics.asStateFlow()

    private val _isTestingChannels = MutableStateFlow(false)
    val isTestingChannels: StateFlow<Boolean> = _isTestingChannels.asStateFlow()

    private var testAllJob: Job? = null

    fun refresh() = repository.refreshNow()
    fun reconnect() = repository.reconnect()
    fun updateServerConfig(host: String, port: Int) = repository.updateServerConfig(host, port)
    fun decreaseStock() = repository.decreaseStock(1)
    fun increaseStock() = repository.increaseStock(1)
    fun restock() = repository.restock()
    fun resetInventory() = repository.resetInventory()
    fun toggleSimulation() = repository.toggleSimulation()
    fun updateThreshold(threshold: Int) = repository.updateThreshold(threshold)
    /** Unit weight of the live shelf (the linked product's weight when one is linked). */
    fun updateUnitWeight(grams: Int) = hub.setLiveUnitWeight(grams)
    /** Reorder threshold of the live shelf's linked product (or the server default if none). */
    fun updateLiveThreshold(threshold: Int) {
        val linked = hub.snapshot.value.linked
        if (linked != null) hub.setThreshold(linked.id, threshold) else repository.updateThreshold(threshold)
    }
    fun selectProduct(id: String) = hub.select(id)
    fun adjustProduct(id: String, delta: Int) = hub.adjust(id, delta)
    fun fillProduct(id: String) = hub.fill(id)
    fun clearActivity() = hub.clearActivity()
    fun exitSimulation() = repository.setSimulationEnabled(false)

    fun refreshNotificationDiagnostics() {
        _notificationDiagnostics.value = notificationHelper.getDiagnostics()
    }

    fun testChannel(channelId: String) {
        notificationHelper.sendTestNotificationForChannel(channelId)
        refreshNotificationDiagnostics()
    }

    fun testAllNotificationChannels() {
        if (testAllJob?.isActive == true) return
        testAllJob = viewModelScope.launch {
            _isTestingChannels.value = true
            try {
                refreshNotificationDiagnostics()
                StocklyNotificationHelper.ALERT_CHANNEL_IDS.forEachIndexed { index, channelId ->
                    if (index > 0) {
                        delay(1800L)
                    }
                    notificationHelper.sendTestNotificationForChannel(channelId)
                }
            } finally {
                _isTestingChannels.value = false
            }
        }
    }

    fun openAppNotificationSettings() = notificationHelper.openAppNotificationSettings()

    fun openChannelNotificationSettings(channelId: String) = notificationHelper.openChannelSettings(channelId)
}
