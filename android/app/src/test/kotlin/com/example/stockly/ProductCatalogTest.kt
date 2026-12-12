package com.example.stockly

import com.example.stockly.data.ProductCatalog
import com.example.stockly.data.ProductCategory
import com.example.stockly.data.SavedProduct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductCatalogTest {
    @Test
    fun catalogHasAllBuiltInProductsWithUniqueIds() {
        val names = ProductCatalog.templates.map { it.name }
        listOf("Coca-Cola", "Pepsi", "Sprite", "Fanta", "Bottled Water", "Milk", "Juice", "Chips", "Biscuits", "Chocolate", "Rice", "Sugar", "Cooking Oil")
            .forEach { assertTrue("missing $it", it in names) }
        assertEquals(ProductCatalog.templates.size, ProductCatalog.templates.map { it.id }.toSet().size)
    }

    @Test
    fun searchFiltersByNameAndCategory() {
        assertEquals(listOf("Pepsi"), ProductCatalog.search("peps", null).map { it.name })
        assertTrue(ProductCatalog.search("", ProductCategory.PANTRY).all { it.category == ProductCategory.PANTRY })
        assertTrue(ProductCatalog.search("pepsi", ProductCategory.SNACKS).isEmpty())
    }

    @Test
    fun duplicateKeyIgnoresCaseAndWhitespaceButNotLocation() {
        assertEquals(SavedProduct.duplicateKeyOf(" Coca-Cola ", "Shelf A"), SavedProduct.duplicateKeyOf("coca-cola", "shelf a "))
        assertNotEquals(SavedProduct.duplicateKeyOf("Coca-Cola", "Shelf A"), SavedProduct.duplicateKeyOf("Coca-Cola", "Shelf B"))
    }

    @Test
    fun fromTemplateKeepsTemplateDefaultsAndCustomHasNoTemplateId() {
        val coke = SavedProduct.fromTemplate(ProductCatalog.byId("coca_cola")!!, defaultThreshold = 3)
        assertEquals("coca_cola", coke.templateId)
        assertEquals(355, coke.unitWeightGrams)
        assertNull(SavedProduct.fromTemplate(ProductCatalog.custom, 3).templateId)
    }
}
