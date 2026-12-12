package com.example.stockly.ui.components

import android.graphics.Paint
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import android.graphics.RuntimeShader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.view.Choreographer
import android.view.Surface
import androidx.annotation.RequiresApi
import androidx.compose.foundation.AndroidExternalSurface
import androidx.compose.foundation.AndroidExternalSurfaceZOrder
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.stockly.ui.theme.LocalReduceMotion
import com.example.stockly.ui.theme.StocklyTheme
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * The geometry of Stockly's ambient light, shared by every renderer so they always agree.
 *
 * Seven radial glows over the base colour, each stored as `[centerX, centerY, radius, alpha]`:
 *  0. product light, top-left (still)        3. product light sweeping across the top
 *  1. violet, right (still)                  4. product light rising and falling on the right
 *  2. cyan highlight, bottom-left (still)    5. product light gliding along the bottom
 *                                            6. violet drifting on the left
 * Glows 0–2 are the still background the glass panels sample; 3–6 are the movement.
 */
internal object AmbientGlows {
    const val COUNT = 7
    const val SIZE = COUNT * 4

    /** Which palette colour each glow uses: 0 = product, 1 = violet, 2 = cyan highlight. */
    val colorIndex = intArrayOf(0, 1, 2, 0, 0, 0, 1)

    /** Fills [out] for a [w]×[h] surface at time [t] seconds. With [moving] false only glows 0–2 are lit. */
    fun fill(out: FloatArray, w: Float, h: Float, t: Double, productAlpha: Float, moving: Boolean) {
        fun wave(period: Double, phase: Double = 0.0) = sin(2.0 * PI * t / period + phase).toFloat()
        set(out, 0, w * 0.08f, h * 0.02f, w * 0.95f, productAlpha)
        set(out, 1, w * 1.0f, h * 0.42f, w * 0.9f, 0.16f)
        set(out, 2, w * 0.15f, h * 0.92f, w * 0.8f, 0.06f)
        if (!moving) {
            for (i in 3 until COUNT) set(out, i, 0f, 0f, 1f, 0f)
            return
        }
        set(
            out, 3,
            w * (0.42f + 0.30f * wave(16.0)), h * (0.0f + 0.05f * wave(13.0, 1.0)),
            w * (0.78f + 0.12f * wave(11.0, 2.0)), productAlpha * 0.85f * (0.65f + 0.35f * wave(7.0)),
        )
        set(
            out, 4,
            w * (1.02f + 0.06f * wave(21.0)), h * (0.55f + 0.18f * wave(19.0, 2.0)),
            w * 0.70f, productAlpha * 0.55f * (0.6f + 0.4f * wave(9.0, 1.0)),
        )
        set(
            out, 5,
            w * (0.5f + 0.35f * wave(23.0, 1.0)), h * 1.02f,
            w * 0.75f, productAlpha * 0.45f * (0.6f + 0.4f * wave(10.0, 3.0)),
        )
        set(
            out, 6,
            w * -0.05f, h * (0.45f + 0.15f * wave(17.0, 1.0)),
            w * 0.65f, 0.09f * (0.6f + 0.4f * wave(12.0, 3.0)),
        )
    }

    private fun set(out: FloatArray, i: Int, x: Float, y: Float, r: Float, a: Float) {
        out[i * 4] = x; out[i * 4 + 1] = y; out[i * 4 + 2] = r; out[i * 4 + 3] = a
    }
}

/** The four colours the ambient light is made of. */
internal class AmbientPalette(val base: Color, val product: Color, val violet: Color, val highlight: Color) {
    fun glowColor(index: Int): Color = when (AmbientGlows.colorIndex[index]) {
        0 -> product
        1 -> violet
        else -> highlight
    }
}

/** Draws the base colour and the lit glows with standard gradients (the non-AGSL path). */
internal fun DrawScope.drawAmbientGlows(glows: FloatArray, palette: AmbientPalette) {
    drawRect(palette.base)
    for (i in 0 until AmbientGlows.COUNT) {
        val a = glows[i * 4 + 3]
        val r = glows[i * 4 + 2]
        if (a <= 0f || r <= 0f) continue
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(palette.glowColor(i).copy(alpha = a.coerceAtMost(1f)), Color.Transparent),
                center = Offset(glows[i * 4], glows[i * 4 + 1]),
                radius = r,
            ),
        )
    }
}

