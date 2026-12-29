package com.hayeco.flipspaces.spatial

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.hayeco.flipspaces.FlipSpacesApp
import com.hayeco.flipspaces.R
import com.hayeco.flipspaces.core.Look
import com.hayeco.flipspaces.core.spatial.AccentStrip
import com.hayeco.flipspaces.core.spatial.CandidateStrip
import com.hayeco.flipspaces.core.spatial.KeyMod
import com.hayeco.flipspaces.core.spatial.KeyboardItem
import com.hayeco.flipspaces.core.spatial.KeyboardLayout
import com.hayeco.flipspaces.core.spatial.KeyboardZone
import com.hayeco.flipspaces.core.spatial.SpaceKey
import com.hayeco.flipspaces.core.spatial.TextFit
import com.hayeco.flipspaces.ui.Glass
import com.hayeco.flipspaces.ui.LookType

/**
 * Unreleased (John Davis: a virtual keyboard in the glasses): the spatial keyboard's card, in the same lit glass as the
 * Control Center ([ControlCenterPainter]). Painted at rest: what is hovered, pressed or held is light the renderer lays
 * over it ([SpaceRenderer]), so typing paints and uploads nothing. The card is painted again only for other key faces
 * (Shift, Caps Lock, another arrangement), its header only when it says something else.
 */
internal object SpaceKeyboardPainter {
    private val glass = Glass()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private const val RIM = 1.8f
    private val INK = SaoLook.INK

    private fun white(alpha: Float) = Color.argb((alpha * 255).toInt().coerceIn(0, 255), 255, 244, 226)

