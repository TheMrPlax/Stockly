package com.example.stockly.notifications

import com.example.stockly.data.ConnectionState
import com.example.stockly.data.InventoryState

data class PendingNotification(
    val id: Int,
    val title: String,
    val message: String,
    val kind: NotificationKind,
)

enum class NotificationKind {
    LOW_STOCK,
    CRITICAL,
    OUT_OF_STOCK,
    RESTOCKED,
    SERVER_DISCONNECTED,
}

/**
 * Pure state tracker that prevents duplicate notifications on repeated sensor/server updates.
 * Triggers alerts only when crossing stock thresholds, resets when restocked,
 * and notifies once when a previously connected server disconnects.
 */
class NotificationStateTracker {
    private var lastNotifiedStatus: String? = null
    private var hasEverConnected: Boolean = false
    private var notifiedDisconnect: Boolean = false

    fun onInventoryUpdate(state: InventoryState): PendingNotification? {
        val currentStatus = state.status
        val previousStatus = lastNotifiedStatus

        // First snapshot establishes baseline without spamming on app launch unless already critical/out
        if (previousStatus == null) {
            lastNotifiedStatus = currentStatus
            return when (currentStatus) {
                "Out of Stock" -> PendingNotification(
                    id = 1003,
                    title = "Out of Stock",
                    message = "${state.productName} are out of stock.",
                    kind = NotificationKind.OUT_OF_STOCK,
                )
                "Critical" -> PendingNotification(
                    id = 1002,
                    title = "Critical Inventory",
                    message = "Critical inventory! Only ${state.quantity} ${canWord(state.quantity)} remaining.",
                    kind = NotificationKind.CRITICAL,
                )
                "Low Stock" -> PendingNotification(
                    id = 1001,
                    title = "Low Stock Alert",
                    message = "${state.productName} are running low. ${state.quantity} ${canWord(state.quantity)} remaining.",
                    kind = NotificationKind.LOW_STOCK,
                )
                else -> null
            }
        }

        if (previousStatus == currentStatus) {
            return null
        }

        lastNotifiedStatus = currentStatus

        return when {
            currentStatus == "Normal" && previousStatus in setOf("Low Stock", "Critical", "Out of Stock") -> {
                PendingNotification(
                    id = 1004,
                    title = "Inventory Restocked",
                    message = "${state.productName} inventory has been replenished.",
                    kind = NotificationKind.RESTOCKED,
                )
            }
            currentStatus == "Low Stock" && previousStatus == "Normal" -> {
                PendingNotification(
                    id = 1001,
                    title = "Low Stock Alert",
                    message = "${state.productName} are running low. ${state.quantity} ${canWord(state.quantity)} remaining.",
                    kind = NotificationKind.LOW_STOCK,
                )
            }
            currentStatus == "Critical" -> {
                PendingNotification(
                    id = 1002,
                    title = "Critical Inventory",
                    message = "Critical inventory! Only ${state.quantity} ${canWord(state.quantity)} remaining.",
                    kind = NotificationKind.CRITICAL,
                )
            }
            currentStatus == "Out of Stock" -> {
                PendingNotification(
                    id = 1003,
                    title = "Out of Stock",
                    message = "${state.productName} are out of stock.",
                    kind = NotificationKind.OUT_OF_STOCK,
                )
            }
            else -> null
        }
    }

    fun onConnectionChanged(connectionState: ConnectionState): PendingNotification? {
        return when (connectionState) {
            ConnectionState.CONNECTED -> {
                hasEverConnected = true
                notifiedDisconnect = false
                null
            }
            ConnectionState.DISCONNECTED -> {
                if (hasEverConnected && !notifiedDisconnect) {
                    notifiedDisconnect = true
                    PendingNotification(
                        id = 1005,
                        title = "Server Disconnected",
                        message = "Stockly has lost connection to the inventory server.",
                        kind = NotificationKind.SERVER_DISCONNECTED,
                    )
                } else {
                    null
                }
            }
            ConnectionState.CONNECTING -> null
        }
    }

    fun reset() {
        lastNotifiedStatus = null
        notifiedDisconnect = false
    }

    private fun canWord(qty: Int): String = if (qty == 1) "can" else "cans"
}
