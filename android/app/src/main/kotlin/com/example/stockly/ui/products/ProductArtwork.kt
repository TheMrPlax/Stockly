package com.example.stockly.ui.products

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.stockly.data.ProductArt
import com.example.stockly.data.ProductCatalog
import com.example.stockly.data.ProductTemplate
import com.example.stockly.data.SavedProduct
import com.example.stockly.ui.theme.StocklyTheme
import android.util.LruCache
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/** Product visual inside a tinted tile: the user's photo if set, otherwise the illustration. */
@Composable
fun ProductVisual(product: SavedProduct, modifier: Modifier = Modifier, corner: Dp = 18.dp) {
    ProductTile(
        art = product.art,
        accent = Color(product.accent),
        secondary = Color(ProductCatalog.secondaryFor(product.templateId, product.art)),
        imagePath = product.imagePath,
        modifier = modifier,
        corner = corner,
    )
}

@Composable
fun TemplateVisual(template: ProductTemplate, modifier: Modifier = Modifier, corner: Dp = 18.dp) {
    ProductTile(template.art, Color(template.accent), Color(template.secondary), null, modifier, corner)
}

@Composable
fun ProductTile(
    art: ProductArt,
    accent: Color,
    secondary: Color,
    imagePath: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 18.dp,
) {
    val c = StocklyTheme.colors
    val shape = RoundedCornerShape(corner)
    val photo = rememberStoredImage(imagePath)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(lerp(c.surfaceElevated, accent, 0.30f), lerp(c.surfaceSunken, accent, 0.10f)),
                ),
            )
            .border(1.dp, accent.copy(alpha = 0.35f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) {
            Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            // Soft spotlight + floor shadow behind the illustration.
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    Brush.radialGradient(listOf(accent.copy(alpha = 0.38f), Color.Transparent), center = Offset(size.width * 0.5f, size.height * 0.42f), radius = size.minDimension * 0.55f),
                    radius = size.minDimension * 0.55f,
                    center = Offset(size.width * 0.5f, size.height * 0.42f),
                )
                drawOval(
                    Color.Black.copy(alpha = 0.32f),
                    topLeft = Offset(size.width * 0.22f, size.height * 0.86f),
                    size = Size(size.width * 0.56f, size.height * 0.07f),
                )
            }
            ProductArtwork(art, accent, secondary, Modifier.fillMaxSize().padding(corner / 3))
        }
    }
}

@Composable
private fun rememberStoredImage(path: String?): ImageBitmap? {
    // Start from the cached bitmap (no flicker when a tile scrolls back in), then confirm on IO.
    val image by produceState(path?.let(StoredImageCache::peek), path) {
        value = if (path == null) null else StoredImageCache.load(path)
    }
    return image
}

/**
 * Decoded product photos shared by every tile that shows them. A shelf can show the same photo
 * up to 20 times on one screen; without this each tile decoded its own copy of the JPEG.
 * Entries are checked against the file's modification time, and concurrent requests for the
 * same file share one decode.
 */
private object StoredImageCache {
    private class Entry(val bitmap: ImageBitmap, val stamp: Long, val bytes: Int)

    private val memory = object : LruCache<String, Entry>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Entry) = value.bytes
    }
    private val inFlight = HashMap<String, Deferred<ImageBitmap?>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun peek(path: String): ImageBitmap? = memory.get(path)?.bitmap

    suspend fun load(path: String): ImageBitmap? {
        val job = synchronized(inFlight) {
            inFlight.getOrPut(path) {
                scope.async { decode(path) }.also { d ->
                    d.invokeOnCompletion { synchronized(inFlight) { inFlight.remove(path, d) } }
                }
            }
        }
        return job.await()
    }

    private fun decode(path: String): ImageBitmap? = runCatching {
        val file = File(path)
        if (!file.exists()) {
            memory.remove(path)
            return@runCatching null
        }
        val stamp = file.lastModified()
        memory.get(path)?.takeIf { it.stamp == stamp }?.let { return@runCatching it.bitmap }
        val bitmap = BitmapFactory.decodeFile(path) ?: return@runCatching null
        bitmap.prepareToDraw()
        bitmap.asImageBitmap().also { memory.put(path, Entry(it, stamp, bitmap.allocationByteCount)) }
    }.getOrNull()
}

