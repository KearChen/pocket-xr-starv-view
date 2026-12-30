package com.hayeco.flipspaces.core.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilmBesideTest {
    @Test
    fun theFilmAndOneWindowAreInViewTogether() {
        val box = FilmBeside.box(3840, 1080)
        assertEquals(FilmBeside.Box(1760, 270, 2720, 810), box)
        // The view, centred on the canvas, runs from 1120 to 2720.
        assertEquals(1920 + FilmBeside.VIEW_W / 2, box.right)
        val (yaw, wide) = FilmBeside.left(0f, 100f, 3840, 1)
        val leftOfView = -kotlin.math.atan(800f / 1920f * kotlin.math.tan(50f * DEG)) / DEG
        assertTrue(yaw - wide / 2f >= leftOfView - 0.01f)
    }

    @Test
    fun theFilmGrowsToTheRightAndStaysOnTheCanvas() {
        var size = 0
        var last = FilmBeside.box(3840, 1080, size)
        repeat(FilmBeside.sizes.size - 1) {
            size = FilmBeside.next(size, bigger = true)
            val box = FilmBeside.box(3840, 1080, size)
            assertEquals(last.left, box.left)
            assertTrue(box.width > last.width)
            assertTrue(box.right <= 3840 && box.top >= 0 && box.bottom <= 1080)
            last = box
        }
        assertEquals(size, FilmBeside.next(size, bigger = true))
        assertEquals(0, FilmBeside.next(0, bigger = false))
    }

    @Test
    fun theSpacesWindowsKeepLeftOfTheFilm() {
        val filmLeft = kotlin.math.atan((2f * 1760 / 3840 - 1f) * kotlin.math.tan(50f * DEG)) / DEG
        for (count in 1..6) {
            val (yaw, wide) = FilmBeside.left(10f, 100f, 3840, count)
            assertEquals(10f + filmLeft, yaw + wide / 2f, 0.01f)
            assertTrue(yaw - wide / 2f >= 10f - 50.01f)
        }
        val (yaw, wide) = FilmBeside.left(10f, 100f, 3840, 1)
        val p = SteadyArrange.arrange(SpaceLayout().add("A", "a.b", "a.b.C")!!.first, yaw, 0f, wide, 36f).panels.single()
        assertTrue(p.yawDeg + p.widthDeg / 2f <= 10f + filmLeft)
        assertTrue(FilmBeside.launcherYaw(0f, 100f, 3840) in -30f..-25f)
    }

    @Test
    fun aTasksBoundsAreReadFromItsConfiguration() {
        val text = "{1.0 ?mcc?mnc w1920dp h1024dp 160dpi winConfig={ mBounds=Rect(960, 0 - 2880, 1024) mAppBounds=Rect(0, 0 - 1, 1) mMaxBounds=Rect(0, 0 - 3840, 1080) mWindowingMode=freeform}}"
        assertEquals("960, 0 - 2880, 1024", FilmBeside.boundsIn(text))
        assertEquals(null, FilmBeside.boundsIn(null))
    }

    @Test
    fun whereAnAppIsDrawnIsReadFromSurfaceFlinger() {
        val dump = " other/a.B#1\n   rel 0 | x\n com.film/a.Player#12\n   rel   1 |  DEVICE |  1760 270 2720 810\n"
        assertEquals(listOf("com.film/a.Player#12: rel 1 | DEVICE | 1760 270 2720 810"), SurfaceFlingerLayers.rows(dump, "com.film"))
    }

    @Test
    fun fillScreenIsTheViewInTheMiddle() {
        assertEquals(FilmBeside.Box(1120, 90, 2720, 990), FilmBeside.filled(3840, 1080))
        assertEquals(FilmBeside.Box(160, 90, 1760, 990), FilmBeside.filled(1920, 1080))
    }

    @Test
    fun theFilmSlidesWithTheWindowsBesideIt() {
        assertEquals(0f, FilmBeside.slide(1760, 0f, 3840, 100f), 0.01f)
        // The view turned right: everything on the canvas moves left; turned to the app's own middle, that is in the middle.
        val box = FilmBeside.box(3840, 1080)
        val (middle, wide) = FilmBeside.angles(box, 3840, 100f)
        assertTrue(middle > 0f && wide > 0f)
        assertTrue(FilmBeside.slide(box.left, 10f, 3840, 100f) < -200f)
        assertTrue(FilmBeside.slide(box.left, -10f, 3840, 100f) > 200f)
        // The windows' right edge and the app's left edge stay together.
        val (yaw, w) = FilmBeside.left(0f, 100f, 3840, 2)
        val edge = yaw + w / 2f - 20f
        val px = 1920f * (1f + kotlin.math.tan(edge * DEG) / kotlin.math.tan(50f * DEG))
        assertEquals(px, box.left + FilmBeside.slide(box.left, 20f, 3840, 100f), 1f)
        assertTrue(FilmBeside.slide(box.left, 170f, 3840, 100f).isFinite())
    }
}
