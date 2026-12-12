package com.example.stockly

import com.example.stockly.data.ConnectionState
import com.example.stockly.data.InventoryState
import com.example.stockly.notifications.NotificationKind
import com.example.stockly.notifications.NotificationStateTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationStateTrackerTest {

    @Test
    fun triggersAlertsOnThresholdCrossingsWithoutDuplicatesAndResetsOnRestock() {
        val tracker = NotificationStateTracker()

        // Initial Normal state -> no alert
        assertNull(tracker.onInventoryUpdate(InventoryState(quantity = 10, status = "Normal")))
        assertNull(tracker.onInventoryUpdate(InventoryState(quantity = 5, status = "Normal")))

        // Cross into Low Stock -> triggers once
        val low = tracker.onInventoryUpdate(InventoryState(quantity = 3, status = "Low Stock"))
        assertEquals(NotificationKind.LOW_STOCK, low?.kind)
        assertEquals("Soft Drinks are running low. 3 cans remaining.", low?.message)

        // Still Low Stock -> no duplicate alert
        assertNull(tracker.onInventoryUpdate(InventoryState(quantity = 2, status = "Low Stock")))

        // Cross into Critical -> triggers once
        val critical = tracker.onInventoryUpdate(InventoryState(quantity = 1, status = "Critical"))
        assertEquals(NotificationKind.CRITICAL, critical?.kind)
        assertEquals("Critical inventory! Only 1 can remaining.", critical?.message)

        // Cross into Out of Stock -> triggers once
        val out = tracker.onInventoryUpdate(InventoryState(quantity = 0, status = "Out of Stock"))
        assertEquals(NotificationKind.OUT_OF_STOCK, out?.kind)
        assertEquals("Soft Drinks are out of stock.", out?.message)

        // Restock to Normal -> triggers Restocked and resets state
        val restocked = tracker.onInventoryUpdate(InventoryState(quantity = 10, status = "Normal"))
        assertEquals(NotificationKind.RESTOCKED, restocked?.kind)
        assertEquals("Soft Drinks inventory has been replenished.", restocked?.message)

        // Dropping to Low Stock again after restock -> triggers again
        val lowAgain = tracker.onInventoryUpdate(InventoryState(quantity = 3, status = "Low Stock"))
        assertEquals(NotificationKind.LOW_STOCK, lowAgain?.kind)
    }

    @Test
    fun triggersDisconnectAlertOnceAfterConnected() {
        val tracker = NotificationStateTracker()

        // Disconnected before ever connecting -> no alert
        assertNull(tracker.onConnectionChanged(ConnectionState.DISCONNECTED))

        // Connect, then disconnect -> triggers once
        assertNull(tracker.onConnectionChanged(ConnectionState.CONNECTED))
        val lost = tracker.onConnectionChanged(ConnectionState.DISCONNECTED)
        assertEquals(NotificationKind.SERVER_DISCONNECTED, lost?.kind)
        assertEquals("Stockly has lost connection to the inventory server.", lost?.message)

        // Repeated disconnect -> no duplicate
        assertNull(tracker.onConnectionChanged(ConnectionState.DISCONNECTED))

        // Reconnect, then disconnect again -> triggers again
        assertNull(tracker.onConnectionChanged(ConnectionState.CONNECTED))
        assertEquals(NotificationKind.SERVER_DISCONNECTED, tracker.onConnectionChanged(ConnectionState.DISCONNECTED)?.kind)
    }
}
