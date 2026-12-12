package com.example.stockly.ui.main

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.stockly.ui.components.AnimatedNumber
import com.example.stockly.ui.components.animatedColor
import com.example.stockly.ui.components.animatedStatusColor
import com.example.stockly.ui.theme.ProductLighting
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.RemoveShoppingCart
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stockly.data.ActivityEntry
import com.example.stockly.data.ActivityKind
import com.example.stockly.data.ActivitySource
import com.example.stockly.data.InventoryState
import com.example.stockly.data.ProductCatalog
import com.example.stockly.data.ProductView
import com.example.stockly.ui.components.ButtonStyle
import com.example.stockly.ui.components.LayeredGlass
import com.example.stockly.ui.components.StocklyButton
import com.example.stockly.ui.components.relativeTime
import com.example.stockly.ui.components.statusColor
import com.example.stockly.ui.products.ProductTile
import com.example.stockly.ui.products.ProductVisual
import com.example.stockly.ui.theme.LocalReduceMotion
import com.example.stockly.ui.theme.MetricNumberStyle
import com.example.stockly.ui.theme.StocklyTheme
import kotlin.math.ceil

/** Circular gauge showing fill level; colour follows stock status. */
@Composable
fun StockGauge(view: ProductView, modifier: Modifier = Modifier, diameter: Int = 132) {
    val c = StocklyTheme.colors
    val color = animatedStatusColor(view.status)
    val reduceMotion = LocalReduceMotion.current
    val progress by animateFloatAsState(view.fillFraction, tween(if (reduceMotion) 0 else 600), label = "gauge")
    // Soft halo that flashes once when the stock count changes.
    val flash = remember { Animatable(0f) }
    var lastQuantity by remember { mutableIntStateOf(view.quantity) }
    LaunchedEffect(view.quantity) {
        if (view.quantity == lastQuantity) return@LaunchedEffect
        lastQuantity = view.quantity
        if (reduceMotion) return@LaunchedEffect
        flash.snapTo(1f)
        flash.animateTo(0f, tween(800, easing = FastOutSlowInEasing))
    }
    val thresholdFraction = if (view.maxCapacity > 0) view.reorderThreshold.toFloat() / view.maxCapacity else 0f
    Box(modifier = modifier.size(diameter.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(diameter.dp)) {
            val stroke = 10.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val start = 135f
            val sweep = 270f
            drawArc(Color.White.copy(alpha = 0.06f), start, sweep, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            if (flash.value > 0f) {
                drawArc(color.copy(alpha = 0.28f * flash.value), start, sweep, false, Offset(inset, inset), arcSize, style = Stroke(stroke * (1f + 0.9f * flash.value), cap = StrokeCap.Round))
            }
            if (progress > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(color.copy(alpha = 0.55f), color, color.copy(alpha = 0.55f))),
                    startAngle = start, sweepAngle = sweep * progress, useCenter = false,
                    topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            // Reorder-threshold tick
            val angle = Math.toRadians((start + sweep * thresholdFraction).toDouble())
            val r = arcSize.width / 2
            val cx = size.width / 2
            val cy = size.height / 2
            val outer = r + stroke * 0.9f
            val inner = r - stroke * 0.9f
            drawLine(
                c.caution.copy(alpha = 0.9f),
                Offset(cx + (inner * kotlin.math.cos(angle)).toFloat(), cy + (inner * kotlin.math.sin(angle)).toFloat()),
                Offset(cx + (outer * kotlin.math.cos(angle)).toFloat(), cy + (outer * kotlin.math.sin(angle)).toFloat()),
                strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedNumber(view.quantity, style = MetricNumberStyle.copy(fontSize = (diameter * 0.3f).sp), color = c.textPrimary)
            Text("of ${view.maxCapacity}", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
        }
    }
}

/** Linear capacity bar with a reorder-threshold marker. */
@Composable
fun CapacityBar(inventory: InventoryState, modifier: Modifier = Modifier) {
    val c = StocklyTheme.colors
    val color = animatedStatusColor(inventory.status)
    val target = if (inventory.maxCapacity > 0) inventory.quantity.toFloat() / inventory.maxCapacity else 0f
    val progress by animateFloatAsState(target.coerceIn(0f, 1f), tween(if (LocalReduceMotion.current) 0 else 500), label = "bar")
    val threshold = if (inventory.maxCapacity > 0) inventory.reorderThreshold.toFloat() / inventory.maxCapacity else 0f
    Canvas(modifier.fillMaxWidth().height(8.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(Color.White.copy(alpha = 0.07f), cornerRadius = r)
        drawRoundRect(Brush.horizontalGradient(listOf(color.copy(alpha = 0.7f), color)), size = Size(size.width * progress, size.height), cornerRadius = r)
        val x = size.width * threshold
        drawLine(c.caution.copy(alpha = 0.9f), Offset(x, -3.dp.toPx()), Offset(x, size.height + 3.dp.toPx()), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
fun CapacityBar(view: ProductView, modifier: Modifier = Modifier) = CapacityBar(view.asInventory(), modifier)

/**
 * Shelf visualisation: rows of five slots resting on shelf boards. Filled slots show the
 * product itself (photo or illustration); slots inside the reorder zone carry an amber marker.
 * Large capacities are scaled to at most [MAX_SLOTS] slots.
 */
@Composable
fun ShelfGrid(view: ProductView, modifier: Modifier = Modifier) {
    val c = StocklyTheme.colors
    val capacity = view.maxCapacity.coerceAtLeast(1)
    val slots = capacity.coerceAtMost(MAX_SLOTS)
    val perSlot = ceil(capacity / slots.toFloat()).toInt().coerceAtLeast(1)
    val filled = if (view.quantity <= 0) 0 else ceil(view.quantity / perSlot.toFloat()).toInt().coerceAtMost(slots)
    val reserveSlots = ceil(view.reorderThreshold / perSlot.toFloat()).toInt()
    val accent = Color(view.product.accent)
    val secondary = Color(ProductCatalog.secondaryFor(view.product.templateId, view.product.art))
    val status = animatedStatusColor(view.status)
    val rows = (slots + SLOTS_PER_ROW - 1) / SLOTS_PER_ROW

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (rowIdx in 0 until rows) {
            Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (colIdx in 0 until SLOTS_PER_ROW) {
                        val slot = rowIdx * SLOTS_PER_ROW + colIdx + 1
                        if (slot <= slots) {
                            ShelfSlot(
                                filled = slot <= filled,
                                inReserve = slot <= reserveSlots,
                                slotNumber = slot,
                                view = view,
                                accent = accent,
                                secondary = secondary,
                                statusColor = status,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
                // Shelf board
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f)))),
                )
            }
        }
        if (perSlot > 1) {
            Text("Each slot ≈ $perSlot ${view.product.unit.plural}", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
        }
    }
}

private const val MAX_SLOTS = 20
private const val SLOTS_PER_ROW = 5

@Composable
private fun ShelfSlot(
    filled: Boolean,
    inReserve: Boolean,
    slotNumber: Int,
    view: ProductView,
    accent: Color,
    secondary: Color,
    statusColor: Color,
    modifier: Modifier = Modifier,
) {
    val c = StocklyTheme.colors
    val duration = if (LocalReduceMotion.current) 0 else 320
    val presence by animateFloatAsState(if (filled) 1f else 0f, tween(duration), label = "slot")
    Box(modifier.aspectRatio(0.72f), contentAlignment = Alignment.BottomCenter) {
        // Empty outline (visible as the product fades out)
        Canvas(Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = 2.dp)) {
            drawRoundRect(
                color = (if (inReserve) c.caution else c.textMuted).copy(alpha = 0.30f * (1f - presence)),
                cornerRadius = CornerRadius(10.dp.toPx()),
                style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 7f), 0f)),
            )
        }
        if (presence < 0.99f) {
            Text(
                "$slotNumber",
                color = c.textMuted.copy(alpha = 0.55f * (1f - presence)),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        if (presence > 0.01f) {
            ProductTile(
                art = view.product.art,
                accent = accent,
                secondary = secondary,
                imagePath = view.product.imagePath,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = presence
                        val s = 0.8f + 0.2f * presence
                        scaleX = s
                        scaleY = s
                        translationY = (1f - presence) * 12.dp.toPx()
                    },
                corner = 10.dp,
            )
        }
        if (inReserve) {
            Box(
                Modifier
                    .padding(bottom = 3.dp)
                    .size(width = 14.dp, height = 3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (filled) statusColor.copy(alpha = 0.9f) else c.caution.copy(alpha = 0.6f)),
            )
        }
    }
}

/** Horizontal picker for the product featured on the Dashboard. */
@Composable
fun ProductSwitcher(views: List<ProductView>, selectedId: String?, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = StocklyTheme.colors
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(views, key = { it.id }) { v ->
            val selected = v.id == selectedId
            val status = animatedStatusColor(v.status)
            val shape = RoundedCornerShape(50)
            // The selected chip takes the product's own light colour (the same one as the ambient glow).
            val light = ProductLighting.lightFor(v.product).color
            val bg = animatedColor(if (selected) light.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f), 320)
            val border = animatedColor(if (selected) light.copy(alpha = 0.60f) else c.glassBorder, 320)
            val scale by animateFloatAsState(if (selected || LocalReduceMotion.current) 1f else 0.95f, tween(260, easing = FastOutSlowInEasing), label = "chipScale")
            Row(
                Modifier
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .clip(shape)
                    .background(bg)
                    .border(1.dp, border, shape)
                    .clickable(onClickLabel = "Show ${v.name} on dashboard") { onSelect(v.id) }
                    .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProductVisual(v.product, Modifier.size(28.dp), corner = 14.dp)
                Spacer(Modifier.width(8.dp))
                Text(v.name, style = MaterialTheme.typography.labelLarge, color = if (selected) c.textPrimary else c.textSecondary, maxLines = 1)
                if (v.needsAttention) {
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(status))
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------- activity

data class ActivityStyle(val icon: ImageVector, val color: Color)

@Composable
fun activityStyle(kind: ActivityKind): ActivityStyle {
    val c = StocklyTheme.colors
    return when (kind) {
        ActivityKind.OUT_OF_STOCK -> ActivityStyle(Icons.Rounded.RemoveShoppingCart, c.critical)
        ActivityKind.CRITICAL -> ActivityStyle(Icons.Rounded.ErrorOutline, c.critical)
        ActivityKind.LOW_STOCK -> ActivityStyle(Icons.Rounded.WarningAmber, c.caution)
        ActivityKind.RESTOCKED -> ActivityStyle(Icons.Rounded.Inventory2, c.healthy)
        ActivityKind.PRODUCT_ADDED -> ActivityStyle(Icons.Rounded.AddCircleOutline, c.accent)
        ActivityKind.PRODUCT_UPDATED -> ActivityStyle(Icons.Rounded.Edit, c.accentSecondary)
        ActivityKind.PRODUCT_REMOVED -> ActivityStyle(Icons.Rounded.DeleteOutline, c.textSecondary)
    }
}

/** One history line: severity icon, message, and product · time · source. */
@Composable
fun ActivityRow(entry: ActivityEntry, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val c = StocklyTheme.colors
    val style = activityStyle(entry.kind)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(style.color.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(style.icon, contentDescription = entry.kind.label, tint = style.color, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.message, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOf(entry.kind.label, relativeTime(entry.timeMillis)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                )
                if (entry.source == ActivitySource.LIVE) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.Sensors, contentDescription = "Live shelf", tint = c.highlight, modifier = Modifier.size(12.dp))
                }
            }
        }
    }
}

