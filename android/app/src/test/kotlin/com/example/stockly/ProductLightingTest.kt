package com.example.stockly

import androidx.compose.ui.graphics.Color
import com.example.stockly.data.ProductCatalog
import com.example.stockly.data.SavedProduct
import com.example.stockly.ui.theme.ProductLighting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductLightingTest {

    private fun fromTemplate(id: String, accent: Long? = null): SavedProduct {
        val t = ProductCatalog.byId(id)!!
        return SavedProduct(templateId = t.id, name = t.name, category = t.category, art = t.art, accent = accent ?: t.accent, unit = t.unit, unitWeightGrams = t.defaultUnitWeightGrams)
    }

    @Test
    fun noProductUsesDefaultBlue() {
        assertEquals(ProductLighting.Default, ProductLighting.lightFor(null))
    }

    @Test
    fun builtInProductsUseTheirTunedLight() {
        assertEquals(ProductLighting.byTemplate.getValue("coca_cola"), ProductLighting.lightFor(fromTemplate("coca_cola")))
        assertEquals(ProductLighting.byTemplate.getValue("pepsi"), ProductLighting.lightFor(fromTemplate("pepsi")))
        assertEquals(ProductLighting.byTemplate.getValue("water"), ProductLighting.lightFor(fromTemplate("water")))
    }

    @Test
    fun everyTemplateHasATunedLight() {
        ProductCatalog.templates.forEach { assertTrue(it.id, it.id in ProductLighting.byTemplate) }
    }

    @Test
    fun editedAccentWinsOverTheTunedLight() {
        val purpleCola = fromTemplate("coca_cola", accent = 0xFF9275FF)
        assertEquals(Color(0xFF9275FF), ProductLighting.lightFor(purpleCola).color)
    }

    @Test
    fun customProductUsesItsAccentOrTheDefault() {
        val custom = ProductCatalog.custom
        val plain = SavedProduct(name = "Tea", category = custom.category, art = custom.art, accent = custom.accent, unit = custom.unit, unitWeightGrams = null)
        assertEquals(ProductLighting.Default, ProductLighting.lightFor(plain))
        assertEquals(Color(0xFF42D9E8), ProductLighting.lightFor(plain.copy(accent = 0xFF42D9E8)).color)
    }

    @Test
    fun brightColoursGlowNoStrongerThanDeepOnes() {
        val yellow = ProductLighting.lightFor(fromTemplate("chips")).glowAlpha(0.2f)
        val red = ProductLighting.lightFor(fromTemplate("coca_cola")).glowAlpha(0.2f)
        assertTrue("yellow $yellow should be dimmer than red $red", yellow < red)
        assertTrue(red <= 0.4f)
    }
}