/** Vector illustration for each [ProductArt], drawn into a square area. */
@Composable
fun ProductArtwork(art: ProductArt, accent: Color, secondary: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val side = size.minDimension
        val dx = (size.width - side) / 2
        val dy = (size.height - side) / 2
        translateInto(dx, dy) {
            val s = Size(side, side)
            when (art) {
                ProductArt.SODA_CAN -> drawCan(s, accent, secondary)
                ProductArt.WATER_BOTTLE -> drawWaterBottle(s, accent, secondary)
                ProductArt.MILK_CARTON -> drawMilkCarton(s, accent, secondary)
                ProductArt.JUICE_BOX -> drawJuiceBox(s, accent, secondary)
                ProductArt.CHIPS_BAG -> drawChipsBag(s, accent, secondary)
                ProductArt.BISCUIT_PACK -> drawBiscuits(s, accent, secondary)
                ProductArt.CHOCOLATE_BAR -> drawChocolate(s, accent, secondary)
                ProductArt.RICE_SACK -> drawRiceSack(s, accent, secondary)
                ProductArt.SUGAR_BAG -> drawSugarBag(s, accent, secondary)
                ProductArt.OIL_BOTTLE -> drawOilBottle(s, accent, secondary)
                ProductArt.GENERIC_BOX -> drawBox(s, accent, secondary)
            }
        }
    }
}

// ------------------------------------------------------------------------------ helpers

private inline fun DrawScope.translateInto(dx: Float, dy: Float, block: DrawScope.() -> Unit) {
    drawContext.transform.translate(dx, dy)
    block()
    drawContext.transform.translate(-dx, -dy)
}

private fun Color.dark(f: Float) = lerp(this, Color.Black, f)
private fun Color.light(f: Float) = lerp(this, Color.White, f)

/** Horizontal cylinder shading: dark edges, bright band left of centre. */
private fun cylinder(base: Color, left: Float, right: Float) = Brush.horizontalGradient(
    0f to base.dark(0.35f), 0.28f to base.light(0.22f), 0.55f to base, 1f to base.dark(0.45f),
    startX = left, endX = right,
)

private fun DrawScope.shine(x: Float, top: Float, bottom: Float, w: Float, alpha: Float = 0.35f) {
    drawLine(Color.White.copy(alpha = alpha), Offset(x, top), Offset(x, bottom), strokeWidth = w, cap = StrokeCap.Round)
}

private fun Size.px(fx: Float, fy: Float) = Offset(width * fx, height * fy)

// ------------------------------------------------------------------------------ art

