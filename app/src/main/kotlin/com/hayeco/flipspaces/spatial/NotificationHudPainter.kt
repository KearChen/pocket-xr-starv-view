package com.hayeco.flipspaces.spatial

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.hayeco.flipspaces.core.spatial.NoteRow
import com.hayeco.flipspaces.ui.LookType

/**
 * StarV View fork: paints the spatial notification HUD card (1280 x 360, 32:9) in the SAO
 * "Aincrad HUD" look: near-black chamfered glass, amber rim, hex lattice, corner brackets, a
 * round app icon, the app's kicker, title and two lines of body text, a dismiss strip with a cross
 * on the right (the last 14 % of the card) and a "tap to open" cue. The texture is static per note;
 * the renderer fades and lifts the card in 3D.
 */
internal object NotificationHudPainter {
    const val WIDTH = 1280
    const val HEIGHT = 360

    data class Labels(
        val kicker: String,
        val open: String,
        val close: String,
        /** Already formatted ("+2 QUEUED"), or null when nothing waits behind this note. */
        val queued: String?,
    )

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun paint(c: Canvas, note: NoteRow, icon: Bitmap?, labels: Labels) {
        c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val w = WIDTH.toFloat()
        val h = HEIGHT.toFloat()
        val card = RectF(12f, 12f, w - 12f, h - 12f)
        val cut = 30f

        // Dark glass body with a faint amber lattice, clipped to the chamfered shape.
        fill.shader = null
        fill.color = Color.TRANSPARENT
        SaoLook.glassFill(c, card, cut, top = 0xF50D151E.toInt(), bottom = 0xF6060A10.toInt(), paint = fill)
        c.save()
        c.clipPath(SaoLook.cutPath(card, cut))
        SaoLook.hexGrid(c, RectF(card.left + 6f, card.top + 6f, card.right - 6f, card.bottom - 6f), 34f, SaoLook.ORANGE, 0.06f, fill)
        // A warm top-left sheen and a thin inner cyan scan line, both clipped to the card.
        fill.shader = LinearGradient(
            card.left, card.top, card.left + 460f, card.top + 120f,
            intArrayOf(0x33FF8A1E.toInt(), 0x00FF8A1E), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawRect(RectF(card.left, card.top, card.left + 460f, card.top + 120f), fill)
        fill.shader = null
        val inner = RectF(card.left + 5f, card.top + 5f, card.right - 5f, card.bottom - 5f)
        SaoLook.glassRim(c, inner, cut - 2f, 1.4f, SaoLook.CYAN, 0.18f, fill)
        c.restore()

        // Amber rim and outer corner brackets: the SAO panel signature.
        SaoLook.glassRim(c, card, cut, 3.2f, SaoLook.AMBER, 0.9f, fill)
        SaoLook.brackets(c, card, 46f, 3.2f, SaoLook.AMBER, 0.85f, stroke, 11f)

        // Left accent bar: orange-to-amber gradient with a cyan foot.
        fill.style = Paint.Style.FILL
        fill.shader = LinearGradient(0f, 64f, 0f, 292f, SaoLook.ORANGE, SaoLook.AMBER, Shader.TileMode.CLAMP)
        c.drawRect(RectF(34f, 66f, 41f, 292f), fill)
        fill.shader = null
        fill.color = SaoLook.CYAN
        c.drawRect(RectF(34f, 300f, 41f, 316f), fill)

        drawAppIcon(c, note, icon, 170f, 180f)

        // Vertical divider and the dismiss strip on the right (u >= 0.86 of the card).
        val closeX = 1100f
        stroke.color = SaoLook.ink(0.24f)
        stroke.strokeWidth = 1.5f
        c.drawLine(closeX, 44f, closeX, h - 44f, stroke)
        fill.color = SaoLook.CYAN
        c.save()
        c.rotate(45f, closeX, 180f)
        c.drawRect(RectF(closeX - 4.5f, 175.5f, closeX + 4.5f, 184.5f), fill)
        c.restore()
        drawCloseStrip(c, (closeX + (w - 18f)) / 2f, 145f, labels.close)

        // Text column.
        val left = 298f
        val maxW = 768f
        val kicker = "${labels.kicker}  //  ${note.app.uppercase()}"
        drawFitted(c, kicker, left, 88f, 25f, 20f, maxW, SaoLook.AMBER, 0.08f, Paint.Align.LEFT, 0.76f)
        drawRule(c, left, 101f, 156f, SaoLook.ORANGE, 0.9f)

        val rawTitle = note.title.trim().ifBlank { note.app }
        val rawBody = note.text.trim()
        val hasBody = rawBody.isNotEmpty() && rawBody != rawTitle
        val titleBaseline = if (hasBody) 164f else 204f
        drawDrawnTitle(c, rawTitle, left, maxW, titleBaseline)
        if (hasBody) {
            text.typeface = LookType.regular
            text.textSize = 37f
            text.color = SaoLook.ink(0.8f)
            text.letterSpacing = 0f
            text.textAlign = Paint.Align.LEFT
            val (l1, l2) = splitTwoLines(rawBody.replace('\n', ' '), text, maxW)
            c.drawText(l1, left, 226f, text)
            if (l2 != null) c.drawText(l2, left, 278f, text)
        }

        // Bottom status row: queued count on the left, "tap to open" and a chevron on the right.
        if (labels.queued != null) {
            fill.color = SaoLook.CYAN
            c.drawRect(RectF(left, 312f, left + 16f, 315f), fill)
            c.drawRect(RectF(left + 21f, 312f, left + 29f, 315f), fill)
            drawFitted(c, labels.queued, left + 42f, 323f, 21f, 16f, 260f, SaoLook.CYAN, 0.06f, Paint.Align.LEFT, 0.8f)
        }
        drawOpenHint(c, left + maxW, 324f, labels.open)
    }

    private fun drawAppIcon(c: Canvas, note: NoteRow, icon: Bitmap?, cx: Float, cy: Float) {
        fill.style = Paint.Style.FILL
        fill.shader = null
        fill.color = 0xE6141E28.toInt()
        c.drawCircle(cx, cy, 88f, fill)
        // Outer thin ring and inner crisp ring.
        stroke.color = SaoLook.ink(0.18f)
        stroke.strokeWidth = 1.8f
        c.drawCircle(cx, cy, 100f, stroke)
        stroke.color = SaoLook.AMBER
        stroke.strokeWidth = 3f
        c.drawCircle(cx, cy, 88f, stroke)
        if (icon != null) {
            val r = 69f
            c.drawBitmap(icon, null, RectF(cx - r, cy - r, cx + r, cy + r), bitmapPaint)
        } else {
            val hue = (note.app.hashCode() and 0x7fffffff) % 360
            fill.color = Color.HSVToColor(floatArrayOf(hue.toFloat(), 0.48f, 0.62f))
            c.drawCircle(cx, cy, 68f, fill)
            drawCentred(c, note.app.take(1).uppercase(), cx, cy + 22f, 62f, SaoLook.GOLD, if (hasCjk(note.app)) LookType.medium else SaoLook.faceBold)
        }
        // Notification dot at the bottom-right of the icon.
        fill.color = SaoLook.ORANGE
        c.drawCircle(cx + 64f, cy + 62f, 10f, fill)
        fill.color = SaoLook.GLASS_BOTTOM
        c.drawCircle(cx + 64f, cy + 62f, 4.5f, fill)
    }

    private fun drawCloseStrip(c: Canvas, cx: Float, ringCy: Float, label: String) {
        // Ringed cross: dark halo first so the mark stays legible over bright glass.
        stroke.color = SaoLook.ink(0.42f)
        stroke.strokeWidth = 2.6f
        c.drawCircle(cx, ringCy, 43f, stroke)
        stroke.strokeCap = Paint.Cap.ROUND
        val half = 16f
        stroke.strokeWidth = 9f
        stroke.color = 0xCC05080C.toInt()
        c.drawLine(cx - half, ringCy - half, cx + half, ringCy + half, stroke)
        c.drawLine(cx + half, ringCy - half, cx - half, ringCy + half, stroke)
        stroke.strokeWidth = 5f
        stroke.color = SaoLook.GOLD
        c.drawLine(cx - half, ringCy - half, cx + half, ringCy + half, stroke)
        c.drawLine(cx + half, ringCy - half, cx - half, ringCy + half, stroke)
        stroke.strokeCap = Paint.Cap.BUTT
        // Label under the cross.
        val labelSize = fitTextSize(label, 180f, 23f, 16f, if (hasCjk(label)) LookType.medium else LookType.medium, text)
        text.typeface = LookType.medium
        text.textSize = labelSize
        text.color = SaoLook.ink(0.66f)
        text.textAlign = Paint.Align.CENTER
        text.letterSpacing = 0.06f
        c.drawText(label, cx, 242f, text)
        text.letterSpacing = 0f
        text.textAlign = Paint.Align.LEFT
        // Small cyan tick pair under the label.
        SaoLook.tickPair(c, cx - 18f, 268f, 36f, 3f, SaoLook.CYAN, 0.7f, fill)
    }

    private fun drawOpenHint(c: Canvas, right: Float, baseline: Float, label: String) {
        val cjk = hasCjk(label)
        val face = if (cjk) LookType.medium else SaoLook.face
        text.typeface = face
        text.textSize = 23f
        text.letterSpacing = 0.08f
        text.color = SaoLook.AMBER
        text.textAlign = Paint.Align.LEFT
        val w = text.measureText(label)
        val x = right - w
        c.drawText(label, x, baseline, text)
        text.letterSpacing = 0f
        // Chevron to the left of the label.
        val chX = x - 26f
        val cy = baseline - 8f
        stroke.color = SaoLook.ORANGE
        stroke.strokeWidth = 4f
        stroke.strokeCap = Paint.Cap.ROUND
        c.drawLine(chX - 7f, cy - 9f, chX + 2f, cy, stroke)
        c.drawLine(chX + 2f, cy, chX - 7f, cy + 9f, stroke)
        stroke.strokeCap = Paint.Cap.BUTT
    }

    private fun drawDrawnTitle(c: Canvas, raw: String, x: Float, maxW: Float, baseline: Float) {
        val cjk = hasCjk(raw)
        val face = if (cjk) LookType.medium else SaoLook.faceBold
        val size = fitTextSize(raw, maxW, if (cjk) 48f else 55f, 34f, face, text)
        text.typeface = face
        text.textSize = size
        text.letterSpacing = 0f
        text.textAlign = Paint.Align.LEFT
        val title = if (text.measureText(raw) <= maxW) raw else ellipsize(raw, text, maxW)
        // Soft dark drop shadow keeps the title crisp over the hex lattice / warm sheen.
        text.color = 0x99000000.toInt()
        c.drawText(title, x + 1.5f, baseline + 2.5f, text)
        text.color = SaoLook.INK
        c.drawText(title, x, baseline, text)
    }

    private fun fitTextSize(s: String, maxW: Float, size: Float, min: Float, face: Typeface, p: Paint): Float {
        p.typeface = face
        p.textSize = size
        val w = p.measureText(s)
        if (w <= maxW || w <= 0f) return size
        return (size * maxW / w).coerceAtLeast(min)
    }

    private fun drawFitted(
        c: Canvas,
        s: String,
        x: Float,
        baseline: Float,
        size: Float,
        min: Float,
        maxW: Float,
        color: Int,
        letterSpacing: Float,
        align: Paint.Align,
        alpha: Float,
    ) {
        val cjk = hasCjk(s)
        val face = if (cjk) LookType.medium else SaoLook.face
        text.typeface = face
        text.textSize = size
        text.letterSpacing = letterSpacing
        text.color = color
        text.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        text.textAlign = align
        val cur = text.textSize
        if (text.measureText(s) > maxW) {
            val scaled = (cur * maxW / text.measureText(s)).coerceAtLeast(min)
            text.textSize = scaled
        }
        val out = if (text.measureText(s) <= maxW) s else ellipsize(s, text, maxW)
        c.drawText(out, x, baseline, text)
        text.alpha = 255
        text.letterSpacing = 0f
        text.textAlign = Paint.Align.LEFT
    }

    private fun ellipsize(s: String, p: Paint, maxW: Float): String {
        if (p.measureText(s) <= maxW) return s
        val ell = "…"
        var lo = 0
        var hi = s.length
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (p.measureText(s.substring(0, mid) + ell) <= maxW) lo = mid else hi = mid - 1
        }
        return s.substring(0, lo).trimEnd() + ell
    }

