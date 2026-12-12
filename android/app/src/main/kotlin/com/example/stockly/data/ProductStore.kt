package com.example.stockly.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * A product the user keeps in inventory. Separate from [ProductTemplate]: a template only
 * pre-fills these fields. Several products may share a template (e.g. one per shelf).
 */
data class SavedProduct(
    val id: String = UUID.randomUUID().toString(),
    val templateId: String? = null,
    val name: String,
    val category: ProductCategory,
    val art: ProductArt,
    val accent: Long,
    val unit: StockUnit,
    val unitWeightGrams: Int?,
    /** Shelf / location label; distinguishes several records of the same product. */
    val location: String = "",
    val quantity: Int = 0,
    val maxCapacity: Int = 10,
    val reorderThreshold: Int = 3,
    /** Absolute path of a photo copied into app storage, or null to use the illustration. */
    val imagePath: String? = null,
    /** When true the quantity/weight come from the live load-cell shelf (server). */
    val linkedToSensor: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
) {
    val status: String get() = computeStockStatus(quantity, reorderThreshold)

    /** Key used to detect accidental duplicates: same name at the same location. */
    val duplicateKey: String get() = duplicateKeyOf(name, location)

    companion object {
        fun duplicateKeyOf(name: String, location: String): String =
            name.trim().lowercase(Locale.ROOT) + "|" + location.trim().lowercase(Locale.ROOT)

        fun fromTemplate(t: ProductTemplate, defaultThreshold: Int): SavedProduct = SavedProduct(
            templateId = t.id.takeIf { it != ProductCatalog.CUSTOM_ID },
            name = t.name,
            category = t.category,
            art = t.art,
            accent = t.accent,
            unit = t.unit,
            unitWeightGrams = t.defaultUnitWeightGrams,
            quantity = 0,
            maxCapacity = 10,
            reorderThreshold = defaultThreshold.coerceIn(1, 9),
        )
    }
}

sealed interface SaveResult {
    data class Saved(val product: SavedProduct) : SaveResult
    data class Duplicate(val existing: SavedProduct) : SaveResult
    data class Invalid(val reason: String) : SaveResult
}

