package com.example.stockly.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberUpdatedState
import com.example.stockly.data.ConnectionState
import com.example.stockly.ui.components.liquid.LiquidButton
import com.example.stockly.ui.components.liquid.LiquidToggle
import com.example.stockly.ui.theme.StocklyTheme
import com.example.stockly.ui.theme.LocalReduceMotion
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith

// ---------------------------------------------------------------- Status semantics

enum class StockLevel { NORMAL, LOW, CRITICAL, OUT, UNKNOWN }

fun stockLevelOf(status: String): StockLevel = when (status) {
    "Normal" -> StockLevel.NORMAL
    "Low Stock" -> StockLevel.LOW
    "Critical" -> StockLevel.CRITICAL
    "Out of Stock" -> StockLevel.OUT
    else -> StockLevel.UNKNOWN
}

@Composable
fun statusColor(status: String): Color {
    val c = StocklyTheme.colors
    return when (stockLevelOf(status)) {
        StockLevel.NORMAL -> c.healthy
        StockLevel.LOW -> c.caution
        StockLevel.CRITICAL, StockLevel.OUT -> c.critical
        StockLevel.UNKNOWN -> c.accent
    }
}

// ---------------------------------------------------------------- Surfaces

/**
 * Content card: a translucent liquid-glass layer over the ambient background (solid when glass
 * is off). Controls inside it refract the card itself. [accent] tints the border, [glow] adds a
 * soft colour wash (e.g. the product's brand colour).
 */
@Composable
fun StocklyCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    accent: Color? = null,
    glow: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = StocklyTheme.colors
    LayeredGlass(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(CardCorner),
        tintAlpha = 0.66f,
        // Eases when the card's status/accent changes (e.g. Normal → Low) instead of switching.
        borderColor = animatedColor(accent?.copy(alpha = 0.40f) ?: c.glassBorder),
        glow = glow,
    ) {
        Column(Modifier.fillMaxWidth().padding(contentPadding), content = content)
    }
}

/** Corner radius shared by cards and panels. */
val CardCorner = 24.dp

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, trailing: (@Composable RowScope.() -> Unit)? = null) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = StocklyTheme.colors.textMuted,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke(this)
    }
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier, size: Int = 8) {
    Box(
        modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(color),
    )
}

/**
 * Pill with a dot and a label. Colour and label ease between states; a stock status that worsens
 * or recovers gets a few soft pulses ([attentionPulse]). [pingKey]: the dot pings when it changes
 * (e.g. each time fresh live data arrives).
 */