private fun DrawScope.drawCan(s: Size, accent: Color, secondary: Color) {
    val l = s.width * 0.29f; val r = s.width * 0.71f
    val top = s.height * 0.12f; val bottom = s.height * 0.88f
    val w = r - l
    // Body
    drawRoundRect(cylinder(accent, l, r), Offset(l, top + w * 0.06f), Size(w, bottom - top - w * 0.06f), CornerRadius(w * 0.16f))
    // Swoosh ribbon
    val wave = Path().apply {
        moveTo(l, s.height * 0.56f)
        cubicTo(l + w * 0.35f, s.height * 0.44f, l + w * 0.65f, s.height * 0.66f, r, s.height * 0.52f)
        lineTo(r, s.height * 0.60f)
        cubicTo(l + w * 0.65f, s.height * 0.74f, l + w * 0.35f, s.height * 0.52f, l, s.height * 0.64f)
        close()
    }
    drawPath(wave, secondary.copy(alpha = 0.92f))
    // Logo dot
    drawCircle(secondary.copy(alpha = 0.9f), radius = w * 0.11f, center = Offset(l + w * 0.5f, s.height * 0.36f))
    drawCircle(accent.dark(0.15f), radius = w * 0.06f, center = Offset(l + w * 0.5f, s.height * 0.36f))
    // Rims
    val rim = Brush.horizontalGradient(listOf(Color(0xFF8A93A3), Color(0xFFE6EAF0), Color(0xFF7A8292)), startX = l, endX = r)
    drawRoundRect(rim, Offset(l + w * 0.04f, top), Size(w * 0.92f, w * 0.14f), CornerRadius(w * 0.07f))
    drawRoundRect(rim, Offset(l + w * 0.06f, bottom - w * 0.08f), Size(w * 0.88f, w * 0.1f), CornerRadius(w * 0.05f))
    drawRoundRect(Color(0xFF5B6372), Offset(l + w * 0.36f, top + w * 0.035f), Size(w * 0.28f, w * 0.05f), CornerRadius(w * 0.03f))
    shine(l + w * 0.24f, top + w * 0.3f, bottom - w * 0.25f, w * 0.07f)
}

private fun DrawScope.drawWaterBottle(s: Size, accent: Color, secondary: Color) {
    val l = s.width * 0.32f; val r = s.width * 0.68f; val w = r - l
    val capTop = s.height * 0.08f
    // Cap
    drawRoundRect(cylinder(secondary, l + w * 0.3f, r - w * 0.3f), Offset(l + w * 0.3f, capTop), Size(w * 0.4f, s.height * 0.07f), CornerRadius(w * 0.06f))
    // Neck + shoulders + body
    val body = Path().apply {
        moveTo(l + w * 0.33f, s.height * 0.15f)
        lineTo(r - w * 0.33f, s.height * 0.15f)
        cubicTo(r - w * 0.3f, s.height * 0.24f, r, s.height * 0.26f, r, s.height * 0.36f)
        lineTo(r, s.height * 0.84f)
        quadraticTo(r, s.height * 0.9f, r - w * 0.12f, s.height * 0.9f)
        lineTo(l + w * 0.12f, s.height * 0.9f)
        quadraticTo(l, s.height * 0.9f, l, s.height * 0.84f)
        lineTo(l, s.height * 0.36f)
        cubicTo(l, s.height * 0.26f, l + w * 0.3f, s.height * 0.24f, l + w * 0.33f, s.height * 0.15f)
        close()
    }
    drawPath(body, Brush.horizontalGradient(listOf(accent.copy(alpha = 0.55f), accent.light(0.55f).copy(alpha = 0.85f), accent.copy(alpha = 0.6f)), startX = l, endX = r))
    // Water inside
    drawRoundRect(accent.copy(alpha = 0.55f), Offset(l + w * 0.05f, s.height * 0.42f), Size(w * 0.9f, s.height * 0.46f), CornerRadius(w * 0.1f))
    // Ridges
    for (i in 0..2) {
        val y = s.height * (0.72f + i * 0.045f)
        drawLine(Color.White.copy(alpha = 0.35f), Offset(l + w * 0.06f, y), Offset(r - w * 0.06f, y), strokeWidth = s.height * 0.008f)
    }
    // Label
    drawRect(secondary, Offset(l, s.height * 0.48f), Size(w, s.height * 0.16f))
    drawCircle(Color.White.copy(alpha = 0.9f), radius = w * 0.1f, center = Offset(l + w * 0.5f, s.height * 0.56f))
    drawPath(body, Color.White.copy(alpha = 0.5f), style = Stroke(s.width * 0.008f))
    shine(l + w * 0.2f, s.height * 0.3f, s.height * 0.82f, w * 0.07f, 0.45f)
}

