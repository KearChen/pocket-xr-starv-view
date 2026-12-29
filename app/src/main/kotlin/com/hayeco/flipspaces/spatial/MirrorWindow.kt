package com.hayeco.flipspaces.spatial

import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.Rect
import android.os.Build
import android.util.Log
import android.view.Surface
import android.view.SurfaceControl
import com.hayeco.flipspaces.core.spatial.MirrorFit
import java.lang.reflect.Method

/**
 * Test build (Mike: protected video should play in the Space): one app window drawn by Android's compositor instead of
 * by the Space. The panel service asks the window manager for a live layer of the window's display
 * ([IPanelHost.mirrorDisplay]); it goes over the Space's own surface on the glasses and is moved with the head. Pocket XR
 * never gets its pixels: Android decides what may show there, as it does for the app's own window, and a screenshot or
 * recording still gets black. One layer an eye. Render thread only.
 */
internal class MirrorWindow(val displayId: Int, private val parent: SurfaceControl, layers: List<SurfaceControl>) {
    /** One eye: [root] is cropped to the eye's part of the surface, [placed] holds the transform, [cursor] is over it. */
    private class Eye(val root: SurfaceControl, val placed: SurfaceControl, val mirror: SurfaceControl, val cursor: SurfaceControl)

    private val transaction = SurfaceControl.Transaction()
    private var shown = false
    private val eyes: List<Eye> = layers.mapIndexed { i, mirror ->
        val root = layer("eye $i", parent)
        val placed = layer("window $i", root)
        val cursor = SurfaceControl.Builder().setName("Pocket XR cursor $i").setParent(root)
            .setBufferSize(CURSOR_PX, CURSOR_PX).setFormat(PixelFormat.TRANSLUCENT).build()
        drawCursor(cursor)
        transaction.setLayer(root, 1).setLayer(placed, 0).setLayer(cursor, 1)
            .reparent(mirror, placed).setVisibility(mirror, true).setVisibility(placed, true)
        Eye(root, placed, mirror, cursor)
    }

    val eyeCount: Int get() = eyes.size

    init {
        transaction.apply()
    }

    fun on(surface: SurfaceControl): Boolean = parent === surface && parent.isValid

    private fun layer(name: String, parent: SurfaceControl) = SurfaceControl.Builder().setName("Pocket XR mirrored $name").setParent(parent).build()

    /** What eye [i] shows, for the next [apply]; [fit] null hides it. [cursorAt] is in the window's display pixels. */
    fun place(i: Int, fit: MirrorFit.Affine?, v: MirrorFit.Viewport, alpha: Float, cursorAt: Pair<Float, Float>?) {
        val e = eyes.getOrNull(i) ?: return
        transaction.setVisibility(e.root, fit != null)
        if (fit == null) return
        val top = v.surfaceHeight - v.y - v.height
        if (Build.VERSION.SDK_INT >= 33) transaction.setCrop(e.root, Rect(v.x, top, v.x + v.width, top + v.height))
        // setMatrix takes (dsdx, dtdx, dtdy, dsdy), which is x's share of x, x's share of y, y's of x, y's of y.
        MATRIX?.invoke(transaction, e.placed, fit.a, fit.c, fit.b, fit.d) ?: transaction.setScale(e.placed, fit.a, fit.d)
        transaction.setPosition(e.placed, fit.tx, fit.ty)
        transaction.setAlpha(e.placed, alpha.coerceIn(0f, 1f))
        transaction.setVisibility(e.cursor, cursorAt != null)
        cursorAt?.let { (x, y) -> transaction.setPosition(e.cursor, fit.x(x, y) - CURSOR_PX / 2f, fit.y(x, y) - CURSOR_PX / 2f) }
        shown = true
    }

    /** Sends what [place] set, for the same refresh as the Space's own frame where Android can be told it (15 and later). */
    fun apply(presentNs: Long) {
        if (Build.VERSION.SDK_INT >= 35 && presentNs > 0L) transaction.setDesiredPresentTimeNanos(presentNs)
        transaction.apply()
    }

    fun hide() {
        if (!shown) return
        shown = false
        eyes.forEach { transaction.setVisibility(it.root, false) }
        transaction.apply()
    }

    fun release() {
        runCatching {
            eyes.forEach { e -> listOf(e.mirror, e.cursor, e.placed, e.root).forEach { if (it.isValid) transaction.reparent(it, null) } }
            transaction.apply()
            eyes.forEach { e -> listOf(e.mirror, e.cursor, e.placed, e.root).forEach { it.release() } }
        }.onFailure { Log.w(TAG, "mirrored window of display $displayId: not all released: ${it.message}") }
    }

    private fun drawCursor(sc: SurfaceControl) {
        runCatching {
            val surface = Surface(sc)
            val canvas = surface.lockCanvas(null)
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val mid = CURSOR_PX / 2f
            paint.color = 0xB0000000.toInt()
            canvas.drawCircle(mid, mid, mid - 1f, paint)
            paint.color = Color.WHITE
            canvas.drawCircle(mid, mid, mid - 5f, paint)
            surface.unlockCanvasAndPost(canvas)
            surface.release()
        }.onFailure { Log.w(TAG, "mirrored window: no cursor over it: ${it.message}") }
    }

    companion object {
        private const val TAG = "FlipSpaces/Panel"
        /** This test build draws protected apps' windows this way; nothing of it is on main. */
        const val ON = true
        private const val CURSOR_PX = 24

        /** Transaction.setMatrix, which apps may call but the SDK leaves out; without it a tilted head gets an upright window. */
        private val MATRIX: Method? = runCatching {
            val f = Float::class.javaPrimitiveType
            SurfaceControl.Transaction::class.java.getMethod("setMatrix", SurfaceControl::class.java, f, f, f, f)
        }.onFailure { Log.w(TAG, "mirrored window: no setMatrix here, so it can't tilt: ${it.message}") }.getOrNull()
    }
}
