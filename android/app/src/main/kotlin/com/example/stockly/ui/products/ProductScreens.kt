@file:OptIn(ExperimentalLayoutApi::class)

package com.example.stockly.ui.products

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import com.example.stockly.ui.components.AnimatedNumber
import com.example.stockly.ui.components.animatedColor
import com.example.stockly.ui.components.animatedInt
import com.example.stockly.ui.theme.LocalReduceMotion
import com.example.stockly.ui.theme.ProductLighting
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material.icons.rounded.SpaceDashboard
import com.example.stockly.data.MeasurementUnit
import com.example.stockly.data.ProductView
import com.example.stockly.ui.components.CardCorner
import com.example.stockly.ui.components.LayeredGlass
import com.example.stockly.ui.components.SettingRow
import com.example.stockly.ui.components.glassActive
import com.example.stockly.ui.main.ShelfGrid
import com.example.stockly.data.ProductArt
import com.example.stockly.data.ProductCatalog
import com.example.stockly.data.ProductCategory
import com.example.stockly.data.ProductTemplate
import com.example.stockly.data.SaveResult
import com.example.stockly.data.SavedProduct
import com.example.stockly.data.StockUnit
import com.example.stockly.ui.components.ButtonStyle
import com.example.stockly.ui.components.EmptyState
import com.example.stockly.ui.components.GlassChrome
import com.example.stockly.ui.components.GlassDialog
import com.example.stockly.ui.components.KeyValueRow
import com.example.stockly.ui.components.LocalPanelBackdrop
import com.example.stockly.ui.components.PanelDivider
import com.example.stockly.ui.components.SectionLabel
import com.example.stockly.ui.components.StatusChip
import com.example.stockly.ui.components.Stepper
import com.example.stockly.ui.components.StocklyButton
import com.example.stockly.ui.components.StocklyCard
import com.example.stockly.ui.components.ToggleRow
import com.example.stockly.ui.components.statusColor
import com.example.stockly.ui.main.CapacityBar
import com.example.stockly.ui.theme.MetricNumberStyle
import com.example.stockly.ui.theme.StocklyTheme
import kotlinx.coroutines.launch

/** Renders the current product-flow screen. */
@Composable
fun ProductRouteHost(
    route: ProductRoute,
    viewModel: ProductsViewModel,
    contentPadding: PaddingValues,
    unit: MeasurementUnit,
) {
    when (route) {
        ProductRoute.Library -> ProductLibraryScreen(viewModel, contentPadding)
        is ProductRoute.Editor -> ProductEditorScreen(viewModel, route, contentPadding)
        is ProductRoute.Detail -> ProductDetailScreen(viewModel, route.productId, contentPadding, unit)
    }
}

// =============================================================================== shared bits

@Composable
private fun ScreenHeader(eyebrow: String, title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    val c = StocklyTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
        GlassChrome(shape = RoundedCornerShape(50), backdrop = LocalPanelBackdrop.current, modifier = Modifier.size(44.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(eyebrow.uppercase(), style = MaterialTheme.typography.labelSmall, color = c.accent)
            Text(title, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke()
    }
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit, dot: Color? = null) {
    val c = StocklyTheme.colors
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) c.accent.copy(alpha = 0.18f) else c.surfaceElevated)
            .border(1.dp, if (selected) c.accent.copy(alpha = 0.6f) else c.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) c.textPrimary else c.textSecondary)
    }
}

@Composable
private fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    number: Boolean = false,
    enabled: Boolean = true,
    suffix: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(if (number) it.filter(Char::isDigit).take(6) else it.take(40)) },
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        suffix = suffix?.let { { Text(it) } },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text, imeAction = ImeAction.Next),
        modifier = modifier.fillMaxWidth(),
    )
}

private fun stockLabel(count: Int, unit: StockUnit) = "$count ${unit.label(count)}"

// =============================================================================== library

