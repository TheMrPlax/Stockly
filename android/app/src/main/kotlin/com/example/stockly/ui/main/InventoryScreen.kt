package com.example.stockly.ui.main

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Inventory
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stockly.data.InventoryState
import com.example.stockly.data.MeasurementUnit
import com.example.stockly.data.ProductView
import com.example.stockly.data.parseIsoMillis
import com.example.stockly.ui.components.ButtonStyle
import com.example.stockly.ui.components.EmptyState
import com.example.stockly.ui.components.GlassDialog
import com.example.stockly.ui.components.KeyValueRow
import com.example.stockly.ui.components.PanelDivider
import com.example.stockly.ui.components.SectionLabel
import com.example.stockly.ui.components.SegmentedRow
import com.example.stockly.ui.components.SettingRow
import com.example.stockly.ui.components.StatusChip
import com.example.stockly.ui.components.Stepper
import com.example.stockly.ui.components.StocklyButton
import com.example.stockly.ui.components.StocklyCard
import com.example.stockly.ui.components.relativeTime
import com.example.stockly.ui.components.entrance
import com.example.stockly.ui.components.rememberEntranceGroup
import androidx.compose.foundation.lazy.itemsIndexed
import com.example.stockly.ui.components.statusColor
import com.example.stockly.ui.products.ProductRoute
import com.example.stockly.ui.products.ProductVisual
import com.example.stockly.ui.products.ProductsViewModel
import com.example.stockly.ui.products.SavedProductCard
import com.example.stockly.ui.theme.MetricNumberStyle
import com.example.stockly.ui.theme.StocklyTheme

private enum class InventoryFilter(val label: String) { ALL("All"), ATTENTION("Needs attention"), LIVE("Live shelf") }

/**
 * Product management: one "Add" button, the product grid (tap a card for its details, where every
 * edit, stock and delete action lives) and, while no product is linked, the unassigned live shelf.
 * Server simulator controls live in Developer options; shelf thresholds/weights in Settings → Advanced.
 */
@Composable
fun InventoryScreen(viewModel: MainScreenViewModel, productsViewModel: ProductsViewModel, contentPadding: PaddingValues) {
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val inventory by viewModel.inventory.collectAsStateWithLifecycle()
    val hasData by viewModel.hasReceivedData.collectAsStateWithLifecycle()
    val simulation by viewModel.simulation.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val unit = settings.measurementUnit
    val c = StocklyTheme.colors
    var filter by rememberSaveable { mutableStateOf(InventoryFilter.ALL) }
    val entrance = rememberEntranceGroup()

    val shown = when (filter) {
        InventoryFilter.ALL -> snapshot.views
        InventoryFilter.ATTENTION -> snapshot.attention
        InventoryFilter.LIVE -> snapshot.views.filter { it.product.linkedToSensor }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item(key = "header") {
            Row(Modifier.padding(top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("STOCKLY", style = MaterialTheme.typography.labelSmall, color = c.accent)
                    Spacer(Modifier.height(2.dp))
                    Text("Inventory", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                }
                StocklyButton("Add", { productsViewModel.openLibrary() }, icon = Icons.Rounded.Add, style = ButtonStyle.Primary)
            }
        }
        if (simulation.enabled) item(key = "sim") { SimulationBanner(onExit = viewModel::exitSimulation) }

        if (snapshot.views.isEmpty()) {
            item(key = "empty") {
                StocklyCard {
                    EmptyState(
                        icon = Icons.Rounded.Category,
                        title = "No products yet",
                        message = "Tap Add to pick a built-in product or create your own.",
                    )
                }
            }
        } else {
            item(key = "filter") {
                SegmentedRow(
                    options = InventoryFilter.entries,
                    selected = filter,
                    label = {
                        when (it) {
                            InventoryFilter.ALL -> "All · ${snapshot.views.size}"
                            InventoryFilter.ATTENTION -> "Attention · ${snapshot.attention.size}"
                            InventoryFilter.LIVE -> it.label
                        }
                    },
                    onSelect = { filter = it },
                )
            }
            if (shown.isEmpty()) {
                item(key = "filter-empty") {
                    Text(
                        if (filter == InventoryFilter.ATTENTION) "Everything is above its reorder level." else "No product is linked to the load-cell shelf.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
            itemsIndexed(shown.chunked(2), key = { _, row -> row.joinToString { it.id } }) { rowIndex, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.animateItem()) {
                    row.forEachIndexed { col, view ->
                        SavedProductCard(
                            view = view,
                            unit = unit,
                            onDashboard = view.id == snapshot.selected?.id,
                            onClick = { productsViewModel.open(ProductRoute.Detail(view.id)) },
                            modifier = Modifier.weight(1f).entrance(entrance, rowIndex * 2 + col),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        // The linked product is already a card above; only an unassigned shelf needs its own card.
        if (snapshot.linked == null && (hasData || simulation.enabled)) {
            item(key = "live-label") { Spacer(Modifier.height(4.dp)); SectionLabel("Live shelf") }
            item(key = "live-card") { UnassignedShelfCard(inventory, unit) }
        }
    }
}

@Composable
private fun UnassignedShelfCard(live: InventoryState, unit: MeasurementUnit) {
    val c = StocklyTheme.colors
    val color = statusColor(live.status)
    StocklyCard(accent = color.takeIf { live.status != "Normal" }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Unassigned shelf", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                Text("Load-cell shelf without a product", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
            StatusChip(live.status, color)
        }
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${live.quantity}", style = MetricNumberStyle.copy(fontSize = MaterialTheme.typography.displaySmall.fontSize), color = c.textPrimary)
            Text(" / ${live.maxCapacity} units", style = MaterialTheme.typography.titleSmall, color = c.textSecondary, modifier = Modifier.padding(bottom = 6.dp))
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(unit.format(live.totalWeightGrams), style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                Text("measured", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(14.dp))
        CapacityBar(live)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Sensors, contentDescription = null, tint = c.highlight, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("Open a product and turn on “Link to load-cell shelf”.", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
    }
}
