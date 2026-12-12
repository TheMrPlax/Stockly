package com.example.stockly.data

/**
 * Display values for one product. A product linked to the load-cell shelf takes its quantity,
 * capacity, measured weight and status from the live reading while one is available; otherwise
 * every value comes from the saved product.
 */
data class ProductView(
    val product: SavedProduct,
    val quantity: Int,
    val maxCapacity: Int,
    val reorderThreshold: Int,
    val unitWeightGrams: Int?,
    /** Total weight in grams, or null if unknown. */
    val weightGrams: Int?,
    /** True when [weightGrams] is a load-cell measurement rather than quantity × unit weight. */
    val weightMeasured: Boolean,
    val status: String,
    /** Values currently come from the live shelf (or the developer simulation of it). */
    val live: Boolean,
    /** Values come from the developer simulation overlay. */
    val simulated: Boolean = false,
) {
    val id: String get() = product.id
    val name: String get() = product.name
    val fillFraction: Float get() = if (maxCapacity > 0) (quantity.toFloat() / maxCapacity).coerceIn(0f, 1f) else 0f
    val needsAttention: Boolean get() = status != StockTransitions.STATUS_NORMAL

    fun asInventory() = InventoryState(
        productName = product.name,
        quantity = quantity,
        maxCapacity = maxCapacity,
        unitWeightGrams = unitWeightGrams ?: 0,
        totalWeightGrams = weightGrams ?: 0,
        reorderThreshold = reorderThreshold,
        status = status,
    )
}

fun SavedProduct.view(live: InventoryState, liveAvailable: Boolean, simulated: Boolean = false): ProductView =
    if (linkedToSensor && liveAvailable) {
        ProductView(
            product = this,
            quantity = live.quantity,
            maxCapacity = live.maxCapacity,
            reorderThreshold = live.reorderThreshold,
            unitWeightGrams = unitWeightGrams ?: live.unitWeightGrams,
            weightGrams = live.totalWeightGrams,
            weightMeasured = true,
            status = live.status,
            live = true,
            simulated = simulated,
        )
    } else {
        ProductView(
            product = this,
            quantity = quantity,
            maxCapacity = maxCapacity,
            reorderThreshold = reorderThreshold,
            unitWeightGrams = unitWeightGrams,
            weightGrams = unitWeightGrams?.let { it * quantity },
            weightMeasured = false,
            status = computeStockStatus(quantity, reorderThreshold),
            live = false,
        )
    }

/**
 * Everything the screens show about inventory, derived from one place: saved products
 * ([ProductStore]), the dashboard selection, and the live shelf reading ([StocklyRepository]).
 */
data class InventorySnapshot(
    val views: List<ProductView> = emptyList(),
    /** Product featured on the Dashboard. */
    val selected: ProductView? = null,
    /** Product linked to the load-cell shelf, if any. */
    val linked: ProductView? = null,
    /** True when a live (or simulated) shelf reading is available. */
    val liveAvailable: Boolean = false,
    val simulated: Boolean = false,
    /** True until [ProductStore] has loaded (always loaded synchronously today). */
    val loading: Boolean = false,
) {
    fun view(id: String?): ProductView? = id?.let { i -> views.firstOrNull { it.id == i } }

    fun count(status: String): Int = views.count { it.status == status }

    /** Products that need attention, most severe first. */
    val attention: List<ProductView>
        get() = views.filter { it.needsAttention }.sortedBy { severityRank(it.status) }

    companion object {
        fun severityRank(status: String): Int = when (status) {
            StockTransitions.STATUS_OUT -> 0
            StockTransitions.STATUS_CRITICAL -> 1
            StockTransitions.STATUS_LOW -> 2
            else -> 3
        }

        /** Pure builder (unit-tested): merges products with the live reading and resolves selection. */
        fun build(
            products: List<SavedProduct>,
            selectedId: String?,
            live: InventoryState,
            liveAvailable: Boolean,
            simulated: Boolean,
        ): InventorySnapshot {
            val views = products.map { it.view(live, liveAvailable, simulated) }
            val linked = views.firstOrNull { it.product.linkedToSensor }
            val selected = views.firstOrNull { it.id == selectedId } ?: linked ?: views.firstOrNull()
            return InventorySnapshot(views, selected, linked, liveAvailable, simulated)
        }
    }
}