/**
 * The still ambient background (glows 0–2) for the glass panels to sample. It is not what the user
 * sees behind the UI: [AmbientLightSurface] draws the same light, moving, on its own surface.
 */
@Composable
fun AmbientBackground(modifier: Modifier = Modifier, glowColor: State<Color>, glowAlpha: State<Float>) {
    val colors = StocklyTheme.colors
    val glows = remember { FloatArray(AmbientGlows.SIZE) }
    Canvas(modifier) {
        AmbientGlows.fill(glows, size.width, size.height, 0.0, glowAlpha.value, moving = false)
        drawAmbientGlows(glows, AmbientPalette(colors.background, glowColor.value, colors.backgroundGlowB, colors.highlight))
    }
}

/**
 * Stockly's ambient light, moving continuously, on a separate surface placed behind the app window.
 *
 * The light is drawn on its own thread, once per display refresh (60, 90 or 120 Hz: frames come from
 * that thread's [Choreographer]), as a single full-screen pass: an AGSL shader on Android 13+, or
 * standard gradients before that. The app window above it is transparent wherever the UI doesn't
 * cover it and is composited by the system, so the movement never makes the UI, the glass panels,
 * the nav bar or dialogs redraw. Rendering stops when the surface goes away (app in the background)
 * and is frozen when Reduce motion is on; colour changes from [glowColor] / [glowAlpha] are picked up
 * on the next frame.
 */
@Composable
fun AmbientLightSurface(modifier: Modifier = Modifier, glowColor: State<Color>, glowAlpha: State<Float>) {
    val colors = StocklyTheme.colors
    val moving = !LocalReduceMotion.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val origin = remember { System.nanoTime() }
    val palette = rememberUpdatedState(Triple(colors.background, colors.backgroundGlowB, colors.highlight))
    val movingState = rememberUpdatedState(moving)

    // The light is only soft gradients, so it renders at a third of the screen resolution and the
    // display hardware scales it up; that costs ~1/9 of the GPU time with no visible difference.
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    AndroidExternalSurface(
        modifier = modifier.onSizeChanged { viewSize = it },
        isOpaque = true,
        zOrder = AndroidExternalSurfaceZOrder.Behind,
        surfaceSize = if (viewSize == IntSize.Zero) IntSize.Zero
        else IntSize((viewSize.width / RENDER_SCALE).coerceAtLeast(1), (viewSize.height / RENDER_SCALE).coerceAtLeast(1)),
    ) {
        onSurface { surface, width, height ->
            val renderer = AmbientRenderer(surface, origin)
            renderer.resize(width, height)
            surface.onChanged { w, h -> renderer.resize(w, h) }
            surface.onDestroyed { renderer.release() }
            try {
                launch { snapshotFlow { glowColor.value }.collect { renderer.setProduct(it.toArgb()) } }
                launch { snapshotFlow { glowAlpha.value }.collect { renderer.setProductAlpha(it) } }
                launch {
                    snapshotFlow { palette.value }.collect { (base, violet, highlight) ->
                        renderer.setPalette(base.toArgb(), violet.toArgb(), highlight.toArgb())
                    }
                }
                launch { snapshotFlow { movingState.value }.collect { renderer.setMoving(it) } }
                // Belt and braces next to the surface lifecycle: never animate while not started.
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    renderer.setActive(true)
                    try { kotlinx.coroutines.awaitCancellation() } finally { renderer.setActive(false) }
                }
            } finally {
                renderer.release()
            }
        }
    }
}

private const val RENDER_SCALE = 3

/**
 * Draws the ambient light into [surface] on its own display-priority thread, paced by that thread's
 * [Choreographer] (so at the display's refresh rate). It draws with its own OpenGL ES context, so it
 * never queues work on the app's RenderThread, which the UI needs for its own frames; if OpenGL can't
 * be set up it falls back to a hardware canvas. All public methods are called from the main thread;
 * drawing happens only on the render thread, without allocating.
 */
