package com.example.stockly.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stockly.data.ActivityKind
import com.example.stockly.data.ProductView
import com.example.stockly.data.StockTransitions
import com.example.stockly.notifications.ChannelStatus
import com.example.stockly.notifications.NotificationDiagnostics
import com.example.stockly.ui.components.ButtonStyle
import com.example.stockly.ui.components.EmptyState
import com.example.stockly.ui.components.GlassDialog
import com.example.stockly.ui.components.PanelDivider
import com.example.stockly.ui.components.SectionLabel
import com.example.stockly.ui.components.SegmentedRow
import com.example.stockly.ui.components.StatusChip
import com.example.stockly.ui.components.StatusDot
import com.example.stockly.ui.components.StocklyButton
import com.example.stockly.ui.components.StocklyCard
import androidx.compose.foundation.layout.Box
import com.example.stockly.ui.components.AnimatedNumber
import com.example.stockly.ui.components.attentionPulse
import com.example.stockly.ui.components.stockLevelOf
import com.example.stockly.ui.products.ProductVisual
import com.example.stockly.ui.theme.MetricNumberStyle
import com.example.stockly.ui.theme.StocklyTheme

private enum class HistoryFilter(val label: String) { ALL("All"), STOCK("Stock alerts"), CHANGES("Changes") }

private const val HISTORY_PAGE = 20
private const val HISTORY_MAX = 60

@Composable
fun AlertsScreen(viewModel: MainScreenViewModel, contentPadding: PaddingValues, onOpenProduct: (String) -> Unit) {
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    val diagnostics by viewModel.notificationDiagnostics.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hasData by viewModel.hasReceivedData.collectAsStateWithLifecycle()
    val simulation by viewModel.simulation.collectAsStateWithLifecycle()
    val c = StocklyTheme.colors
    var filter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }
    var confirmClear by remember { mutableStateOf(false) }
    // History grows in pages so the glass card stays short; a 60-row card was one huge layer.
    var historyLimit by rememberSaveable(filter) { mutableStateOf(HISTORY_PAGE) }

    val out = snapshot.views.filter { it.status == StockTransitions.STATUS_OUT }
    val critical = snapshot.views.filter { it.status == StockTransitions.STATUS_CRITICAL }
    val low = snapshot.views.filter { it.status == StockTransitions.STATUS_LOW }
    val history = when (filter) {
        HistoryFilter.ALL -> activity
        HistoryFilter.STOCK -> activity.filter { it.kind.isStock }
        HistoryFilter.CHANGES -> activity.filter { !it.kind.isStock }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item(key = "header") {
            Column(Modifier.padding(top = 4.dp, bottom = 4.dp)) {
                Text("STOCKLY", style = MaterialTheme.typography.labelSmall, color = c.accent)
                Spacer(Modifier.height(2.dp))
                Text("Alerts", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
            }
        }

        item(key = "summary") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("Out of stock", "${out.size}", "empty shelves", Modifier.weight(1f), valueColor = if (out.isNotEmpty()) c.critical else c.textMuted, number = out.size)
                MetricTile("Critical", "${critical.size}", "almost empty", Modifier.weight(1f), valueColor = if (critical.isNotEmpty()) c.critical else c.textMuted, number = critical.size)
                MetricTile("Low stock", "${low.size}", "below reorder", Modifier.weight(1f), valueColor = if (low.isNotEmpty()) c.caution else c.textMuted, number = low.size)
            }
        }

        item(key = "active-label") { SectionLabel("Active alerts") }
        if (out.isEmpty() && critical.isEmpty() && low.isEmpty()) {
            item(key = "active-none") {
                StocklyCard {
                    EmptyState(
                        Icons.Rounded.CheckCircle,
                        if (snapshot.views.isEmpty()) "No products tracked" else "All stocked up",
                        if (snapshot.views.isEmpty()) "Add products in Inventory to get low-stock alerts." else "Every product is above its reorder level.",
                    )
                }
            }
        } else {
            val controlsFor = { v: ProductView -> !v.product.linkedToSensor || (hasData && !simulation.enabled) }
            if (out.isNotEmpty()) item(key = "out") { AlertGroup("Out of stock", "Restock now", c.critical, true, out, controlsFor, onOpenProduct, viewModel::fillProduct) }
            if (critical.isNotEmpty()) item(key = "critical") { AlertGroup("Critical", "Restock soon", c.critical, false, critical, controlsFor, onOpenProduct, viewModel::fillProduct) }
            if (low.isNotEmpty()) item(key = "low") { AlertGroup("Low stock", "Below reorder level", c.caution, false, low, controlsFor, onOpenProduct, viewModel::fillProduct) }
        }

        item(key = "delivery") { DeliveryCard(diagnostics, settings.notificationsEnabled, viewModel::openAppNotificationSettings) }

        item(key = "history-label") {
            SectionLabel("History", trailing = {
                if (activity.isNotEmpty()) StocklyButton("Clear", { confirmClear = true }, style = ButtonStyle.Ghost)
            })
        }
        item(key = "history-filter") {
            SegmentedRow(HistoryFilter.entries, filter, { it.label }, { filter = it })
        }
        if (history.isEmpty()) {
            item(key = "history-empty") {
                StocklyCard {
                    EmptyState(Icons.Rounded.NotificationsNone, "Nothing here yet", "Low-stock, critical, out-of-stock and restock events — and product changes — are kept here.")
                }
            }
        } else {
            item(key = "history") {
                StocklyCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                    val shown = history.take(historyLimit.coerceAtMost(HISTORY_MAX))
                    shown.forEachIndexed { i, entry ->
                        if (i > 0) PanelDivider()
                        ActivityRow(entry, onClick = entry.productId?.takeIf { snapshot.view(it) != null }?.let { id -> { onOpenProduct(id) } })
                    }
                    val more = history.size.coerceAtMost(HISTORY_MAX) - shown.size
                    if (more > 0) {
                        PanelDivider()
                        StocklyButton(
                            "Show ${more.coerceAtMost(HISTORY_PAGE)} more",
                            onClick = { historyLimit += HISTORY_PAGE },
                            modifier = Modifier.fillMaxWidth(),
                            style = ButtonStyle.Ghost,
                        )
                    }
                }
            }
        }

    }

    if (confirmClear) {
        GlassDialog(
            title = "Clear alert history?",
            message = "Removes the stock alert and product change history on this phone. Products and stock levels are not affected.",
            onDismiss = { confirmClear = false },
            confirmLabel = "Clear",
            destructive = true,
            onConfirm = {
                viewModel.clearActivity()
                confirmClear = false
            },
        )
    }
}

