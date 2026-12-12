package com.example.stockly.ui.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.stockly.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

/*
 * Shared motion for Stockly. Every animation here is short, one-shot (no endless loops), runs only
 * while its screen is shown, and is skipped when Reduce motion (or the system "Remove animations")
 * is on. Movement uses graphicsLayer only, so it never re-lays out or re-composes the screen.
 */

private val AlwaysVisible: State<Boolean> = mutableStateOf(true)

/** Whether the screen this content belongs to is currently shown (tabs stay composed while hidden). */
val LocalScreenVisible = staticCompositionLocalOf { AlwaysVisible }

/** Suspends until the current screen is shown. */
private suspend fun State<Boolean>.awaitVisible() {
    snapshotFlow { value }.first { it }
}

// ------------------------------------------------------------------------------------ entrance

/**
 * Staggered entrance for the cards of one screen. It plays once, the first time the screen is
 * shown; content composed later (scrolled into view, or after the entrance) appears without motion.
 */
@Stable
class EntranceGroup internal constructor(val enabled: Boolean) {
    internal var startedAt by mutableLongStateOf(0L)
    internal var finished by mutableStateOf(!enabled)
}

private const val ENTRANCE_WINDOW_MS = 900L
private const val ENTRANCE_STAGGER_MS = 55L
private const val ENTRANCE_DURATION_MS = 380

@Composable
fun rememberEntranceGroup(): EntranceGroup {
    val reduceMotion = LocalReduceMotion.current
    val visible = LocalScreenVisible.current
    val group = remember { EntranceGroup(enabled = !reduceMotion) }
    LaunchedEffect(group) {
        if (!group.enabled) return@LaunchedEffect
        visible.awaitVisible()
        group.startedAt = SystemClock.uptimeMillis()
        delay(ENTRANCE_WINDOW_MS + ENTRANCE_DURATION_MS)
        group.finished = true
    }
    return group
}

/** Fades and lifts this item in as part of [group]; [index] sets its place in the stagger. */
@Composable
fun Modifier.entrance(group: EntranceGroup, index: Int): Modifier {
    val progress = remember { Animatable(if (group.finished) 1f else 0f) }
    LaunchedEffect(group) {
        if (progress.value >= 1f) return@LaunchedEffect
        val start = snapshotFlow { group.startedAt }.first { it > 0L }
        val wait = index.coerceAtMost(8) * ENTRANCE_STAGGER_MS - (SystemClock.uptimeMillis() - start)
        if (SystemClock.uptimeMillis() - start > ENTRANCE_WINDOW_MS) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        if (wait > 0) delay(wait)
        progress.animateTo(1f, tween(ENTRANCE_DURATION_MS, easing = FastOutSlowInEasing))
    }
    return graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * 18.dp.toPx()
        // No offscreen buffer for the fade: glass cards are expensive to redraw into one.
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

// ------------------------------------------------------------------------------------ numbers

/**
 * A number that rolls to its new value (up when it grows, down when it shrinks) and gives a small
 * bump, so stock changes are noticed without being loud.
 */
@Composable
fun AnimatedNumber(
    value: Int,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    format: (Int) -> String = { it.toString() },
) {
    if (LocalReduceMotion.current) {
        Text(format(value), style = style, color = color, modifier = modifier, maxLines = 1)
        return
    }
    val bump = remember { Animatable(0f) }
    var previous by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (value == previous) return@LaunchedEffect
        previous = value
        bump.snapTo(1f)
        bump.animateTo(0f, tween(420, easing = FastOutSlowInEasing))
    }
    Box(
        modifier.graphicsLayer {
            val s = 1f + 0.06f * bump.value
            scaleX = s
            scaleY = s
        },
    ) {
        AnimatedContent(
            targetState = value,
            transitionSpec = {
                val up = targetState > initialState
                (slideInVertically(tween(260)) { if (up) it / 2 else -it / 2 } + fadeIn(tween(200))) togetherWith
                    (slideOutVertically(tween(220)) { if (up) -it / 2 else it / 2 } + fadeOut(tween(150))) using
                    SizeTransform(clip = false)
            },
            contentAlignment = Alignment.BottomStart,
            label = "number",
        ) { v -> Text(format(v), style = style, color = color, maxLines = 1) }
    }
}