private class AmbientRenderer(private val surface: Surface, private val originNanos: Long) : Choreographer.FrameCallback {
    private val thread = HandlerThread("StocklyAmbient", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val handler = Handler(thread.looper)

    // Written on the main thread, read on the render thread.
    @Volatile private var width = 0
    @Volatile private var height = 0
    @Volatile private var product = 0xFF2F7CFF.toInt()
    @Volatile private var productAlpha = 0f
    @Volatile private var base = 0xFF070B14.toInt()
    @Volatile private var violet = 0xFF9275FF.toInt()
    @Volatile private var highlight = 0xFF5EE7FF.toInt()
    @Volatile private var moving = true
    @Volatile private var active = false

    // Render thread only.
    private var choreographer: Choreographer? = null
    private var painter: Painter? = null
    private var scheduled = false
    private var released = false
    private val glows = FloatArray(AmbientGlows.SIZE)

    private var releaseRequested = false // main thread only

    private val requestFrame = Runnable {
        if (released || scheduled || !active) return@Runnable
        val c = choreographer ?: Choreographer.getInstance().also { choreographer = it }
        scheduled = true
        c.postFrameCallback(this)
    }

    fun resize(w: Int, h: Int) { width = w; height = h; handler.post(requestFrame) }
    fun setProduct(argb: Int) { product = argb; handler.post(requestFrame) }
    fun setProductAlpha(a: Float) { productAlpha = a; handler.post(requestFrame) }
    fun setPalette(base: Int, violet: Int, highlight: Int) {
        this.base = base; this.violet = violet; this.highlight = highlight; handler.post(requestFrame)
    }
    fun setMoving(m: Boolean) { moving = m; handler.post(requestFrame) }
    fun setActive(a: Boolean) { active = a; handler.post(requestFrame) }

    override fun doFrame(frameTimeNanos: Long) {
        scheduled = false
        if (released || !active) return
        val w = width
        val h = height
        if (w > 0 && h > 0 && surface.isValid) {
            val animate = moving
            val t = if (animate) (frameTimeNanos - originNanos) / 1e9 else 0.0
            AmbientGlows.fill(glows, w.toFloat(), h.toFloat(), t, productAlpha, moving = true)
            val p = painter ?: createPainter().also { painter = it }
            if (!p.draw(w, h, glows, base, product, violet, highlight)) return // surface gone
            if (!animate) return // Reduce motion: one still frame, redrawn only when something changes.
        }
        scheduled = true
        choreographer?.postFrameCallback(this)
    }

    private fun createPainter(): Painter = try {
        GlPainter(surface)
    } catch (e: RuntimeException) {
        Log.w("StocklyAmbient", "OpenGL ES unavailable, drawing the ambient light with a canvas", e)
        CanvasPainter(surface)
    }

    /** Stops drawing before returning (the surface may be destroyed right after) and ends the thread. */
    fun release() {
        // Called from the surface callback and again when its coroutine ends: only the first counts.
        if (releaseRequested) return
        releaseRequested = true
        val done = CountDownLatch(1)
        handler.post {
            released = true
            choreographer?.removeFrameCallback(this)
            painter?.release()
            painter = null
            done.countDown()
        }
        done.await(500, TimeUnit.MILLISECONDS)
        thread.quitSafely()
    }
}

private interface Painter {
    /** Draws and presents one frame; false if the surface can't be drawn to any more. */
    fun draw(w: Int, h: Int, glows: FloatArray, base: Int, product: Int, violet: Int, highlight: Int): Boolean
    fun release()
}

/**
 * The whole light as one full-screen OpenGL ES 2.0 pass on the ambient thread's own context (works on
 * every supported Android version). Per frame only uniforms change; nothing is allocated.
 */
private class GlPainter(surface: Surface) : Painter {
    private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private val uGlows: Int
    private val uBase: Int
    private val uProduct: Int
    private val uViolet: Int
    private val uHighlight: Int
    private val uHeight: Int

    // The vertex array must stay reachable while GL reads it.
    private var heldTriangle: java.nio.FloatBuffer? = null

