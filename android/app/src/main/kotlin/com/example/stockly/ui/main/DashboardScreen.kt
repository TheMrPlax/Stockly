package com.example.stockly.ui.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stockly.data.ConnectionState
import com.example.stockly.data.InventorySnapshot
import com.example.stockly.data.InventoryState
import com.example.stockly.data.MeasurementUnit
import com.example.stockly.data.ProductView
import com.example.stockly.data.ServerConfig
import com.example.stockly.data.StockTransitions
import com.example.stockly.data.parseIsoMillis
import com.example.stockly.ui.components.ButtonStyle
import com.example.stockly.ui.components.ConnectionChip
import com.example.stockly.ui.components.EmptyState
import com.example.stockly.ui.components.PanelDivider
import com.example.stockly.ui.components.SectionLabel
import com.example.stockly.ui.components.SettingRow
import com.example.stockly.ui.components.StatusChip
import com.example.stockly.ui.components.StocklyButton
import com.example.stockly.ui.components.StocklyCard
import com.example.stockly.ui.components.animatedInt
import com.example.stockly.ui.components.animatedStatusColor
import com.example.stockly.ui.components.entrance
import com.example.stockly.ui.components.rememberEntranceGroup
import com.example.stockly.ui.components.relativeTime
import com.example.stockly.ui.components.statusColor
import com.example.stockly.ui.products.ProductVisual
import com.example.stockly.ui.theme.LocalReduceMotion
import com.example.stockly.ui.theme.MetricNumberStyle
import com.example.stockly.ui.theme.StocklyTheme

@Composable
fun DashboardScreen(
    viewModel: MainScreenViewModel,
    contentPadding: PaddingValues,
    onOpenAlerts: () -> Unit,
    onOpenConnection: () -> Unit,
    onOpenProduct: (String) -> Unit,
    onAddProduct: () -> Unit,
) {
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    // Dashboard shows stock alerts only; product changes stay in the Alerts history.
    val recentAlerts = activity.filter { it.kind.isStock }
    val connection by viewModel.connectionState.collectAsStateWithLifecycle()
    val serverConfig by viewModel.serverConfig.collectAsStateWithLifecycle()
    val liveInventory by viewModel.inventory.collectAsStateWithLifecycle()
    val hasData by viewModel.hasReceivedData.collectAsStateWithLifecycle()
    val simulation by viewModel.simulation.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val lastError by viewModel.lastError.collectAsStateWithLifecycle()
    val unit = settings.measurementUnit
    val selected = snapshot.selected
    val reduceMotion = LocalReduceMotion.current
    val entrance = rememberEntranceGroup()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") { DashboardHeader(connection, simulation.enabled, pingKey = liveInventory.lastUpdated, modifier = Modifier.entrance(entrance, 0)) }
        if (simulation.enabled) item(key = "sim") { SimulationBanner(onExit = viewModel::exitSimulation) }

        if (selected == null) {
            item(key = "empty") {
                StocklyCard {
                    EmptyState(
                        icon = Icons.Rounded.Category,
                        title = "Add your first product",
                        message = "Pick a product from the built-in library or create your own. Its stock, weight and alerts appear here.",
                        action = { StocklyButton("Add product", onAddProduct, style = ButtonStyle.Primary, icon = Icons.Rounded.Add) },
                    )
                }
            }
            item(key = "live-unassigned") {
                UnassignedLiveShelf(hasData || simulation.enabled, connection, serverConfig, liveInventory, lastError, unit, viewModel::reconnect, onOpenConnection)
            }
            return@LazyColumn
        }

        if (snapshot.views.size > 1) {
            item(key = "switcher") {
                ProductSwitcher(snapshot.views, selected.id, onSelect = viewModel::selectProduct, modifier = Modifier.entrance(entrance, 1))
            }
        }

        item(key = "hero") {
            AnimatedContent(
                targetState = selected.id,
                modifier = Modifier.entrance(entrance, 2),
                transitionSpec = { val d = if (reduceMotion) 0 else 260; fadeIn(tween(d)) togetherWith fadeOut(tween(d / 2)) },
                label = "heroProduct",
            ) { id ->
                // Always render the latest values of the product being shown.
                val view = snapshot.view(id) ?: selected
                HeroCard(view = view, unit = unit, onOpen = { onOpenProduct(view.id) })
            }
        }

        item(key = "shelf") {
          Column(Modifier.entrance(entrance, 3)) {
            SectionLabel("Shelf · ${selected.product.location.ifBlank { selected.name }}")
            Spacer(Modifier.height(8.dp))
            StocklyCard(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 12.dp)) {
                ShelfGrid(selected)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${selected.quantity} of ${selected.maxCapacity} slots filled",
                        style = MaterialTheme.typography.bodySmall,
                        color = StocklyTheme.colors.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Text("▬ reorder zone", style = MaterialTheme.typography.labelSmall, color = StocklyTheme.colors.caution)
                }
            }
          }
        }

        item(key = "activity") {
          Column(Modifier.entrance(entrance, 4)) {
            SectionLabel("Recent alerts", trailing = {
                if (recentAlerts.isNotEmpty()) StocklyButton("View all", onClick = onOpenAlerts, style = ButtonStyle.Ghost)
            })
            StocklyCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                if (recentAlerts.isEmpty()) {
                    Text(
                        "No alerts yet. Low-stock, critical, out-of-stock and restock alerts appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StocklyTheme.colors.textSecondary,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    recentAlerts.take(4).forEachIndexed { i, entry ->
                        if (i > 0) PanelDivider()
                        ActivityRow(entry, onClick = entry.productId?.takeIf { id -> snapshot.view(id) != null }?.let { id -> { onOpenProduct(id) } })
                    }
                }
            }
          }
        }

    }
}

