package com.hayeco.flipspaces.core.spatial

import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MirrorFitTest {
    private val projection = Mat4.perspective(28f, 16f / 9f, 0.05f, 100f)
    private val whole = MirrorFit.Viewport(0, 0, 1920, 1080, 1080)
    private val ahead = SpacePanel(1, "Film", "p", "a", 0f, 0f, distanceM = 2f, widthDeg = 30f, heightDeg = 17f)

    private fun corners(f: MirrorFit.Affine, w: Float, h: Float) =
        listOf(f.x(0f, 0f) to f.y(0f, 0f), f.x(w, 0f) to f.y(w, 0f), f.x(0f, h) to f.y(0f, h), f.x(w, h) to f.y(w, h))

    @Test
    fun `a window straight ahead is upright, centred and on its corners`() {
        val f = requireNotNull(MirrorFit.fit(ahead, projection, whole, 1280, 720))
        assertEquals(960f, f.x(640f, 360f), 0.5f)
        assertEquals(540f, f.y(640f, 360f), 0.5f)
        assertTrue("not mirrored or upside down", f.a > 0f && f.d > 0f)
        assertEquals(0f, f.b, 1e-4f)
        assertEquals(0f, f.c, 1e-4f)
        val topLeft = requireNotNull(MirrorFit.project(projection, whole, PanelCurve.point(ahead, -0.5f, 0.5f)))
        assertEquals(topLeft.first, f.x(0f, 0f), 0.5f)
        assertEquals(topLeft.second, f.y(0f, 0f), 0.5f)
    }

    @Test
    fun `turned and tilted, the picture stays within a few pixels of the window`() {
        val head = Quat.axisAngle(Vec3(0f, 0f, 1f), 0.3f) * Quat.axisAngle(Vec3(0f, 1f, 0f), 0.12f)
        val viewProj = projection * Mat4.rotation(head.conjugate())
        val f = requireNotNull(MirrorFit.fit(ahead, viewProj, whole, 1280, 720))
        assertTrue("the tilt is kept", abs(f.b) > 0.01f)
        val want = listOf(-0.5f to 0.5f, 0.5f to 0.5f, -0.5f to -0.5f, 0.5f to -0.5f)
            .map { (x, y) -> requireNotNull(MirrorFit.project(viewProj, whole, PanelCurve.point(ahead, x, y))) }
        corners(f, 1280f, 720f).zip(want).forEach { (got, w) ->
            assertTrue("$got is far from $w", hypot(got.first - w.first, got.second - w.second) < 40f)
        }
    }

    @Test
    fun `the right eye's half is offset by the left's width`() {
        val left = requireNotNull(MirrorFit.fit(ahead, projection, MirrorFit.Viewport(0, 0, 1920, 1080, 1080), 1280, 720))
        val right = requireNotNull(MirrorFit.fit(ahead, projection, MirrorFit.Viewport(1920, 0, 1920, 1080, 1080), 1280, 720))
        assertEquals(1920f, right.tx - left.tx, 0.5f)
    }

    @Test
    fun `upright keeps the size and the middle and drops the tilt`() {
        val head = Quat.axisAngle(Vec3(0f, 0f, 1f), 0.3f)
        val f = requireNotNull(MirrorFit.fit(ahead, projection * Mat4.rotation(head.conjugate()), whole, 1786, 976))
        val level = requireNotNull(MirrorFit.fit(ahead, projection, whole, 1786, 976))
        val up = f.upright(893f, 488f)
        assertEquals(0f, up.b, 0f)
        assertEquals(0f, up.c, 0f)
        assertEquals(level.a, up.a, 0.01f)
        assertEquals(level.d, up.d, 0.01f)
        assertEquals(f.x(893f, 488f), up.x(893f, 488f), 0.5f)
        assertEquals(f.y(893f, 488f), up.y(893f, 488f), 0.5f)
    }

    @Test
    fun `the upright part and the tilt inside it make the whole`() {
        val head = Quat.axisAngle(Vec3(0f, 0f, 1f), 0.2f) * Quat.axisAngle(Vec3(0f, 1f, 0f), 0.1f)
        val f = requireNotNull(MirrorFit.fit(ahead, projection * Mat4.rotation(head.conjugate()), whole, 1786, 976))
        val up = f.upright(893f, 488f)
        val tilt = f.within(up)
        assertEquals(0.2f, tilt.lean, 0.05f)
        for ((x, y) in listOf(0f to 0f, 1786f to 0f, 300f to 900f)) {
            assertEquals(f.x(x, y), up.x(tilt.x(x, y), tilt.y(x, y)), 0.2f)
            assertEquals(f.y(x, y), up.y(tilt.x(x, y), tilt.y(x, y)), 0.2f)
        }
    }

    @Test
    fun `in parts, a window off to one side has its far edge taller, as in the Space`() {
        val big = ahead.copy(widthDeg = 40f, heightDeg = 22.5f)
        val viewProj = projection * Mat4.rotation(Quat.fromYawPitch(-15f, 0f).conjugate())
        val part = MirrorFit.Part(0f, 0f, 1786f, 976f)
        val one = requireNotNull(MirrorFit.fit(big, viewProj, whole, 1786, 976, part))
        val parts = MirrorFit.parts(1786, 976, 8, 3)
        val many = parts.map { requireNotNull(MirrorFit.fit(big, viewProj, whole, 1786, 976, it)) }
        assertTrue("whole ${one.skew}", one.skew > 20f)
        assertTrue("in parts ${many.maxOf { it.skew }}", many.maxOf { it.skew } < 3f)
        assertTrue("the far column is the taller", many[7].affine.d > many[0].affine.d * 1.1f)
        for ((p, f) in parts.zip(many)) {
            val x = (p.left + p.right) / 2f
            val y = (p.top + p.bottom) / 2f
            val true_ = requireNotNull(MirrorFit.project(viewProj, whole, PanelCurve.point(big, x / 1786f - 0.5f, 0.5f - y / 976f)))
            assertTrue(hypot(true_.first - f.affine.x(x, y), true_.second - f.affine.y(x, y)) < 2f)
        }
    }

    @Test
    fun `a window is cut into only as many parts as its view needs`() {
        val big = ahead.copy(widthDeg = 40f, heightDeg = 22.5f, curve = 0f)
        val part = MirrorFit.Part(0f, 0f, 1786f, 976f)
        val now = MirrorFit.GRIDS.last()
        val sizes = listOf(0f, -4f, -8f, -15f).map { yaw ->
            val viewProj = projection * Mat4.rotation(Quat.fromYawPitch(yaw, 0f).conjugate())
            val g = MirrorFit.grid(MirrorFit.fit(big, viewProj, whole, 1786, 976, part), MirrorFit.GRIDS.first())
            val fits = MirrorFit.parts(1786, 976, g.columns, g.rows).map { requireNotNull(MirrorFit.fit(big, viewProj, whole, 1786, 976, it)) }
            if (g != MirrorFit.GRIDS.last()) assertTrue("$yaw: ${fits.maxOf { it.skew }}", fits.maxOf { it.skew } < 3.5f)
            g.size
        }
        println("parts at 0, 4, 8, 15 degrees: $sizes")
        assertEquals(1, sizes[0])
        assertEquals(sizes.sorted(), sizes)
        assertTrue("$sizes", sizes[1] <= 6)
        assertEquals(now, MirrorFit.grid(null, now))
    }

    @Test
    fun `the parts don't switch to and fro on the limit`() {
        val a = MirrorFit.Affine(1f, 0f, 0f, 1f, 0f, 0f)
        val one = MirrorFit.GRIDS[0]
        val two = MirrorFit.grid(MirrorFit.Fit(a, 2.6f), one)
        assertEquals(2, two.size)
        assertEquals(two, MirrorFit.grid(MirrorFit.Fit(a, 2.4f), two))
        assertEquals(one, MirrorFit.grid(MirrorFit.Fit(a, 1.6f), two))
    }

    @Test
    fun `parts cover the picture once`() {
        val parts = MirrorFit.parts(1786, 976, 8, 3)
        assertEquals(24, parts.size)
        assertEquals(1786f * 976f, parts.sumOf { ((it.right - it.left) * (it.bottom - it.top)).toDouble() }.toFloat(), 1f)
        assertEquals(1, parts.count { it.holds(1000f, 500f) })
    }

    @Test
    fun `straight ahead there is nothing to cut up for`() {
        val f = requireNotNull(MirrorFit.fit(ahead, projection, whole, 1786, 976, MirrorFit.Part(0f, 0f, 1786f, 976f)))
        assertTrue(f.skew < 0.1f)
    }

    @Test
    fun `an eye holds only its own half`() {
        val right = MirrorFit.Viewport(1920, 0, 1920, 1080, 1080)
        assertTrue(right.holds(1920f, 0f) && right.holds(3839f, 1079f))
        assertTrue(!right.holds(1919f, 500f) && !right.holds(2000f, 1080f))
    }

    @Test
    fun `behind the head there is nothing to draw`() {
        assertNull(MirrorFit.fit(ahead.copy(yawDeg = 180f), projection, whole, 1280, 720))
    }
}
