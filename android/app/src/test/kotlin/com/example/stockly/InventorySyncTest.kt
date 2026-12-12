package com.example.stockly

import com.example.stockly.data.ActivityKind
import com.example.stockly.data.InventoryHub
import com.example.stockly.data.InventorySnapshot
import com.example.stockly.data.InventoryState
import com.example.stockly.data.ProductArt
import com.example.stockly.data.ProductCategory
import com.example.stockly.data.SavedProduct
import com.example.stockly.data.StockTransitions
import com.example.stockly.data.StockUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InventorySyncTest {
    private fun product(
        id: String,
        name: String = id,
        quantity: Int = 8,
        capacity: Int = 10,
        threshold: Int = 3,
        unitWeight: Int? = 355,
        linked: Boolean = false,
    ) = SavedProduct(
        id = id, name = name, category = ProductCategory.BEVERAGES, art = ProductArt.SODA_CAN, accent = 0xFFE41E2B,
        unit = StockUnit.CAN, unitWeightGrams = unitWeight, quantity = quantity, maxCapacity = capacity,
        reorderThreshold = threshold, linkedToSensor = linked,
    )

    private val serverDefault = InventoryState() // "Soft Drinks", 10 × 300 g — must never leak into product views

    // ------------------------------------------------------------------ snapshot / single source of truth

    @Test
    fun manualProductViewUsesSavedValuesNotServerDefaults() {
        val snap = InventorySnapshot.build(listOf(product("coke", "Coca-Cola", quantity = 5, unitWeight = 330)), null, serverDefault, liveAvailable = true, simulated = false)
        val v = snap.selected!!
        assertEquals("Coca-Cola", v.name)
        assertEquals(5, v.quantity)
        assertEquals(330, v.unitWeightGrams)
        assertEquals(1650, v.weightGrams)
        assertFalse(v.weightMeasured)
        assertEquals("Normal", v.status)
    }

    @Test
    fun editedProductIsReflectedInTheNextSnapshot() {
        val before = product("coke", "Coca-Cola", quantity = 8)
        val after = before.copy(name = "Coke Zero", unitWeightGrams = 330, quantity = 2, reorderThreshold = 4)
        val s1 = InventorySnapshot.build(listOf(before), "coke", serverDefault, false, false)
        val s2 = InventorySnapshot.build(listOf(after), "coke", serverDefault, false, false)
        assertEquals("Coca-Cola", s1.selected!!.name)
        assertEquals("Coke Zero", s2.selected!!.name)
        assertEquals(660, s2.selected!!.weightGrams)
        assertEquals(4, s2.selected!!.reorderThreshold)
        assertEquals("Low Stock", s2.selected!!.status)
    }

    @Test
    fun linkedProductTakesQuantityAndMeasuredWeightFromLiveShelfButKeepsItsName() {
        val live = serverDefault.copy(quantity = 4, maxCapacity = 12, totalWeightGrams = 1420, status = "Normal", reorderThreshold = 3)
        val snap = InventorySnapshot.build(listOf(product("coke", "Coca-Cola", quantity = 9, linked = true)), null, live, liveAvailable = true, simulated = false)
        val v = snap.linked!!
        assertEquals("Coca-Cola", v.name)
        assertEquals(4, v.quantity)
        assertEquals(12, v.maxCapacity)
        assertEquals(1420, v.weightGrams)
        assertTrue(v.weightMeasured)
        assertTrue(v.live)
    }

    @Test
    fun linkedProductFallsBackToLastSavedReadingWhenOffline() {
        val snap = InventorySnapshot.build(listOf(product("coke", quantity = 6, linked = true)), null, serverDefault, liveAvailable = false, simulated = false)
        assertEquals(6, snap.linked!!.quantity)
        assertFalse(snap.linked!!.live)
    }

    @Test
    fun selectionPrefersExplicitThenLinkedThenFirst() {
        val a = product("a")
        val b = product("b", linked = true)
        val c = product("c")
        assertEquals("c", InventorySnapshot.build(listOf(a, b, c), "c", serverDefault, false, false).selected!!.id)
        assertEquals("b", InventorySnapshot.build(listOf(a, b, c), null, serverDefault, false, false).selected!!.id)
        assertEquals("b", InventorySnapshot.build(listOf(a, b, c), "deleted-id", serverDefault, false, false).selected!!.id)
        assertEquals("a", InventorySnapshot.build(listOf(a, c), null, serverDefault, false, false).selected!!.id)
        assertNull(InventorySnapshot.build(emptyList(), "a", serverDefault, true, false).selected)
    }

    @Test
    fun attentionListIsOrderedBySeverity() {
        val snap = InventorySnapshot.build(
            listOf(product("low", quantity = 3), product("ok", quantity = 9), product("out", quantity = 0), product("crit", quantity = 1)),
            null, serverDefault, false, false,
        )
        assertEquals(listOf("out", "crit", "low"), snap.attention.map { it.id })
        assertEquals(1, snap.count("Normal"))
    }

    // ------------------------------------------------------------------ stock transitions (mirror the server)

    @Test
    fun transitionsMatchServerRules() {
        fun t(prev: Int, next: Int, threshold: Int = 3) = StockTransitions.between(
            "Pepsi", StockUnit.CAN,
            com.example.stockly.data.computeStockStatus(prev, threshold), com.example.stockly.data.computeStockStatus(next, threshold), prev, next,
        )?.kind
        assertEquals(ActivityKind.LOW_STOCK, t(4, 3))
        assertEquals(ActivityKind.CRITICAL, t(2, 1))
        assertEquals(ActivityKind.OUT_OF_STOCK, t(1, 0))
        assertEquals(ActivityKind.RESTOCKED, t(0, 10))
        assertEquals(ActivityKind.RESTOCKED, t(2, 4))
        assertNull(t(9, 8)) // still normal
        assertNull(t(3, 2)) // low → low
        assertNull(t(1, 2)) // critical → low while refilling: no new alert
        assertEquals(ActivityKind.CRITICAL, t(4, 1)) // normal → critical skips low
    }

    @Test
    fun thresholdEditThatCrossesLevelRaisesAlert() {
        val kind = StockTransitions.between("Milk", StockUnit.CARTON, "Normal", "Low Stock", 4, 4)?.kind
        assertEquals(ActivityKind.LOW_STOCK, kind)
    }

    @Test
    fun transitionMessagesUseProductNameAndUnit() {
        val critical = StockTransitions.between("Milk", StockUnit.CARTON, "Low Stock", "Critical", 2, 1)!!
        assertEquals("Only 1 carton of Milk left.", critical.message)
        val out = StockTransitions.between("Milk", StockUnit.CARTON, "Critical", "Out of Stock", 1, 0)!!
        assertEquals("Milk is out of stock.", out.message)
    }

    @Test
    fun serverEventTypesMapToActivityKinds() {
        assertEquals(ActivityKind.LOW_STOCK, ActivityKind.fromServerEventType("low_stock"))
        assertEquals(ActivityKind.OUT_OF_STOCK, ActivityKind.fromServerEventType("out_of_stock"))
        assertNull(ActivityKind.fromServerEventType("normal"))
    }

    @Test
    fun productNotificationIdsAreStableAndOutsideFixedIdRanges() {
        val id = InventoryHub.notificationIdFor("abc")
        assertEquals(id, InventoryHub.notificationIdFor("abc"))
        assertNotEquals(id, InventoryHub.notificationIdFor("abd"))
        assertTrue(id >= 10_000)
    }
}
