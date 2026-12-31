package com.hayeco.flipspaces.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import com.hayeco.flipspaces.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * SAO / Aincrad style cold-start title card ("LINK START").
 *
 * A black stage with an amber HUD: rotating targeting rings, converging crosshair lines, a sweeping
 * scan line and the SAO UI title card. Runs for [DURATION_MS]; a tap skips it and calls [onFinished]
 * exactly once. Drawn on a software Canvas overlay, so it sits above the trackpad's native frame.
 */
class SaoBootAnimationView(
    context: Context,
    private val showSkipHint: Boolean = true,
    private val onFinished: () -> Unit,
) : View(context) {
    private val unit = resources.displayMetrics.density
    private val saoFont: Typeface = runCatching { resources.getFont(R.font.sao_ui_bold) }.getOrElse { Typeface.DEFAULT_BOLD }
    private val saoLightFont: Typeface = runCatching { resources.getFont(R.font.sao_ui) }.getOrElse { Typeface.DEFAULT }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = saoFont
    }
    private val textGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        typeface = saoFont
    }
    private val dash = DashPathEffect(floatArrayOf(22f * unit, 12f * unit), 0f)
    private val arcRect = RectF()
    private val path = Path()
    private var bgShader: RadialGradient? = null
    private var bgW = 0
    private var bgH = 0

    private var startMs = 0L
    private var running = false
    private var finished = false
    private var finishPosted = false

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        isClickable = true
        contentDescription = "SAO LINK START boot animation"
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!running && !finished) {
            startMs = SystemClock.uptimeMillis()
            running = true
            postInvalidateOnAnimation()
        }
    }

    override fun onDetachedFromWindow() {
        running = false
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            finish()
            return true
        }
        return true
    }

    private fun finish() {
        if (finished) return
        finished = true
        running = false
        onFinished()
    }

    override fun onDraw(canvas: Canvas) {
        if (!running) return
        val elapsed = SystemClock.uptimeMillis() - startMs
        if (elapsed >= DURATION_MS) {
            // Removing the view from inside onDraw (while ViewGroup is walking its children to build display
            // lists) crashed on Android 13 with a null child in ViewGroup.dispatchGetDisplayList; remove it on
            // the next loop turn instead.
            if (!finishPosted) {
                finishPosted = true
                post { finish() }
            }
            return
        }
        drawFrame(canvas, elapsed)
        postInvalidateOnAnimation()
    }

    /** Draws the card at [elapsed] ms onto any canvas, for offline previews and screenshots. */
    internal fun previewAt(canvas: Canvas, elapsed: Long) = drawFrame(canvas, elapsed)

    private fun drawFrame(canvas: Canvas, elapsed: Long) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h * 0.49f
        val u = min(w, h)

        // Overall fade: quick in, slow out.
        val fadeIn = clamp01(elapsed / 260f)
        val fadeOut = if (elapsed > DURATION_MS - FADE_OUT_MS) {
            clamp01((DURATION_MS - elapsed) / FADE_OUT_MS.toFloat())
        } else 1f
        val fade = easeInOut(fadeIn) * easeInOut(fadeOut)

        canvas.drawColor(Color.BLACK)
        drawBackdrop(canvas, w, h, cx, cy, u)

        // HUD status strip, top and bottom, very quiet.
        val chrome = fade * clamp01((elapsed - 120f) / 500f)
        drawChrome(canvas, w, h, chrome)

        // Targeting rings: they contract into place, then breathe and rotate.
        val ringIn = easeOutCubic(clamp01((elapsed - 40f) / 820f))
        val breathe = 1f + 0.012f * sin((elapsed / 320f) * PI.toFloat())
        val r = u * (0.205f + 0.155f * (1f - ringIn)) * breathe
        drawRings(canvas, cx, cy, r, elapsed, fade * ringIn)

        // Four crosshair arms closing in on the centre.
        val armIn = easeOutCubic(clamp01((elapsed - 110f) / 700f))
        drawCrosshair(canvas, cx, cy, u, armIn, fade)

        // Centre diamond pulse.
        drawCentreMark(canvas, cx, cy, r, elapsed, fade * ringIn)

        // Title card: SAO // SYSTEM, LINK START, Pocket XR x StarV View.
        val titleIn = easeOutCubic(clamp01((elapsed - 820f) / 560f))
        drawTitle(canvas, cx, cy, u, elapsed, fade * titleIn)

        // Vertical scanning sweep across the HUD after the title lands.
        val sweep = clamp01((elapsed - 1320f) / 780f)
        if (sweep > 0f && sweep < 1f) drawSweep(canvas, w, h, cx, u, sweep, fade)

        // Tap hint at the bottom: the phone overlay takes taps; the glasses card leaves it out (no touch screen).
        if (showSkipHint) {
            val hint = fade * clamp01((elapsed - 1100f) / 450f)
            text.typeface = saoLightFont
            text.textSize = u * 0.024f
            text.letterSpacing = 0.18f
            text.color = withAlpha(AMBER, 0.55f * hint)
            text.style = Paint.Style.FILL
            canvas.drawText(context.getString(R.string.sao_boot_skip), cx, h - u * 0.075f, text)
        }
    }

    private fun drawBackdrop(canvas: Canvas, w: Float, h: Float, cx: Float, cy: Float, u: Float) {
        if (bgW != canvas.width || bgH != canvas.height || bgShader == null) {
            bgW = canvas.width
            bgH = canvas.height
            bgShader = RadialGradient(
                cx, cy, u * 0.78f,
                intArrayOf(0x38FF8A1A, 0x12FF6A00, 0x00050506),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        fill.shader = bgShader
        fill.color = Color.WHITE
        canvas.drawRect(0f, 0f, w, h, fill)
        fill.shader = null

        // Faint engineering grid, stronger near the centre.
        stroke.shader = null
        stroke.pathEffect = null
        val step = u / 13f
        var x = ((w / 2f) % step)
        while (x < w) {
            stroke.color = withAlpha(AMBER, 0.035f)
            stroke.strokeWidth = 1f
            canvas.drawLine(x, 0f, x, h, stroke)
            x += step
        }
        var y = ((h / 2f) % step)
        while (y < h) {
            canvas.drawLine(0f, y, w, y, stroke)
            y += step
        }
    }

    private fun drawChrome(canvas: Canvas, w: Float, h: Float, alpha: Float) {
        if (alpha <= 0f) return
        val m = 26f * unit
        val len = 30f * unit
        stroke.pathEffect = null
        stroke.strokeWidth = 2.4f * unit
        stroke.color = withAlpha(AMBER, 0.55f * alpha)
        // Four corner brackets.
        val corners = arrayOf(
            floatArrayOf(m, m, 1f, 1f), floatArrayOf(w - m, m, -1f, 1f),
            floatArrayOf(m, h - m, 1f, -1f), floatArrayOf(w - m, h - m, -1f, -1f),
        )
        for (c in corners) {
            canvas.drawLine(c[0], c[1], c[0] + c[2] * len, c[1], stroke)
            canvas.drawLine(c[0], c[1], c[0], c[1] + c[3] * len, stroke)
        }

        text.typeface = saoLightFont
        text.style = Paint.Style.FILL
        text.textAlign = Paint.Align.LEFT
        text.letterSpacing = 0.16f
        text.textSize = 10.5f * unit
        text.color = withAlpha(AMBER, 0.62f * alpha)
        canvas.drawText("SAO // SYSTEM", m + 16f * unit, m + 22f * unit, text)
        canvas.drawText("AINCRAD BOOT SEQUENCE", m + 16f * unit, h - m - 12f * unit, text)
        text.textAlign = Paint.Align.RIGHT
        canvas.drawText("v1.9.8", w - m - 16f * unit, m + 22f * unit, text)
        text.textAlign = Paint.Align.CENTER
    }

    private fun drawRings(canvas: Canvas, cx: Float, cy: Float, r: Float, elapsed: Long, alpha: Float) {
        if (alpha <= 0f) return
        val spin = elapsed / 1000f * 42f

        // Outer dashed targeting ring.
        stroke.pathEffect = dash
        stroke.strokeWidth = 2.2f * unit
        stroke.color = withAlpha(AMBER, 0.55f * alpha)
        arcRect.set(cx - r, cy - r, cx + r, cy + r)
        canvas.save()
        canvas.rotate(spin, cx, cy)
        canvas.drawArc(arcRect, 0f, 360f, false, stroke)
        canvas.restore()

        // Inner hairline ring.
        stroke.pathEffect = null
        stroke.strokeWidth = 1.4f * unit
        stroke.color = withAlpha(WHITE, 0.28f * alpha)
        val r2 = r * 0.78f
        arcRect.set(cx - r2, cy - r2, cx + r2, cy + r2)
        canvas.drawArc(arcRect, 0f, 360f, false, stroke)

        // Slow counter-rotating broken arcs.
        val r3 = r * 1.16f
        stroke.strokeWidth = 3.2f * unit
        stroke.color = withAlpha(ORANGE, 0.62f * alpha)
        arcRect.set(cx - r3, cy - r3, cx + r3, cy + r3)
        canvas.save()
        canvas.rotate(-spin * 0.65f, cx, cy)
        canvas.drawArc(arcRect, -26f, 74f, false, stroke)
        canvas.drawArc(arcRect, 150f, 40f, false, stroke)
        canvas.drawArc(arcRect, 250f, 30f, false, stroke)
        canvas.restore()

        // 48 fine tick marks on the outer ring.
        stroke.strokeWidth = 1.5f * unit
        for (i in 0 until 48) {
            val big = i % 6 == 0
            val ang = (i / 48.0 * 2.0 * PI + spin / 180.0 * PI).toFloat()
            val ca = cos(ang)
            val sa = sin(ang)
            val r0 = r * 1.04f
            val r1 = r * (if (big) 1.11f else 1.075f)
            stroke.color = withAlpha(if (big) AMBER else WHITE, (if (big) 0.72f else 0.28f) * alpha)
            canvas.drawLine(cx + ca * r0, cy + sa * r0, cx + ca * r1, cy + sa * r1, stroke)
        }

        // Six small diamond nodes around the ring, like a lock-on bracket.
        fill.color = withAlpha(AMBER, 0.85f * alpha)
        for (i in 0 until 6) {
            val ang = (i / 6.0 * 2.0 * PI - PI / 2).toFloat()
            val px = cx + cos(ang) * r * 0.89f
            val py = cy + sin(ang) * r * 0.89f
            val d = 4.2f * unit
            path.reset()
            path.moveTo(px, py - d)
            path.lineTo(px + d, py)
            path.lineTo(px, py + d)
            path.lineTo(px - d, py)
            path.close()
            canvas.drawPath(path, fill)
        }
    }

    private fun drawCrosshair(canvas: Canvas, cx: Float, cy: Float, u: Float, progress: Float, fade: Float) {
        val alpha = fade * progress
        if (alpha <= 0f) return
        val outer = u * 0.46f
        // Keep a clear gap round the centre so the arms frame the title instead of crossing it.
        val inner = u * (0.27f - 0.065f * progress)
        stroke.pathEffect = null
        stroke.strokeWidth = 2.2f * unit
        stroke.color = withAlpha(WHITE, 0.55f * alpha)
        // Top, bottom, left, right arms, with a gap at the end nearest the centre.
        canvas.drawLine(cx, cy - outer, cx, cy - inner, stroke)
        canvas.drawLine(cx, cy + outer, cx, cy + inner, stroke)
        canvas.drawLine(cx - outer, cy, cx - inner, cy, stroke)
        canvas.drawLine(cx + outer, cy, cx + inner, cy, stroke)

        // Short accent stubs near the outer ends.
        stroke.strokeWidth = 5f * unit
        stroke.color = withAlpha(AMBER, 0.5f * alpha)
        val stub = u * 0.06f
        canvas.drawLine(cx, cy - outer, cx, cy - outer + stub, stroke)
        canvas.drawLine(cx, cy + outer, cx, cy + outer - stub, stroke)
        canvas.drawLine(cx - outer, cy, cx - outer + stub, cy, stroke)
        canvas.drawLine(cx + outer, cy, cx + outer - stub, cy, stroke)
    }

    private fun drawCentreMark(canvas: Canvas, cx: Float, cy: Float, r: Float, elapsed: Long, alpha: Float) {
        if (alpha <= 0f) return
        val d = r * 0.075f
        fill.color = withAlpha(AMBER, 0.9f * alpha)
        path.reset()
        path.moveTo(cx, cy - d)
        path.lineTo(cx + d, cy)
        path.lineTo(cx, cy + d)
        path.lineTo(cx - d, cy)
        path.close()
        canvas.drawPath(path, fill)

        stroke.pathEffect = null
        stroke.strokeWidth = 1.8f * unit
        stroke.color = withAlpha(WHITE, 0.75f * alpha)
        val pulse = 1f + 0.18f * sin((elapsed / 180f) * PI.toFloat())
        canvas.drawCircle(cx, cy, d * 2.1f * pulse, stroke)
    }

    private fun drawTitle(canvas: Canvas, cx: Float, cy: Float, u: Float, elapsed: Long, alpha: Float) {
        if (alpha <= 0f) return
        val shift = (1f - alpha) * u * 0.012f
        val baseY = cy + shift

        // Main title, with a soft stroke glow underneath.
        val titleSize = u * 0.098f
        text.typeface = saoFont
        text.letterSpacing = 0.2f
        text.textSize = titleSize
        textGlow.typeface = saoFont
        textGlow.letterSpacing = 0.2f
        textGlow.textSize = titleSize
        textGlow.strokeWidth = 5f * unit
        textGlow.color = withAlpha(AMBER, 0.28f * alpha)
        canvas.drawText("LINK START", cx, baseY + titleSize * 0.36f, textGlow)
        text.style = Paint.Style.FILL
        text.color = if (elapsed in 900..1750) {
            // A short flash as the title lands.
            val flash = 1f - clamp01(kotlin.math.abs(elapsed - 1180f) / 260f)
            withAlpha(mixColor(WHITE, AMBER, 0.25f + 0.5f * flash), alpha)
        } else {
            withAlpha(WHITE, alpha)
        }
        canvas.drawText("LINK START", cx, baseY + titleSize * 0.36f, text)

        // Expanding underline.
        val lineProgress = easeOutCubic(clamp01((elapsed - 980f) / 520f))
        val half = u * 0.24f * lineProgress
        stroke.strokeWidth = 1.5f * unit
        stroke.color = withAlpha(AMBER, 0.75f * alpha)
        val lineY = baseY + u * 0.075f
        canvas.drawLine(cx - half, lineY, cx + half, lineY, stroke)
        stroke.strokeWidth = 3f * unit
        canvas.drawLine(cx - u * 0.03f, lineY, cx + u * 0.03f, lineY, stroke)

        // Product line underneath.
        text.typeface = saoLightFont
        text.style = Paint.Style.FILL
        text.letterSpacing = 0.3f
        text.textSize = u * 0.021f
        text.color = withAlpha(AMBER, 0.7f * alpha)
        canvas.drawText("POCKET XR  ×  STARV VIEW", cx, baseY + u * 0.115f, text)
        text.letterSpacing = 0f
    }

    private fun drawSweep(canvas: Canvas, w: Float, h: Float, cx: Float, u: Float, progress: Float, fade: Float) {
        val y = h * (0.18f + 0.64f * progress)
        val alpha = kotlin.math.sin(progress * PI.toFloat()) * fade
        if (alpha <= 0f) return
        stroke.pathEffect = null
        stroke.strokeWidth = 1.2f * unit
        stroke.color = withAlpha(AMBER, 0.18f * alpha)
        canvas.drawLine(w * 0.1f, y, w * 0.9f, y, stroke)
        stroke.strokeWidth = 3.5f * unit
        stroke.color = withAlpha(WHITE, 0.32f * alpha)
        canvas.drawLine(cx - u * 0.22f, y, cx + u * 0.22f, y, stroke)
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        (color and 0x00FFFFFF) or ((clamp01(alpha) * 255f).toInt() shl 24)

    private fun mixColor(a: Int, b: Int, t: Float): Int {
        val k = clamp01(t)
        val r = ((a ushr 16 and 0xFF) * (1 - k) + (b ushr 16 and 0xFF) * k).toInt()
        val g = ((a ushr 8 and 0xFF) * (1 - k) + (b ushr 8 and 0xFF) * k).toInt()
        val bl = ((a and 0xFF) * (1 - k) + (b and 0xFF) * k).toInt()
        return Color.rgb(r, g, bl)
    }

    private fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)
    private fun easeOutCubic(v: Float): Float = 1f - (1f - v) * (1f - v) * (1f - v)
    private fun easeInOut(v: Float): Float = v * v * (3f - 2f * v)

    companion object {
        /** Whole title card, ms. */
        const val DURATION_MS = 2600
        /** Last stretch that fades to black before [onFinished]. */
        const val FADE_OUT_MS = 360

        private const val AMBER = 0xFFFFB347.toInt()
        private const val ORANGE = 0xFFFF7A18.toInt()
        private const val WHITE = 0xFFFFF4E0.toInt()
    }
}