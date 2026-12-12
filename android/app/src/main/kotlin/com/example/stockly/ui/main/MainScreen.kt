package com.example.stockly.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import kotlinx.coroutines.delay
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.stockly.ui.theme.StocklyTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.stockly.data.ConnectionState
import com.example.stockly.ui.components.AmbientBackground
import com.example.stockly.ui.components.AmbientLightSurface
import com.example.stockly.ui.components.LocalScreenVisible
import com.example.stockly.ui.theme.ProductLighting
import com.example.stockly.ui.theme.AmbientLight
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.rememberUpdatedState
import com.example.stockly.ui.components.FloatingNavBar
import com.example.stockly.ui.components.LocalOverlayController
import com.example.stockly.ui.components.LocalPanelBackdrop
import com.example.stockly.ui.components.NavItem
import com.example.stockly.ui.components.OverlayController
import com.example.stockly.ui.components.OverlayHost
import com.example.stockly.ui.components.stockLevelOf
import com.example.stockly.ui.components.StockLevel
import com.example.stockly.ui.settings.DeveloperScreen
import com.example.stockly.ui.settings.SettingsScreen
import com.example.stockly.ui.settings.SettingsViewModel
import com.example.stockly.ui.products.ProductRoute
import com.example.stockly.ui.products.ProductRouteHost
import com.example.stockly.ui.products.ProductsViewModel
import com.example.stockly.ui.theme.LocalReduceMotion
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.example.stockly.ui.components.glassActive
import com.example.stockly.ui.components.liquid.LiquidBottomTab
import com.example.stockly.ui.components.liquid.LiquidBottomTabs
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop

enum class Destination { DASHBOARD, INVENTORY, ALERTS, SETTINGS }

/** Base opacity of the product-coloured ambient glow (balanced per colour by [AmbientLight.glowAlpha]). */
private const val AMBIENT_GLOW_ALPHA = 0.20f

/**
 * App shell. Layering (bottom → top):
 *  0. The moving ambient light, drawn on its own surface behind this window ([AmbientLightSurface]);
 *     the window is transparent where the UI doesn't cover it, so the movement never redraws the UI.
 *  1. The same light, still, recorded as `panelBackdrop` (sampled by in-content glass panels) but
 *     not drawn in the window.
 *  2. Screen content, recorded as `screenBackdrop`.
 *  3. Floating glass nav bar and glass dialogs, which sample (1) + (2) combined ([chromeBackdrop]).
 */
