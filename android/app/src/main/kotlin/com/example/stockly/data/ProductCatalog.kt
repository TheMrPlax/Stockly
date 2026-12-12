package com.example.stockly.data

/**
 * Built-in product templates. These are a read-only catalog used to pre-fill the Add Product
 * form; they are never shown as inventory. Actual inventory lives in [ProductStore].
 */
enum class ProductCategory(val label: String) {
    BEVERAGES("Beverages"),
    DAIRY("Dairy"),
    SNACKS("Snacks"),
    PANTRY("Pantry"),
    OTHER("Other"),
}

/** Illustration drawn for a product (see ui/products/ProductArtwork.kt). */
enum class ProductArt(val label: String) {
    SODA_CAN("Can"),
    WATER_BOTTLE("Bottle"),
    MILK_CARTON("Carton"),
    JUICE_BOX("Juice box"),
    CHIPS_BAG("Snack bag"),
    BISCUIT_PACK("Pack"),
    CHOCOLATE_BAR("Bar"),
    RICE_SACK("Sack"),
    SUGAR_BAG("Bag"),
    OIL_BOTTLE("Jug"),
    GENERIC_BOX("Box"),
}

/** Counting unit for a product ("12 cans"). */
enum class StockUnit(val singular: String, val plural: String) {
    CAN("can", "cans"),
    BOTTLE("bottle", "bottles"),
    CARTON("carton", "cartons"),
    BAG("bag", "bags"),
    PACK("pack", "packs"),
    BAR("bar", "bars"),
    BOX("box", "boxes"),
    PIECE("piece", "pieces");

    fun label(count: Int): String = if (count == 1) singular else plural
}

data class ProductTemplate(
    val id: String,
    val name: String,
    val category: ProductCategory,
    val art: ProductArt,
    /** Main brand-like accent (ARGB). */
    val accent: Long,
    /** Secondary colour used for labels/details in the illustration (ARGB). */
    val secondary: Long,
    val unit: StockUnit,
    /** Suggested weight of one unit in grams; editable when adding. */
    val defaultUnitWeightGrams: Int?,
)

object ProductCatalog {
    const val CUSTOM_ID = "custom"

    val templates: List<ProductTemplate> = listOf(
        ProductTemplate("coca_cola", "Coca-Cola", ProductCategory.BEVERAGES, ProductArt.SODA_CAN, 0xFFE41E2B, 0xFFFFFFFF, StockUnit.CAN, 355),
        ProductTemplate("pepsi", "Pepsi", ProductCategory.BEVERAGES, ProductArt.SODA_CAN, 0xFF1F5BD6, 0xFFE32934, StockUnit.CAN, 355),
        ProductTemplate("sprite", "Sprite", ProductCategory.BEVERAGES, ProductArt.SODA_CAN, 0xFF1FA34A, 0xFFFFD23F, StockUnit.CAN, 355),
        ProductTemplate("fanta", "Fanta", ProductCategory.BEVERAGES, ProductArt.SODA_CAN, 0xFFFF8A1F, 0xFF2E5BBA, StockUnit.CAN, 355),
        ProductTemplate("water", "Bottled Water", ProductCategory.BEVERAGES, ProductArt.WATER_BOTTLE, 0xFF4FC3F7, 0xFF1565C0, StockUnit.BOTTLE, 520),
        ProductTemplate("juice", "Juice", ProductCategory.BEVERAGES, ProductArt.JUICE_BOX, 0xFFFFB300, 0xFF7CB342, StockUnit.CARTON, 1050),
        ProductTemplate("milk", "Milk", ProductCategory.DAIRY, ProductArt.MILK_CARTON, 0xFF8FB8FF, 0xFFFFFFFF, StockUnit.CARTON, 1030),
        ProductTemplate("chips", "Chips", ProductCategory.SNACKS, ProductArt.CHIPS_BAG, 0xFFFFC928, 0xFFE53935, StockUnit.BAG, 150),
        ProductTemplate("biscuits", "Biscuits", ProductCategory.SNACKS, ProductArt.BISCUIT_PACK, 0xFFD08A45, 0xFF6D4C41, StockUnit.PACK, 200),
        ProductTemplate("chocolate", "Chocolate", ProductCategory.SNACKS, ProductArt.CHOCOLATE_BAR, 0xFFB0703F, 0xFFE8C26A, StockUnit.BAR, 100),
        ProductTemplate("rice", "Rice", ProductCategory.PANTRY, ProductArt.RICE_SACK, 0xFF5FCB9A, 0xFFF3EBDC, StockUnit.BAG, 1000),
        ProductTemplate("sugar", "Sugar", ProductCategory.PANTRY, ProductArt.SUGAR_BAG, 0xFFF48FB1, 0xFFFFFFFF, StockUnit.BAG, 1000),
        ProductTemplate("cooking_oil", "Cooking Oil", ProductCategory.PANTRY, ProductArt.OIL_BOTTLE, 0xFFF2C230, 0xFF2E7D32, StockUnit.BOTTLE, 920),
    )

    /** Starting point for a completely custom product. */
    val custom = ProductTemplate(CUSTOM_ID, "", ProductCategory.OTHER, ProductArt.GENERIC_BOX, 0xFF3987FF, 0xFFEEF2F8, StockUnit.PIECE, null)

    /** Colours offered in the editor's colour picker (template colours first, then extras). */
    val palette: List<Long> = (templates.map { it.accent } + listOf(0xFF3987FF, 0xFF9275FF, 0xFF42D9E8, 0xFF94A3B8)).distinct()

    fun byId(id: String?): ProductTemplate? = templates.firstOrNull { it.id == id }

    fun search(query: String, category: ProductCategory?): List<ProductTemplate> {
        val q = query.trim()
        return templates.filter { t ->
            (category == null || t.category == category) &&
                (q.isEmpty() || t.name.contains(q, ignoreCase = true) || t.category.label.contains(q, ignoreCase = true))
        }
    }

    /** Secondary (detail) colour for an art style when a product has no template. */
    fun secondaryFor(templateId: String?, art: ProductArt): Long =
        byId(templateId)?.secondary ?: templates.firstOrNull { it.art == art }?.secondary ?: custom.secondary
}
