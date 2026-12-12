package com.example.stockly.ui.products

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.example.stockly.data.InventoryHub
import com.example.stockly.data.InventorySnapshot
import com.example.stockly.data.ProductCatalog
import com.example.stockly.data.ProductCategory
import com.example.stockly.data.SaveResult
import com.example.stockly.data.SavedProduct
import com.example.stockly.data.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Screens of the product flow, shown on top of the tab content. */
sealed interface ProductRoute {
    data object Library : ProductRoute

    /** Add (from a template, or a copy of [copyOfId] for another location) or edit [productId]. */
    data class Editor(
        val templateId: String? = null,
        val productId: String? = null,
        val copyOfId: String? = null,
        /** Pre-filled name for a custom product (e.g. the search text). */
        val prefillName: String? = null,
    ) : ProductRoute

    data class Detail(val productId: String) : ProductRoute
}

/** Product navigation + editor state. All product data and changes go through [InventoryHub]. */
class ProductsViewModel(application: Application) : AndroidViewModel(application) {
    private val hub = InventoryHub.getInstance(application)
    private val settingsStore = SettingsStore.getInstance(application)

    val products: StateFlow<List<SavedProduct>> = hub.products
    val snapshot: StateFlow<InventorySnapshot> = hub.snapshot

    private val _stack = MutableStateFlow<List<ProductRoute>>(emptyList())
    val stack: StateFlow<List<ProductRoute>> = _stack.asStateFlow()

    /** Library search/filter, kept here so they survive opening a template and coming back. */
    var libraryQuery by mutableStateOf("")
    var libraryCategory by mutableStateOf<ProductCategory?>(null)

    /** Photos imported by an editor that may not end up saved; cleaned up when editors close. */
    private val pendingImages = mutableSetOf<String>()

    // ------------------------------------------------------------------ navigation
    fun open(route: ProductRoute) = _stack.update { it + route }
    fun back() = setStack(_stack.value.dropLast(1))
    fun closeAll() = setStack(emptyList())

    fun openLibrary() {
        libraryQuery = ""
        libraryCategory = null
        open(ProductRoute.Library)
    }

    /** Clears the product flow and shows [route] alone (e.g. the detail of a product just added). */
    fun showOnly(route: ProductRoute) = setStack(listOf(route))

    private fun setStack(routes: List<ProductRoute>) {
        _stack.value = routes
        if (routes.none { it is ProductRoute.Editor }) sweepPendingImages()
    }

    private fun sweepPendingImages() {
        pendingImages.forEach(hub::discardUnsavedImage)
        pendingImages.clear()
    }

    override fun onCleared() = sweepPendingImages()

    // ------------------------------------------------------------------ products
    fun get(id: String): SavedProduct? = hub.get(id)

    fun findDuplicate(name: String, location: String, excludeId: String?) = hub.findDuplicate(name, location, excludeId)

    /** Initial editor state for a route. */
    fun draftFor(route: ProductRoute.Editor): SavedProduct? {
        route.productId?.let { return hub.get(it) }
        route.copyOfId?.let { id ->
            val src = hub.get(id) ?: return null
            return src.copy(
                id = java.util.UUID.randomUUID().toString(),
                location = "",
                quantity = 0,
                linkedToSensor = false,
                imagePath = null,
                createdAt = System.currentTimeMillis(),
            )
        }
        val template = ProductCatalog.byId(route.templateId) ?: ProductCatalog.custom
        return SavedProduct.fromTemplate(template, settingsStore.current.defaultThreshold)
    }

    fun save(product: SavedProduct): SaveResult = hub.save(product)
    fun delete(id: String) = hub.delete(id)
    fun setLinked(id: String, linked: Boolean) = hub.setLinked(id, linked)
    fun select(id: String) = hub.select(id)

    suspend fun importImage(uri: Uri): String? = hub.importImage(uri)?.also { pendingImages += it }

    // ------------------------------------------------------------------ stock
    fun liveControlsEnabled(): Boolean = hub.liveControlsEnabled()
    fun adjust(product: SavedProduct, delta: Int) = hub.adjust(product.id, delta)
    fun fill(product: SavedProduct) = hub.fill(product.id)
    fun setQuantity(product: SavedProduct, quantity: Int) = hub.setQuantity(product.id, quantity)
}
