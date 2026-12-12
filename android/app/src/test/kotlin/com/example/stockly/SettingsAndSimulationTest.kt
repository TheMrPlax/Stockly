package com.example.stockly

import com.example.stockly.data.DeveloperModeUnlocker
import com.example.stockly.data.MeasurementUnit
import com.example.stockly.data.SimulationState
import com.example.stockly.data.computeStockStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAndSimulationTest {

    @Test
    fun developerModeUnlocksOnSeventhTapWithinWindow() {
        val unlocker = DeveloperModeUnlocker()
        var t = 1_000L
        val results = (1..7).map { unlocker.tap(t.also { t += 300 }, alreadyUnlocked = false) }
        assertEquals(DeveloperModeUnlocker.Result.None, results[0])
        assertEquals(DeveloperModeUnlocker.Result.Progress(4), results[2])
        assertEquals(DeveloperModeUnlocker.Result.Unlocked, results[6])
    }

    @Test
    fun developerModeTapCountResetsAfterPause() {
        val unlocker = DeveloperModeUnlocker()
        repeat(5) { unlocker.tap(1_000L + it * 100, false) }
        // Long pause restarts the count
        assertEquals(DeveloperModeUnlocker.Result.None, unlocker.tap(10_000L, false))
        assertEquals(DeveloperModeUnlocker.Result.AlreadyUnlocked, unlocker.tap(10_100L, true))
    }

    @Test
    fun stockStatusMatchesServerRules() {
        assertEquals("Out of Stock", computeStockStatus(0, 3))
        assertEquals("Critical", computeStockStatus(1, 3))
        assertEquals("Low Stock", computeStockStatus(3, 3))
        assertEquals("Normal", computeStockStatus(4, 3))
    }

    @Test
    fun simulationProducesLabelledInventoryForEachLevel() {
        val sim = SimulationState(enabled = true, quantity = 10, maxCapacity = 10, unitWeightGrams = 300, reorderThreshold = 3)
        for (level in listOf("Normal", "Low Stock", "Critical", "Out of Stock")) {
            val inv = sim.copy(quantity = sim.quantityFor(level)).toInventory("Soft Drinks")
            assertEquals(level, inv.status)
            assertEquals("simulation", inv.mode)
            assertEquals(inv.quantity * 300, inv.totalWeightGrams)
        }
        val offline = sim.copy(esp32Disconnected = true).toInventory("Soft Drinks")
        assertNull(offline.rawReading)
        assertTrue(offline.sensorStatus.contains("OFFLINE"))
    }

    @Test
    fun measurementUnitsFormat() {
        assertEquals("3,000 g", MeasurementUnit.GRAMS.format(3000))
        assertEquals("3.00 kg", MeasurementUnit.KILOGRAMS.format(3000))
        assertEquals("6.61 lb", MeasurementUnit.POUNDS.format(3000))
    }
}