/** An integer that counts smoothly to its new value (e.g. a weight in grams). */
@Composable
fun animatedInt(value: Int): Int {
    val d = if (LocalReduceMotion.current) 0 else 500
    return animateIntAsState(value, tween(d, easing = FastOutSlowInEasing), label = "int").value
}

// ------------------------------------------------------------------------------------ status

/** Stock status colour that eases between Normal, Low and Empty instead of switching. */
@Composable
fun animatedStatusColor(status: String): Color = animatedColor(statusColor(status))

@Composable
fun animatedColor(target: Color, durationMs: Int = 450): Color {
    val d = if (LocalReduceMotion.current) 0 else durationMs
    return animateColorAsState(target, tween(d), label = "color").value
}

/**
 * A few soft pulses that call attention to a stock problem: amber "breathing" for low stock,
 * an expanding red ring for critical / empty. Pulses play when [trigger] changes (and, with
 * [onShow], each time the screen is shown), then the element rests; nothing loops forever.
 */
@Composable
fun Modifier.attentionPulse(
    level: StockLevel,
    color: Color,
    trigger: Any?,
    corner: Dp = 50.dp,
    onShow: Boolean = false,
    skipFirst: Boolean = true,
): Modifier {
    val reduceMotion = LocalReduceMotion.current
    val visible = LocalScreenVisible.current
    val pulse = remember { Animatable(0f) }
    val animated = level == StockLevel.LOW || level == StockLevel.CRITICAL || level == StockLevel.OUT
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(trigger, animated, reduceMotion) {
        val isFirst = first
        first = false
        if (!animated || reduceMotion) return@LaunchedEffect
        if (isFirst && skipFirst && !onShow) return@LaunchedEffect
        val cycles = if (level == StockLevel.LOW) 3 else 2
        val play: suspend () -> Unit = {
            repeat(cycles) {
                pulse.snapTo(0f)
                pulse.animateTo(1f, tween(if (level == StockLevel.LOW) 1300 else 1100, easing = LinearEasing))
            }
            pulse.snapTo(0f)
        }
        if (onShow) {
            snapshotFlow { visible.value }.collectLatest { if (it) play() }
        } else {
            visible.awaitVisible()
            play()
        }
    }
    if (!animated) return this
    return drawBehind {
        val p = pulse.value
        if (p <= 0f) return@drawBehind
        val r = corner.toPx().coerceAtMost(size.minDimension / 2)
        if (level == StockLevel.LOW) {
            // Breathing amber wash: up and back down once per cycle.
            val a = 0.22f * kotlin.math.sin(p * Math.PI).toFloat()
            drawRoundRect(color.copy(alpha = a), cornerRadius = CornerRadius(r))
        } else {
            // Restrained red ring that grows outward and fades.
            val grow = 6.dp.toPx() * p
            drawRoundRect(
                color = color.copy(alpha = 0.55f * (1f - p)),
                topLeft = androidx.compose.ui.geometry.Offset(-grow, -grow),
                size = androidx.compose.ui.geometry.Size(size.width + grow * 2, size.height + grow * 2),
                cornerRadius = CornerRadius(r + grow),
                style = Stroke(width = 1.5.dp.toPx()),
            )
        }
    }
}

/** Small one-shot "ping" ring, e.g. on the connection dot when fresh live data arrives. */
@Composable
fun Modifier.dataPing(color: Color, trigger: Any?): Modifier {
    val reduceMotion = LocalReduceMotion.current
    val visible = LocalScreenVisible.current
    val ping = remember { Animatable(0f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(trigger) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (reduceMotion || !visible.value) return@LaunchedEffect
        ping.snapTo(0f)
        ping.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        ping.snapTo(0f)
    }
    return drawBehind {
        val p = ping.value
        if (p <= 0f) return@drawBehind
        drawCircle(color.copy(alpha = 0.5f * (1f - p)), radius = size.minDimension / 2 * (1f + 1.4f * p), style = Stroke(1.2.dp.toPx()))
    }
}