@Composable
fun ProductLibraryScreen(viewModel: ProductsViewModel, contentPadding: PaddingValues) {
    val c = StocklyTheme.colors
    val products by viewModel.products.collectAsStateWithLifecycle()
    var query by viewModel::libraryQuery
    var category by viewModel::libraryCategory
    val results = remember(query, category) { ProductCatalog.search(query, category) }
    val counts = remember(products) { products.groupingBy { it.templateId }.eachCount() }
    val categories = remember { ProductCatalog.templates.map { it.category }.distinct() }
    val full: (androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope) -> GridItemSpan = { GridItemSpan(it.maxLineSpan) }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = full) { ScreenHeader("Add product", "Product library", onBack = viewModel::back) }
        item(span = full) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(40) },
                placeholder = { Text("Search products") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = c.textMuted) },
                trailingIcon = if (query.isNotEmpty()) ({
                    IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = c.textMuted) }
                }) else null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item(span = full) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { ChoiceChip("All", category == null, { category = null }) }
                items(categories) { cat -> ChoiceChip(cat.label, category == cat, { category = if (category == cat) null else cat }) }
            }
        }
        item(span = full) {
            CustomProductCard(
                name = query.trim(),
                onClick = { viewModel.open(ProductRoute.Editor(templateId = ProductCatalog.CUSTOM_ID, prefillName = query.trim().ifEmpty { null })) },
            )
        }
        if (results.isEmpty()) {
            item(span = full) {
                StocklyCard {
                    EmptyState(
                        icon = Icons.Rounded.SearchOff,
                        title = "No built-in match",
                        message = "Nothing in the library matches “${query.trim()}”. Create it as a custom product above.",
                    )
                }
            }
        } else {
            item(span = full) { SectionLabel("Built-in products · ${results.size}") }
            items(results, key = { it.id }) { template ->
                TemplateCard(template, inInventory = counts[template.id] ?: 0) {
                    viewModel.open(ProductRoute.Editor(templateId = template.id))
                }
            }
        }
    }
}

