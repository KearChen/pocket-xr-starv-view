package com.hayeco.flipspaces.core.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** StarV View display controls in the glasses-side Control Center: layout, height and presses. */
class StarVDisplayControlTest {
    private val viewW = 44.8f
    private val viewH = 26.1f

    @Test
    fun theStarVRowFitsInTheViewAndDoesNotChangeTheDefaultCard() {
        val c = ControlCenter()
        val plain = ControlCenterLayout.layout(ControlCenterState(windows = 2, presets = listOf("A", "B", "C")))
        assertFalse(plain.zones.any { it.item is ControlItem.StarVBrightnessBar || it.item is ControlItem.StarVColorMode })
        val starv = ControlCenterLayout.layout(
            ControlCenterState(
                windows = 2,
                presets = listOf("A", "B", "C"),
                starv = true,
                starvBrightness = 5,
                starvColorMode = 0,
            )
        )
        assertNotNull(starv.displayStrip)
        assertNotNull(starv.brightnessBar)
        assertTrue("tallest ${c.heightDeg(starv)}", c.heightDeg(starv) <= viewH - 6f)
        assertTrue(ControlCenter.WIDTH_DEG <= viewW - 4f)
        for (i in starv.zones.indices) for (j in i + 1 until starv.zones.size) {
            val a = starv.zones[i]
            val b = starv.zones[j]
            assertFalse("${a.item} and ${b.item} overlap", a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom)
        }
        for (z in starv.zones) {
            assertTrue("${z.item} inside", z.left >= 0f && z.right <= ControlCenterLayout.WIDTH_PX && z.top >= 0f && z.bottom <= starv.heightPx)
        }
    }

    @Test
    fun brightnessBarMapsToTenSteps() {
        val bar = floatArrayOf(100f, 0f, 1000f, 60f)
        assertEquals(1, ControlCenterLayout.brightnessAt(100f, bar))
        assertEquals(1, ControlCenterLayout.brightnessAt(50f, bar))
        assertEquals(10, ControlCenterLayout.brightnessAt(1000f, bar))
        assertEquals(10, ControlCenterLayout.brightnessAt(1200f, bar))
        assertEquals(6, ControlCenterLayout.brightnessAt(550f, bar))
    }

    @Test
    fun pressesReturnBrightnessAndColourActions() {
        val c = ControlCenter()
        c.open(0f, 0f, 0L)
        val state = ControlCenterState(starv = true, starvBrightness = 5, starvColorMode = 0)
        val l = ControlCenterLayout.layout(state)
        fun pressAt(x: Float, item: ControlItem): ControlCenterAction {
            val z = l.zones.first { it.item == item }
            val h = c.heightDeg(l)
            val yaw = c.yaw + ((x / ControlCenterLayout.WIDTH_PX) - 0.5f) * ControlCenter.WIDTH_DEG
            val pitch = c.pitch + (0.5f - ((z.top + z.bottom) / 2f) / l.heightPx) * h
            return c.press(Ray(Vec3.ZERO, Vec3.direction(yaw, pitch)), l)
        }
        fun press(item: ControlItem): ControlCenterAction {
            val z = l.zones.first { it.item == item }
            return pressAt((z.left + z.right) / 2f, item)
        }
        assertEquals(ControlCenterAction.StarVBrightness(4), press(ControlItem.StarVBrightnessDown(5)))
        assertEquals(ControlCenterAction.StarVBrightness(6), press(ControlItem.StarVBrightnessUp(5)))
        assertEquals(ControlCenterAction.StarVCycleColorMode, press(ControlItem.StarVColorMode))
        val bar = l.brightnessBar!!
        assertEquals(ControlCenterAction.StarVBrightness(1), pressAt(bar[0] + 1f, ControlItem.StarVBrightnessBar(5)))
        assertEquals(ControlCenterAction.StarVBrightness(10), pressAt(bar[2] - 1f, ControlItem.StarVBrightnessBar(5)))

        val low = ControlCenterLayout.layout(state.copy(starvBrightness = 1))
        assertFalse(low.zones.first { it.item is ControlItem.StarVBrightnessDown }.enabled)
        val high = ControlCenterLayout.layout(state.copy(starvBrightness = 10))
        assertFalse(high.zones.first { it.item is ControlItem.StarVBrightnessUp }.enabled)
    }

    @Test
    fun spaceViewMapsToTheGlassesFirmware2D3DState() {
        assertEquals(StarVViewProtocol.THREE_D, StarVViewProtocol.twoDThreeDFor(GlassesView.SBS_3D))
        assertEquals(StarVViewProtocol.TWO_D, StarVViewProtocol.twoDThreeDFor(GlassesView.FLAT_2D))
    }
}