    private fun splitTwoLines(s: String, p: Paint, maxW: Float): Pair<String, String?> {
        if (p.measureText(s) <= maxW) return s to null
        var lo = 0
        var hi = s.length
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (p.measureText(s.substring(0, mid)) <= maxW) lo = mid else hi = mid - 1
        }
        var cut = lo
        if (cut > 0) {
            val space = s.lastIndexOf(' ', cut.coerceAtMost(s.length - 1))
            if (space > cut * 0.55f) cut = space
        }
        val first = s.substring(0, cut).trimEnd()
        val rest = s.substring(cut).trimStart()
        val second = ellipsize(rest, p, maxW)
        return first to second
    }

    private fun drawRule(c: Canvas, x: Float, y: Float, w: Float, color: Int, alpha: Float) {
        fill.style = Paint.Style.FILL
        fill.shader = null
        fill.color = Color.argb((alpha * 255).toInt(), Color.red(color), Color.green(color), Color.blue(color))
        c.drawRect(RectF(x, y, x + w, y + 2.4f), fill)
    }

    private fun drawCentred(c: Canvas, s: String, cx: Float, baseline: Float, size: Float, color: Int, face: Typeface) {
        text.typeface = face
        text.textSize = size
        text.color = color
        text.textAlign = Paint.Align.CENTER
        text.letterSpacing = 0f
        c.drawText(s, cx, baseline, text)
        text.textAlign = Paint.Align.LEFT
    }

    private fun hasCjk(s: String): Boolean = s.any { it.code >= 0x2E80 }
}