@Composable
private fun DashboardHeader(connection: ConnectionState, simulated: Boolean, pingKey: Any?, modifier: Modifier = Modifier) {
    val c = StocklyTheme.colors
    Row(modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("STOCKLY", style = MaterialTheme.typography.labelSmall, color = c.accent)
            Spacer(Modifier.height(2.dp))
            Text("Overview", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
        }
        ConnectionChip(connection, simulated, pingKey = pingKey)
    }
}

@Composable
private fun HeroCard(
    view: ProductView,
    unit: MeasurementUnit,
    onOpen: () -> Unit,
) {
    val c = StocklyTheme.colors
    val status = animatedStatusColor(view.status)
    val accent = Color(view.product.accent)
    StocklyCard(accent = if (view.needsAttention) statusColor(view.status) else accent, glow = accent) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClickLabel = "Open ${view.name}", onClick = onOpen)) {
            ProductVisual(view.product, Modifier.size(76.dp), corner = 20.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(view.name, style = MaterialTheme.typography.titleLarge, color = c.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(view.product.category.label, view.product.location.ifBlank { null }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    maxLines = 1,
                )
                Spacer(Modifier.height(8.dp))
                StatusChip(view.status, status)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = c.textMuted)
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StockGauge(view, diameter = 124)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    view.weightGrams?.let { unit.format(animatedInt(it)) } ?: "—",
                    style = MetricNumberStyle.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize),
                    color = c.textPrimary,
                    maxLines = 1,
                )
                Text(
                    if (view.weightMeasured) "measured on the shelf" else "estimated from unit weight",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
                Spacer(Modifier.height(10.dp))
                Text(stockMessage(view), style = MaterialTheme.typography.bodyMedium, color = if (view.needsAttention) status else c.textPrimary)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (view.live) Icons.Rounded.Sensors else Icons.Rounded.TouchApp,
                        contentDescription = null,
                        tint = if (view.live) c.highlight else c.textMuted,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        when {
                            view.simulated -> "Simulated shelf"
                            view.live -> "Live shelf"
                            view.product.linkedToSensor -> "Last shelf reading"
                            else -> "Manual count"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (view.live) c.highlight else c.textMuted,
                    )
                }
            }
        }
    }
}

private fun stockMessage(v: ProductView): String {
    val u = v.product.unit
    return when (v.status) {
        StockTransitions.STATUS_OUT -> "Empty — restock required"
        StockTransitions.STATUS_CRITICAL -> "Only ${v.quantity} ${u.label(v.quantity)} left"
        StockTransitions.STATUS_LOW -> "${v.quantity} ${u.label(v.quantity)} left · below reorder level"
        else -> "${v.quantity} ${u.label(v.quantity)} in stock"
    }
}

/** When no product exists yet: show the live shelf reading as unassigned, or the connection state. */
@Composable
private fun UnassignedLiveShelf(
    hasLive: Boolean,
    connection: ConnectionState,
    config: ServerConfig,
    live: InventoryState,
    lastError: String?,
    unit: MeasurementUnit,
    onRetry: () -> Unit,
    onOpenConnection: () -> Unit,
) {
    val c = StocklyTheme.colors
    SectionLabel("Live shelf")
    Spacer(Modifier.height(8.dp))
    StocklyCard {
        when {
            hasLive -> {
                Text("Unassigned load-cell shelf", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Reading ${live.quantity} of ${live.maxCapacity} units · ${unit.format(live.totalWeightGrams)}. Add a product above, then turn on “Link to load-cell shelf” on its page.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
            connection == ConnectionState.CONNECTING -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = c.accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text("Connecting to ${config.displayAddress}…", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
            else -> EmptyState(
                icon = Icons.Rounded.CloudOff,
                title = "Live shelf not connected",
                message = lastError?.let { "Can't reach ${config.displayAddress}. $it" } ?: "Readings from the load-cell shelf appear once the server connects.",
                action = {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StocklyButton("Retry", onClick = onRetry, style = ButtonStyle.Primary, icon = Icons.Rounded.Refresh)
                        StocklyButton("Connection", onClick = onOpenConnection, icon = Icons.Rounded.Router)
                    }
                },
            )
        }
    }
}