private fun DrawScope.drawMilkCarton(s: Size, accent: Color, secondary: Color) {
    val l = s.width * 0.28f; val m = s.width * 0.58f; val r = s.width * 0.72f
    val roofY = s.height * 0.3f; val bottom = s.height * 0.9f
    // Side face
    drawRect(Brush.verticalGradient(listOf(secondary.dark(0.22f), secondary.dark(0.32f))), Offset(m, roofY), Size(r - m, bottom - roofY))
    // Front face
    drawRect(Brush.verticalGradient(listOf(secondary, secondary.dark(0.08f))), Offset(l, roofY), Size(m - l, bottom - roofY))
    // Gable roof
    val front = Path().apply { moveTo(l, roofY); lineTo(l + (m - l) * 0.5f, s.height * 0.16f); lineTo(m, roofY); close() }
    drawPath(front, secondary.dark(0.06f))
    val side = Path().apply { moveTo(m, roofY); lineTo(l + (m - l) * 0.5f, s.height * 0.16f); lineTo(l + (m - l) * 0.5f + (r - m), s.height * 0.16f); lineTo(r, roofY); close() }
    drawPath(side, secondary.dark(0.26f))
    drawRect(secondary.dark(0.12f), Offset(l + (m - l) * 0.5f - s.width * 0.005f, s.height * 0.1f), Size(r - m + s.width * 0.01f, s.height * 0.06f))
    // Accent band + drop
    drawRect(accent, Offset(l, s.height * 0.58f), Size(m - l, s.height * 0.2f))
    drawRect(accent.dark(0.25f), Offset(m, s.height * 0.58f), Size(r - m, s.height * 0.2f))
    val cx = l + (m - l) * 0.5f; val cy = s.height * 0.45f; val d = s.width * 0.06f
    val drop = Path().apply {
        moveTo(cx, cy - d * 1.4f)
        cubicTo(cx + d * 1.1f, cy - d * 0.2f, cx + d, cy + d, cx, cy + d)
        cubicTo(cx - d, cy + d, cx - d * 1.1f, cy - d * 0.2f, cx, cy - d * 1.4f)
        close()
    }
    drawPath(drop, accent)
    drawLine(Color.White.copy(alpha = 0.7f), Offset(l + (m - l) * 0.15f, s.height * 0.68f), Offset(l + (m - l) * 0.85f, s.height * 0.68f), strokeWidth = s.height * 0.012f, cap = StrokeCap.Round)
}

private fun DrawScope.drawJuiceBox(s: Size, accent: Color, secondary: Color) {
    val l = s.width * 0.3f; val r = s.width * 0.7f; val w = r - l
    val top = s.height * 0.24f; val bottom = s.height * 0.9f
    // Straw
    drawLine(Color(0xFFF5F5F5), Offset(l + w * 0.68f, top + s.height * 0.02f), Offset(l + w * 0.78f, s.height * 0.08f), strokeWidth = s.width * 0.035f, cap = StrokeCap.Round)
    drawLine(accent.dark(0.1f), Offset(l + w * 0.78f, s.height * 0.08f), Offset(l + w * 0.95f, s.height * 0.05f), strokeWidth = s.width * 0.035f, cap = StrokeCap.Round)
    // Box
    drawRoundRect(cylinder(accent, l, r), Offset(l, top), Size(w, bottom - top), CornerRadius(w * 0.08f))
    drawRect(accent.dark(0.2f), Offset(l, top), Size(w, s.height * 0.05f))
    // Fruit
    val c = Offset(l + w * 0.5f, s.height * 0.58f); val rad = w * 0.26f
    drawCircle(accent.light(0.35f), radius = rad * 1.1f, center = c)
    drawCircle(Brush.radialGradient(listOf(accent.light(0.4f), accent.dark(0.1f)), center = c - Offset(rad * 0.3f, rad * 0.3f), radius = rad * 1.3f), radius = rad, center = c)
    for (i in 0 until 6) {
        val a = Math.toRadians(i * 60.0)
        drawLine(Color.White.copy(alpha = 0.55f), c, c + Offset((rad * 0.8f * kotlin.math.cos(a)).toFloat(), (rad * 0.8f * kotlin.math.sin(a)).toFloat()), strokeWidth = s.width * 0.01f)
    }
    val leaf = Path().apply {
        moveTo(c.x + rad * 0.1f, c.y - rad)
        quadraticTo(c.x + rad * 0.9f, c.y - rad * 1.7f, c.x + rad * 1.1f, c.y - rad * 1.15f)
        quadraticTo(c.x + rad * 0.6f, c.y - rad * 0.8f, c.x + rad * 0.1f, c.y - rad)
        close()
    }
    drawPath(leaf, secondary)
    shine(l + w * 0.14f, top + s.height * 0.08f, bottom - s.height * 0.06f, w * 0.05f, 0.3f)
}

