package com.example.stockly.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalStocklyColors = staticCompositionLocalOf { MidnightColors }

/** When false, glass surfaces fall back to solid translucent fills (cheaper to render). */
val LocalGlassEnabled = staticCompositionLocalOf { true }

/** When true, decorative animations are shortened or skipped. */
val LocalReduceMotion = staticCompositionLocalOf { false }

object StocklyTheme {
    val colors: StocklyColors
        @Composable @ReadOnlyComposable get() = LocalStocklyColors.current
}

@Composable
fun StocklyTheme(
    colors: StocklyColors = MidnightColors,
    glassEnabled: Boolean = true,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val scheme = darkColorScheme(
        primary = colors.accent,
        onPrimary = Color.White,
        primaryContainer = colors.accent.copy(alpha = 0.18f),
        onPrimaryContainer = colors.textPrimary,
        secondary = colors.accentSecondary,
        onSecondary = Color.White,
        tertiary = colors.highlight,
        background = colors.background,
        onBackground = colors.textPrimary,
        surface = colors.surface,
        onSurface = colors.textPrimary,
        surfaceVariant = colors.surfaceElevated,
        onSurfaceVariant = colors.textSecondary,
        surfaceContainerHigh = colors.surfaceElevated,
        surfaceContainerHighest = colors.surfaceElevated,
        outline = colors.borderStrong,
        outlineVariant = colors.border,
        error = colors.critical,
    )
    CompositionLocalProvider(
        LocalStocklyColors provides colors,
        LocalGlassEnabled provides glassEnabled,
        LocalReduceMotion provides reduceMotion,
    ) {
        MaterialTheme(colorScheme = scheme, typography = Typography, content = content)
    }
}
