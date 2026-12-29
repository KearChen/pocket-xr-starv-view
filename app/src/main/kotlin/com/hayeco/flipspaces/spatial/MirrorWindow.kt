package com.hayeco.flipspaces.spatial

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.Rect
import android.os.Build
import android.util.Log
import android.view.Surface
import android.view.SurfaceControl
import com.hayeco.flipspaces.core.spatial.MirrorFit

/**
 * Test build (Mike: protected video should play in the Space): one app window drawn by Android's compositor instead of
 * by the Space. The panel service asks the window manager for a live layer of the window's display
 * ([IPanelHost.mirrorDisplay]); it goes over the Space's own surface on the glasses and is moved with the head. Pocket XR
 * never gets its pixels: Android decides what may show there, as it does for the app's own window, and a screenshot or
 * recording still gets black. One layer an eye. Render thread only.
 */
internal class MirrorWindow(val displayId: Int, private val parent: SurfaceControl, layers: List<SurfaceControl>) {
    /**
     * One eye: [root] is cropped to the eye's part of the surface, [placed] holds the size and place,
     * [tilted] inside it the tilt, [cursor] is over it. Android strips a tilt an app sets, so the panel service sets that one.
     */
    private class Eye(val root: SurfaceControl, val placed: SurfaceControl, val tilted: SurfaceControl, val mirror: SurfaceControl, val cursor: SurfaceControl)

    private val transaction = SurfaceControl.Transaction()
    private var shown = false

    /** Each eye's last [place]. */
    private val last = Array<Pair<MirrorFit.Affine?, MirrorFit.Viewport>>(layers.size) { Pair(null, MirrorFit.Viewport(0, 0, 0, 0, 0)) }
    private val eyes: List<Eye> = layers.mapIndexed { i, mirror ->
        val root = layer("eye $i", parent)
        val placed = layer("window $i", root)
        val tilted = layer("tilt $i", placed)
        val cursor = SurfaceControl.Builder().setName("Pocket XR cursor $i").setParent(root)
            .setBufferSize(CURSOR_PX, CURSOR_PX).setFormat(PixelFormat.TRANSLUCENT).build()
        drawCursor(cursor)
        transaction.setLayer(root, 1).setLayer(placed, 0).setLayer(cursor, 1)
            .reparent(mirror, tilted).setVisibility(mirror, true).setVisibility(tilted, true).setVisibility(placed, true)
        Eye(root, placed, tilted, mirror, cursor)
    }

    val eyeCount: Int get() = eyes.size

    /** The panel service has the tilt layers; until then, and when it won't, the window stays upright. */
    @Volatile private var tilts = false
    private val sent = FloatArray(eyes.size * 6)
    private val next = FloatArray(eyes.size * 6)

    init {
        transaction.apply()
        PanelHost.holdLayers(displayId, eyes.map { it.tilted }) { why ->
            tilts = why == null
            Log.i(TAG, "mirrored window: display $displayId tilts with the head: ${why ?: "yes"}")
        }
    }

    fun on(surface: SurfaceControl): Boolean = parent === surface && parent.isValid

    private fun layer(name: String, parent: SurfaceControl) = SurfaceControl.Builder().setName("Pocket XR mirrored $name").setParent(parent).build()

    /**
     * Where window pixel ([x], [y]) was last shown on the surface, in the first eye that has it in view, or null. Android
     * drops every touch on a protected window's own display, where it is blacked out, and takes them where it is shown.
     */
    fun shownAt(x: Float, y: Float): Pair<Float, Float>? {
        if (!shown) return null
        for ((fit, v) in last) {
            val at = Pair((fit ?: continue).x(x, y), fit.y(x, y))
            if (v.holds(at.first, at.second)) return at
        }
        return null
    }

