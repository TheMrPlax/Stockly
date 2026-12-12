package com.example.stockly.ui.components

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import com.example.stockly.ui.theme.LocalGlassEnabled
import com.example.stockly.ui.theme.LocalReduceMotion
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.example.stockly.ui.theme.StocklyTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/**
 * Backdrop that glass panels sample: the ambient background layer only (never the scrolling
 * content itself, which would make a panel sample its own pixels).
 */
val LocalPanelBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Set by liquid controls (buttons, toggles) that sit inside a [LayeredGlass]. The panel only
 * records its own surface as a refractable layer once something inside it asks for one, so
 * cards that hold just text and pictures skip that extra offscreen pass.
 */
@Stable
class GlassLayerRequest {
    var needed by mutableStateOf(false)
        internal set

    fun request() {
        if (!needed) needed = true
    }
}

val LocalGlassLayerRequest = staticCompositionLocalOf<GlassLayerRequest?> { null }

/** Call from a liquid control to make the enclosing [LayeredGlass] export a layer it can refract. */
@Composable
fun RequestGlassLayer() {
    val request = LocalGlassLayerRequest.current ?: return
    SideEffect { request.request() }
}

/** Real-time blur needs RenderEffect (API 31). Below that we use a solid translucent fill. */
val BlurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** True when liquid glass (blur/refraction through the Backdrop library) should be drawn. */
val glassActive: Boolean
    @Composable get() = LocalGlassEnabled.current && BlurSupported

/**
 * Liquid glass modifier built on Kyant's Backdrop. Effects are kept restrained (light blur and
 * vibrancy; lens refraction only when requested) to keep rendering cheap. Falls back to a solid
 * tinted surface when glass is disabled in Settings, unsupported, or no backdrop is available.
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape,
    backdrop: Backdrop? = LocalPanelBackdrop.current,
    blurRadius: Dp = 18.dp,
    refraction: Boolean = false,
    tintAlpha: Float = 0.58f,
    tint: Color = StocklyTheme.colors.glassTint,
    shadow: Boolean = true,
    borderColor: Color = StocklyTheme.colors.glassBorder,
    /** Records this surface (backdrop + tint, not content) so children can refract it. */
    exportTo: LayerBackdrop? = null,
    /** Optional colour wash over the tint (e.g. a product accent), drawn as a soft top glow. */
    glow: Color? = null,
): Modifier {
    val glass = glassActive && backdrop != null
    val base = if (glass) {
        this.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                // Blur is the costly pass; panels over the smooth ambient background skip it (0 dp).
                if (blurRadius > 0.dp) blur(blurRadius.toPx())
                if (refraction) lens(refractionHeight = 14.dp.toPx(), refractionAmount = 22.dp.toPx())
            },
            highlight = { Highlight.Default.copy(alpha = 0.45f) },
            shadow = if (shadow) {
                { Shadow(radius = 22.dp, color = Color.Black.copy(alpha = 0.35f)) }
            } else null,
            exportedBackdrop = exportTo,
            onDrawSurface = {
                drawRect(tint.copy(alpha = tintAlpha))
                if (glow != null) drawRect(Brush.verticalGradient(listOf(glow.copy(alpha = 0.16f), Color.Transparent), endY = size.height * 0.7f))
            },
        )
    } else {
        this
            .clip(shape)
            .background(tint.copy(alpha = 0.96f))
            .then(if (glow != null) Modifier.background(Brush.verticalGradient(listOf(glow.copy(alpha = 0.12f), Color.Transparent))) else Modifier)
    }
    return base.border(1.dp, borderColor, shape)
}

/**
 * Glass container whose own surface becomes the [LocalPanelBackdrop] for its content, so liquid
 * controls inside it (buttons, toggles, sliders) refract the panel rather than the page behind it.
 * The surface is only recorded as a layer once a liquid control inside asks for it
 * ([RequestGlassLayer]); until then children see the page backdrop.
 *
 * Panels sit directly on the [AmbientBackground], which is made of soft gradients only, so a
 * blur of it looks the same as the unblurred background: the default [blurRadius] is 0 dp, which
 * keeps vibrancy, tint, rim highlight and glow but skips the expensive blur pass.
 */
