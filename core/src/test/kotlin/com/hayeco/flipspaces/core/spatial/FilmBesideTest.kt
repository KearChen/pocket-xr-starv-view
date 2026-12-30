package com.hayeco.flipspaces.core.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilmBesideTest {
    @Test
    fun theFilmHasTheRightHalfInFullHd() {
        assertEquals(FilmBeside.Box(1920, 0, 3840, 1080), FilmBeside.box(3840, 1080))
    }

    @Test
    fun theSpacesWindowsKeepToTheLeftHalf() {
        val (yaw, wide) = FilmBeside.left(10f, 80f)
        assertEquals(-10f, yaw, 0.001f)
        assertEquals(40f, wide, 0.001f)
        val p = SteadyArrange.arrange(SpaceLayout().add("A", "a.b", "a.b.C")!!.first, yaw, 0f, wide, 26f).panels.single()
        assertTrue(p.yawDeg + p.widthDeg / 2f <= 10f && p.yawDeg - p.widthDeg / 2f >= -30f)
    }
}