/** Persists saved products as JSON in SharedPreferences and exposes them as a StateFlow. */
class ProductStore private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("stockly_products", Context.MODE_PRIVATE)
    private val imageDir = File(appContext.filesDir, "product_images")
    private val _products = MutableStateFlow(read())
    val products: StateFlow<List<SavedProduct>> = _products.asStateFlow()

    /** Product chosen for the Dashboard (persisted). Null means "linked product, else first". */
    private val _selectedId = MutableStateFlow(prefs.getString(KEY_SELECTED, null)?.takeIf { id -> _products.value.any { it.id == id } })
    val selectedId: StateFlow<String?> = _selectedId.asStateFlow()

    fun select(id: String?) {
        if (id != null && get(id) == null) return
        _selectedId.value = id
        prefs.edit().putString(KEY_SELECTED, id).apply()
    }

    fun get(id: String): SavedProduct? = _products.value.firstOrNull { it.id == id }

    fun findDuplicate(name: String, location: String, excludeId: String? = null): SavedProduct? {
        val key = SavedProduct.duplicateKeyOf(name, location)
        return _products.value.firstOrNull { it.id != excludeId && it.duplicateKey == key }
    }

    /** Adds a new product or replaces the one with the same id. Rejects name+location duplicates. */
    @Synchronized
    fun save(product: SavedProduct): SaveResult {
        val clean = product.copy(name = product.name.trim(), location = product.location.trim())
        validate(clean)?.let { return SaveResult.Invalid(it) }
        findDuplicate(clean.name, clean.location, excludeId = clean.id)?.let { return SaveResult.Duplicate(it) }
        val previous = get(clean.id)
        val saved = clean.copy(updatedAt = System.currentTimeMillis())
        _products.update { list ->
            val withoutOtherLinks = if (saved.linkedToSensor) list.map { if (it.id != saved.id && it.linkedToSensor) it.copy(linkedToSensor = false) else it } else list
            if (previous == null) withoutOtherLinks + saved else withoutOtherLinks.map { if (it.id == saved.id) saved else it }
        }
        if (previous?.imagePath != null && previous.imagePath != saved.imagePath) deleteImage(previous.imagePath)
        persist()
        return SaveResult.Saved(saved)
    }

    @Synchronized
    fun delete(id: String) {
        val removed = get(id) ?: return
        _products.update { list -> list.filterNot { it.id == id } }
        removed.imagePath?.let(::deleteImage)
        if (_selectedId.value == id) select(null)
        persist()
    }

    @Synchronized
    fun adjustQuantity(id: String, delta: Int) = mutate(id) { it.copy(quantity = (it.quantity + delta).coerceIn(0, it.maxCapacity)) }

    @Synchronized
    fun setQuantity(id: String, quantity: Int) = mutate(id) { it.copy(quantity = quantity.coerceIn(0, it.maxCapacity)) }

    /**
     * Stores the latest live shelf reading on the linked product, so the last known count is
     * shown (and survives restarts) while the server is offline. The product keeps ownership of
     * its name, unit weight and threshold; only quantity and capacity come from the shelf.
     * Doesn't touch [SavedProduct.updatedAt], which tracks user edits.
     */
    @Synchronized
    fun syncFromLive(quantity: Int, maxCapacity: Int) {
        val linked = _products.value.firstOrNull { it.linkedToSensor } ?: return
        val cap = maxCapacity.coerceIn(2, 9_999)
        val qty = quantity.coerceIn(0, cap)
        val threshold = linked.reorderThreshold.coerceIn(1, cap - 1)
        if (linked.quantity == qty && linked.maxCapacity == cap && linked.reorderThreshold == threshold) return
        _products.update { list -> list.map { if (it.id == linked.id) it.copy(quantity = qty, maxCapacity = cap, reorderThreshold = threshold) else it } }
        persist()
    }

    /** Links [id] to the live shelf (unlinking any other product), or unlinks it. */
    @Synchronized
    fun setLinked(id: String, linked: Boolean) {
        if (get(id) == null) return
        _products.update { list ->
            list.map {
                when {
                    it.id == id -> it.copy(linkedToSensor = linked, updatedAt = System.currentTimeMillis())
                    linked && it.linkedToSensor -> it.copy(linkedToSensor = false)
                    else -> it
                }
            }
        }
        persist()
    }

    /**
     * Copies a picked image into app storage (downscaled), so it survives restarts and doesn't
     * depend on the source app's permission. Returns the stored file path, or null on failure.
     */
    suspend fun importImage(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = appContext.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= MAX_IMAGE_PX && bounds.outHeight / (sample * 2) >= MAX_IMAGE_PX) sample *= 2
            val bitmap = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null
            imageDir.mkdirs()
            val file = File(imageDir, "${UUID.randomUUID()}.jpg")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            bitmap.recycle()
            file.absolutePath
        }.getOrNull()
    }

    /** Removes an imported image that was never saved to a product (e.g. the editor was cancelled). */
    fun discardUnsavedImage(path: String?) {
        if (path == null) return
        if (_products.value.none { it.imagePath == path }) deleteImage(path)
    }

    private fun deleteImage(path: String) {
        runCatching { File(path).takeIf { it.parentFile == imageDir }?.delete() }
    }

    private inline fun mutate(id: String, transform: (SavedProduct) -> SavedProduct) {
        var changed = false
        _products.update { list ->
            list.map { p ->
                if (p.id == id) transform(p).let { n -> if (n != p) { changed = true; n.copy(updatedAt = System.currentTimeMillis()) } else p } else p
            }
        }
        if (changed) persist()
    }

    private fun validate(p: SavedProduct): String? = when {
        p.name.isBlank() -> "Enter a product name."
        p.maxCapacity !in 1..9_999 -> "Capacity must be between 1 and 9,999."
        p.quantity !in 0..p.maxCapacity -> "Quantity can't exceed capacity."
        p.reorderThreshold !in 1 until p.maxCapacity.coerceAtLeast(2) -> "Reorder threshold must be below capacity."
        p.unitWeightGrams != null && p.unitWeightGrams !in 1..100_000 -> "Unit weight must be between 1 g and 100 kg."
        else -> null
    }

    private fun persist() {
        val array = JSONArray()
        _products.value.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_PRODUCTS, array.toString()).apply()
    }

    private fun read(): List<SavedProduct> {
        val raw = prefs.getString(KEY_PRODUCTS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i -> runCatching { array.getJSONObject(i).toProduct() }.getOrNull() }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val KEY_PRODUCTS = "saved_products_v1"
        private const val KEY_SELECTED = "selected_product_id"
        private const val MAX_IMAGE_PX = 512

        @Volatile private var instance: ProductStore? = null

        fun getInstance(context: Context): ProductStore =
            instance ?: synchronized(this) { instance ?: ProductStore(context).also { instance = it } }
    }
}

// ------------------------------------------------------------------------------------ JSON

internal fun SavedProduct.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("templateId", templateId ?: JSONObject.NULL)
    put("name", name)
    put("category", category.name)
    put("art", art.name)
    put("accent", accent)
    put("unit", unit.name)
    put("unitWeightGrams", unitWeightGrams ?: JSONObject.NULL)
    put("location", location)
    put("quantity", quantity)
    put("maxCapacity", maxCapacity)
    put("reorderThreshold", reorderThreshold)
    put("imagePath", imagePath ?: JSONObject.NULL)
    put("linkedToSensor", linkedToSensor)
    put("createdAt", createdAt)
    put("updatedAt", updatedAt)
}

internal fun JSONObject.toProduct(): SavedProduct = SavedProduct(
    id = getString("id"),
    templateId = optStringOrNull("templateId"),
    name = getString("name"),
    category = enumOr(optString("category"), ProductCategory.OTHER),
    art = enumOr(optString("art"), ProductArt.GENERIC_BOX),
    accent = optLong("accent", ProductCatalog.custom.accent),
    unit = enumOr(optString("unit"), StockUnit.PIECE),
    unitWeightGrams = if (isNull("unitWeightGrams") || !has("unitWeightGrams")) null else getInt("unitWeightGrams"),
    location = optString("location", ""),
    quantity = optInt("quantity", 0),
    maxCapacity = optInt("maxCapacity", 10),
    reorderThreshold = optInt("reorderThreshold", 3),
    imagePath = optStringOrNull("imagePath")?.takeIf { File(it).exists() },
    linkedToSensor = optBoolean("linkedToSensor", false),
    createdAt = optLong("createdAt", 0L),
    updatedAt = optLong("updatedAt", 0L),
)

private fun JSONObject.optStringOrNull(key: String): String? = if (!has(key) || isNull(key)) null else getString(key)

private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
    name?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: fallback
