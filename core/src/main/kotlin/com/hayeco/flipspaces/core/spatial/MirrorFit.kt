package com.hayeco.flipspaces.core.spatial

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Test build (protected video in a window): where a window's picture goes when Android's compositor draws it instead of
 * the Space's own renderer. A compositor layer can be moved, scaled, turned and sheared but not given perspective, so the
 * window's four corners as the eye sees them become the nearest parallelogram.
 */
object MirrorFit {
    /** A layer's transform: x' = a x + b y + tx, y' = c x + d y + ty, in the surface's pixels, y down. */
    data class Affine(val a: Float, val b: Float, val c: Float, val d: Float, val tx: Float, val ty: Float) {
        fun x(px: Float, py: Float): Float = a * px + b * py + tx
        fun y(px: Float, py: Float): Float = c * px + d * py + ty

        /** What comes first when this is [outer] after it: this = outer(inner(p)). [outer] is upright. */
        fun within(outer: Affine): Affine = Affine(
            a / outer.a, b / outer.a, c / outer.d, d / outer.d, (tx - outer.tx) / outer.a, (ty - outer.ty) / outer.d,
        )

        /** How far from upright, as the larger of its two off-axis shares; about the tilt in radians. */
        val lean: Float get() = maxOf(abs(b), abs(c))

        /**
         * The same size about the same middle with no tilt or shear, for a picture of [widthPx] by [heightPx]. Android
         * throws away an app's transform that isn't upright (it stayed at full size on Mike's Flip 7, 29 December 2026).
         */
        fun upright(widthPx: Int, heightPx: Int): Affine {
            val sx = hypot(a, c)
            val sy = hypot(b, d)
            val midX = x(widthPx / 2f, heightPx / 2f)
            val midY = y(widthPx / 2f, heightPx / 2f)
            return Affine(sx, 0f, 0f, sy, midX - sx * widthPx / 2f, midY - sy * heightPx / 2f)
        }
    }

    /** The part of the surface one eye draws in, as GL counts it: [y] is up from the surface's bottom edge. */
    data class Viewport(val x: Int, val y: Int, val width: Int, val height: Int, val surfaceHeight: Int) {
        /** Whether a point in the surface's pixels, y down, is in this eye's part. */
        fun holds(px: Float, py: Float): Boolean {
            val top = surfaceHeight - y - height
            return px >= x && px < x + width && py >= top && py < top + height
        }
    }

    /** [point] on the surface in pixels, y down, or null when it is behind the eye. */
    fun project(viewProj: Mat4, v: Viewport, point: Vec3): Pair<Float, Float>? {
        val p = viewProj.transform(point)
        if (p[3] <= 1e-4f) return null
        return Pair(
            v.x + (p[0] / p[3] + 1f) / 2f * v.width,
            v.surfaceHeight - (v.y + (p[1] / p[3] + 1f) / 2f * v.height),
        )
    }

    /** The transform that puts a [widthPx] by [heightPx] picture on [panel], or null when a corner is behind the eye. */
    fun fit(panel: SpacePanel, viewProj: Mat4, v: Viewport, widthPx: Int, heightPx: Int): Affine? {
        if (widthPx <= 0 || heightPx <= 0) return null
        val tl = project(viewProj, v, PanelCurve.point(panel, -0.5f, 0.5f)) ?: return null
        val tr = project(viewProj, v, PanelCurve.point(panel, 0.5f, 0.5f)) ?: return null
        val bl = project(viewProj, v, PanelCurve.point(panel, -0.5f, -0.5f)) ?: return null
        val br = project(viewProj, v, PanelCurve.point(panel, 0.5f, -0.5f)) ?: return null
        // The picture's two edges as the mean of the window's opposite sides, about the mean of its corners.
        val acrossX = (tr.first - tl.first + br.first - bl.first) / 2f
        val acrossY = (tr.second - tl.second + br.second - bl.second) / 2f
        val downX = (bl.first - tl.first + br.first - tr.first) / 2f
        val downY = (bl.second - tl.second + br.second - tr.second) / 2f
        val midX = (tl.first + tr.first + bl.first + br.first) / 4f
        val midY = (tl.second + tr.second + bl.second + br.second) / 4f
        return Affine(
            a = acrossX / widthPx, b = downX / heightPx, c = acrossY / widthPx, d = downY / heightPx,
            tx = midX - (acrossX + downX) / 2f, ty = midY - (acrossY + downY) / 2f,
        )
    }
}
