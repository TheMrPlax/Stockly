package com.example.stockly.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stockly.data.ConnectionState
import com.example.stockly.notifications.StocklyNotificationHelper
import com.example.stockly.ui.components.ButtonStyle
import com.example.stockly.ui.components.GlassChrome
import com.example.stockly.ui.components.GlassDialog
import com.example.stockly.ui.components.GlassPanel
import com.example.stockly.ui.components.KeyValueRow
import com.example.stockly.ui.components.LocalPanelBackdrop
import com.example.stockly.ui.components.PanelDivider
import com.example.stockly.ui.components.SectionLabel
import com.example.stockly.ui.components.SettingRow
import com.example.stockly.ui.components.StatusChip
import com.example.stockly.ui.components.Stepper
import com.example.stockly.ui.components.StocklyButton
import com.example.stockly.ui.components.ToggleRow
import com.example.stockly.ui.components.clockTime
import com.example.stockly.ui.components.formatUptime
import com.example.stockly.ui.components.relativeTime
import com.example.stockly.ui.main.ChannelRow
import com.example.stockly.ui.main.MainScreenViewModel
import com.example.stockly.ui.components.statusColor
import com.example.stockly.ui.theme.MonoStyle
import com.example.stockly.ui.theme.StocklyTheme
import kotlinx.coroutines.delay