@Composable
private fun TemplateCard(template: ProductTemplate, inInventory: Int, onClick: () -> Unit) {
    val c = StocklyTheme.colors
    val accent = Color(template.accent)
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(lerp(c.surface, accent, 0.08f), c.surface)))
            .border(1.dp, accent.copy(alpha = 0.22f), shape)
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        TemplateVisual(template, Modifier.fillMaxWidth().aspectRatio(1.1f))
        Spacer(Modifier.height(10.dp))
        Text(template.name, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
        Text(
            listOfNotNull(template.category.label, template.defaultUnitWeightGrams?.let { "$it g/${template.unit.singular}" }).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        if (inInventory > 0) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = c.highlight, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("$inInventory in inventory", style = MaterialTheme.typography.labelSmall, color = c.highlight)
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun CustomProductCard(name: String, onClick: () -> Unit) {
    val c = StocklyTheme.colors
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(c.accent.copy(alpha = 0.18f), c.accentSecondary.copy(alpha = 0.10f))))
            .border(1.dp, c.accent.copy(alpha = 0.4f), shape)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProductTile(ProductArt.GENERIC_BOX, c.accent, Color(0xFFEEF2F8), null, Modifier.size(64.dp), corner = 16.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(if (name.isEmpty()) "Create custom product" else "Create “$name”", style = MaterialTheme.typography.titleSmall, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Your own name, photo, colour and settings", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
        Icon(Icons.Rounded.Add, contentDescription = null, tint = c.accent)
    }
}

// =============================================================================== editor

@Composable
fun ProductEditorScreen(viewModel: ProductsViewModel, route: ProductRoute.Editor, contentPadding: PaddingValues) {
    val c = StocklyTheme.colors
    val initial = remember(route) { viewModel.draftFor(route) }
    if (initial == null) {
        LaunchedEffect(Unit) { viewModel.back() }
        return
    }
    val products by viewModel.products.collectAsStateWithLifecycle()
    val isEdit = route.productId != null
    val linked = isEdit && initial.linkedToSensor
    val scope = rememberCoroutineScope()

    var name by rememberSaveable { mutableStateOf(route.prefillName ?: initial.name) }
    var location by rememberSaveable { mutableStateOf(initial.location) }
    var category by rememberSaveable { mutableStateOf(initial.category) }
    var art by rememberSaveable { mutableStateOf(initial.art) }
    var accent by rememberSaveable { mutableLongStateOf(initial.accent) }
    var unit by rememberSaveable { mutableStateOf(initial.unit) }
    var weight by rememberSaveable { mutableStateOf(initial.unitWeightGrams?.toString() ?: "") }
    var quantity by rememberSaveable { mutableStateOf(initial.quantity.toString()) }
    var capacity by rememberSaveable { mutableStateOf(initial.maxCapacity.toString()) }
    var threshold by rememberSaveable { mutableIntStateOf(initial.reorderThreshold) }
    var imagePath by rememberSaveable { mutableStateOf(initial.imagePath) }
    var error by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            importing = true
            val path = viewModel.importImage(uri)
            if (path != null) imagePath = path else error = "That image couldn't be loaded."
            importing = false
        }
    }

    val cap = capacity.toIntOrNull()
    val qty = quantity.toIntOrNull()
    val unitWeight = weight.takeIf { it.isNotBlank() }?.toIntOrNull()
    val maxThreshold = ((cap ?: 2) - 1).coerceAtLeast(1)
    val duplicate = remember(name, location, products) { viewModel.findDuplicate(name, location, initial.id) }
    val canSave = name.isNotBlank() && duplicate == null && cap != null && qty != null && !importing

    val draft = initial.copy(
        name = name, location = location, category = category, art = art, accent = accent, unit = unit,
        unitWeightGrams = unitWeight, quantity = qty ?: 0, maxCapacity = cap ?: 0,
        reorderThreshold = threshold.coerceIn(1, maxThreshold), imagePath = imagePath,
    )

    fun save() {
        when (val result = viewModel.save(draft)) {
            is SaveResult.Saved -> if (isEdit) viewModel.back() else viewModel.showOnly(ProductRoute.Detail(result.product.id))
            is SaveResult.Duplicate -> error = "“${result.existing.name}” already exists${result.existing.location.let { if (it.isBlank()) "" else " at $it" }}."
            is SaveResult.Invalid -> error = result.reason
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "header") {
            ScreenHeader(
                eyebrow = if (isEdit) "Edit product" else if (route.copyOfId != null) "Another location" else "New product",
                title = name.ifBlank { "Untitled product" },
                onBack = viewModel::back,
            )
        }

        // Live preview
        item(key = "preview") {
            StocklyCard(contentPadding = PaddingValues(14.dp), accent = Color(accent)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProductTile(art, Color(accent), Color(ProductCatalog.secondaryFor(initial.templateId, art)), imagePath, Modifier.size(96.dp), corner = 20.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name.ifBlank { "Product name" }, style = MaterialTheme.typography.titleLarge, color = if (name.isBlank()) c.textMuted else c.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(listOf(category.label, location.ifBlank { "No location" }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        Spacer(Modifier.height(8.dp))
                        Text(stockLabel(qty ?: 0, unit) + (cap?.let { " of $it" } ?: ""), style = MaterialTheme.typography.labelLarge, color = Color(accent))
                    }
                }
            }
        }

        if (duplicate != null) {
            item(key = "duplicate") {
                StocklyCard(accent = c.caution) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = c.caution, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Already in inventory", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                            Text(
                                "“${duplicate.name}” is already tracked${duplicate.location.let { if (it.isBlank()) " without a location" else " at $it" }}. " +
                                    "Give this one a different shelf or location to track it separately.",
                                style = MaterialTheme.typography.bodySmall, color = c.textSecondary,
                            )
                            Spacer(Modifier.height(10.dp))
                            StocklyButton("View existing", { viewModel.showOnly(ProductRoute.Detail(duplicate.id)) }, style = ButtonStyle.Secondary)
                        }
                    }
                }
            }
        }

        // ---- Details
        item(key = "details-label") { SectionLabel("Details") }
        item(key = "details") {
            StocklyCard {
                Field(name, { name = it; error = null }, "Product name", placeholder = "e.g. Coca-Cola 330 ml")
                Spacer(Modifier.height(10.dp))
                Field(location, { location = it; error = null }, "Shelf / location", placeholder = "e.g. Shelf A, Fridge 2")
                Spacer(Modifier.height(14.dp))
                Text("CATEGORY", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProductCategory.entries.forEach { ChoiceChip(it.label, category == it, { category = it }) }
                }
                Spacer(Modifier.height(14.dp))
                Text("UNIT", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StockUnit.entries.forEach { u -> ChoiceChip(u.singular.replaceFirstChar { it.uppercase() }, unit == u, { unit = u }) }
                }
            }
        }

        // ---- Appearance
        item(key = "appearance-label") { SectionLabel("Appearance") }
        item(key = "appearance") {
            StocklyCard {
                Text("ILLUSTRATION", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ProductArt.entries) { a ->
                        val selected = a == art && imagePath == null
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { art = a; imagePath = null }) {
                            Box(Modifier.border(2.dp, if (selected) c.textPrimary else Color.Transparent, RoundedCornerShape(16.dp)).padding(3.dp)) {
                                ProductTile(a, Color(accent), Color(ProductCatalog.secondaryFor(null, a)), null, Modifier.size(58.dp), corner = 13.dp)
                            }
                            Text(a.label, style = MaterialTheme.typography.labelSmall, color = if (selected) c.textPrimary else c.textMuted, fontSize = 10.sp)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("ACCENT COLOUR", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProductCatalog.palette.forEach { argb ->
                        val selected = argb == accent
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .border(2.dp, if (selected) c.textPrimary else Color.Transparent, CircleShape)
                                .padding(4.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .clickable { accent = argb },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("PHOTO", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StocklyButton(
                        if (importing) "Loading…" else if (imagePath == null) "Choose photo" else "Change photo",
                        { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        Modifier.weight(1f), icon = Icons.Rounded.Image, enabled = !importing,
                    )
                    if (imagePath != null) StocklyButton("Use illustration", { imagePath = null }, Modifier.weight(1f), style = ButtonStyle.Ghost)
                }
            }
        }

        // ---- Stock
        item(key = "stock-label") { SectionLabel("Stock") }
        item(key = "stock") {
            StocklyCard {
                if (linked) {
                    Text("Quantity and capacity come from the live shelf while this product is linked. Unit weight and the reorder threshold are sent to the shelf when you save.", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    Spacer(Modifier.height(10.dp))
                }
                Field(weight, { weight = it; error = null }, "Unit weight (optional)", number = true, suffix = "g per ${unit.singular}")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(quantity, { quantity = it; error = null }, "Quantity", Modifier.weight(1f), number = true, enabled = !linked)
                    Field(capacity, { capacity = it; error = null }, "Capacity", Modifier.weight(1f), number = true, enabled = !linked)
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Reorder threshold", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        Text("Low-stock at ≤ ${threshold.coerceIn(1, maxThreshold)} ${unit.plural}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    }
                    Stepper(
                        value = "${threshold.coerceIn(1, maxThreshold)}",
                        onDecrease = { threshold = (threshold.coerceIn(1, maxThreshold) - 1).coerceAtLeast(1) },
                        onIncrease = { threshold = (threshold.coerceIn(1, maxThreshold) + 1).coerceAtMost(maxThreshold) },
                        decreaseEnabled = threshold > 1,
                        increaseEnabled = threshold < maxThreshold,
                    )
                }
            }
        }

        item(key = "save") {
            error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = c.critical, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            }
            StocklyButton(
                if (isEdit) "Save changes" else "Add to inventory",
                ::save,
                Modifier.fillMaxWidth(),
                style = ButtonStyle.Primary,
                icon = if (isEdit) Icons.Rounded.Check else Icons.Rounded.Add,
                enabled = canSave,
            )
        }
    }
}

// =============================================================================== detail

@Composable
fun ProductDetailScreen(
    viewModel: ProductsViewModel,
    productId: String,
    contentPadding: PaddingValues,
    unit: MeasurementUnit,
) {
    val c = StocklyTheme.colors
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val view = snapshot.view(productId)
    if (view == null) {
        LaunchedEffect(Unit) { viewModel.back() }
        return
    }
    val product = view.product
    val accent = Color(product.accent)
    val status = statusColor(view.status)
    val linkedOther = snapshot.linked?.product?.takeIf { it.id != product.id }
    val onDashboard = snapshot.selected?.id == product.id
    val controlsEnabled = !product.linkedToSensor || viewModel.liveControlsEnabled()
    var confirmDelete by remember { mutableStateOf(false) }
    var editQuantity by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            ScreenHeader(product.category.label, product.name, onBack = viewModel::back) {
                GlassChrome(shape = RoundedCornerShape(50), backdrop = LocalPanelBackdrop.current, modifier = Modifier.size(44.dp)) {
                    IconButton(onClick = { viewModel.open(ProductRoute.Editor(productId = product.id)) }, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit product", tint = c.textPrimary)
                    }
                }
            }
        }

        // Hero
        item {
            StocklyCard(contentPadding = PaddingValues(0.dp), accent = accent, glow = accent) {
                ProductVisual(product, Modifier.fillMaxWidth().height(200.dp), corner = 0.dp)
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(product.name, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                            Text(
                                listOfNotNull(
                                    product.location.ifBlank { null },
                                    when {
                                        view.live -> "Live shelf"
                                        product.linkedToSensor -> "Last shelf reading"
                                        else -> "Manual count"
                                    },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = c.textSecondary,
                            )
                        }
                        StatusChip(view.status, status)
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        AnimatedNumber(
                            view.quantity,
                            style = MetricNumberStyle.copy(fontSize = MaterialTheme.typography.displaySmall.fontSize),
                            color = c.textPrimary,
                            modifier = if (!product.linkedToSensor) Modifier.clickable { editQuantity = true } else Modifier,
                        )
                        Text(" / ${view.maxCapacity} ${product.unit.label(view.maxCapacity)}", style = MaterialTheme.typography.titleSmall, color = c.textSecondary, modifier = Modifier.padding(bottom = 6.dp))
                        Spacer(Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(view.weightGrams?.let { unit.format(animatedInt(it)) } ?: "—", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                            Text(if (view.weightMeasured) "measured" else "estimated", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    CapacityBar(view.asInventory())
                }
            }
        }

        // Shelf
        item {
            SectionLabel("Shelf")
            Spacer(Modifier.height(8.dp))
            StocklyCard(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 12.dp)) {
                ShelfGrid(view)
            }
        }

        // Stock controls
        item {
            SectionLabel("Stock")
            Spacer(Modifier.height(8.dp))
            StocklyCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StocklyButton("Remove 1", { viewModel.adjust(product, -1) }, Modifier.weight(1f), icon = Icons.Rounded.Remove, enabled = controlsEnabled && view.quantity > 0)
                    StocklyButton("Add 1", { viewModel.adjust(product, 1) }, Modifier.weight(1f), icon = Icons.Rounded.Add, enabled = controlsEnabled && view.quantity < view.maxCapacity)
                }
                Spacer(Modifier.height(10.dp))
                StocklyButton("Restock to ${view.maxCapacity}", { viewModel.fill(product) }, Modifier.fillMaxWidth(), style = ButtonStyle.Primary, enabled = controlsEnabled && view.quantity < view.maxCapacity)
                if (product.linkedToSensor && !controlsEnabled) {
                    Spacer(Modifier.height(10.dp))
                    Text("Live shelf controls are unavailable until the server is connected (and the developer simulation is off).", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                } else if (!product.linkedToSensor) {
                    Spacer(Modifier.height(8.dp))
                    Text("Tip: tap the quantity to enter an exact count.", style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                }
            }
        }

        // Info
        item {
            StocklyCard(contentPadding = PaddingValues(vertical = 6.dp)) {
                KeyValueRow("Unit", product.unit.singular.replaceFirstChar { it.uppercase() })
                KeyValueRow("Unit weight", view.unitWeightGrams?.let(unit::format) ?: "Not set")
                KeyValueRow("Reorder threshold", "≤ ${view.reorderThreshold} ${product.unit.label(view.reorderThreshold)}")
                KeyValueRow("Category", product.category.label)
                KeyValueRow("Based on", ProductCatalog.byId(product.templateId)?.name ?: "Custom product")
            }
        }

        // Live shelf link
        item {
            SectionLabel("Live shelf")
            Spacer(Modifier.height(8.dp))
            StocklyCard(contentPadding = PaddingValues(0.dp)) {
                ToggleRow(
                    title = "Link to load-cell shelf",
                    checked = product.linkedToSensor,
                    onCheckedChange = { viewModel.setLinked(product.id, it) },
                    subtitle = when {
                        product.linkedToSensor -> "Quantity and weight come from the ESP32 / server."
                        linkedOther != null -> "Replaces “${linkedOther.name}” as the monitored product."
                        else -> "Use the sensor's live quantity and weight for this product."
                    },
                    icon = Icons.Rounded.Sensors,
                    iconTint = c.highlight,
                )
            }
        }

        // Actions
        item {
            StocklyCard(contentPadding = PaddingValues(0.dp)) {
                if (onDashboard) {
                    SettingRow(
                        "Shown on Dashboard",
                        subtitle = "This product is featured on the Overview",
                        icon = Icons.Rounded.SpaceDashboard,
                        iconTint = c.highlight,
                    )
                } else {
                    ActionRow("Show on Dashboard", Icons.Rounded.SpaceDashboard, c.highlight) { viewModel.select(product.id) }
                }
                PanelDivider()
                ActionRow("Add at another location", Icons.Rounded.AddLocationAlt, c.accent) {
                    viewModel.open(ProductRoute.Editor(copyOfId = product.id))
                }
                PanelDivider()
                ActionRow("Delete product", Icons.Rounded.Delete, c.critical) { confirmDelete = true }
            }
        }
    }

    if (confirmDelete) {
        GlassDialog(
            title = "Delete ${product.name}?",
            message = "This removes the product${product.location.let { if (it.isBlank()) "" else " at $it" }} and its saved settings from this device. Live server inventory is not affected.",
            onDismiss = { confirmDelete = false },
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                viewModel.delete(product.id)
            },
        )
    }
    if (editQuantity) {
        var input by remember { mutableStateOf(product.quantity.toString()) }
        val parsed = input.toIntOrNull()
        GlassDialog(
            title = "Set quantity",
            message = "Current count of ${product.name} (0–${product.maxCapacity}).",
            onDismiss = { editQuantity = false },
            confirmLabel = "Save",
            confirmEnabled = parsed != null && parsed in 0..product.maxCapacity,
            onConfirm = {
                parsed?.let { viewModel.setQuantity(product, it) }
                editQuantity = false
            },
            body = { Field(input, { input = it }, "Quantity", number = true, suffix = product.unit.plural) },
        )
    }
}

