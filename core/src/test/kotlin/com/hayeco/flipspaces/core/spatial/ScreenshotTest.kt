package com.hayeco.flipspaces.core.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unreleased: the Control Center's Screenshot button (a PNG of the Space to the phone's gallery). */
class ScreenshotControlTest {
    @Test
    fun theButtonSitsLeftOfTheKeyboardInEveryLayout() {
        for (offered in listOf(false, true)) {
            val l = ControlCenterLayout.layout(ControlCenterState(windows = 4, phoneScreenOffOffered = offered))
            val shot = l.zones.first { it.item == ControlItem.Screenshot }
            val keyboard = l.zones.first { it.item == ControlItem.Keyboard }
            assertEquals(ControlCenterLayout.TITLE_H, shot.bottom - shot.top, 0.01f)
            assertEquals(ControlCenterLayout.TITLE_H, shot.right - shot.left, 0.01f)
            assertTrue("inside the card", shot.left >= 0f && shot.right <= ControlCenterLayout.WIDTH_PX && shot.top >= 0f && shot.bottom <= l.heightPx)
            assertTrue("left of the keyboard, no overlap", shot.right <= keyboard.left)
            if (offered) {
                val phoneOff = l.zones.first { it.item == ControlItem.PhoneScreenOff }
                assertTrue("right of Screen off, no overlap", phoneOff.right <= shot.left)
            }
        }
    }

    @Test
    fun aPressClosesTheCardAndAsksForAScreenshot() {
        val c = ControlCenter()
        c.open(0f, 0f, 0L)
        val l = ControlCenterLayout.layout(ControlCenterState(windows = 4, phoneScreenOffOffered = true))
        val z = l.zones.first { it.item == ControlItem.Screenshot }
        val x = (z.left + z.right) / 2f
        val y = (z.top + z.bottom) / 2f
        val yaw = c.yaw + (x / ControlCenterLayout.WIDTH_PX - 0.5f) * ControlCenter.WIDTH_DEG
        val pitch = (0.5f - y / l.heightPx) * c.heightDeg(l)
        assertEquals(ControlCenterAction.TakeScreenshot, c.press(Ray(Vec3.ZERO, Vec3.direction(yaw, pitch)), l))
        assertFalse("the card closes so it is not in the picture", c.isOpen)
    }
}