private fun DrawScope.drawChipsBag(s: Size, accent: Color, secondary: Color) {
    val l = s.width * 0.24f; val r = s.width * 0.76f; val w = r - l
    val top = s.height * 0.12f; val bottom = s.height * 0.9f
    val teeth = 7
    val bag = Path().apply {
        moveTo(l, top + s.height * 0.03f)
        for (i in 1..teeth) lineTo(l + w * i / teeth, if (i % 2 == 0) top + s.height * 0.03f else top)
        cubicTo(r + w * 0.06f, s.height * 0.35f, r + w * 0.06f, s.height * 0.7f, r, bottom - s.height * 0.03f)
        for (i in teeth - 1 downTo 0) lineTo(l + w * i / teeth, if (i % 2 == 0) bottom - s.height * 0.03f else bottom)
        cubicTo(l - w * 0.06f, s.height * 0.7f, l - w * 0.06f, s.height * 0.35f, l, top + s.height * 0.03f)
        close()
    }
    drawPath(bag, cylinder(accent, l, r))
    drawRect(accent.dark(0.25f), Offset(l, top + s.height * 0.03f), Size(w, s.height * 0.05f))
    drawRect(accent.dark(0.25f), Offset(l, bottom - s.height * 0.08f), Size(w, s.height * 0.05f))
    // Burst + chips
    val c = s.px(0.5f, 0.52f)
    drawCircle(secondary, radius = w * 0.3f, center = c)
    drawCircle(secondary.light(0.25f), radius = w * 0.3f, center = c, style = Stroke(s.width * 0.012f))
    val chip = Color(0xFFF7D27A)
    drawOval(chip, Offset(c.x - w * 0.2f, c.y - w * 0.06f), Size(w * 0.24f, w * 0.15f))
    drawOval(chip.dark(0.1f), Offset(c.x - w * 0.02f, c.y - w * 0.13f), Size(w * 0.22f, w * 0.14f))
    drawOval(chip.light(0.15f), Offset(c.x - w * 0.08f, c.y + w * 0.04f), Size(w * 0.22f, w * 0.13f))
    shine(l + w * 0.16f, s.height * 0.26f, s.height * 0.76f, w * 0.05f, 0.3f)
}

