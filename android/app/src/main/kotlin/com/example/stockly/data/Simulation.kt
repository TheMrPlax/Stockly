package com.example.stockly.data

private val isoFormat = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US)
    .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }

/** ISO-8601 UTC timestamp (java.time is unavailable below API 26 without desugaring). */
@Synchronized
fun isoNow(): String = isoFormat.format(java.util.Date())

@Synchronized
fun parseIsoMillis(iso: String): Long? = runCatching { isoFormat.parse(iso)?.time }.getOrNull()

/** Mirrors the server's computeStockStatus so simulated data behaves exactly like live data. */
fun computeStockStatus(quantity: Int, reorderThreshold: Int): String {
    if (quantity <= 0) return "Out of Stock"
    val critical = maxOf(1, reorderThreshold / 3)
    return when {
        quantity <= critical -> "Critical"
        quantity <= reorderThreshold -> "Low Stock"
        else -> "Normal"
    }
}

/**
 * Developer-mode simulation overlay. Lives only in memory on the phone; it never writes to the
 * server, so live inventory data is never modified. While [enabled], the UI shows simulated values
 * (clearly labelled) and the real stream keeps running underneath.
 */
data class SimulationState(
    val enabled: Boolean = false,
    val quantity: Int = 10,
    val maxCapacity: Int = 10,
    val unitWeightGrams: Int = 300,
    val reorderThreshold: Int = 3,
    val esp32Disconnected: Boolean = false,
    val serverDisconnected: Boolean = false,
) {
    fun toInventory(productName: String): InventoryState {
        val qty = quantity.coerceIn(0, maxCapacity)
        return InventoryState(
            productName = productName,
            quantity = qty,
            maxCapacity = maxCapacity,
            unitWeightGrams = unitWeightGrams,
            totalWeightGrams = qty * unitWeightGrams,
            reorderThreshold = reorderThreshold,
            status = computeStockStatus(qty, reorderThreshold),
            simulationPaused = true,
            autoRestock = false,
            mode = "simulation",
            sensorStatus = if (esp32Disconnected) "SIM_SENSOR_OFFLINE" else "SIMULATED",
            rawReading = if (esp32Disconnected) null else SIM_RAW_OFFSET + qty.toLong() * unitWeightGrams * SIM_RAW_PER_GRAM,
            lastUpdated = isoNow(),
        )
    }

    /** Quantity that puts the simulation in the requested stock level for the current threshold. */
    fun quantityFor(level: String): Int = when (level) {
        "Normal" -> maxCapacity
        "Low Stock" -> reorderThreshold.coerceAtMost(maxCapacity)
        "Critical" -> maxOf(1, reorderThreshold / 3)
        else -> 0
    }

    companion object {
        // Illustrative HX711 scaling used only for simulated raw counts.
        const val SIM_RAW_OFFSET = 84_210L
        const val SIM_RAW_PER_GRAM = 420L
    }
}

data class LogEntry(val timeMillis: Long, val tag: String, val message: String, val isError: Boolean = false)

data class SensorSample(
    val timeMillis: Long,
    val weightGrams: Int,
    val quantity: Int,
    val status: String,
    val sensorStatus: String,
    val rawReading: Long?,
    val source: String,
)

data class ServerHealth(
    val uptimeSeconds: Long,
    val wsClients: Int,
    val port: Int,
    val addresses: List<String>,
    val fetchedAt: Long,
)

data class Esp32Probe(val host: String, val reachable: Boolean, val checkedAt: Long, val detail: String)
