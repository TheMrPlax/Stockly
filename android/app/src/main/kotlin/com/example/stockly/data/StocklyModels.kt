package com.example.stockly.data

enum class ConnectionState {
    CONNECTED,
    CONNECTING,
    DISCONNECTED,
}

data class ServerConfig(
    val host: String = DEFAULT_HOST,
    val port: Int = DEFAULT_PORT,
) {
    val httpBaseUrl: String
        get() = "http://$host:$port"

    val wsUrl: String
        get() = "ws://$host:$port/ws"

    val displayAddress: String
        get() = "$host:$port"

    companion object {
        // 10.0.2.2 reaches the host Windows laptop from the Android Emulator.
        // On a physical phone over Wi-Fi, change this in Settings to the laptop's LAN IP (e.g. 192.168.1.42).
        const val DEFAULT_HOST = "10.0.2.2"
        const val DEFAULT_PORT = 8080
    }
}

data class InventoryState(
    val productName: String = "Soft Drinks",
    val quantity: Int = 10,
    val maxCapacity: Int = 10,
    val unitWeightGrams: Int = 300,
    val totalWeightGrams: Int = 3000,
    val reorderThreshold: Int = 3,
    val status: String = "Normal",
    val simulationPaused: Boolean = false,
    val autoRestock: Boolean = true,
    val mode: String = "simulator",
    val sensorStatus: String = "SIMULATED_OK",
    val lastUpdated: String = "",
    /** Raw HX711 count reported by the ESP32 (null when the source doesn't provide it). */
    val rawReading: Long? = null,
)

data class StockEvent(
    val id: String,
    val eventType: String,
    val status: String,
    val previousStatus: String,
    val quantity: Int,
    val reorderThreshold: Int,
    val message: String,
    val timestamp: String,
)
