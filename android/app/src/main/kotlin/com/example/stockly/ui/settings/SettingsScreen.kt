package com.example.stockly.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MotionPhotosOff
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.RemoveShoppingCart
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stockly.R
import com.example.stockly.data.AppearanceMode
import com.example.stockly.data.ConnectionMode
import com.example.stockly.data.ConnectionState
import com.example.stockly.data.MeasurementUnit
import com.example.stockly.data.ServerConfig
import com.example.stockly.ui.components.ButtonStyle
import com.example.stockly.ui.components.ConnectionChip
import com.example.stockly.ui.components.GlassDialog
import com.example.stockly.ui.components.GlassPanel
import com.example.stockly.ui.components.PanelDivider
import com.example.stockly.ui.components.SectionLabel
import com.example.stockly.ui.components.SegmentedRow
import com.example.stockly.ui.components.SettingRow
import com.example.stockly.ui.components.Stepper
import com.example.stockly.ui.components.StocklyButton
import com.example.stockly.ui.components.ToggleRow
import com.example.stockly.ui.main.MainScreenViewModel
import com.example.stockly.ui.theme.StocklyTheme

private enum class SettingsDialog { NONE, SERVER, ESP32, WEIGHT, RESTORE }

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    mainViewModel: MainScreenViewModel,
    contentPadding: PaddingValues,
    onOpenDeveloper: () -> Unit,
) {
    val context = LocalContext.current
    val c = StocklyTheme.colors
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val inventory by viewModel.liveInventory.collectAsStateWithLifecycle()
    val connection by viewModel.liveConnectionState.collectAsStateWithLifecycle()
    val serverConfig by mainViewModel.serverConfig.collectAsStateWithLifecycle()
    val hasData by mainViewModel.hasReceivedData.collectAsStateWithLifecycle()
    val snapshot by mainViewModel.snapshot.collectAsStateWithLifecycle()
    val linked = snapshot.linked
    var dialog by remember { mutableStateOf(SettingsDialog.NONE) }
    var toast by remember { mutableStateOf<Toast?>(null) }
    var advancedOpen by rememberSaveable { mutableStateOf(false) }

    val subToggles = s.notificationsEnabled

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(top = 4.dp, bottom = 4.dp)) {
                Text("STOCKLY", style = MaterialTheme.typography.labelSmall, color = c.accent)
                Spacer(Modifier.height(2.dp))
                Text("Settings", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
            }
        }

        // ------------------------------------------------------------------ GENERAL
        item { SectionLabel("General") }
        item {
            GlassPanel {
                SettingRow("Appearance", subtitle = "Dark theme variant", icon = Icons.Rounded.Palette)
                SegmentedRow(
                    options = AppearanceMode.entries,
                    selected = s.appearance,
                    label = { it.label },
                    onSelect = { mode -> viewModel.update { it.copy(appearance = mode) } },
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                )
                PanelDivider()
                ToggleRow("Glass effects", s.glassEffects, { v -> viewModel.update { it.copy(glassEffects = v) } },
                    subtitle = "Live blur on navigation and panels. Turn off to save battery.", icon = Icons.Rounded.BlurOn)
                PanelDivider()
                ToggleRow("Reduce motion", s.reduceMotion, { v -> viewModel.update { it.copy(reduceMotion = v) } },
                    subtitle = "Minimise transitions and gauge animations", icon = Icons.Rounded.MotionPhotosOff)
                PanelDivider()
                SettingRow("Restore default settings", subtitle = "Resets preferences on this phone (products and server data are kept)",
                    icon = Icons.Rounded.Restore, iconTint = c.critical, onClick = { dialog = SettingsDialog.RESTORE })
            }
        }

        // ------------------------------------------------------------------ NOTIFICATIONS
        item { SectionLabel("Notifications") }
        item {
            GlassPanel {
                ToggleRow("Stock alerts", s.notificationsEnabled, { v -> viewModel.update { it.copy(notificationsEnabled = v) } },
                    subtitle = "Master switch for all Stockly alerts", icon = Icons.Rounded.Notifications)
                PanelDivider()
                ToggleRow("Low stock", s.lowStockAlerts, { v -> viewModel.update { it.copy(lowStockAlerts = v) } },
                    icon = Icons.Rounded.WarningAmber, iconTint = c.caution, enabled = subToggles)
                // Critical and out-of-stock alerts share one Android channel, so they share one switch.
                ToggleRow("Critical & out of stock", s.criticalAlerts && s.outOfStockAlerts,
                    { v -> viewModel.update { it.copy(criticalAlerts = v, outOfStockAlerts = v) } },
                    icon = Icons.Rounded.ErrorOutline, iconTint = c.critical, enabled = subToggles)
                ToggleRow("Restocked", s.restockAlerts, { v -> viewModel.update { it.copy(restockAlerts = v) } },
                    icon = Icons.Rounded.Inventory2, iconTint = c.healthy, enabled = subToggles)
                ToggleRow("Server disconnected", s.connectionAlerts, { v -> viewModel.update { it.copy(connectionAlerts = v) } },
                    icon = Icons.Rounded.WifiOff, iconTint = c.textSecondary, enabled = subToggles)
                PanelDivider()
                ToggleRow("Alert sound", s.alertSound, { v -> viewModel.update { it.copy(alertSound = v) } },
                    subtitle = "Stockly's custom urgent and restock sounds", icon = Icons.Rounded.VolumeUp, enabled = subToggles)
                ToggleRow("Vibration", s.alertVibration, { v -> viewModel.update { it.copy(alertVibration = v) } },
                    subtitle = "Distinct pattern for critical alerts", icon = Icons.Rounded.Vibration, enabled = subToggles)
                PanelDivider()
                SettingRow("Android notification settings", subtitle = "Channels, lock screen and Do Not Disturb",
                    icon = Icons.Rounded.Tune, iconTint = c.textSecondary, onClick = mainViewModel::openAppNotificationSettings)
            }
        }

        // ------------------------------------------------------------------ CONNECTIONS
        item { SectionLabel("Connections") }
        item {
            GlassPanel {
                SettingRow(
                    "Status",
                    subtitle = when {
                        s.connectionMode == ConnectionMode.DIRECT -> "Direct mode · laptop server link closed"
                        connection == ConnectionState.CONNECTED -> "Connected to ${serverConfig.displayAddress}"
                        connection == ConnectionState.CONNECTING -> "Connecting to ${serverConfig.displayAddress}…"
                        else -> "Not connected to ${serverConfig.displayAddress}"
                    },
                    icon = Icons.Rounded.Router,
                    iconTint = c.highlight,
                    trailing = { ConnectionChip(connection) },
                )
                PanelDivider()
                SettingRow("Connection mode", subtitle = modeDescription(s.connectionMode), icon = Icons.Rounded.Sync)
                SegmentedRow(
                    // Direct mode can't receive inventory yet, so it is only listed while still selected.
                    options = ConnectionMode.entries.filter { it != ConnectionMode.DIRECT || s.connectionMode == ConnectionMode.DIRECT },
                    selected = s.connectionMode,
                    label = { it.label },
                    onSelect = viewModel::setConnectionMode,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                )
                PanelDivider()
                SettingRow("Server address", subtitle = serverConfig.displayAddress, icon = Icons.Rounded.Dns,
                    onClick = { dialog = SettingsDialog.SERVER })
                StocklyButton(
                    if (s.connectionMode == ConnectionMode.DIRECT) "Check ESP32 now" else "Reconnect",
                    onClick = viewModel::reconnect,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    icon = Icons.Rounded.Sync,
                )
            }
        }

        // ------------------------------------------------------------------ ADVANCED (collapsed)
        item { SectionLabel("Advanced") }
        item {
            GlassPanel {
                SettingRow(
                    if (advancedOpen) "Hide advanced settings" else "Show advanced settings",
                    subtitle = "Default threshold, weight units, live-shelf weight, ESP32 address",
                    icon = Icons.Rounded.Settings,
                    iconTint = c.textSecondary,
                    showChevron = false,
                    onClick = { advancedOpen = !advancedOpen },
                    trailing = {
                        Icon(if (advancedOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = c.textMuted)
                    },
                )
                if (advancedOpen) {
                    PanelDivider()
                    SettingRow(
                        "Default low-stock threshold",
                        subtitle = when {
                            linked != null -> "Used for new products · the live shelf follows ${linked.name}"
                            hasData -> "Used for new products and the unassigned live shelf · max ${inventory.maxCapacity - 1}"
                            else -> "Used for new products; applied to the shelf when the server connects"
                        },
                        icon = Icons.Rounded.Tune,
                        trailing = {
                            val maxT = if (hasData) inventory.maxCapacity - 1 else 99
                            Stepper(
                                "${s.defaultThreshold}",
                                onDecrease = { setThreshold(viewModel, hasData, s.defaultThreshold - 1) },
                                onIncrease = { setThreshold(viewModel, hasData, s.defaultThreshold + 1) },
                                decreaseEnabled = s.defaultThreshold > 1,
                                increaseEnabled = s.defaultThreshold < maxT,
                            )
                        },
                    )
                    PanelDivider()
                    SettingRow("Weight unit", subtitle = "How weights are displayed", icon = Icons.Rounded.Straighten)
                    SegmentedRow(
                        options = MeasurementUnit.entries,
                        selected = s.measurementUnit,
                        label = { it.symbol },
                        onSelect = { u -> viewModel.update { it.copy(measurementUnit = u) } },
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    )
                    PanelDivider()
                    // One place per case: a linked product's unit weight is edited on the product itself.
                    SettingRow(
                        "Live shelf unit weight",
                        subtitle = when {
                            linked != null -> "${s.measurementUnit.format(linked.unitWeightGrams ?: inventory.unitWeightGrams)} per ${linked.product.unit.singular} · set on ${linked.name} (edit the product to change it)"
                            !hasData -> "Available when connected"
                            else -> "${s.measurementUnit.format(inventory.unitWeightGrams)} per unit · used while no product is linked"
                        },
                        icon = Icons.Rounded.Scale,
                        iconTint = c.highlight,
                        onClick = if (hasData && linked == null) ({ dialog = SettingsDialog.WEIGHT }) else null,
                    )
                    PanelDivider()
                    SettingRow(
                        "ESP32 device address",
                        subtitle = s.esp32Host.ifBlank { "Not set" } + " · used for reachability checks",
                        icon = Icons.Rounded.Memory,
                        iconTint = c.accentSecondary,
                        onClick = { dialog = SettingsDialog.ESP32 },
                    )
                }
            }
        }

        // ------------------------------------------------------------------ DEVELOPER (hidden until unlocked)
        if (s.developerMode) {
            item { SectionLabel("Developer") }
            item {
                GlassPanel {
                    SettingRow("Developer options", subtitle = "Diagnostics, server simulator, sensor and notification tests, logs",
                        icon = Icons.Rounded.Code, iconTint = c.accentSecondary, onClick = onOpenDeveloper)
                }
            }
        }

        // ------------------------------------------------------------------ ABOUT
        item { SectionLabel("About") }
        item {
            val info = viewModel.appInfo
            GlassPanel {
                SettingRow(
                    "Stockly",
                    subtitle = "Version ${info.versionName} (build ${info.versionCode}) · ${info.buildType}",
                    icon = Icons.Rounded.Info,
                    showChevron = false,
                    onClick = {
                        viewModel.onBuildNumberTapped()?.let { msg ->
                            toast?.cancel()
                            toast = Toast.makeText(context, msg, Toast.LENGTH_SHORT).also { it.show() }
                        }
                    },
                )
                PanelDivider()
                SettingRow("App information", subtitle = "Permissions, storage and battery in Android settings", icon = Icons.Rounded.Apps,
                    iconTint = c.textSecondary,
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    })
                PanelDivider()
                SettingRow("Project", subtitle = context.getString(R.string.project_info), icon = Icons.Rounded.Inventory2, iconTint = c.textSecondary)
            }
        }
    }

    when (dialog) {
        SettingsDialog.SERVER -> ServerAddressDialog(serverConfig, onDismiss = { dialog = SettingsDialog.NONE }) { host, port ->
            mainViewModel.updateServerConfig(host, port)
            dialog = SettingsDialog.NONE
        }
        SettingsDialog.ESP32 -> {
            var host by remember { mutableStateOf(s.esp32Host) }
            GlassDialog(
                title = "ESP32 device",
                message = "Local IP of the ESP32 load-cell controller. Stockly checks that it is reachable for diagnostics. Readings normally arrive through the laptop server.",
                onDismiss = { dialog = SettingsDialog.NONE },
                confirmLabel = "Save",
                onConfirm = {
                    viewModel.setEsp32Host(host)
                    dialog = SettingsDialog.NONE
                },
                body = {
                    OutlinedTextField(host, { host = it.trim() }, label = { Text("ESP32 IP address") }, placeholder = { Text("e.g. 192.168.1.60") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
                },
            )
        }
        SettingsDialog.WEIGHT -> {
            var input by remember { mutableStateOf((linked?.unitWeightGrams ?: inventory.unitWeightGrams).toString()) }
            val parsed = input.toIntOrNull()
            GlassDialog(
                title = "Live shelf unit weight",
                message = if (linked != null) "Weight of one ${linked.product.unit.singular} of ${linked.name} in grams. Saved on the product and sent to the server."
                    else "Weight of one unit in grams, used by the server to turn weight into a quantity.",
                onDismiss = { dialog = SettingsDialog.NONE },
                confirmLabel = "Save",
                confirmEnabled = parsed != null && parsed in 1..100_000,
                onConfirm = {
                    parsed?.let(mainViewModel::updateUnitWeight)
                    dialog = SettingsDialog.NONE
                },
                body = {
                    OutlinedTextField(input, { input = it.filter(Char::isDigit).take(6) }, label = { Text("Grams per unit") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                },
            )
        }
        SettingsDialog.RESTORE -> GlassDialog(
            title = "Restore default settings?",
            message = "Appearance, units, connection mode, ESP32 address and alert preferences return to their defaults. The server address and inventory data are kept.",
            onDismiss = { dialog = SettingsDialog.NONE },
            confirmLabel = "Restore",
            destructive = true,
            onConfirm = {
                viewModel.restoreDefaults()
                dialog = SettingsDialog.NONE
            },
        )
        SettingsDialog.NONE -> Unit
    }
}

private fun setThreshold(viewModel: SettingsViewModel, connected: Boolean, value: Int) {
    if (connected) viewModel.setDefaultThreshold(value) else viewModel.update { it.copy(defaultThreshold = value) }
}

private fun modeDescription(mode: ConnectionMode) = when (mode) {
    ConnectionMode.AUTOMATIC -> "Laptop server, plus ESP32 reachability checks"
    ConnectionMode.SERVER -> "Laptop server only"
    ConnectionMode.DIRECT -> "ESP32 only — live streaming needs firmware support"
}

@Composable
internal fun ServerAddressDialog(current: ServerConfig, onDismiss: () -> Unit, onSave: (String, Int) -> Unit) {
    var host by remember { mutableStateOf(current.host) }
    var port by remember { mutableStateOf(current.port.toString()) }
    val portValue = port.toIntOrNull()
    GlassDialog(
        title = "Server address",
        message = "Use 10.0.2.2 on the Android Emulator, or the laptop's Wi-Fi IP (e.g. 192.168.1.42) on a phone.",
        onDismiss = onDismiss,
        confirmLabel = "Save & connect",
        confirmEnabled = host.isNotBlank() && portValue != null && portValue in 1..65535,
        onConfirm = { onSave(host, portValue ?: ServerConfig.DEFAULT_PORT) },
        body = {
            OutlinedTextField(host, { host = it.trim() }, label = { Text("Server IP / host") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
            Row {
                OutlinedTextField(port, { port = it.filter(Char::isDigit).take(5) }, label = { Text("Port") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            }
        },
    )
}
