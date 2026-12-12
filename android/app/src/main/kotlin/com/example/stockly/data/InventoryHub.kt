package com.example.stockly.data

import android.content.Context
import android.net.Uri
import com.example.stockly.notifications.PendingNotification
import com.example.stockly.notifications.StocklyNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Single source of truth for inventory shown anywhere in the app.
 *
 * - Saved products live in [ProductStore] (persisted); the live load-cell reading lives in
 *   [StocklyRepository]. [snapshot] merges them, so Dashboard, Inventory, product screens, Alerts
 *   and Settings all observe the same values and update together.
 * - Every product change goes through this class, which records it in [ActivityStore] and raises
 *   the same stock alerts for manually counted products that the server raises for the live shelf.
 */
class InventoryHub private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val store = ProductStore.getInstance(appContext)
    private val repository = StocklyRepository.getInstance(appContext)
    private val activityStore = ActivityStore.getInstance(appContext)
    private val settings = SettingsStore.getInstance(appContext)
    private val notifications = StocklyNotificationHelper(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val products: StateFlow<List<SavedProduct>> = store.products
    val activity: StateFlow<List<ActivityEntry>> = activityStore.entries

    val snapshot: StateFlow<InventorySnapshot> = combine(
        store.products,
        store.selectedId,
        repository.inventory,
        repository.hasReceivedData,
        repository.simulation,
    ) { products, selectedId, live, hasData, sim ->
        InventorySnapshot.build(products, selectedId, live, liveAvailable = hasData || sim.enabled, simulated = sim.enabled)
    }.stateIn(
        scope,
        SharingStarted.Eagerly,
        InventorySnapshot.build(
            store.products.value, store.selectedId.value, repository.inventory.value,
            repository.hasReceivedData.value || repository.simulation.value.enabled, repository.simulation.value.enabled,
        ),
    )

    init {
        // Stock transitions of manually counted products → history + notifications.
        scope.launch {
            var previous = store.products.value.associateBy { it.id }
            store.products.collect { list ->
                list.forEach { p ->
                    val old = previous[p.id] ?: return@forEach
                    if (p.linkedToSensor || old.linkedToSensor) return@forEach // live shelf has its own alerts
                    StockTransitions.between(p.name, p.unit, old.status, p.status, old.quantity, p.quantity)
                        ?.let { recordTransition(p, it) }
                }
                previous = list.associateBy { it.id }
            }
        }
        // Keep the linked product's stored count in step with the real shelf (not the simulation).
        scope.launch {
            combine(repository.liveInventory, repository.hasReceivedData) { live, has -> if (has) live.quantity to live.maxCapacity else null }
                .distinctUntilChanged()
                .collect { reading -> reading?.let { (qty, cap) -> store.syncFromLive(qty, cap) } }
        }
    }

    // ------------------------------------------------------------------ queries
    fun get(id: String): SavedProduct? = store.get(id)
    fun findDuplicate(name: String, location: String, excludeId: String?) = store.findDuplicate(name, location, excludeId)

    /** Whether live-shelf controls can act on the server. */
    fun liveControlsEnabled(): Boolean = repository.hasReceivedData.value && !repository.simulation.value.enabled

    // ------------------------------------------------------------------ mutations
    fun save(product: SavedProduct): SaveResult {
        val before = store.get(product.id)
        val result = store.save(product)
        if (result !is SaveResult.Saved) return result
        val saved = result.product
        if (before == null) {
            store.select(saved.id)
            log(ActivityKind.PRODUCT_ADDED, saved, "${saved.name} added${saved.location.ifBlank { null }?.let { " at $it" } ?: ""} with ${saved.quantity} ${saved.unit.label(saved.quantity)}.")
        } else {
            val changes = describeChanges(before, saved)
            if (changes.isNotEmpty()) log(ActivityKind.PRODUCT_UPDATED, saved, "${saved.name}: ${changes.joinToString(", ")}.")
        }
        if (saved.linkedToSensor) repository.pushLinkedProduct(saved)
        return result
    }

    fun delete(id: String) {
        val product = store.get(id) ?: return
        store.delete(id)
        log(ActivityKind.PRODUCT_REMOVED, product, "${product.name}${product.location.ifBlank { null }?.let { " ($it)" } ?: ""} removed from inventory.")
    }

    /** Features [id] on the Dashboard. */
    fun select(id: String) = store.select(id)

    fun setLinked(id: String, linked: Boolean) {
        val product = store.get(id) ?: return
        if (product.linkedToSensor == linked) return
        store.setLinked(id, linked)
        log(
            ActivityKind.PRODUCT_UPDATED, product,
            if (linked) "${product.name} linked to the load-cell shelf." else "${product.name} unlinked from the load-cell shelf.",
        )
        if (linked) {
            store.select(id)
            store.get(id)?.let(repository::pushLinkedProduct)
        }
    }

    fun adjust(id: String, delta: Int) {
        val product = store.get(id) ?: return
        if (product.linkedToSensor) {
            if (!liveControlsEnabled()) return
            if (delta < 0) repository.decreaseStock(-delta) else if (delta > 0) repository.increaseStock(delta)
        } else {
            store.adjustQuantity(id, delta)
        }
    }

    fun fill(id: String) {
        val product = store.get(id) ?: return
        if (product.linkedToSensor) {
            if (liveControlsEnabled()) repository.restock()
        } else {
            store.setQuantity(id, product.maxCapacity)
        }
    }

    fun setQuantity(id: String, quantity: Int) {
        val product = store.get(id) ?: return
        if (!product.linkedToSensor) store.setQuantity(id, quantity)
    }

    /** Sets the reorder threshold of a product; for the linked product the server follows. */
    fun setThreshold(id: String, threshold: Int) {
        val product = store.get(id) ?: return
        save(product.copy(reorderThreshold = threshold))
    }

    /** Unit weight of the live shelf: the linked product's weight if there is one, else the server's. */
    fun setLiveUnitWeight(grams: Int) {
        val linked = store.products.value.firstOrNull { it.linkedToSensor }
        if (linked != null) save(linked.copy(unitWeightGrams = grams)) else repository.updateUnitWeight(grams)
    }

    suspend fun importImage(uri: Uri): String? = store.importImage(uri)
    fun discardUnsavedImage(path: String?) = store.discardUnsavedImage(path)

    fun clearActivity() = activityStore.clear()

    // ------------------------------------------------------------------ helpers
    private fun recordTransition(product: SavedProduct, t: StockTransition) {
        activityStore.add(
            ActivityEntry(
                kind = t.kind,
                productId = product.id,
                productName = product.name,
                message = t.message,
                status = product.status,
                quantity = product.quantity,
            ),
        )
        val kind = t.kind.notificationKind ?: return
        notifications.showAlert(PendingNotification(notificationIdFor(product.id), "${t.title} · ${product.name}", t.message, kind))
    }

    private fun log(kind: ActivityKind, product: SavedProduct, message: String) {
        activityStore.add(ActivityEntry(kind = kind, productId = product.id, productName = product.name, message = message, quantity = product.quantity))
    }

    private fun describeChanges(a: SavedProduct, b: SavedProduct): List<String> {
        val unit = settings.current.measurementUnit
        fun grams(g: Int?) = g?.let(unit::format) ?: "not set"
        return buildList {
            if (a.name != b.name) add("renamed from ${a.name}")
            if (a.location != b.location) add("location ${a.location.ifBlank { "none" }} → ${b.location.ifBlank { "none" }}")
            if (a.category != b.category) add("category ${b.category.label}")
            if (a.unitWeightGrams != b.unitWeightGrams) add("unit weight ${grams(a.unitWeightGrams)} → ${grams(b.unitWeightGrams)}")
            if (a.quantity != b.quantity && !b.linkedToSensor) add("quantity ${a.quantity} → ${b.quantity}")
            if (a.maxCapacity != b.maxCapacity && !b.linkedToSensor) add("capacity ${a.maxCapacity} → ${b.maxCapacity}")
            if (a.reorderThreshold != b.reorderThreshold) add("reorder at ${a.reorderThreshold} → ${b.reorderThreshold}")
            if (a.unit != b.unit) add("counted in ${b.unit.plural}")
            if (a.art != b.art || a.accent != b.accent || a.imagePath != b.imagePath) add("new look")
        }
    }

    companion object {
        /** One notification slot per product (a newer alert replaces the older one). */
        fun notificationIdFor(productId: String): Int = 10_000 + (productId.hashCode() and 0x7FFFFFFF) % 1_000_000

        @Volatile private var instance: InventoryHub? = null

        fun getInstance(context: Context): InventoryHub =
            instance ?: synchronized(this) { instance ?: InventoryHub(context).also { instance = it } }
    }
}