@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    viewModel: MainScreenViewModel = viewModel(),
    settingsViewModel: SettingsViewModel = viewModel(),
    productsViewModel: ProductsViewModel = viewModel(),
) {
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val productStack by productsViewModel.stack.collectAsStateWithLifecycle()
    val productRoute: ProductRoute? = productStack.lastOrNull()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshNotificationDiagnostics()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var showDeveloper by rememberSaveable { mutableStateOf(false) }
    val destination = Destination.entries[tabIndex]

    BackHandler(enabled = productRoute != null || showDeveloper || destination != Destination.DASHBOARD) {
        when {
            productRoute != null -> productsViewModel.back()
            showDeveloper -> showDeveloper = false
            else -> tabIndex = 0
        }
    }

    val panelBackdrop = rememberLayerBackdrop()
    val screenBackdrop = rememberLayerBackdrop()
    val chromeBackdrop = rememberCombinedBackdrop(panelBackdrop, screenBackdrop)
    val overlay = remember { OverlayController() }
    val reduceMotion = LocalReduceMotion.current

    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val contentPadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = insets.calculateTopPadding() + 12.dp,
        bottom = insets.calculateBottomPadding() + 104.dp,
    )

    // Ambient light follows the product being viewed (detail or editor), otherwise the product
    // selected on the Dashboard; with no product it is the default Stockly blue. The colour states
    // are only read while drawing the background, so a change never recomposes the screens.
    val litProductId = when (val r = productRoute) {
        is ProductRoute.Detail -> r.productId
        is ProductRoute.Editor -> r.productId ?: r.copyOfId
        else -> null
    } ?: snapshot.selected?.id
    val light = ProductLighting.lightFor(snapshot.view(litProductId)?.product ?: snapshot.selected?.product)
    val lightSpec = tween<Float>(if (reduceMotion) 0 else 1100, easing = FastOutSlowInEasing)
    val glowColor = animateColorAsState(light.color, tween(if (reduceMotion) 0 else 1100, easing = FastOutSlowInEasing), label = "ambientColor")
    val glowAlpha = animateFloatAsState(light.glowAlpha(AMBIENT_GLOW_ALPHA), lightSpec, label = "ambientAlpha")

    val alertActive = snapshot.views.any { stockLevelOf(it.status) in setOf(StockLevel.CRITICAL, StockLevel.OUT) } ||
        (snapshot.linked != null && connectionState == ConnectionState.DISCONNECTED)
    val openProduct: (String) -> Unit = { id -> productsViewModel.showOnly(ProductRoute.Detail(id)) }

    CompositionLocalProvider(
        LocalPanelBackdrop provides panelBackdrop,
        LocalOverlayController provides overlay,
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            // What the user sees: the moving light on its own surface behind this window.
            AmbientLightSurface(Modifier.fillMaxSize(), glowColor, glowAlpha)
            // What glass panels sample: the same light, still. Recorded but never drawn here.
            AmbientBackground(
                Modifier.fillMaxSize().graphicsLayer { alpha = 0f }.layerBackdrop(panelBackdrop),
                glowColor,
                glowAlpha,
            )
            Box(Modifier.fillMaxSize().layerBackdrop(screenBackdrop)) {
                // Tabs stay composed once visited and are only shown or hidden, so switching tabs
                // never rebuilds a whole glass screen on the frame of the tap (that rebuild took
                // ~100 ms on a Galaxy A56). The other tabs are prepared shortly after launch.
                val overlayOpen = productRoute != null || showDeveloper
                val visited = remember { mutableStateListOf(destination) }
                if (destination !in visited) visited += destination
                LaunchedEffect(Unit) {
                    delay(1_200)
                    for (d in Destination.entries) {
                        if (d !in visited) {
                            visited += d
                            delay(400)
                        }
                    }
                }
                for (d in Destination.entries) {
                    if (d !in visited) continue
                    key(d) {
                        val shown = !overlayOpen && d == destination
                        // A hidden tab is reset to transparent, so it never flashes before fading in.
                        val fade = remember { Animatable(if (shown) 1f else 0f) }
                        LaunchedEffect(shown) {
                            when {
                                !shown -> fade.snapTo(0f)
                                reduceMotion -> fade.snapTo(1f)
                                else -> fade.animateTo(1f, tween(150))
                            }
                        }
                        val visibleState = rememberUpdatedState(shown)
                        Box(Modifier.fillMaxSize().placeOnlyIf(shown).graphicsLayer { alpha = fade.value }) {
                          CompositionLocalProvider(LocalScreenVisible provides visibleState) {
                            when (d) {
                                Destination.DASHBOARD -> DashboardScreen(
                                    viewModel = viewModel,
                                    contentPadding = contentPadding,
                                    onOpenAlerts = { tabIndex = Destination.ALERTS.ordinal },
                                    onOpenConnection = { tabIndex = Destination.SETTINGS.ordinal },
                                    onOpenProduct = openProduct,
                                    onAddProduct = productsViewModel::openLibrary,
                                )
                                Destination.INVENTORY -> InventoryScreen(viewModel = viewModel, productsViewModel = productsViewModel, contentPadding = contentPadding)
                                Destination.ALERTS -> AlertsScreen(viewModel = viewModel, contentPadding = contentPadding, onOpenProduct = openProduct)
                                Destination.SETTINGS -> SettingsScreen(
                                    viewModel = settingsViewModel,
                                    mainViewModel = viewModel,
                                    contentPadding = contentPadding,
                                    onOpenDeveloper = { showDeveloper = true },
                                )
                            }
                          }
                        }
                    }
                }

                // Product pages and Developer options are drawn over the (hidden) tabs, faded in.
                if (overlayOpen) {
                    key(productRoute ?: "developer") {
                        val fade = remember { Animatable(if (reduceMotion) 1f else 0f) }
                        LaunchedEffect(Unit) { fade.animateTo(1f, tween(150)) }
                        Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }) {
                            val route = productRoute
                            if (route != null) {
                                ProductRouteHost(
                                    route = route,
                                    viewModel = productsViewModel,
                                    contentPadding = contentPadding,
                                    unit = settings.measurementUnit,
                                )
                            } else {
                                DeveloperScreen(contentPadding = contentPadding, onBack = { showDeveloper = false }, viewModel = settingsViewModel, mainViewModel = viewModel)
                            }
                        }
                    }
                }
            }

            // Soft scrim so scrolled content fades under the status bar instead of colliding with it.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(insets.calculateTopPadding() + 8.dp)
                    .background(Brush.verticalGradient(listOf(StocklyTheme.colors.background.copy(alpha = 0.92f), Color.Transparent))),
            )

            val navItems = listOf(
                NavItem("Dashboard", Icons.Rounded.SpaceDashboard),
                NavItem("Inventory", Icons.Rounded.Inventory2),
                NavItem("Alerts", Icons.Rounded.Notifications, badge = alertActive),
                NavItem("Settings", Icons.Rounded.Settings),
            )
            val onSelectTab: (Int) -> Unit = {
                showDeveloper = false
                productsViewModel.closeAll()
                tabIndex = it
            }
            val navModifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .widthIn(max = 480.dp)
            if (glassActive) {
                // Kyant0/AndroidLiquidGlass bottom tabs: draggable liquid selection pill with lens refraction.
                val c = StocklyTheme.colors
                LiquidBottomTabs(
                    selectedTabIndex = { tabIndex },
                    onTabSelected = { if (it != tabIndex) onSelectTab(it) },
                    backdrop = chromeBackdrop,
                    tabsCount = navItems.size,
                    accentColor = c.accent,
                    containerColor = c.glassTint.copy(alpha = 0.55f),
                    onTabReselected = onSelectTab,
                    modifier = navModifier,
                ) {
                    navItems.forEachIndexed { index, item ->
                        LiquidBottomTab(
                            onClick = { onSelectTab(index) },
                            modifier = Modifier.semantics {
                                selected = index == tabIndex
                                contentDescription = item.label
                            },
                        ) {
                            BadgedBox(badge = {
                                if (item.badge) Badge(containerColor = c.critical, contentColor = Color.White, modifier = Modifier.size(7.dp))
                            }) {
                                Icon(item.icon, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(22.dp))
                            }
                            Text(item.label, style = MaterialTheme.typography.labelSmall, color = c.textSecondary, maxLines = 1)
                        }
                    }
                }
            } else {
                FloatingNavBar(
                    items = navItems,
                    selectedIndex = tabIndex,
                    onSelect = onSelectTab,
                    backdrop = chromeBackdrop,
                    modifier = navModifier,
                )
            }

            OverlayHost(controller = overlay, backdrop = chromeBackdrop)
        }
    }
}

/** Keeps the content composed and measured but neither placed nor drawn (and not touchable) while hidden. */
private fun Modifier.placeOnlyIf(shown: Boolean): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { if (shown) placeable.place(0, 0) }
}