    init {
        try {
            check(display != EGL14.EGL_NO_DISPLAY) { "no EGL display" }
            val version = IntArray(2)
            check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize" }
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            val wanted = intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_NONE,
            )
            check(EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, count, 0) && count[0] > 0) { "eglChooseConfig" }
            context = EGL14.eglCreateContext(
                display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
            )
            check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext" }
            eglSurface = EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
            check(eglSurface != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface" }
            check(EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) { "eglMakeCurrent" }

            val program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, compile(GLES20.GL_VERTEX_SHADER, AMBIENT_VERTEX_GLSL))
            GLES20.glAttachShader(program, compile(GLES20.GL_FRAGMENT_SHADER, AMBIENT_FRAGMENT_GLSL))
            GLES20.glBindAttribLocation(program, 0, "pos")
            GLES20.glLinkProgram(program)
            val linked = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
            check(linked[0] != 0) { "link: " + GLES20.glGetProgramInfoLog(program) }
            GLES20.glUseProgram(program)
            uGlows = GLES20.glGetUniformLocation(program, "g")
            uBase = GLES20.glGetUniformLocation(program, "baseColor")
            uProduct = GLES20.glGetUniformLocation(program, "productColor")
            uViolet = GLES20.glGetUniformLocation(program, "violetColor")
            uHighlight = GLES20.glGetUniformLocation(program, "highlightColor")
            uHeight = GLES20.glGetUniformLocation(program, "height")

            // One triangle that covers the whole viewport.
            val triangle = ByteBuffer.allocateDirect(6 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
                .put(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f)).apply { position(0) }
            GLES20.glEnableVertexAttribArray(0)
            GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, triangle)
            heldTriangle = triangle
        } catch (e: RuntimeException) {
            release()
            throw e
        }
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { "compile: " + GLES20.glGetShaderInfoLog(shader) }
        return shader
    }

    override fun draw(w: Int, h: Int, glows: FloatArray, base: Int, product: Int, violet: Int, highlight: Int): Boolean {
        GLES20.glViewport(0, 0, w, h)
        GLES20.glUniform4fv(uGlows, AmbientGlows.COUNT, glows, 0)
        rgb(uBase, base); rgb(uProduct, product); rgb(uViolet, violet); rgb(uHighlight, highlight)
        GLES20.glUniform1f(uHeight, h.toFloat())
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
        return EGL14.eglSwapBuffers(display, eglSurface)
    }

    private fun rgb(location: Int, argb: Int) = GLES20.glUniform3f(
        location, ((argb shr 16) and 0xFF) / 255f, ((argb shr 8) and 0xFF) / 255f, (argb and 0xFF) / 255f,
    )

    override fun release() {
        if (display == EGL14.EGL_NO_DISPLAY) return
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, eglSurface)
        if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
        eglSurface = EGL14.EGL_NO_SURFACE
        context = EGL14.EGL_NO_CONTEXT
        heldTriangle = null
        EGL14.eglReleaseThread()
    }
}

/** Fallback when OpenGL ES can't be set up: a hardware canvas, with AGSL on Android 13+. */
private class CanvasPainter(private val surface: Surface) : Painter {
    private val agsl = if (Build.VERSION.SDK_INT >= 33) AgslDrawer() else null
    private val gradients = if (agsl == null) GradientDrawer() else null

    override fun draw(w: Int, h: Int, glows: FloatArray, base: Int, product: Int, violet: Int, highlight: Int): Boolean {
        val canvas = try { surface.lockHardwareCanvas() } catch (e: RuntimeException) { return false }
        try {
            if (agsl != null) agsl.draw(canvas, glows, base, product, violet, highlight)
            else gradients?.draw(canvas, w, h, glows, base, product, violet, highlight)
        } finally {
            try { surface.unlockCanvasAndPost(canvas) } catch (_: RuntimeException) { }
        }
        return true
    }

    override fun release() = Unit
}

/** Android 13+: the whole light in one AGSL pass; only uniforms change per frame. */
@RequiresApi(33)
private class AgslDrawer {
    private val shader = RuntimeShader(AMBIENT_AGSL)
    private val paint = Paint().apply { shader = this@AgslDrawer.shader }
    private val names = Array(AmbientGlows.COUNT) { "g$it" }