    /** What eye [i] shows, for the next [apply]; [full] null hides it. [cursorAt] is in the window's [w] by [h] pixels. */
    fun place(i: Int, full: MirrorFit.Affine?, w: Int, h: Int, v: MirrorFit.Viewport, alpha: Float, cursorAt: Pair<Float, Float>?) {
        val e = eyes.getOrNull(i) ?: return
        val up = full?.upright(w, h)
        val tilt = up?.let { full.within(it) }?.takeIf { tilts && it.lean > MIN_LEAN }
        val fit = if (tilt != null) full else up
        last[i] = Pair(fit, v)
        (tilt ?: UPRIGHT).let { t ->
            val at = i * 6
            next[at] = t.a; next[at + 1] = t.b; next[at + 2] = t.c; next[at + 3] = t.d; next[at + 4] = t.tx; next[at + 5] = t.ty
        }
        transaction.setVisibility(e.root, fit != null)
        if (fit == null || up == null) return
        val top = v.surfaceHeight - v.y - v.height
        if (Build.VERSION.SDK_INT >= 33) transaction.setCrop(e.root, Rect(v.x, top, v.x + v.width, top + v.height))
        transaction.setScale(e.placed, up.a, up.d)
        transaction.setPosition(e.placed, up.tx, up.ty)
        transaction.setAlpha(e.placed, alpha.coerceIn(0f, 1f))
        transaction.setVisibility(e.cursor, cursorAt != null)
        cursorAt?.let { (x, y) -> transaction.setPosition(e.cursor, fit.x(x, y) + CURSOR_GAP_PX, fit.y(x, y) + CURSOR_GAP_PX) }
        shown = true
    }

    /**
     * Sends what [place] set: with the Space's own frame through [withFrame] (Mike: the window moved wrongly with the
     * head), else for the same refresh where Android can be told it (15 and later).
     */
    fun apply(presentNs: Long, withFrame: (SurfaceControl.Transaction) -> Boolean) {
        if (tilts && next.indices.any { kotlin.math.abs(next[it] - sent[it]) > if (it % 6 >= 4) 0.1f else 1e-4f }) {
            next.copyInto(sent)
            PanelHost.tiltLayers(displayId, sent.copyOf())
        }
        send { frame ->
            withFrame(frame).also { if (!it && Build.VERSION.SDK_INT >= 35 && presentNs > 0L) frame.setDesiredPresentTimeNanos(presentNs) }
        }
    }

    /** Goes the same way as [apply], so a frame still waiting to be shown can't bring the window back after it. */
    fun hide(withFrame: (SurfaceControl.Transaction) -> Boolean) {
        if (!shown) return
        shown = false
        eyes.forEach { transaction.setVisibility(it.root, false) }
        send(withFrame)
    }

    private fun send(withFrame: (SurfaceControl.Transaction) -> Boolean) {
        val frame = SurfaceControl.Transaction().merge(transaction)
        if (!withFrame(frame)) frame.apply()
        frame.close()
    }

    fun release() {
        runCatching {
            PanelHost.holdLayers(displayId, emptyList()) {}
            eyes.forEach { e -> listOf(e.mirror, e.cursor, e.tilted, e.placed, e.root).forEach { if (it.isValid) transaction.reparent(it, null) } }
            transaction.apply()
            eyes.forEach { e -> listOf(e.mirror, e.cursor, e.tilted, e.placed, e.root).forEach { it.release() } }
        }.onFailure { Log.w(TAG, "mirrored window of display $displayId: not all released: ${it.message}") }
    }

    private fun drawCursor(sc: SurfaceControl) {
        runCatching {
            val surface = Surface(sc)
            val canvas = surface.lockCanvas(null)
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            // An arrow with its tip in the top left corner.
            val end = CURSOR_PX.toFloat()
            val arrow = Path().apply {
                moveTo(1f, 1f)
                lineTo(1f, end * 0.8f)
                lineTo(end * 0.24f, end * 0.6f)
                lineTo(end * 0.58f, end * 0.58f)
                close()
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = Color.WHITE
            canvas.drawPath(arrow, paint)
            paint.color = Color.BLACK
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            canvas.drawPath(arrow, paint)
            surface.unlockCanvasAndPost(canvas)
            surface.release()
        }.onFailure { Log.w(TAG, "mirrored window: no cursor over it: ${it.message}") }
    }

    companion object {
        private const val TAG = "FlipSpaces/Panel"
        /** This test build draws protected apps' windows this way; nothing of it is on main. */
        const val ON = true
        private const val CURSOR_PX = 32
        private val UPRIGHT = MirrorFit.Affine(1f, 0f, 0f, 1f, 0f, 0f)

        /** About a sixth of a degree: less tilt than this is not worth a turned layer, which only the GPU can draw. */
        private const val MIN_LEAN = 0.003f

        /**
         * The arrow starts this far off the spot it points at. Android refuses a touch with another app's layer over it,
         * and a dot right on the spot had 34 of Mike's 35 clicks refused (29 December 2026).
         */
        private const val CURSOR_GAP_PX = 3f
    }
}