private fun DrawScope.drawBiscuits(s: Size, accent: Color, secondary: Color) {
    val l = s.width * 0.12f; val r = s.width * 0.88f; val w = r - l
    val top = s.height * 0.34f; val h = s.height * 0.36f
    // Wrapper (rolled pack) with crimped ends
    drawRoundRect(Brush.verticalGradient(listOf(secondary.light(0.15f), secondary, secondary.dark(0.35f)), startY = top, endY = top + h), Offset(l + w * 0.06f, top), Size(w * 0.88f, h), CornerRadius(h * 0.35f))
    for (end in listOf(l, r - w * 0.08f)) {
        drawRoundRect(secondary.dark(0.25f), Offset(end, top + h * 0.12f), Size(w * 0.08f, h * 0.76f), CornerRadius(h * 0.1f))
        for (i in 1..3) drawLine(secondary.dark(0.45f), Offset(end + w * 0.02f * i, top + h * 0.16f), Offset(end + w * 0.02f * i, top + h * 0.84f), strokeWidth = s.width * 0.006f)
    }
    // Window with stacked biscuits
    val winL = l + w * 0.28f; val winW = w * 0.44f
    drawRoundRect(Color.Black.copy(alpha = 0.25f), Offset(winL, top + h * 0.14f), Size(winW, h * 0.72f), CornerRadius(h * 0.2f))
    for (i in 0 until 5) {
        val x = winL + winW * (0.1f + i * 0.17f)
        drawRoundRect(Brush.horizontalGradient(listOf(accent.light(0.2f), accent, accent.dark(0.25f)), startX = x, endX = x + winW * 0.13f), Offset(x, top + h * 0.2f), Size(winW * 0.13f, h * 0.6f), CornerRadius(winW * 0.06f))
        for (d in 0..2) drawCircle(accent.dark(0.4f), radius = s.width * 0.007f, center = Offset(x + winW * 0.065f, top + h * (0.35f + d * 0.15f)))
    }
    drawLine(Color.White.copy(alpha = 0.35f), Offset(l + w * 0.14f, top + h * 0.2f), Offset(r - w * 0.14f, top + h * 0.2f), strokeWidth = h * 0.06f, cap = StrokeCap.Round)
}

private fun DrawScope.drawChocolate(s: Size, accent: Color, secondary: Color) {
    val l = s.width * 0.3f; val r = s.width * 0.7f; val w = r - l
    val top = s.height * 0.1f; val bottom = s.height * 0.9f
    val split = s.height * 0.44f
    // Exposed chocolate segments
    drawRoundRect(accent.dark(0.35f), Offset(l, top), Size(w, split - top + s.height * 0.04f), CornerRadius(w * 0.08f))
    val cols = 2; val rows = 3
    val gw = w * 0.84f / cols; val gh = (split - top - s.height * 0.02f) / rows
    for (i in 0 until cols) for (j in 0 until rows) {
        val x = l + w * 0.08f + i * gw; val y = top + s.height * 0.02f + j * gh
        drawRoundRect(Brush.linearGradient(listOf(accent.light(0.12f), accent.dark(0.2f)), start = Offset(x, y), end = Offset(x + gw, y + gh)), Offset(x + gw * 0.06f, y + gh * 0.06f), Size(gw * 0.88f, gh * 0.88f), CornerRadius(gw * 0.12f))
    }
    // Foil edge
    val foil = Path().apply {
        moveTo(l - w * 0.03f, split + s.height * 0.02f)
        for (i in 0..8) lineTo(l - w * 0.03f + (w * 1.06f) * i / 8, split + if (i % 2 == 0) s.height * 0.02f else -s.height * 0.015f)
        lineTo(r + w * 0.03f, split + s.height * 0.06f); lineTo(l - w * 0.03f, split + s.height * 0.06f); close()
    }
    drawPath(foil, Brush.horizontalGradient(listOf(Color(0xFFB8BEC8), Color(0xFFF2F4F7), Color(0xFF9AA1AD)), startX = l, endX = r))
    // Wrapper
    drawRoundRect(cylinder(secondary, l - w * 0.03f, r + w * 0.03f), Offset(l - w * 0.03f, split + s.height * 0.05f), Size(w * 1.06f, bottom - split - s.height * 0.05f), CornerRadius(w * 0.06f))
    drawRect(accent.dark(0.2f), Offset(l - w * 0.03f, s.height * 0.64f), Size(w * 1.06f, s.height * 0.1f))
    drawCircle(secondary.light(0.4f), radius = w * 0.1f, center = Offset(l + w * 0.5f, s.height * 0.69f))
}

