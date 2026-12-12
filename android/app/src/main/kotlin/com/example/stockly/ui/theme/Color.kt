package com.example.stockly.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Brand accents shared by every appearance. Red is reserved for critical alerts and errors. */
val ElectricBlue = Color(0xFF3987FF)
val SoftViolet = Color(0xFF9275FF)
val SignalCyan = Color(0xFF42D9E8)
val CriticalRed = Color(0xFFFF4545)
val CautionAmber = Color(0xFFFFB547)

@Immutable
data class StocklyColors(
    val background: Color,
    val backgroundGlowA: Color,
    val backgroundGlowB: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceSunken: Color,
    val border: Color,
    val borderStrong: Color,
    val glassTint: Color,
    val glassBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color = ElectricBlue,
    val accentSecondary: Color = SoftViolet,
    val highlight: Color = SignalCyan,
    val critical: Color = CriticalRed,
    val caution: Color = CautionAmber,
    val healthy: Color = SignalCyan,
)

/** Default Stockly identity: deep navy. */
val MidnightColors = StocklyColors(
    background = Color(0xFF070B14),
    backgroundGlowA = Color(0xFF3987FF),
    backgroundGlowB = Color(0xFF9275FF),
    surface = Color(0xFF0A1020),
    surfaceElevated = Color(0xFF101827),
    surfaceSunken = Color(0xFF060A12),
    border = Color(0xFF1A2438),
    borderStrong = Color(0xFF26324A),
    glassTint = Color(0xFF0E1628),
    glassBorder = Color(0x33A9C4FF),
    textPrimary = Color(0xFFEEF2F8),
    textSecondary = Color(0xFF9AA6BC),
    textMuted = Color(0xFF627089),
)

/** Neutral graphite variant for users who prefer less blue in the chrome. */
val GraphiteColors = StocklyColors(
    background = Color(0xFF0B0C0F),
    backgroundGlowA = Color(0xFF3987FF),
    backgroundGlowB = Color(0xFF6B6F7A),
    surface = Color(0xFF121317),
    surfaceElevated = Color(0xFF191B20),
    surfaceSunken = Color(0xFF08090B),
    border = Color(0xFF23262D),
    borderStrong = Color(0xFF30343D),
    glassTint = Color(0xFF16181D),
    glassBorder = Color(0x33FFFFFF),
    textPrimary = Color(0xFFF1F2F4),
    textSecondary = Color(0xFFA2A6AF),
    textMuted = Color(0xFF6A6F79),
)
