package com.hayeco.flipspaces.spatial

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.hayeco.flipspaces.ui.LookType
import kotlin.math.cos
import kotlin.math.sin

/**
 * Sword Art Online glasses theme: the amber HUD palette, chamfered glass, hex-grid watermarks,
 * targeting brackets and the SAO UI fan typeface. Only the glasses' surfaces use this; the phone's
 * own screens keep the shared [com.hayeco.flipspaces.core.Look] tokens (which also lean amber now
 * so the whole fork feels like one HUD).
 */
internal object SaoLook {
    val ORANGE = 0xFFFF8A1E.toInt()
    val AMBER = 0xFFFFC266.toInt()
    val GOLD = 0xFFFFE0A8.toInt()
    val CYAN = 0xFF58E6D0.toInt()
    val RED = 0xFFFF4B3E.toInt()
    val INK = 0xFFFFF1DC.toInt()
    val GLASS_TOP = 0xF20D141D.toInt()
    val GLASS_BOTTOM = 0xF6060A10.toInt()

    val face: Typeface get() = LookType.sao
    val faceBold: Typeface get() = LookType.saoBold

    fun ink(alpha: Float) = Color.argb((alpha * 255).toInt().coerceIn(0, 255), 255, 241, 220)

    fun cutPath(r: RectF, cut: Float): Path {
        val c = cut.coerceAtMost(minOf(r.width(), r.height()) * 0.42f)
        return Path().apply {
            moveTo(r.left + c, r.top)
            lineTo(r.right - c, r.top)
            lineTo(r.right, r.top + c)
            lineTo(r.right, r.bottom - c)
            lineTo(r.right - c, r.bottom)
            lineTo(r.left + c, r.bottom)
            lineTo(r.left, r.bottom - c)
            lineTo(r.left, r.top + c)
            close()
        }
    }

    /** A chamfered glass panel: near-black blue gradient with a faint amber sheen at the top. */
    fun glassFill(c: Canvas, r: RectF, cut: Float, top: Int = GLASS_TOP, bottom: Int = GLASS_BOTTOM, paint: Paint) {
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        paint.shader = LinearGradient(
            r.left, r.top, r.right, r.bottom,
            intArrayOf(top, bottom), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawPath(cutPath(r, cut), paint)
        paint.shader = null
    }

    fun glassRim(c: Canvas, r: RectF, cut: Float, width: Float, color: Int = AMBER, alpha: Float = 0.65f, paint: Paint) {
        val inset = width / 2f
        val box = RectF(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.color = Color.argb((alpha * 255).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
        c.drawPath(cutPath(box, cut.coerceAtMost(minOf(box.width(), box.height()) * 0.4f)), paint)
    }

    /** Thin corner brackets, inset [inset] from [r]. */
    fun brackets(c: Canvas, r: RectF, len: Float, width: Float, color: Int, alpha: Float, paint: Paint, inset: Float = 0f) {
        val l = r.left + inset
        val t = r.top + inset
        val rr = r.right - inset
        val b = r.bottom - inset
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.strokeCap = Paint.Cap.SQUARE
        paint.color = Color.argb((alpha * 255).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
        for (q in listOf(
            floatArrayOf(l, t, 1f, 1f), floatArrayOf(rr, t, -1f, 1f),
            floatArrayOf(l, b, 1f, -1f), floatArrayOf(rr, b, -1f, -1f),
        )) {
            val x = q[0]
            val y = q[1]
            c.drawLine(x, y, x + q[2] * len, y, paint)
            c.drawLine(x, y, x, y + q[3] * len, paint)
        }
    }

    /** A faint hex lattice clipped to [r], the signature SAO HUD texture. */
    fun hexGrid(c: Canvas, r: RectF, cell: Float, color: Int, alpha: Float, paint: Paint) {
        c.save()
        c.clipRect(r)
        val dx = cell * 1.7320508f
        val dy = cell * 1.5f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.2f
        paint.color = Color.argb((alpha * 255).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
        val path = Path()
        var row = 0
        var cy = r.top - cell
        while (cy < r.bottom + cell) {
            val offset = if (row % 2 == 0) 0f else dx / 2f
            var cx = r.left - dx + offset
            while (cx < r.right + dx) {
                path.reset()
                for (i in 0 until 6) {
                    val a = Math.toRadians(60.0 * i + 30.0)
                    val x = cx + cell * cos(a).toFloat()
                    val y = cy + cell * sin(a).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                c.drawPath(path, paint)
                cx += dx
            }
            cy += dy
            row++
        }
        c.restore()
    }

    /** Small HUD tag in the SAO typeface. */
    fun tag(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, paint: Paint, align: Paint.Align = Paint.Align.LEFT) {
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.typeface = face
        paint.textSize = size
        paint.color = color
        paint.textAlign = align
        paint.letterSpacing = 0.08f
        c.drawText(s, x, y, paint)
        paint.letterSpacing = 0f
        paint.textAlign = Paint.Align.LEFT
    }

    /** A segmented HP-style gauge. */
    fun hpBar(c: Canvas, r: RectF, value: Float, paint: Paint, color: Int = ORANGE, segments: Int = 24) {
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = Color.argb(150, 25, 18, 10)
        c.drawRect(r, paint)
        val gap = 2.2f
        val sw = (r.width() - gap * (segments - 1)) / segments
        val filled = (value.coerceIn(0f, 1f) * segments).toInt()
        for (i in 0 until segments) {
            paint.color = if (i < filled) color else Color.argb(55, 255, 180, 90)
            val x = r.left + i * (sw + gap)
            c.drawRect(RectF(x, r.top, x + sw, r.bottom), paint)
        }
    }

    /** A thin cyan scanline/accent pair used around HUD labels. */
    fun tickPair(c: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int, alpha: Float, paint: Paint) {
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = Color.argb((alpha * 255).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
        c.drawRect(RectF(x, y, x + w * 0.62f, y + h), paint)
        c.drawRect(RectF(x + w * 0.74f, y, x + w, y + h), paint)
    }
}