/** A severity group of active alerts. [emphasis] gives the most severe group a filled header. */
@Composable
private fun AlertGroup(
    title: String,
    hint: String,
    color: Color,
    emphasis: Boolean,
    views: List<ProductView>,
    controlsEnabled: (ProductView) -> Boolean,
    onOpen: (String) -> Unit,
    onRestock: (String) -> Unit,
) {
    val c = StocklyTheme.colors
    val kind = when (views.first().status) {
        StockTransitions.STATUS_OUT -> ActivityKind.OUT_OF_STOCK
        StockTransitions.STATUS_CRITICAL -> ActivityKind.CRITICAL
        else -> ActivityKind.LOW_STOCK
    }
    val style = activityStyle(kind)
    StocklyCard(contentPadding = PaddingValues(0.dp), accent = color) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(color.copy(alpha = if (emphasis) 0.18f else 0.08f))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Low: a few amber "breaths"; critical / empty: a restrained red ring. Plays each time
            // Alerts is opened and when the group changes, then rests.
            Box(
                Modifier
                    .size(28.dp)
                    .attentionPulse(stockLevelOf(views.first().status), color, trigger = views.size, corner = 9.dp, onShow = true),
                contentAlignment = Alignment.Center,
            ) {
                Icon(style.icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(6.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Spacer(Modifier.width(8.dp))
            Text("· $hint", style = MaterialTheme.typography.bodySmall, color = c.textSecondary, modifier = Modifier.weight(1f))
            AnimatedNumber(views.size, style = MetricNumberStyle, color = color)
        }
        views.forEachIndexed { i, v ->
            if (i > 0) PanelDivider()
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = "Open ${v.name}") { onOpen(v.id) }
                    .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProductVisual(v.product, Modifier.size(44.dp), corner = 12.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(v.name, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${v.quantity} of ${v.maxCapacity} ${v.product.unit.label(v.maxCapacity)} · reorder at ${v.reorderThreshold}" +
                            (v.product.location.ifBlank { null }?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    CapacityBar(v)
                }
                Spacer(Modifier.width(10.dp))
                StocklyButton("Restock", { onRestock(v.id) }, style = ButtonStyle.Ghost, enabled = controlsEnabled(v))
            }
        }
    }
}

@Composable
private fun DeliveryCard(d: NotificationDiagnostics, enabledInApp: Boolean, onOpenSettings: () -> Unit) {
    val c = StocklyTheme.colors
    val allReady = d.postNotificationsGranted && d.appNotificationsEnabled && d.channels.all { it.isEnabled && it.hasSound }
    val (label, color, detail) = when {
        !d.postNotificationsGranted -> Triple("Permission needed", c.critical, "Allow notifications so Stockly can alert you when stock runs low.")
        !d.appNotificationsEnabled -> Triple("Blocked by Android", c.critical, "Notifications are turned off for Stockly in system settings.")
        !enabledInApp -> Triple("Paused in Stockly", c.caution, "Alerts are turned off in Settings → Notifications.")
        allReady -> Triple("Alerts active", c.healthy, "Background monitoring delivers alerts even when the app is closed.")
        else -> Triple("Channel muted", c.caution, "One or more alert channels is muted in Android settings.")
    }
    StocklyCard(accent = color.takeIf { !allReady || !enabledInApp }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Delivery", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Spacer(Modifier.height(2.dp))
                Text(detail, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
            Spacer(Modifier.width(12.dp))
            StatusChip(label, color)
        }
        if (!d.postNotificationsGranted || !d.appNotificationsEnabled) {
            Spacer(Modifier.height(12.dp))
            StocklyButton("Open notification settings", onClick = onOpenSettings, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** One notification channel with its Android status, a test button and a link to its system settings (Developer options). */
@Composable
internal fun ChannelRow(ch: ChannelStatus, onTest: () -> Unit, onConfigure: () -> Unit) {
    val c = StocklyTheme.colors
    val (status, color) = when {
        !ch.isEnabled -> "Blocked in Android settings" to c.critical
        !ch.hasSound -> "Muted (no sound)" to c.caution
        ch.vibrationEnabled -> "Sound on · vibration" to c.healthy
        else -> "Sound on" to c.healthy
    }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        StatusDot(color)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(ch.name.removePrefix("Stockly — "), style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(status, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
        StocklyButton("Test", onClick = onTest, style = ButtonStyle.Ghost)
        IconButton(onClick = onConfigure, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceSunken.copy(alpha = 0.0f))) {
            Icon(Icons.Rounded.Tune, contentDescription = "Channel settings for ${ch.name}", tint = c.textSecondary, modifier = Modifier.size(18.dp))
        }
    }
}