    fun draw(canvas: android.graphics.Canvas, glows: FloatArray, base: Int, product: Int, violet: Int, highlight: Int) {
        for (i in 0 until AmbientGlows.COUNT) {
            shader.setFloatUniform(names[i], glows[i * 4], glows[i * 4 + 1], glows[i * 4 + 2], glows[i * 4 + 3])
        }
        shader.setColorUniform("baseColor", base)
        shader.setColorUniform("productColor", product)
        shader.setColorUniform("violetColor", violet)
        shader.setColorUniform("highlightColor", highlight)
        paint.shader = shader
        canvas.drawPaint(paint)
    }
}

/** Before Android 13: the same glows with standard gradients, through the shared drawing code. */
private class GradientDrawer {
    private val scope = CanvasDrawScope()
    private val density = Density(1f)

    fun draw(canvas: android.graphics.Canvas, w: Int, h: Int, glows: FloatArray, base: Int, product: Int, violet: Int, highlight: Int) {
        val palette = AmbientPalette(Color(base), Color(product), Color(violet), Color(highlight))
        scope.draw(density, LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(canvas), Size(w.toFloat(), h.toFloat())) {
            drawAmbientGlows(glows, palette)
        }
    }
}

private const val AMBIENT_VERTEX_GLSL = """
attribute vec2 pos;
void main() { gl_Position = vec4(pos, 0.0, 1.0); }
"""

/** The same seven glows and blending as [AMBIENT_AGSL] (checked against the gradient version). */
private const val AMBIENT_FRAGMENT_GLSL = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform vec4 g[7];
uniform vec3 baseColor;
uniform vec3 productColor;
uniform vec3 violetColor;
uniform vec3 highlightColor;
uniform float height;

vec3 glow(vec3 dst, vec2 p, vec4 gl, vec3 c) {
    float k = 1.0 - clamp(distance(p, gl.xy) / gl.z, 0.0, 1.0);
    return mix(dst, c, clamp(gl.w, 0.0, 1.0) * k);
}

void main() {
    vec2 p = vec2(gl_FragCoord.x, height - gl_FragCoord.y);
    vec3 col = baseColor;
    col = glow(col, p, g[0], productColor);
    col = glow(col, p, g[1], violetColor);
    col = glow(col, p, g[2], highlightColor);
    col = glow(col, p, g[3], productColor);
    col = glow(col, p, g[4], productColor);
    col = glow(col, p, g[5], productColor);
    col = glow(col, p, g[6], violetColor);
    float n = fract(52.9829189 * fract(dot(floor(p), vec2(0.06711056, 0.00583715)))) - 0.5;
    gl_FragColor = vec4(col + n / 255.0, 1.0);
}
"""

/**
 * One pass for all seven glows. Each glow blends exactly like a two-stop radial gradient from its
 * colour to transparent drawn over the previous result, so it matches [drawAmbientGlows]; a tiny
 * per-pixel noise keeps the dark gradients from banding.
 */
private const val AMBIENT_AGSL = """
uniform float4 g0; uniform float4 g1; uniform float4 g2; uniform float4 g3;
uniform float4 g4; uniform float4 g5; uniform float4 g6;
layout(color) uniform half4 baseColor;
layout(color) uniform half4 productColor;
layout(color) uniform half4 violetColor;
layout(color) uniform half4 highlightColor;

half3 glow(half3 dst, float2 p, float4 g, half3 c) {
    float k = 1.0 - clamp(distance(p, g.xy) / g.z, 0.0, 1.0);
    return mix(dst, c, half(clamp(g.w, 0.0, 1.0) * k));
}

half4 main(float2 p) {
    half3 col = baseColor.rgb;
    col = glow(col, p, g0, productColor.rgb);
    col = glow(col, p, g1, violetColor.rgb);
    col = glow(col, p, g2, highlightColor.rgb);
    col = glow(col, p, g3, productColor.rgb);
    col = glow(col, p, g4, productColor.rgb);
    col = glow(col, p, g5, productColor.rgb);
    col = glow(col, p, g6, violetColor.rgb);
    float n = fract(sin(dot(floor(p), float2(12.9898, 78.233))) * 43758.5453) - 0.5;
    col += half(n / 255.0);
    return half4(col, 1.0);
}
"""