private enum class DevDialog { NONE, DISABLE_DEV, CLEAR_LOGS, RESET_SERVER }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperScreen(contentPadding: PaddingValues, onBack: () -> Unit, viewModel: SettingsViewModel, mainViewModel: MainScreenViewModel) {
    val c = StocklyTheme.colors
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val sim by viewModel.simulation.collectAsStateWithLifecycle()
    val live by viewModel.liveInventory.collectAsStateWithLifecycle()
    val connection by viewModel.liveConnectionState.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val samples by viewModel.sensorSamples.collectAsStateWithLifecycle()
    val lastMessageAt by viewModel.lastMessageAt.collectAsStateWithLifecycle()
    val health by viewModel.serverHealth.collectAsStateWithLifecycle()
    val probe by viewModel.esp32Probe.collectAsStateWithLifecycle()
    val hasData by mainViewModel.hasReceivedData.collectAsStateWithLifecycle()
    val diagnostics by mainViewModel.notificationDiagnostics.collectAsStateWithLifecycle()
    val testingChannels by mainViewModel.isTestingChannels.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf(DevDialog.NONE) }
    var deviceIps by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(Unit) {
        mainViewModel.refreshNotificationDiagnostics()
        viewModel.refreshDiagnostics()
        deviceIps = viewModel.deviceIpAddresses()
    }
    // If developer mode gets turned off (e.g. by "Restore defaults" elsewhere), leave this screen.
    LaunchedEffect(settings.developerMode) { if (!settings.developerMode) onBack() }

    val unit = settings.measurementUnit
    val sensorSource = if (sim.enabled) sim.toInventory(live.productName) else live

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
                GlassChrome(shape = RoundedCornerShape(50), backdrop = LocalPanelBackdrop.current, modifier = Modifier.size(44.dp)) {
                    IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to settings", tint = c.textPrimary)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("DEVELOPER MODE", style = MaterialTheme.typography.labelSmall, color = c.accentSecondary)
                    Text("Developer options", style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
                }
            }
        }

        // -------------------------------------------------------------- Device diagnostics
        item {
            SectionLabel("Device diagnostics", trailing = {
                StocklyButton("Refresh", onClick = {
                    viewModel.refreshDiagnostics()
                    deviceIps = viewModel.deviceIpAddresses()
                }, style = ButtonStyle.Ghost, icon = Icons.Rounded.Refresh)
            })
        }
        item {
            GlassPanel(contentPadding = 0.dp) {
                Spacer(Modifier.height(6.dp))
                StateRow("Laptop server", when (connection) {
                    ConnectionState.CONNECTED -> "Connected" to c.healthy
                    ConnectionState.CONNECTING -> "Connecting" to c.caution
                    ConnectionState.DISCONNECTED -> "Disconnected" to c.critical
                })
                // Only these two rows follow the clock, so only they recompose every second.
                Esp32ViaServerRow(live.mode, lastMessageAt, sim.enabled && sim.esp32Disconnected)
                StateRow("ESP32 (direct probe)", when (probe?.reachable) {
                    true -> "Reachable" to c.healthy
                    false -> "Unreachable" to c.critical
                    null -> (if (settings.esp32Host.isBlank()) "No address" else "Not checked") to c.textMuted
                })
                PanelDivider()
                KeyValueRow("Connection mode", settings.connectionMode.label)
                KeyValueRow("Server endpoint", health?.let { "port ${it.port} · ${it.wsClients} client(s) · up ${formatUptime(it.uptimeSeconds)}" } ?: "Health unavailable", mono = true)
                KeyValueRow("Server IPs", health?.addresses?.joinToString("\n")?.ifBlank { "—" } ?: "—", mono = true)
                KeyValueRow("Phone IP", deviceIps.joinToString("\n").ifBlank { "No active network" }, mono = true)
                KeyValueRow("ESP32 address", settings.esp32Host.ifBlank { "Not set" }, mono = true)
                KeyValueRow("Last reading", samples.firstOrNull()?.let { "${unit.format(it.weightGrams)} · ${it.quantity} units" } ?: "—")
                LastCommunicationRow(lastMessageAt)
                Spacer(Modifier.height(6.dp))
            }
        }

        // -------------------------------------------------------------- Sensor testing
        item { SectionLabel("Sensor testing · HX711") }
        item {
            GlassPanel {
                Spacer(Modifier.height(6.dp))
                KeyValueRow("Raw HX711 count", sensorSource.rawReading?.toString() ?: "Not reported by firmware", mono = true)
                KeyValueRow("Calculated weight", unit.format(sensorSource.totalWeightGrams), mono = true)
                KeyValueRow("Calculated quantity", "${sensorSource.quantity} × ${unit.format(sensorSource.unitWeightGrams)}", mono = true)
                KeyValueRow("Sensor status", sensorSource.sensorStatus, valueColor = if (sensorSource.sensorStatus.contains("OFFLINE") || sensorSource.sensorStatus.contains("ERR")) c.critical else c.textPrimary, mono = true)
                KeyValueRow("Source", if (sim.enabled) "Simulation" else live.mode)
                Spacer(Modifier.height(6.dp))
            }
        }

        // -------------------------------------------------------------- Server simulator (moved from Inventory)
        item { SectionLabel("Server simulator") }
        item {
            val serverControls = hasData && !sim.enabled
            GlassPanel(contentPadding = 16.dp) {
                Text(
                    when {
                        sim.enabled -> "Disabled while mock telemetry is on."
                        !hasData -> "Connect to the laptop server to use these controls."
                        else -> "Mode: ${live.mode}${if (live.mode == "simulator" && live.simulationPaused) " (paused)" else ""} · ${live.quantity}/${live.maxCapacity} units. These act on the server's live shelf."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StocklyButton("Sell 1", mainViewModel::decreaseStock, Modifier.weight(1f), icon = Icons.Rounded.Remove, enabled = serverControls)
                    StocklyButton("Add 1", mainViewModel::increaseStock, Modifier.weight(1f), icon = Icons.Rounded.Add, enabled = serverControls)
                }
                Spacer(Modifier.height(10.dp))
                StocklyButton("Restock to ${live.maxCapacity}", mainViewModel::restock, Modifier.fillMaxWidth(), enabled = serverControls)
                if (live.mode == "simulator") {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StocklyButton(
                            if (live.simulationPaused) "Resume" else "Pause",
                            mainViewModel::toggleSimulation,
                            Modifier.weight(1f),
                            icon = if (live.simulationPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            enabled = serverControls,
                        )
                        StocklyButton("Reset", { dialog = DevDialog.RESET_SERVER }, Modifier.weight(1f), icon = Icons.Rounded.RestartAlt, enabled = serverControls)
                    }
                }
            }
        }

        // -------------------------------------------------------------- Simulation
        item { SectionLabel("Simulation tools") }
        item {
            GlassPanel {
                ToggleRow(
                    "Mock telemetry",
                    sim.enabled,
                    viewModel::setSimulationEnabled,
                    subtitle = "Show simulated readings on this phone. Live data keeps streaming and is never modified.",
                    iconTint = c.accentSecondary,
                )
                if (sim.enabled) {
                    PanelDivider()
                    SettingRow("Quantity", subtitle = "${sim.quantity} of ${sim.maxCapacity} · ${sim.toInventory(live.productName).status}", trailing = {
                        Stepper("${sim.quantity}",
                            onDecrease = { viewModel.updateSimulation { it.copy(quantity = it.quantity - 1) } },
                            onIncrease = { viewModel.updateSimulation { it.copy(quantity = it.quantity + 1) } },
                            decreaseEnabled = sim.quantity > 0, increaseEnabled = sim.quantity < sim.maxCapacity)
                    })
                    SettingRow("Product weight", subtitle = unit.format(sim.unitWeightGrams) + " per unit", trailing = {
                        Stepper("${sim.unitWeightGrams}g",
                            onDecrease = { viewModel.updateSimulation { it.copy(unitWeightGrams = (it.unitWeightGrams - 10).coerceAtLeast(10)) } },
                            onIncrease = { viewModel.updateSimulation { it.copy(unitWeightGrams = it.unitWeightGrams + 10) } },
                            decreaseEnabled = sim.unitWeightGrams > 10)
                    })
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("Normal", "Low Stock", "Critical", "Out of Stock").forEach { level ->
                            StocklyButton(level, onClick = { viewModel.simulateLevel(level) })
                        }
                        StocklyButton("Restock", onClick = viewModel::simulateRestock, style = ButtonStyle.Primary)
                    }
                    PanelDivider()
                    ToggleRow("Simulate ESP32 disconnection", sim.esp32Disconnected, { v -> viewModel.updateSimulation { it.copy(esp32Disconnected = v) } })
                    ToggleRow("Simulate server disconnection", sim.serverDisconnected, { v -> viewModel.updateSimulation { it.copy(serverDisconnected = v) } },
                        subtitle = "UI shows offline; the real connection stays up")
                    StocklyButton("Reset simulated values", onClick = viewModel::resetSimulation, modifier = Modifier.fillMaxWidth().padding(16.dp))
                }
            }
        }

        // -------------------------------------------------------------- Notification testing
        item { SectionLabel("Notification testing") }
        item {
            GlassPanel {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StocklyButton("General", onClick = { viewModel.testChannel(StocklyNotificationHelper.CHANNEL_GENERAL) })
                    StocklyButton("Low stock", onClick = { viewModel.testChannel(StocklyNotificationHelper.CHANNEL_LOW_STOCK) })
                    StocklyButton("System", onClick = { viewModel.testChannel(StocklyNotificationHelper.CHANNEL_SYSTEM_ALERTS) })
                    StocklyButton("Critical alert", onClick = viewModel::testCriticalAlert, style = ButtonStyle.Destructive)
                    StocklyButton("Urgent sound", onClick = viewModel::previewUrgentSound)
                    StocklyButton("Restock chime", onClick = viewModel::previewRestockSound)
                    StocklyButton("Vibration", onClick = viewModel::testVibration)
                }
            }
        }
        item { SectionLabel("Notification channels") }
        item {
            GlassPanel(contentPadding = 0.dp) {
                Spacer(Modifier.height(6.dp))
                diagnostics.channels.forEachIndexed { i, ch ->
                    if (i > 0) PanelDivider()
                    ChannelRow(ch, onTest = { mainViewModel.testChannel(ch.channelId) }, onConfigure = { mainViewModel.openChannelNotificationSettings(ch.channelId) })
                }
                StocklyButton(
                    if (testingChannels) "Sending test notifications…" else "Test all channels",
                    onClick = mainViewModel::testAllNotificationChannels,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    style = ButtonStyle.Primary,
                    icon = Icons.Rounded.NotificationsActive,
                    enabled = !testingChannels,
                )
            }
        }

        // -------------------------------------------------------------- Debug information
        item { SectionLabel("Debug information") }
        item {
            val info = viewModel.appInfo
            GlassPanel {
                Spacer(Modifier.height(6.dp))
                KeyValueRow("App version", "${info.versionName} (${info.versionCode}) · ${info.buildType}", mono = true)
                KeyValueRow("Android", info.androidVersion)
                KeyValueRow("Device", info.device)
                StateRow("Monitoring service", if (viewModel.monitoringServiceRunning) "Running" to c.healthy else "Stopped" to c.critical)
                Spacer(Modifier.height(6.dp))
            }
        }
        item {
            SectionLabel("Connection log", trailing = {
                StocklyButton("Clear", onClick = { dialog = DevDialog.CLEAR_LOGS }, style = ButtonStyle.Ghost, icon = Icons.Rounded.DeleteSweep, enabled = logs.isNotEmpty() || samples.isNotEmpty())
            })
        }
        item {
            GlassPanel(contentPadding = 16.dp) {
                if (logs.isEmpty()) {
                    Text("No log entries.", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                } else {
                    logs.take(20).forEach { e ->
                        Text(
                            "${clockTime(e.timeMillis)}  ${e.tag.padEnd(7)} ${e.message}",
                            style = MonoStyle.copy(fontSize = MonoStyle.fontSize * 0.92f),
                            color = if (e.isError) c.critical else c.textSecondary,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }
        }
        item { SectionLabel("Recent sensor updates") }
        item {
            GlassPanel(contentPadding = 16.dp) {
                if (samples.isEmpty()) {
                    Text("No readings received yet.", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                } else {
                    samples.take(12).forEach { s ->
                        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(clockTime(s.timeMillis), style = MonoStyle, color = c.textMuted)
                            Spacer(Modifier.width(10.dp))
                            Text("${unit.format(s.weightGrams)} · ${s.quantity}u · raw ${s.rawReading ?: "—"}", style = MonoStyle, color = c.textSecondary, modifier = Modifier.weight(1f))
                            Text(s.status, style = MonoStyle, color = statusColor(s.status))
                        }
                    }
                }
            }
        }

        // -------------------------------------------------------------- Developer controls
        item { SectionLabel("Developer controls") }
        item {
            GlassPanel {
                ToggleRow("Developer mode", true, { dialog = DevDialog.DISABLE_DEV }, subtitle = "Turn off to hide these options again")
            }
        }
    }

    when (dialog) {
        DevDialog.DISABLE_DEV -> GlassDialog(
            title = "Turn off Developer Mode?",
            message = "Developer options will be hidden and any simulation will stop. Tap the version 7 times to enable it again.",
            onDismiss = { dialog = DevDialog.NONE },
            confirmLabel = "Turn off",
            destructive = true,
            onConfirm = {
                dialog = DevDialog.NONE
                viewModel.disableDeveloperMode()
            },
        )
        DevDialog.CLEAR_LOGS -> GlassDialog(
            title = "Clear logs?",
            message = "Connection logs and recent sensor updates on this phone will be deleted.",
            onDismiss = { dialog = DevDialog.NONE },
            confirmLabel = "Clear",
            destructive = true,
            onConfirm = {
                viewModel.clearLogs()
                dialog = DevDialog.NONE
            },
        )
        DevDialog.RESET_SERVER -> GlassDialog(
            title = "Reset server inventory?",
            message = "The server simulator returns to its initial stock level and threshold. Saved products keep their settings.",
            onDismiss = { dialog = DevDialog.NONE },
            confirmLabel = "Reset",
            destructive = true,
            onConfirm = {
                mainViewModel.resetInventory()
                dialog = DevDialog.NONE
            },
        )
        DevDialog.NONE -> Unit
    }
}

@Composable
private fun StateRow(label: String, state: Pair<String, androidx.compose.ui.graphics.Color>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = StocklyTheme.colors.textSecondary, modifier = Modifier.weight(1f))
        StatusChip(state.first, state.second)
    }
}

/** Current time, refreshed every second; read it only in the small composables that display it. */
@Composable
private fun rememberNow(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) { delay(1000); value = System.currentTimeMillis() }
    }
    return now
}

@Composable
private fun Esp32ViaServerRow(mode: String, lastMessageAt: Long?, simulatedOffline: Boolean) {
    val c = StocklyTheme.colors
    val now = rememberNow()
    val reporting = mode == "hardware" && lastMessageAt != null && now - lastMessageAt < 30_000
    StateRow("ESP32 (via server)", when {
        simulatedOffline -> "Offline (simulated)" to c.critical
        reporting -> "Reporting" to c.healthy
        mode == "hardware" -> "Stale" to c.caution
        else -> "Not reporting" to c.textMuted
    })
}

@Composable
private fun LastCommunicationRow(lastMessageAt: Long?) {
    val now = rememberNow()
    KeyValueRow("Last communication", lastMessageAt?.let { "${clockTime(it)} (${relativeTime(it, now)})" } ?: "Never")
}