@Composable
fun LayeredGlass(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tintAlpha: Float = 0.62f,
    blurRadius: Dp = 0.dp,
    borderColor: Color = StocklyTheme.colors.glassBorder,
    glow: Color? = null,
    shadow: Boolean = false,
    content: @Composable () -> Unit,
) {
    val layer = rememberLayerBackdrop()
    val request = remember { GlassLayerRequest() }
    val outer = LocalPanelBackdrop.current
    val glass = glassActive && outer != null
    val export = glass && request.needed
    Box(
        modifier.glassSurface(
            shape = shape,
            blurRadius = blurRadius,
            tintAlpha = tintAlpha,
            shadow = shadow,
            borderColor = borderColor,
            exportTo = if (export) layer else null,
            glow = glow,
        ),
    ) {
        CompositionLocalProvider(
            LocalPanelBackdrop provides if (export) layer else outer,
            LocalGlassLayerRequest provides if (glass) request else null,
        ) { content() }
    }
}

/** A glass panel for settings, developer tools and other control groups. */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    contentPadding: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    LayeredGlass(modifier = modifier.fillMaxWidth(), shape = shape) {
        Column(Modifier.fillMaxWidth().padding(contentPadding), content = content)
    }
}

// ---------------------------------------------------------------------------------------------
// Glass dialog overlay. Dialogs are rendered inside the app window (above the content layer) so
// they can sample the live UI through the Backdrop layer instead of opening a separate window.
// ---------------------------------------------------------------------------------------------

@Stable
class OverlayController {
    internal var content by mutableStateOf<(@Composable () -> Unit)?>(null)
    internal var onDismiss by mutableStateOf<(() -> Unit)?>(null)
}

val LocalOverlayController = staticCompositionLocalOf<OverlayController?> { null }

@Composable
fun OverlayHost(controller: OverlayController, backdrop: Backdrop?, modifier: Modifier = Modifier) {
    val content = controller.content
    BackHandler(enabled = content != null) { controller.onDismiss?.invoke() }
    AnimatedVisibility(visible = content != null, enter = fadeIn(tween(160)), exit = fadeOut(tween(120))) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { controller.onDismiss?.invoke() },
        )
    }
    AnimatedVisibility(
        visible = content != null,
        enter = fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.94f),
        exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.96f),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(modifier = Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.Center) {
            val panelShape = RoundedCornerShape(28.dp)
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .glassSurface(panelShape, backdrop = backdrop, blurRadius = 24.dp, tintAlpha = 0.78f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { /* consume taps */ },
            ) {
                content?.invoke()
            }
        }
    }
}

/**
 * Confirmation / form dialog. Shown while composed; dismissed by [onDismiss].
 * Falls back to nothing if no [OverlayHost] is present (e.g. isolated previews).
 */
@Composable
fun GlassDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    message: String? = null,
    dismissLabel: String = "Cancel",
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    body: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val controller = LocalOverlayController.current ?: return
    val latestDismiss by rememberUpdatedState(onDismiss)
    val latestConfirm by rememberUpdatedState(onConfirm)
    val latestBody by rememberUpdatedState(body)
    val dialogContent: @Composable () -> Unit = {
        val colors = StocklyTheme.colors
        Column(modifier = Modifier.padding(24.dp)) {
            Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            if (message != null) {
                Spacer(Modifier.height(8.dp))
                Text(message, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            }
            latestBody?.let {
                Spacer(Modifier.height(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = it)
            }
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            ) {
                StocklyButton(text = dismissLabel, onClick = { latestDismiss() }, style = ButtonStyle.Ghost)
                StocklyButton(
                    text = confirmLabel,
                    onClick = { latestConfirm() },
                    style = if (destructive) ButtonStyle.Destructive else ButtonStyle.Primary,
                    enabled = confirmEnabled,
                )
            }
        }
    }
    SideEffect {
        controller.content = dialogContent
        controller.onDismiss = { latestDismiss() }
    }
    DisposableEffect(controller) {
        onDispose {
            controller.content = null
            controller.onDismiss = null
        }
    }
}

/** Small helper so floating glass controls get consistent padding inside. */
@Composable
fun GlassChrome(
    modifier: Modifier = Modifier,
    shape: Shape,
    backdrop: Backdrop?,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.glassSurface(shape, backdrop = backdrop, blurRadius = 14.dp, refraction = true, tintAlpha = 0.62f),
        content = content,
    )
}