/** Shown on every screen while the developer simulation overlay is active. */
@Composable
fun SimulationBanner(onExit: () -> Unit, modifier: Modifier = Modifier) {
    val c = StocklyTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.accentSecondary.copy(alpha = 0.14f))
            .border(1.dp, c.accentSecondary.copy(alpha = 0.45f), shape)
            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Science, contentDescription = null, tint = c.accentSecondary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Simulation active", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text("Showing simulated live-shelf values. Saved inventory is untouched.", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
        StocklyButton("Exit", onClick = onExit, style = ButtonStyle.Ghost)
    }
}

/** Small glass tile with a label, a metric and a caption. */
@Composable
fun MetricTile(label: String, value: String, caption: String?, modifier: Modifier = Modifier, valueColor: Color? = null, onClick: (() -> Unit)? = null, number: Int? = null) {
    val c = StocklyTheme.colors
    LayeredGlass(modifier = modifier, shape = RoundedCornerShape(20.dp), tintAlpha = 0.62f) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(14.dp),
        ) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = c.textMuted, maxLines = 1)
            Spacer(Modifier.height(8.dp))
            val tint = animatedColor(valueColor ?: c.textPrimary)
            if (number != null) {
                AnimatedNumber(number, style = MetricNumberStyle.copy(fontSize = 19.sp), color = tint)
            } else {
                Text(value, style = MetricNumberStyle.copy(fontSize = 19.sp), color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (caption != null) {
                Spacer(Modifier.height(2.dp))
                Text(caption, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
