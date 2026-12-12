package com.example.stockly.data

import com.example.stockly.notifications.NotificationKind
import java.util.UUID

/** What an [ActivityEntry] records. Stock kinds are ordered by severity in the UI. */
enum class ActivityKind(val label: String) {
    OUT_OF_STOCK("Out of stock"),
    CRITICAL("Critical"),
    LOW_STOCK("Low stock"),
    RESTOCKED("Restocked"),
    PRODUCT_ADDED("Added"),
    PRODUCT_UPDATED("Updated"),
    PRODUCT_REMOVED("Removed"),
    ;

    val isStock: Boolean get() = this in STOCK_KINDS

    val notificationKind: NotificationKind?
        get() = when (this) {
            OUT_OF_STOCK -> NotificationKind.OUT_OF_STOCK
            CRITICAL -> NotificationKind.CRITICAL
            LOW_STOCK -> NotificationKind.LOW_STOCK
            RESTOCKED -> NotificationKind.RESTOCKED
            else -> null
        }

    companion object {
        val STOCK_KINDS = setOf(OUT_OF_STOCK, CRITICAL, LOW_STOCK, RESTOCKED)

        /** Maps the server's eventType ("low_stock", "critical", ...) to a kind. */
        fun fromServerEventType(type: String): ActivityKind? = when (type) {
            "low_stock" -> LOW_STOCK
            "critical" -> CRITICAL
            "out_of_stock" -> OUT_OF_STOCK
            "restocked" -> RESTOCKED
            else -> null
        }
    }
}

/** Where an activity entry came from. */
enum class ActivitySource { MANUAL, LIVE }

/**
 * One line of inventory history shown on the Dashboard ("Recent activity") and in Alerts.
 * Persisted by [ActivityStore], so the history survives restarts.
 */
data class ActivityEntry(
    val id: String = UUID.randomUUID().toString(),
    val timeMillis: Long = System.currentTimeMillis(),
    val kind: ActivityKind,
    val productId: String?,
    val productName: String,
    val message: String,
    /** Stock status after the event ("Normal", "Low Stock", ...), blank for lifecycle events. */
    val status: String = "",
    val quantity: Int? = null,
    val source: ActivitySource = ActivitySource.MANUAL,
)

/** A status change worth recording and notifying about. */
data class StockTransition(val kind: ActivityKind, val title: String, val message: String)

/**
 * Pure stock-transition rules. Mirrors the server's `_checkStatusTransition` so manually counted
 * products raise exactly the same alerts as the live load-cell shelf.
 */
object StockTransitions {
    fun between(
        productName: String,
        unit: StockUnit,
        previousStatus: String,
        nextStatus: String,
        previousQuantity: Int,
        nextQuantity: Int,
    ): StockTransition? {
        if (nextQuantity > previousQuantity && previousStatus != STATUS_NORMAL && nextStatus == STATUS_NORMAL) {
            return StockTransition(ActivityKind.RESTOCKED, "Restocked", "$productName restocked to $nextQuantity ${unit.label(nextQuantity)}.")
        }
        if (previousStatus == nextStatus) return null
        return when {
            nextStatus == STATUS_OUT -> StockTransition(ActivityKind.OUT_OF_STOCK, "Out of stock", "$productName is out of stock.")
            nextStatus == STATUS_CRITICAL -> StockTransition(
                ActivityKind.CRITICAL, "Critical stock",
                "Only $nextQuantity ${unit.label(nextQuantity)} of $productName left.",
            )
            nextStatus == STATUS_LOW && previousStatus == STATUS_NORMAL -> StockTransition(
                ActivityKind.LOW_STOCK, "Low stock",
                "$productName is running low: $nextQuantity ${unit.label(nextQuantity)} left.",
            )
            else -> null
        }
    }

    const val STATUS_NORMAL = "Normal"
    const val STATUS_LOW = "Low Stock"
    const val STATUS_CRITICAL = "Critical"
    const val STATUS_OUT = "Out of Stock"
}
