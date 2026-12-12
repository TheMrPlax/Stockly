package com.example.stockly

import com.example.stockly.ui.components.AmbientGlows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientGlowsTest {
    private fun glows(t: Double, moving: Boolean, alpha: Float = 0.2f) =
        FloatArray(AmbientGlows.SIZE).also { AmbientGlows.fill(it, 1080f, 2340f, t, alpha, moving) }

    @Test fun stillBackgroundLightsOnlyTheThreeStillGlows() {
        val g = glows(12.3, moving = false)
        for (i in 0 until 3) assertTrue("glow $i lit", g[i * 4 + 3] > 0f)
        for (i in 3 until AmbientGlows.COUNT) assertEquals("glow $i off", 0f, g[i * 4 + 3], 0f)
    }

    @Test fun stillGlowsAreTheSameWithAndWithoutMovement() {
        // Glass panels sample the still glows; the moving surface must draw exactly the same ones.
        val still = glows(5.0, moving = false)
        val moving = glows(5.0, moving = true)
        for (k in 0 until 3 * 4) assertEquals(still[k], moving[k], 0f)
    }

    @Test fun movingGlowsActuallyMove() {
        val a = glows(0.0, moving = true)
        val b = glows(2.0, moving = true)
        for (i in 3 until AmbientGlows.COUNT) {
            val moved = a[i * 4] != b[i * 4] || a[i * 4 + 1] != b[i * 4 + 1] || a[i * 4 + 3] != b[i * 4 + 3]
            assertTrue("glow $i changes over time", moved)
        }
    }

    @Test fun productGlowsFollowTheProductStrength() {
        val dim = glows(3.0, moving = true, alpha = 0.1f)
        val bright = glows(3.0, moving = true, alpha = 0.2f)
        for (i in intArrayOf(0, 3, 4, 5)) assertEquals(bright[i * 4 + 3], dim[i * 4 + 3] * 2f, 1e-6f)
        // Violet and cyan keep Stockly's identity regardless of product.
        for (i in intArrayOf(1, 2, 6)) assertEquals(bright[i * 4 + 3], dim[i * 4 + 3], 0f)
    }

    @Test fun alphasStayInRange() {
        var t = 0.0
        while (t < 120.0) {
            val g = glows(t, moving = true, alpha = 0.4f)
            for (i in 0 until AmbientGlows.COUNT) assertTrue(g[i * 4 + 3] in 0f..1f && g[i * 4 + 2] > 0f)
            t += 0.37
        }
    }
}