    /** The card and its keys. [shift]: the signs' upper faces; [capitals]: the letters'; [chinese]: pinyin mode. */
    fun paint(c: Canvas, l: KeyboardLayout, shift: Boolean, capitals: Boolean, chinese: Boolean = false) {
        val w = KeyboardLayout.WIDTH_PX
        val h = KeyboardLayout.HEIGHT_PX
        c.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.SRC)
        val card = RectF(1f, 1f, w - 1f, h - 1f)
        val cut = 34f
        SaoLook.glassFill(c, card, cut, top = 0xF40D151E.toInt(), bottom = 0xF4060A10.toInt(), paint = fill)
        SaoLook.hexGrid(c, RectF(card.left + 6f, card.top + 6f, card.right - 6f, card.bottom - 6f), 36f, SaoLook.ORANGE, 0.05f, fill)
        SaoLook.glassRim(c, card, cut, 3f, SaoLook.AMBER, 0.85f, fill)
        SaoLook.brackets(c, card, 44f, 3f, SaoLook.AMBER, 0.7f, stroke, 15f)
        for (z in l.keys) key(c, z, (z.item as KeyboardItem.Key).key, shift, capitals && !chinese, chinese)
        // The resize handle: an arc following the card's corner, as on a window.
        stroke.color = SaoLook.ORANGE
        stroke.strokeWidth = 5f
        val r = KeyboardLayout.CARD_RADIUS - 14f
        c.drawArc(RectF(w - 14f - 2 * r, h - 14f - 2 * r, w - 14f, h - 14f), 12f, 66f, false, stroke)
    }

    fun keyRect(z: KeyboardZone) = RectF(z.left + KeyboardLayout.KEY_INSET, z.top + KeyboardLayout.KEY_INSET, z.right - KeyboardLayout.KEY_INSET, z.bottom - KeyboardLayout.KEY_INSET)

    private fun key(c: Canvas, z: KeyboardZone, key: SpaceKey, shift: Boolean, capitals: Boolean, chinese: Boolean) {
        val r = keyRect(z)
        val types = key is SpaceKey.Type || key == SpaceKey.Plain.SPACE
        // Chamfered SAO key caps. What types is a little brighter than what acts, so the letters read as one block.
        val topA = if (types) 0x30 else 0x1A
        val botA = if (types) 0x1C else 0x0E
        SaoLook.glassFill(
            c, r, 10f,
            top = Color.argb(topA, 255, 238, 210), bottom = Color.argb(botA, 255, 205, 150),
            paint = fill,
        )
        SaoLook.glassRim(c, r, 10f, RIM, if (types) SaoLook.AMBER else SaoLook.GOLD, if (types) 0.62f else 0.38f, fill)
        val x = r.centerX()
        val y = r.centerY()
        when (key) {
            is SpaceKey.Type -> if (key.letter) {
                centred(c, (if (capitals) key.upper else key.lower).toString(), x, y, 44f, INK, r.width(), SaoLook.faceBold)
                // The marks a finger finds on a real keyboard, for the eye.
                if (key.lower == 'f' || key.lower == 'j') {
                    fill.color = SaoLook.ORANGE
                    c.drawRect(RectF(x - 11f, r.bottom - 15f, x + 11f, r.bottom - 12f), fill)
                }
            } else {
                centred(c, (if (shift) key.upper else key.lower).toString(), x, y + 9f, 38f, INK, r.width())
                centred(c, (if (shift) key.lower else key.upper).toString(), x, r.top + 21f, 23f, white(0.5f), r.width())
            }
            is SpaceKey.Mod -> label(c, r, when (key.mod) {
                KeyMod.CTRL -> "Ctrl"
                KeyMod.ALT -> "Alt"
                KeyMod.SHIFT -> "Shift"
                KeyMod.WIN -> "Win"
            })
            SpaceKey.CapsLock -> label(c, r, "Caps Lock")
            SpaceKey.Arrangement -> globe(c, x, y)
            SpaceKey.Language -> {
                if (chinese) {
                    fill.color = Color.argb(52, 255, 138, 46)
                    c.drawRoundRect(RectF(r.left + 6f, r.top + 6f, r.right - 6f, r.bottom - 6f), 8f, 8f, fill)
                }
                centred(c, if (chinese) "中" else "英", x, y - 5f, 34f, if (chinese) SaoLook.AMBER else INK, r.width() - 8f)
                centred(c, if (chinese) "拼音" else "EN", x, r.bottom - 17f, 16f, white(if (chinese) 0.7f else 0.5f), r.width() - 12f)
            }
            is SpaceKey.Plain -> when (key) {
                SpaceKey.Plain.BACKSPACE -> label(c, r, "Backspace")
                SpaceKey.Plain.TAB -> label(c, r, "Tab")
                SpaceKey.Plain.ENTER -> label(c, r, "Enter")
                SpaceKey.Plain.ESCAPE -> label(c, r, "Esc")
                SpaceKey.Plain.DELETE -> label(c, r, "Del")
                SpaceKey.Plain.SPACE -> {
                    stroke.color = white(0.55f)
                    stroke.strokeWidth = 3.5f
                    c.drawLines(floatArrayOf(x - 34f, y - 2f, x - 34f, y + 9f, x - 34f, y + 9f, x + 34f, y + 9f, x + 34f, y + 9f, x + 34f, y - 2f), stroke)
                }
                SpaceKey.Plain.LEFT -> arrow(c, x, y, 180f)
                SpaceKey.Plain.UP -> arrow(c, x, y, -90f)
                SpaceKey.Plain.DOWN -> arrow(c, x, y, 90f)
                SpaceKey.Plain.RIGHT -> arrow(c, x, y, 0f)
            }
        }
    }

    /** The header over the card: what is being typed into, the bar that carries it, and its buttons. */
    fun paintHeader(c: Canvas, l: KeyboardLayout, title: String, ready: Boolean, pinned: Boolean) {
        c.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.SRC)
        val cy = KeyboardLayout.HEADER_H / 2f + 2f
        val mid = KeyboardLayout.WIDTH_PX / 2f
        // A small light: accent when the keys have somewhere to go.
        val dot = KeyboardLayout.PAD + 18f
        if (ready) glass.glow(c, dot, cy, 20f, Look.ACCENT, 0.7f)
        fill.color = if (ready) Look.ACCENT else white(0.35f)
        c.drawCircle(dot, cy, 7f, fill)
        val left = dot + 26f
        fitted(c, title, left, cy, 28f, white(if (ready) 0.92f else 0.7f), l.zone(KeyboardItem.Closer).left - 24f - left)
        fill.color = white(0.42f)
        c.drawRoundRect(RectF(mid - GRAB_W / 2f, cy - 4.5f, mid + GRAB_W / 2f, cy + 4.5f), 4.5f, 4.5f, fill)
        for (z in l.header) {
            if (z.item == KeyboardItem.Move) continue
            val r = RectF(z.left, z.top, z.right, z.bottom)
            val radius = r.width() / 2f
            val on = z.item == KeyboardItem.Pin && pinned
            if (on) glass.on(c, r, radius) else glass.fill(c, r, radius, white(0.08f))
            glass.rim(c, r, radius, RIM, 0.85f)
            stroke.color = INK
            stroke.strokeWidth = 3.6f
            when (z.item) {
                KeyboardItem.Close -> {
                    val k = radius * 0.27f
                    c.drawLine(z.cx - k, z.cy - k, z.cx + k, z.cy + k, stroke)
                    c.drawLine(z.cx + k, z.cy - k, z.cx - k, z.cy + k, stroke)
                }
                KeyboardItem.Pin -> pin(c, z.cx, z.cy, on)
                // The trackpad's own pictures for the same two things.
                KeyboardItem.Closer -> icon(c, R.drawable.ic_cover_closer, z.cx, z.cy)
                KeyboardItem.Further -> icon(c, R.drawable.ic_cover_further, z.cx, z.cy)
                else -> phone(c, z.cx, z.cy)
            }
        }
    }

    /** The accents over a held letter, in a picture of [strip]'s size. */
    fun paintAccents(c: Canvas, strip: AccentStrip) {
        c.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.SRC)
        val r = RectF(1f, 1f, strip.right - strip.left - 1f, KeyboardLayout.ACCENT_H - 1f)
        glass.fill(c, r, ACCENT_RADIUS, 0, LinearGradient(0f, 0f, 0f, r.bottom, Color.rgb(82, 48, 20), Color.rgb(34, 22, 12), Shader.TileMode.CLAMP))
        SaoLook.glassRim(c, r, 18f, 2.4f, SaoLook.ORANGE, 0.95f, fill)
        strip.chars.forEachIndexed { i, ch ->
            centred(c, ch.toString(), (i + 0.5f) * KeyboardLayout.ACCENT_W, r.centerY(), 46f, INK, KeyboardLayout.ACCENT_W, SaoLook.faceBold)
        }
    }

    /** The pinyin candidate strip floating above the card: the pinyin line on top, Chinese candidates beneath. */
    fun paintCandidates(c: Canvas, strip: CandidateStrip) {
        val w = (strip.right - strip.left).toInt()
        val h = KeyboardLayout.CANDIDATE_H.toInt()
        c.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.SRC)
        val card = RectF(1f, 1f, w - 1f, h - 1f)
        SaoLook.glassFill(c, card, 26f, top = 0xF30D151E.toInt(), bottom = 0xF3060A10.toInt(), paint = fill)
        SaoLook.hexGrid(c, RectF(card.left + 6f, card.top + 6f, card.right - 6f, card.bottom - 6f), 34f, SaoLook.ORANGE, 0.05f, fill)
        SaoLook.glassRim(c, card, 26f, 2.6f, SaoLook.AMBER, 0.92f, fill)
        SaoLook.brackets(c, card, 30f, 2.2f, SaoLook.AMBER, 0.55f, stroke, 12f)

        // Pinyin line: a small orange tick, the "拼音" label, then what the letters spell.
        val lineCy = KeyboardLayout.CANDIDATE_LINE_H / 2f - 2f
        fill.color = SaoLook.ORANGE
        c.drawRoundRect(RectF(24f, lineCy - 9f, 30f, lineCy + 9f), 3f, 3f, fill)
        fitted(c, "拼音", 42f, lineCy, 21f, white(0.55f), 70f)
        text.textAlign = Paint.Align.LEFT
        text.typeface = SaoLook.face
        val pagerW = if (strip.pageCount > 1) CandidateStrip.PAGER_TOTAL + 16f else 0f
        val pinyin = TextFit.fit(strip.pinyin, 30f, w - 160f - pagerW) { t, sz ->
            text.textSize = sz
            text.measureText(t)
        }
        text.textSize = pinyin.size
        text.color = SaoLook.AMBER
        c.drawText(pinyin.text, 112f, lineCy + pinyin.size * 0.355f, text)
        if (strip.pageCount > 1) {
            val prevCx = w - CandidateStrip.PAGER_W - CandidateStrip.PAGER_LABEL_W - CandidateStrip.PAGER_W / 2f
            val labelCx = w - CandidateStrip.PAGER_W - CandidateStrip.PAGER_LABEL_W / 2f
            val nextCx = w - CandidateStrip.PAGER_W / 2f
            val prevTint = if (strip.page > 0) SaoLook.AMBER else white(0.25f)
            val nextTint = if (strip.page < strip.pageCount - 1) SaoLook.AMBER else white(0.25f)
            centred(c, "‹", prevCx, lineCy, 34f, prevTint, CandidateStrip.PAGER_W, SaoLook.faceBold)
            centred(c, "${strip.page + 1}/${strip.pageCount}", labelCx, lineCy, 22f, white(0.75f), CandidateStrip.PAGER_LABEL_W)
            centred(c, "›", nextCx, lineCy, 34f, nextTint, CandidateStrip.PAGER_W, SaoLook.faceBold)
        }
        stroke.color = white(0.16f)
        stroke.strokeWidth = 1.5f
        c.drawLine(22f, KeyboardLayout.CANDIDATE_LINE_H - 1f, w - 22f, KeyboardLayout.CANDIDATE_LINE_H - 1f, stroke)

        val rowTop = KeyboardLayout.CANDIDATE_LINE_H
        val rowH = h - rowTop
        if (strip.candidates.isEmpty()) {
            centred(c, "词典载入中…", w / 2f, rowTop + rowH / 2f, 28f, white(0.55f), w - 80f)
            return
        }
        val cellW = w / strip.candidates.size.toFloat()
        strip.candidates.forEachIndexed { i, word ->
            val cx = (i + 0.5f) * cellW
            val cy = rowTop + rowH / 2f - 1f
            centred(c, word, cx, cy, 42f, if (i == 0) INK else white(0.84f), cellW - 18f)
            if (i == 0) {
                fill.color = SaoLook.ORANGE
                c.drawRoundRect(RectF(cx - 22f, h - 12f, cx + 22f, h - 8f), 2f, 2f, fill)
            } else {
                fill.color = white(0.14f)
                c.drawRect(RectF(i * cellW - 0.75f, rowTop + 22f, i * cellW + 0.75f, h - 22f), fill)
            }
        }
    }

    private fun icon(c: Canvas, id: Int, x: Float, y: Float) {
        val d = FlipSpacesApp.app.getDrawable(id)?.mutate() ?: return
        d.setTint(INK)
        d.setBounds((x - 21f).toInt(), (y - 21f).toInt(), (x + 21f).toInt(), (y + 21f).toInt())
        d.draw(c)
    }

    private fun label(c: Canvas, r: RectF, s: String) = centred(c, s, r.centerX(), r.centerY(), 25f, white(0.86f), r.width() - 16f)

    private fun centred(c: Canvas, s: String, x: Float, cy: Float, size: Float, color: Int, maxW: Float, face: Typeface = LookType.medium) {
        text.textAlign = Paint.Align.CENTER
        line(c, s, x, cy, size, color, maxW, face)
    }

    private fun fitted(c: Canvas, s: String, x: Float, cy: Float, size: Float, color: Int, maxW: Float) {
        text.textAlign = Paint.Align.LEFT
        line(c, s, x, cy, size, color, maxW)
    }

    private fun line(c: Canvas, s: String, x: Float, cy: Float, size: Float, color: Int, maxW: Float, face: Typeface = LookType.medium) {
        text.typeface = face
        val f = TextFit.fit(s, size, maxW) { t, sz ->
            text.textSize = sz
            text.measureText(t)
        }
        text.textSize = f.size
        text.color = color
        c.drawText(f.text, x, cy + f.size * 0.355f, text)
    }

    private fun arrow(c: Canvas, x: Float, y: Float, degrees: Float) {
        stroke.color = white(0.86f)
        stroke.strokeWidth = 4f
        c.save()
        c.rotate(degrees, x, y)
        c.drawLine(x - 13f, y, x + 13f, y, stroke)
        c.drawLine(x + 13f, y, x + 4f, y - 9f, stroke)
        c.drawLine(x + 13f, y, x + 4f, y + 9f, stroke)
        c.restore()
    }

    private fun globe(c: Canvas, x: Float, y: Float) {
        stroke.color = white(0.86f)
        stroke.strokeWidth = 3.2f
        c.drawCircle(x, y, 17f, stroke)
        c.drawOval(RectF(x - 7.5f, y - 17f, x + 7.5f, y + 17f), stroke)
        c.drawLine(x - 17f, y, x + 17f, y, stroke)
    }

    private val pinPath = Path()

    /** A drawing pin, leaning; upright and filled when it holds. */
    private fun pin(c: Canvas, x: Float, y: Float, on: Boolean) {
        c.save()
        if (!on) c.rotate(38f, x, y)
        pinPath.rewind()
        pinPath.moveTo(x - 7f, y - 15f)
        pinPath.lineTo(x + 7f, y - 15f)
        pinPath.lineTo(x + 5f, y - 3f)
        pinPath.lineTo(x + 11f, y + 4f)
        pinPath.lineTo(x - 11f, y + 4f)
        pinPath.lineTo(x - 5f, y - 3f)
        pinPath.close()
        if (on) {
            fill.color = INK
            c.drawPath(pinPath, fill)
        }
        c.drawPath(pinPath, stroke)
        c.drawLine(x, y + 4f, x, y + 16f, stroke)
        c.restore()
    }

    /** A phone with its keyboard up. */
    private fun phone(c: Canvas, x: Float, y: Float) {
        c.drawRoundRect(RectF(x - 11f, y - 18f, x + 11f, y + 18f), 5f, 5f, stroke)
        fill.color = INK
        for (row in 0..1) for (i in -1..1) c.drawCircle(x + i * 5.5f, y + 5f + row * 6f, 1.9f, fill)
    }

    /** The title: the window typed into, the launcher's search, or what to do when there is neither. */
    fun title(launcher: Boolean, window: String?): String = when {
        launcher -> FlipSpacesApp.text(R.string.space_kb_search)
        window != null -> FlipSpacesApp.text(R.string.space_kb_typing_into, window)
        else -> FlipSpacesApp.text(R.string.space_kb_no_window)
    }

    private const val GRAB_W = KeyboardLayout.BAR_W
    const val ACCENT_RADIUS = 28f
}