private fun DrawScope.drawRiceSack(s: Size, accent: Color, secondary: Color) {
    val cx = s.width * 0.5f
    val sack = Path().apply {
        moveTo(cx - s.width * 0.1f, s.height * 0.22f)
        cubicTo(cx - s.width * 0.34f, s.height * 0.3f, cx - s.width * 0.3f, s.height * 0.86f, cx - s.width * 0.2f, s.height * 0.9f)
        lineTo(cx + s.width * 0.2f, s.height * 0.9f)
        cubicTo(cx + s.width * 0.3f, s.height * 0.86f, cx + s.width * 0.34f, s.height * 0.3f, cx + s.width * 0.1f, s.height * 0.22f)
        close()
    }
    drawPath(sack, cylinder(secondary, cx - s.width * 0.3f, cx + s.width * 0.3f))
    // Tied top flaps
    val top = Path().apply {
        moveTo(cx - s.width * 0.1f, s.height * 0.22f)
        lineTo(cx - s.width * 0.16f, s.height * 0.1f); lineTo(cx - s.width * 0.04f, s.height * 0.14f)
        lineTo(cx, s.height * 0.08f); lineTo(cx + s.width * 0.05f, s.height * 0.14f)
        lineTo(cx + s.width * 0.16f, s.height * 0.1f); lineTo(cx + s.width * 0.1f, s.height * 0.22f); close()
    }
    drawPath(top, secondary.dark(0.15f))
    drawRoundRect(accent.dark(0.2f), Offset(cx - s.width * 0.12f, s.height * 0.2f), Size(s.width * 0.24f, s.height * 0.04f), CornerRadius(s.width * 0.02f))
    // Label with grains
    drawRoundRect(accent, Offset(cx - s.width * 0.2f, s.height * 0.46f), Size(s.width * 0.4f, s.height * 0.26f), CornerRadius(s.width * 0.04f))
    val grain = secondary.light(0.4f)
    for (i in 0 until 5) {
        val gx = cx - s.width * 0.12f + i * s.width * 0.06f
        val gy = s.height * (0.56f + if (i % 2 == 0) 0.02f else -0.02f)
        drawOval(grain, Offset(gx - s.width * 0.015f, gy - s.height * 0.03f), Size(s.width * 0.03f, s.height * 0.06f))
    }
    drawLine(Color.White.copy(alpha = 0.8f), Offset(cx - s.width * 0.12f, s.height * 0.67f), Offset(cx + s.width * 0.12f, s.height * 0.67f), strokeWidth = s.height * 0.012f, cap = StrokeCap.Round)
}

private fun DrawScope.drawSugarBag(s: Size, accent: Color, secondary: Color) {
    val l = s.width * 0.28f; val r = s.width * 0.72f; val w = r - l
    val top = s.height * 0.22f; val bottom = s.height * 0.9f
    // Folded top
    drawRect(secondary.dark(0.14f), Offset(l + w * 0.04f, s.height * 0.12f), Size(w * 0.92f, top - s.height * 0.1f))
    drawLine(secondary.dark(0.3f), Offset(l + w * 0.04f, s.height * 0.17f), Offset(r - w * 0.04f, s.height * 0.17f), strokeWidth = s.height * 0.008f)
    // Bag
    drawRoundRect(cylinder(secondary, l, r), Offset(l, top), Size(w, bottom - top), CornerRadius(w * 0.06f))
    // Label
    drawRoundRect(accent, Offset(l + w * 0.1f, s.height * 0.42f), Size(w * 0.8f, s.height * 0.3f), CornerRadius(w * 0.08f))
    // Sugar cubes
    val cube = s.width * 0.07f
    listOf(Offset(l + w * 0.24f, s.height * 0.52f), Offset(l + w * 0.5f, s.height * 0.5f), Offset(l + w * 0.37f, s.height * 0.6f)).forEach { o ->
        drawRoundRect(Color.White, o, Size(cube, cube), CornerRadius(cube * 0.15f))
        drawRoundRect(accent.dark(0.2f), o, Size(cube, cube), CornerRadius(cube * 0.15f), style = Stroke(s.width * 0.006f))
    }
    shine(l + w * 0.12f, top + s.height * 0.04f, bottom - s.height * 0.04f, w * 0.05f, 0.4f)
}