@Composable
private fun ActionRow(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, onClick: () -> Unit) {
    val c = StocklyTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = if (tint == c.critical) c.critical else c.textPrimary, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = c.textMuted, modifier = Modifier.size(20.dp))
    }
}

// =============================================================================== inventory card

/** Card shown in the Inventory grid for a saved product. */
@Composable
fun SavedProductCard(
    view: ProductView,
    unit: MeasurementUnit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDashboard: Boolean = false,
) {
    val c = StocklyTheme.colors
    val product = view.product
    val accent = Color(product.accent)
    val status = statusColor(view.status)
    // Press: a subtle scale-down. The Dashboard product gets a brighter rim in its own light colour.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current
    val scale by animateFloatAsState(if (pressed && !reduceMotion) 0.97f else 1f, tween(if (pressed) 90 else 220), label = "cardPress")
    val border = when {
        view.needsAttention -> status.copy(alpha = 0.5f)
        onDashboard -> ProductLighting.lightFor(product).color.copy(alpha = 0.62f)
        else -> accent.copy(alpha = 0.30f)
    }
    LayeredGlass(
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
        shape = RoundedCornerShape(CardCorner),
        tintAlpha = 0.62f,
        borderColor = animatedColor(border),
        glow = accent,
    ) {
    Column(
        modifier = Modifier
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClickLabel = "Open ${product.name} details", onClick = onClick)
            .padding(10.dp),
    ) {
        Box {
            ProductVisual(product, Modifier.fillMaxWidth().aspectRatio(1.25f))
            if (view.live) {
                Row(
                    Modifier
                        .padding(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Sensors, contentDescription = null, tint = c.highlight, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("LIVE", style = MaterialTheme.typography.labelSmall, color = c.highlight, fontSize = 10.sp)
                }
            }
            if (onDashboard) {
                Icon(
                    Icons.Rounded.SpaceDashboard,
                    contentDescription = "Shown on Dashboard",
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(4.dp)
                        .size(12.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.padding(horizontal = 4.dp)) {
            Text(product.name, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(product.location.ifBlank { product.category.label }, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                AnimatedNumber(view.quantity, style = MetricNumberStyle.copy(fontSize = 22.sp), color = c.textPrimary)
                Text(" / ${view.maxCapacity}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary, modifier = Modifier.padding(bottom = 3.dp))
                Spacer(Modifier.weight(1f))
                Text(view.weightGrams?.let(unit::format) ?: "—", style = MaterialTheme.typography.labelMedium, color = c.textSecondary, modifier = Modifier.padding(bottom = 3.dp), maxLines = 1)
            }
            Spacer(Modifier.height(8.dp))
            CapacityBar(view.asInventory())
            Spacer(Modifier.height(10.dp))
            StatusChip(view.status, status)
        }
        Spacer(Modifier.height(4.dp))
    }
}
}
