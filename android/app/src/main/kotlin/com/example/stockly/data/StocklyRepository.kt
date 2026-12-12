package com.example.stockly.data

import android.content.Context
import android.util.Log
import com.example.stockly.notifications.NotificationStateTracker
import com.example.stockly.notifications.PendingNotification
import com.example.stockly.notifications.StocklyNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class StocklyRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val configStore = ServerConfigStore(appContext)
    private val settingsStore = SettingsStore.getInstance(appContext)
    private val productStore = ProductStore.getInstance(appContext)
    private val activityStore = ActivityStore.getInstance(appContext)
    private val notificationHelper = StocklyNotificationHelper(appContext)
    private val notificationTracker = NotificationStateTracker()
    private val simulationTracker = NotificationStateTracker()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS) // Required for long-lived WebSocket
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val probeClient = client.newBuilder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS)
        .build()

    private val _serverConfig = MutableStateFlow(configStore.load())
    val serverConfig: StateFlow<ServerConfig> = _serverConfig.asStateFlow()

    // ---- Live data (always reflects the real server stream) -----------------------------------
    private val _liveInventory = MutableStateFlow(InventoryState())
    val liveInventory: StateFlow<InventoryState> = _liveInventory.asStateFlow()

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val liveConnectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _hasReceivedData = MutableStateFlow(false)
    val hasReceivedData: StateFlow<Boolean> = _hasReceivedData.asStateFlow()

    private val _events = MutableStateFlow<List<StockEvent>>(emptyList())
    val events: StateFlow<List<StockEvent>> = _events.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    // ---- Developer diagnostics -----------------------------------------------------------------
    private val _simulation = MutableStateFlow(SimulationState())
    val simulation: StateFlow<SimulationState> = _simulation.asStateFlow()

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val _sensorSamples = MutableStateFlow<List<SensorSample>>(emptyList())
    val sensorSamples: StateFlow<List<SensorSample>> = _sensorSamples.asStateFlow()

    private val _lastMessageAt = MutableStateFlow<Long?>(null)
    val lastMessageAt: StateFlow<Long?> = _lastMessageAt.asStateFlow()

    private val _serverHealth = MutableStateFlow<ServerHealth?>(null)
    val serverHealth: StateFlow<ServerHealth?> = _serverHealth.asStateFlow()

    private val _esp32Probe = MutableStateFlow<Esp32Probe?>(null)
    val esp32Probe: StateFlow<Esp32Probe?> = _esp32Probe.asStateFlow()

    // ---- What the UI shows: live data, or the labelled simulation overlay ----------------------
    val inventory: StateFlow<InventoryState> = combine(_liveInventory, _simulation) { live, sim ->
        if (sim.enabled) sim.toInventory(live.productName) else live
    }.stateIn(scope, SharingStarted.Eagerly, _liveInventory.value)

    val connectionState: StateFlow<ConnectionState> = combine(_connectionState, _simulation) { live, sim ->
        if (sim.enabled && sim.serverDisconnected) ConnectionState.DISCONNECTED else live
    }.stateIn(scope, SharingStarted.Eagerly, _connectionState.value)

    private var webSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var probeJob: Job? = null
    private var reconnectAttempt = 0
    private var isManualDisconnect = false
    private var thresholdSyncedThisSession = false

    init {
        scope.launch {
            settingsStore.settings
                .map { it.connectionMode to it.esp32Host }
                .distinctUntilChanged()
                .collect { (mode, host) -> applyConnectionMode(mode, host) }
        }
    }

    private val connectionMode: ConnectionMode get() = settingsStore.current.connectionMode

    fun connect() {
        if (connectionMode == ConnectionMode.DIRECT) {
            log("Link", "Direct mode: laptop server link not opened")
            return
        }
        isManualDisconnect = false
        reconnectJob?.cancel()
        openWebSocket()
    }

    fun reconnect() {
        if (connectionMode == ConnectionMode.DIRECT) {
            probeEsp32Now()
            return
        }
        log("Link", "Manual reconnect to ${_serverConfig.value.displayAddress}")
        isManualDisconnect = false
        reconnectAttempt = 0
        reconnectJob?.cancel()
        webSocket?.close(1000, "Reconnecting")
        webSocket = null
        openWebSocket()
    }

    private fun disconnectServer(reason: String) {
        isManualDisconnect = true
        reconnectJob?.cancel()
        webSocket?.close(1000, reason)
        webSocket = null
        _connectionState.value = ConnectionState.DISCONNECTED
        notificationHelper.updateMonitorNotification("Direct mode — server link closed")
    }

    private fun applyConnectionMode(mode: ConnectionMode, esp32Host: String) {
        log("Link", "Connection mode: ${mode.label}${if (esp32Host.isNotBlank()) " (ESP32 $esp32Host)" else ""}")
        when (mode) {
            ConnectionMode.DIRECT -> disconnectServer("Direct mode")
            else -> if (_connectionState.value == ConnectionState.DISCONNECTED && webSocket == null && isManualDisconnect) connect()
        }
        probeJob?.cancel()
        _esp32Probe.value = null
        if (mode != ConnectionMode.SERVER && esp32Host.isNotBlank()) {
            probeJob = scope.launch {
                while (isActive) {
                    probeEsp32(esp32Host)
                    delay(10_000L)
                }
            }
        }
    }

    fun probeEsp32Now() {
        val host = settingsStore.current.esp32Host
        if (host.isBlank()) return
        scope.launch { probeEsp32(host) }
    }

    private fun probeEsp32(host: String) {
        val url = if (host.startsWith("http")) host else "http://$host"
        val probe = try {
            probeClient.newCall(Request.Builder().url(url).get().build()).execute().use { r ->
                Esp32Probe(host, true, System.currentTimeMillis(), "HTTP ${r.code}")
            }
        } catch (e: Exception) {
            Esp32Probe(host, false, System.currentTimeMillis(), e.message ?: "Unreachable")
        }
        val previous = _esp32Probe.value
        if (previous == null || previous.reachable != probe.reachable) {
            log("ESP32", if (probe.reachable) "ESP32 $host reachable (${probe.detail})" else "ESP32 $host unreachable: ${probe.detail}", !probe.reachable)
        }
        _esp32Probe.value = probe
    }

    fun updateServerConfig(host: String, port: Int) {
        val cleanHost = host.trim().ifEmpty { ServerConfig.DEFAULT_HOST }
        val cleanPort = port.coerceIn(1, 65535)
        val newConfig = ServerConfig(cleanHost, cleanPort)
        configStore.save(newConfig)
        _serverConfig.value = newConfig
        notificationTracker.reset()
        thresholdSyncedThisSession = false
        log("Config", "Server address set to ${newConfig.displayAddress}")
        reconnect()
    }

    fun refreshNow() {
        scope.launch {
            val config = _serverConfig.value
            try {
                val req = Request.Builder()
                    .url("${config.httpBaseUrl}/api/inventory")
                    .get()
                    .build()
                client.newCall(req).execute().use { response ->
                    val body = response.body?.string()
                    if (response.isSuccessful && body != null) {
                        val json = JSONObject(body)
                        val data = json.optJSONObject("data")
                        if (data != null) {
                            handleInventoryData(data)
                            _lastError.value = null
                        }
                    } else {
                        _lastError.value = "Server returned HTTP ${response.code}"
                    }
                }
            } catch (e: Exception) {
                _lastError.value = e.message ?: "Failed to reach ${config.displayAddress}"
            }

            if (_connectionState.value == ConnectionState.DISCONNECTED && connectionMode != ConnectionMode.DIRECT) {
                reconnect()
            }
        }
    }

    fun fetchServerHealth() {
        scope.launch {
            val config = _serverConfig.value
            try {
                client.newCall(Request.Builder().url("${config.httpBaseUrl}/api/health").get().build()).execute().use { r ->
                    val body = r.body?.string()
                    if (r.isSuccessful && body != null) {
                        val json = JSONObject(body)
                        val addrs = json.optJSONArray("addresses")
                        val list = buildList {
                            if (addrs != null) for (i in 0 until addrs.length()) {
                                addrs.optJSONObject(i)?.let { add("${it.optString("address")} (${it.optString("interfaceName")})") }
                            }
                        }
                        _serverHealth.value = ServerHealth(
                            uptimeSeconds = json.optLong("uptimeSeconds"),
                            wsClients = json.optInt("wsClients"),
                            port = json.optInt("port", config.port),
                            addresses = list,
                            fetchedAt = System.currentTimeMillis(),
                        )
                    } else {
                        log("Health", "Health check failed (HTTP ${r.code})", true)
                    }
                }
            } catch (e: Exception) {
                _serverHealth.value = null
                log("Health", "Health check failed: ${e.message}", true)
            }
        }
    }

    fun decreaseStock(amount: Int = 1) = postAction("/api/inventory/decrease", JSONObject().put("amount", amount))
    fun increaseStock(amount: Int = 1) = postAction("/api/inventory/increase", JSONObject().put("amount", amount))
    fun restock() = postAction("/api/inventory/restock", JSONObject())
    fun resetInventory() = postAction("/api/inventory/reset", JSONObject())
    fun toggleSimulation() = postAction("/api/simulator/toggle", JSONObject())

    /**
     * Saves the default low-stock threshold. It is also sent to the server unless a product is
     * linked to the shelf, in which case that product's own threshold governs the shelf.
     */
    fun updateThreshold(threshold: Int) {
        settingsStore.update { it.copy(defaultThreshold = threshold) }
        if (linkedProduct() == null) pushThreshold(threshold)
    }

    /** Sets the live shelf's reorder threshold on the server. */
    fun pushThreshold(threshold: Int) =
        postAction("/api/inventory/threshold", JSONObject().put("threshold", threshold))

    /**
     * Sends the linked product's name, unit weight and threshold to the server so its weight to
     * quantity conversion, status and event messages match the product shown in the app.
     * The name endpoint is optional (older servers): its failure is logged, not surfaced.
     */
    fun pushLinkedProduct(product: SavedProduct) {
        if (!hasReceivedData.value || _simulation.value.enabled) return
        val live = _liveInventory.value
        if (live.productName != product.name) {
            postAction("/api/inventory/product", JSONObject().put("productName", product.name), quiet = true)
        }
        product.unitWeightGrams?.let { grams -> if (grams != live.unitWeightGrams) updateUnitWeight(grams) }
        val threshold = product.reorderThreshold
        if (threshold != live.reorderThreshold && threshold in 1 until live.maxCapacity) pushThreshold(threshold)
    }

    private fun linkedProduct(): SavedProduct? = productStore.products.value.firstOrNull { it.linkedToSensor }

    fun updateUnitWeight(grams: Int) =
        postAction("/api/inventory/unit-weight", JSONObject().put("unitWeightGrams", grams))

    private fun postAction(path: String, payload: JSONObject, quiet: Boolean = false) {
        scope.launch {
            val config = _serverConfig.value
            try {
                val mediaType = "application/json; charset=utf-8".toMediaType()
                val req = Request.Builder()
                    .url("${config.httpBaseUrl}$path")
                    .post(payload.toString().toRequestBody(mediaType))
                    .build()
                client.newCall(req).execute().use { response ->
                    val body = response.body?.string()
                    if (response.isSuccessful && body != null) {
                        val json = JSONObject(body)
                        json.optJSONObject("data")?.let { handleInventoryData(it) }
                        _lastError.value = null
                    } else {
                        val serverMsg = body?.let { runCatching { JSONObject(it).optString("error") }.getOrNull() }
                        val message = serverMsg?.takeIf { it.isNotBlank() } ?: "Action failed (HTTP ${response.code})"
                        if (!quiet) _lastError.value = message
                        log("API", "$path failed: $message", true)
                    }
                }
            } catch (e: Exception) {
                val message = e.message ?: "Request failed"
                if (!quiet) _lastError.value = message
                log("API", "$path failed: $message", true)
            }
        }
    }

    @Synchronized
    private fun openWebSocket() {
        val config = _serverConfig.value
        if (_connectionState.value == ConnectionState.CONNECTING) return

        webSocket?.cancel()
        _connectionState.value = ConnectionState.CONNECTING
        notificationHelper.updateMonitorNotification("Connecting to ${config.displayAddress}...")
        log("Link", "Connecting to ${config.wsUrl}")

        val request = Request.Builder()
            .url(config.wsUrl)
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt = 0
                _lastError.value = null
                _connectionState.value = ConnectionState.CONNECTED
                notificationTracker.onConnectionChanged(ConnectionState.CONNECTED)
                notificationHelper.updateMonitorNotification("Connected to ${config.displayAddress}")
                log("Link", "Connected to ${config.displayAddress}")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val json = JSONObject(text)
                    val type = json.optString("type")
                    json.optJSONObject("data")?.let { handleInventoryData(it) }

                    if (type == "inventory_snapshot") {
                        json.optJSONArray("events")?.let { arr ->
                            _events.value = parseEvents(arr)
                            recordServerEvents(_events.value)
                        }
                        syncDefaultThreshold()
                    } else if (type == "stock_event") {
                        json.optJSONObject("event")?.let { evObj ->
                            val ev = parseEvent(evObj)
                            _events.value = (listOf(ev) + _events.value).take(25)
                            recordServerEvents(listOf(ev))
                            log("Event", ev.message)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to parse WS message", e)
                    log("Link", "Malformed message: ${e.message}", true)
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                handleDisconnect("Connection closed ($code)")
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                handleDisconnect(t.message ?: "Connection lost")
            }
        })
    }

    /**
     * Once per session, aligns the server with the app: the linked product's name, unit weight and
     * threshold if a product is linked, otherwise the user's default low-stock threshold.
     */
    private fun syncDefaultThreshold() {
        if (thresholdSyncedThisSession) return
        thresholdSyncedThisSession = true
        val linked = linkedProduct()
        if (linked != null) {
            log("Config", "Applying linked product '${linked.name}' to the live shelf")
            pushLinkedProduct(linked)
            return
        }
        val desired = settingsStore.current.defaultThreshold
        val live = _liveInventory.value
        if (desired != live.reorderThreshold && desired in 1 until live.maxCapacity) {
            log("Config", "Applying default threshold $desired (server had ${live.reorderThreshold})")
            pushThreshold(desired)
        }
    }

    /** Copies server stock events into the persistent activity history, attributed to the linked product. */
    private fun recordServerEvents(events: List<StockEvent>) {
        val linked = linkedProduct()
        val serverName = _liveInventory.value.productName
        val entries = events.mapNotNull { ev ->
            val kind = ActivityKind.fromServerEventType(ev.eventType) ?: return@mapNotNull null
            ActivityEntry(
                id = "srv:${ev.id}",
                timeMillis = parseIsoMillis(ev.timestamp) ?: System.currentTimeMillis(),
                kind = kind,
                productId = linked?.id,
                productName = linked?.name ?: serverName,
                message = if (linked != null && serverName.isNotBlank()) ev.message.replace(serverName, linked.name) else ev.message,
                status = ev.status,
                quantity = ev.quantity,
                source = ActivitySource.LIVE,
            )
        }
        activityStore.addAll(entries)
    }

    private fun handleDisconnect(reason: String) {
        if (isManualDisconnect && connectionMode == ConnectionMode.DIRECT) {
            _connectionState.value = ConnectionState.DISCONNECTED
            return
        }
        _connectionState.value = ConnectionState.DISCONNECTED
        _lastError.value = reason
        notificationHelper.updateMonitorNotification("Disconnected — retrying...")
        log("Link", "Disconnected: $reason", true)

        val alert = notificationTracker.onConnectionChanged(ConnectionState.DISCONNECTED)
        if (alert != null) {
            notificationHelper.showAlert(alert)
        }

        if (!isManualDisconnect) {
            scheduleReconnect()
        }
    }

    private fun scheduleReconnect() {
        if (reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            val delayMs = minOf(15_000L, 2_000L shl minOf(reconnectAttempt, 3))
            reconnectAttempt += 1
            delay(delayMs)
            openWebSocket()
        }
    }

    private fun handleInventoryData(obj: JSONObject) {
        val parsed = InventoryState(
            productName = obj.optString("productName", "Soft Drinks"),
            quantity = obj.optInt("quantity", 0),
            maxCapacity = obj.optInt("maxCapacity", 10),
            unitWeightGrams = obj.optInt("unitWeightGrams", 300),
            totalWeightGrams = obj.optInt("totalWeightGrams", 0),
            reorderThreshold = obj.optInt("reorderThreshold", 3),
            status = obj.optString("status", "Normal"),
            simulationPaused = obj.optBoolean("simulationPaused", false),
            autoRestock = obj.optBoolean("autoRestock", true),
            mode = obj.optString("mode", "simulator"),
            sensorStatus = obj.optString("sensorStatus", "SIMULATED_OK"),
            lastUpdated = obj.optString("lastUpdated", ""),
            rawReading = if (obj.has("rawReading") && !obj.isNull("rawReading")) obj.optLong("rawReading") else null,
        )
        val previous = _liveInventory.value
        val isFirst = !_hasReceivedData.value
        _liveInventory.value = parsed
        _hasReceivedData.value = true
        _lastMessageAt.value = System.currentTimeMillis()

        if (isFirst || previous.lastUpdated != parsed.lastUpdated) {
            recordSample(parsed, source = parsed.mode)
        }

        // Alerts name the product the user linked to the shelf, not the server's default label.
        val named = linkedProduct()?.let { parsed.copy(productName = it.name) } ?: parsed
        val pending = notificationTracker.onInventoryUpdate(named)
        if (pending != null) {
            notificationHelper.showAlert(pending)
        }
    }

    private fun recordSample(state: InventoryState, source: String) {
        val sample = SensorSample(
            timeMillis = System.currentTimeMillis(),
            weightGrams = state.totalWeightGrams,
            quantity = state.quantity,
            status = state.status,
            sensorStatus = state.sensorStatus,
            rawReading = state.rawReading,
            source = source,
        )
        _sensorSamples.update { (listOf(sample) + it).take(MAX_SAMPLES) }
    }

    // ---- Simulation (developer mode) -------------------------------------------------------------

    fun setSimulationEnabled(enabled: Boolean) {
        val live = _liveInventory.value
        _simulation.update {
            if (enabled) it.copy(
                enabled = true,
                maxCapacity = live.maxCapacity,
                reorderThreshold = live.reorderThreshold,
                unitWeightGrams = live.unitWeightGrams,
                quantity = live.quantity,
            ) else SimulationState()
        }
        simulationTracker.reset()
        if (enabled) simulationTracker.onInventoryUpdate(_simulation.value.toInventory(live.productName))
        log("Sim", if (enabled) "Simulation enabled — live data hidden, not modified" else "Simulation disabled — showing live data")
    }

    fun updateSimulation(transform: (SimulationState) -> SimulationState) {
        val before = _simulation.value
        if (!before.enabled) return
        val after = transform(before).let { it.copy(quantity = it.quantity.coerceIn(0, it.maxCapacity)) }
        _simulation.value = after
        val state = after.toInventory(_liveInventory.value.productName)
        recordSample(state, source = "simulation")

        simulationTracker.onInventoryUpdate(state)?.let { notificationHelper.showAlert(it.asSimulated()) }
        if (after.serverDisconnected != before.serverDisconnected) {
            val conn = if (after.serverDisconnected) ConnectionState.DISCONNECTED else ConnectionState.CONNECTED
            if (after.serverDisconnected) simulationTracker.onConnectionChanged(ConnectionState.CONNECTED)
            simulationTracker.onConnectionChanged(conn)?.let { notificationHelper.showAlert(it.asSimulated()) }
            log("Sim", if (after.serverDisconnected) "Simulated server disconnection" else "Simulated server reconnected")
        }
        if (after.esp32Disconnected != before.esp32Disconnected) {
            log("Sim", if (after.esp32Disconnected) "Simulated ESP32 disconnection" else "Simulated ESP32 reconnected")
        }
        if (after.quantity != before.quantity) log("Sim", "Simulated quantity ${before.quantity} → ${after.quantity} (${state.status})")
    }

    fun resetSimulation() {
        if (!_simulation.value.enabled) return
        val live = _liveInventory.value
        _simulation.value = SimulationState(
            enabled = true,
            quantity = live.quantity,
            maxCapacity = live.maxCapacity,
            unitWeightGrams = live.unitWeightGrams,
            reorderThreshold = live.reorderThreshold,
        )
        simulationTracker.reset()
        simulationTracker.onInventoryUpdate(_simulation.value.toInventory(live.productName))
        log("Sim", "Simulated values reset to live snapshot")
    }

    private fun PendingNotification.asSimulated() = copy(id = id + 500, title = "Simulation · $title")

    // ---- Logs --------------------------------------------------------------------------------------

    fun log(tag: String, message: String, isError: Boolean = false) {
        _logs.update { (listOf(LogEntry(System.currentTimeMillis(), tag, message, isError)) + it).take(MAX_LOGS) }
    }

    fun clearLogs() {
        _logs.value = emptyList()
        _sensorSamples.value = emptyList()
    }

    private fun parseEvents(array: JSONArray): List<StockEvent> {
        val list = mutableListOf<StockEvent>()
        for (i in 0 until array.length()) {
            array.optJSONObject(i)?.let { list.add(parseEvent(it)) }
        }
        return list
    }

    private fun parseEvent(obj: JSONObject): StockEvent {
        return StockEvent(
            id = obj.optString("id", ""),
            eventType = obj.optString("eventType", ""),
            status = obj.optString("status", ""),
            previousStatus = obj.optString("previousStatus", ""),
            quantity = obj.optInt("quantity", 0),
            reorderThreshold = obj.optInt("reorderThreshold", 3),
            message = obj.optString("message", ""),
            timestamp = obj.optString("timestamp", ""),
        )
    }

    companion object {
        private const val TAG = "StocklyRepository"
        private const val MAX_LOGS = 200
        private const val MAX_SAMPLES = 30

        @Volatile
        private var instance: StocklyRepository? = null

        fun getInstance(context: Context): StocklyRepository {
            return instance ?: synchronized(this) {
                instance ?: StocklyRepository(context).also { instance = it }
            }
        }
    }
}
