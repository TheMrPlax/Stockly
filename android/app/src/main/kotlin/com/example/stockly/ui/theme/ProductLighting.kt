package com.example.stockly.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.stockly.data.ProductCatalog
import com.example.stockly.data.SavedProduct
import kotlin.math.sqrt

/**
 * Ambient light for one product: the colour that softly lights the background behind the UI,
 * and a relative [strength] (1 = normal) for colours that should stay quieter, e.g. water.
 */
@Immutable
data class AmbientLight(val color: Color, val strength: Float = 1f) {
    /**
     * Glow opacity for this light. Bright hues (yellow, cyan) read much stronger than deep ones
     * (blue, red) at the same opacity, so opacity is scaled by luminance to keep every product
     * equally restrained.
     */
    fun glowAlpha(base: Float): Float {
        val l = color.luminance().coerceAtLeast(0.04f)
        val balance = sqrt(REFERENCE_LUMINANCE / l).coerceIn(0.6f, 1.25f)
        return (base * balance * strength).coerceIn(0f, 0.4f)
    }

    private companion object {
        /** Luminance of the default electric blue; colours are balanced against it. */
        const val REFERENCE_LUMINANCE = 0.23f
    }
}

/**
 * The single place that decides which ambient colour a product gets. To tune or add a product,
 * edit [byTemplate]. Products without an entry use their own saved accent colour (product
 * metadata); no product at all uses the default Stockly electric blue.
 */
object ProductLighting {
    val Default = AmbientLight(ElectricBlue)

    /** Tuned ambient colours for built-in products, keyed by [ProductCatalog] template id. */
    val byTemplate: Map<String, AmbientLight> = mapOf(
        "coca_cola" to AmbientLight(Color(0xFFD0121F)), // deep Coca-Cola red
        "pepsi" to AmbientLight(Color(0xFF1F5FE0)), // Pepsi blue
        "sprite" to AmbientLight(Color(0xFF1DB85C)), // fresh green
        "fanta" to AmbientLight(Color(0xFFFF7A1A)), // orange
        "water" to AmbientLight(Color(0xFF3CC4E6), strength = 0.8f), // subtle cyan
        "juice" to AmbientLight(Color(0xFFFFA81F)),
        "milk" to AmbientLight(Color(0xFF8FB8FF), strength = 0.85f),
        "chips" to AmbientLight(Color(0xFFFFC21F)),
        "biscuits" to AmbientLight(Color(0xFFD08A45)),
        "chocolate" to AmbientLight(Color(0xFFB0703F)),
        "rice" to AmbientLight(Color(0xFF5FCB9A)),
        "sugar" to AmbientLight(Color(0xFFF48FB1), strength = 0.85f),
        "cooking_oil" to AmbientLight(Color(0xFFF2C230)),
    )

    /**
     * Light for [product]. A built-in product keeps its tuned colour unless its accent was changed
     * in the editor, in which case the chosen accent wins.
     */
    fun lightFor(product: SavedProduct?): AmbientLight {
        if (product == null) return Default
        val template = ProductCatalog.byId(product.templateId)
        val tuned = product.templateId?.let(byTemplate::get)
        if (tuned != null && template != null && template.accent == product.accent) return tuned
        return if (product.accent == ProductCatalog.custom.accent) Default else AmbientLight(Color(product.accent))
    }
}