private fun DrawScope.drawOilBottle(s: Size, accent: Color, secondary: Color) {
    val l = s.width * 0.28f; val r = s.width * 0.7f; val w = r - l
    // Cap
    drawRoundRect(cylinder(secondary, l + w * 0.34f, r - w * 0.34f), Offset(l + w * 0.34f, s.height * 0.08f), Size(w * 0.32f, s.height * 0.08f), CornerRadius(w * 0.05f))
    val body = Path().apply {
        moveTo(l + w * 0.36f, s.height * 0.16f)
        lineTo(r - w * 0.36f, s.height * 0.16f)
        cubicTo(r - w * 0.3f, s.height * 0.28f, r, s.height * 0.28f, r, s.height * 0.4f)
        lineTo(r, s.height * 0.86f)
        quadraticTo(r, s.height * 0.9f, r - w * 0.1f, s.height * 0.9f)
        lineTo(l + w * 0.1f, s.height * 0.9f)
        quadraticTo(l, s.height * 0.9f, l, s.height * 0.86f)
        lineTo(l, s.height * 0.4f)
        cubicTo(l, s.height * 0.28f, l + w * 0.3f, s.height * 0.28f, l + w * 0.36f, s.height * 0.16f)
        close()
    }
    drawPath(body, cylinder(accent, l, r))
    // Handle
    drawArc(accent.dark(0.2f), -80f, 160f, false, Offset(r - w * 0.18f, s.height * 0.3f), Size(w * 0.36f, s.height * 0.2f), style = Stroke(s.width * 0.035f, cap = StrokeCap.Round))
    // Label with olive/leaf
    drawRoundRect(secondary, Offset(l + w * 0.08f, s.height * 0.5f), Size(w * 0.84f, s.height * 0.24f), CornerRadius(w * 0.08f))
    val c = Offset(l + w * 0.5f, s.height * 0.62f)
    drawOval(accent.light(0.2f), Offset(c.x - w * 0.12f, c.y - s.height * 0.04f), Size(w * 0.24f, s.height * 0.08f))
    drawOval(secondary.light(0.45f), Offset(c.x - w * 0.03f, c.y - s.height * 0.07f), Size(w * 0.16f, s.height * 0.04f))
    shine(l + w * 0.14f, s.height * 0.36f, s.height * 0.84f, w * 0.05f, 0.4f)
}

private fun DrawScope.drawBox(s: Size, accent: Color, secondary: Color) {
    val front = Path().apply {
        moveTo(s.width * 0.18f, s.height * 0.38f); lineTo(s.width * 0.5f, s.height * 0.5f)
        lineTo(s.width * 0.5f, s.height * 0.9f); lineTo(s.width * 0.18f, s.height * 0.78f); close()
    }
    val side = Path().apply {
        moveTo(s.width * 0.5f, s.height * 0.5f); lineTo(s.width * 0.82f, s.height * 0.38f)
        lineTo(s.width * 0.82f, s.height * 0.78f); lineTo(s.width * 0.5f, s.height * 0.9f); close()
    }
    val lid = Path().apply {
        moveTo(s.width * 0.18f, s.height * 0.38f); lineTo(s.width * 0.5f, s.height * 0.26f)
        lineTo(s.width * 0.82f, s.height * 0.38f); lineTo(s.width * 0.5f, s.height * 0.5f); close()
    }
    drawPath(front, accent)
    drawPath(side, accent.dark(0.3f))
    drawPath(lid, accent.light(0.25f))
    // Tape
    drawLine(secondary.copy(alpha = 0.85f), s.px(0.34f, 0.32f), s.px(0.66f, 0.44f), strokeWidth = s.width * 0.06f)
    drawLine(secondary.copy(alpha = 0.6f), s.px(0.66f, 0.44f), s.px(0.66f, 0.56f), strokeWidth = s.width * 0.06f)
    drawLine(Color.White.copy(alpha = 0.6f), s.px(0.26f, 0.62f), s.px(0.42f, 0.68f), strokeWidth = s.width * 0.02f, cap = StrokeCap.Round)
}