@Composable
fun StatusChip(text: String, color: Color, modifier: Modifier = Modifier, pingKey: Any? = null) {
    val shown = animatedColor(color)
    val d = if (LocalReduceMotion.current) 0 else 1
    Row(
        modifier = modifier
            .attentionPulse(stockLevelOf(text), shown, trigger = text)
            .clip(RoundedCornerShape(50))
            .background(shown.copy(alpha = 0.12f))
            .border(1.dp, shown.copy(alpha = 0.32f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(shown, size = 6, modifier = if (pingKey != null) Modifier.dataPing(shown, pingKey) else Modifier)
        Spacer(Modifier.width(6.dp))
        AnimatedContent(
            targetState = text,
            transitionSpec = { fadeIn(tween(220 * d)) togetherWith fadeOut(tween(140 * d)) using SizeTransform(clip = false) },
            label = "statusText",
        ) { t -> Text(t, style = MaterialTheme.typography.labelMedium, color = shown, maxLines = 1) }
    }
}

@Composable
fun ConnectionChip(state: ConnectionState, simulated: Boolean = false, modifier: Modifier = Modifier, pingKey: Any? = null) {
    val c = StocklyTheme.colors
    val (label, color) = when {
        simulated -> "Simulation" to c.accentSecondary
        state == ConnectionState.CONNECTED -> "Live" to c.healthy
        state == ConnectionState.CONNECTING -> "Connecting" to c.caution
        else -> "Offline" to c.critical
    }
    StatusChip(label, color, modifier, pingKey = pingKey.takeIf { state == ConnectionState.CONNECTED || simulated })
}

// ---------------------------------------------------------------- Buttons

enum class ButtonStyle { Primary, Secondary, Ghost, Destructive }

/**
 * Stockly button. With glass on, Primary / Secondary / Destructive render as the library's
 * [LiquidButton] (lens refraction + press-to-stretch interaction) sampling the surface they sit
 * on; Ghost stays flat. With glass off they fall back to solid rounded buttons.
 */
@Composable
fun StocklyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Secondary,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val c = StocklyTheme.colors
    val backdrop = LocalPanelBackdrop.current
    if (style != ButtonStyle.Ghost && glassActive && backdrop != null) {
        RequestGlassLayer()
        val (tint, surface, fg) = when (style) {
            ButtonStyle.Primary -> Triple(c.accent, Color.Unspecified, Color.White)
            ButtonStyle.Destructive -> Triple(c.critical, Color.Unspecified, Color.White)
            else -> Triple(Color.Unspecified, Color.White.copy(alpha = 0.08f), c.textPrimary)
        }
        LiquidButton(
            onClick = onClick,
            backdrop = backdrop,
            modifier = modifier,
            tint = tint,
            surfaceColor = surface,
            enabled = enabled,
            height = 46.dp,
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    val shape = RoundedCornerShape(14.dp)
    val (bg, fg, border) = when (style) {
        ButtonStyle.Primary -> Triple(c.accent, Color.White, Color.Transparent)
        ButtonStyle.Secondary -> Triple(c.surfaceElevated, c.textPrimary, c.borderStrong)
        ButtonStyle.Ghost -> Triple(Color.Transparent, c.textSecondary, Color.Transparent)
        ButtonStyle.Destructive -> Triple(c.critical.copy(alpha = 0.14f), c.critical, c.critical.copy(alpha = 0.45f))
    }
    val alpha = if (enabled) 1f else 0.4f
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 46.dp)
            .clip(shape)
            .background(bg.copy(alpha = bg.alpha * alpha))
            .border(1.dp, border.copy(alpha = border.alpha * alpha), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg.copy(alpha = alpha), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = fg.copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Stepper(
    value: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    decreaseEnabled: Boolean = true,
    increaseEnabled: Boolean = true,
) {
    val c = StocklyTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(c.surfaceSunken.copy(alpha = 0.6f))
            .border(1.dp, c.border, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepperButton(Icons.Rounded.Remove, "Decrease", decreaseEnabled, onDecrease)
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            color = c.textPrimary,
            modifier = Modifier.defaultMinSize(minWidth = 44.dp).padding(horizontal = 6.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        StepperButton(Icons.Rounded.Add, "Increase", increaseEnabled, onIncrease)
    }
}

@Composable
private fun StepperButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = StocklyTheme.colors
    Box(
        modifier = Modifier
            .size(40.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) c.textPrimary else c.textMuted.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
    }
}

// ---------------------------------------------------------------- Settings rows

@Composable
private fun RowIcon(icon: ImageVector?, tint: Color) {
    if (icon == null) return
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
    Spacer(Modifier.width(14.dp))
}

@Composable
fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = StocklyTheme.colors.accent,
    onClick: (() -> Unit)? = null,
    showChevron: Boolean = onClick != null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val c = StocklyTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon, iconTint)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
        if (showChevron) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = c.textMuted, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = StocklyTheme.colors.accent,
    enabled: Boolean = true,
) {
    val c = StocklyTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon, if (enabled) iconTint else c.textMuted)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (enabled) c.textPrimary else c.textMuted)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary.copy(alpha = if (enabled) 1f else 0.6f))
            }
        }
        Spacer(Modifier.width(12.dp))
        StocklySwitch(checked, onCheckedChange, enabled)
    }
}

@Composable
fun <T> SegmentedRow(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StocklyTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surfaceSunken.copy(alpha = 0.6f))
            .border(1.dp, c.border, shape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            val bg by animateColorAsState(if (isSelected) c.accent.copy(alpha = 0.22f) else Color.Transparent, tween(180), label = "seg")
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(bg)
                    .clickable(role = Role.RadioButton) { onSelect(option) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) c.textPrimary else c.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun PanelDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 16.dp),
        thickness = 1.dp,
        color = StocklyTheme.colors.border.copy(alpha = 0.7f),
    )
}

@Composable
fun KeyValueRow(key: String, value: String, valueColor: Color = StocklyTheme.colors.textPrimary, mono: Boolean = false) {
    val c = StocklyTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(key, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, maxLines = 1)
        Spacer(Modifier.width(16.dp))
        Text(
            value,
            style = if (mono) com.example.stockly.ui.theme.MonoStyle.copy(fontSize = 13.sp) else MaterialTheme.typography.bodyMedium,
            color = valueColor,
            maxLines = 3,
            modifier = Modifier.weight(1f),
            overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val c = StocklyTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.surfaceElevated)
                .border(1.dp, c.border, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(message, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}

/**
 * Switch: the library's [LiquidToggle] (draggable glass thumb that refracts the track) when glass
 * is available, otherwise a Material switch in Stockly colours.
 */
@Composable
fun StocklySwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val c = StocklyTheme.colors
    val backdrop = LocalPanelBackdrop.current
    if (glassActive && backdrop != null) {
        RequestGlassLayer()
        val latest by rememberUpdatedState(checked)
        LiquidToggle(
            selected = { latest },
            onSelect = { if (it != latest) onCheckedChange(it) },
            backdrop = backdrop,
            accentColor = c.accent,
            trackColor = c.textMuted.copy(alpha = 0.32f),
            enabled = enabled,
        )
    } else {
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = c.accent,
                checkedBorderColor = c.accent,
                uncheckedThumbColor = c.textSecondary,
                uncheckedTrackColor = c.surfaceSunken,
                uncheckedBorderColor = c.borderStrong,
            ),
        )
    }
}
