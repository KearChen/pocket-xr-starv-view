package com.hayeco.flipspaces.core.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unreleased: the Control Center's Screen off pill (phone panel dark while the Space stays up on the glasses). */
class PhoneScreenOffControlTest {
    @Test
    fun thePillIsOnlyOfferedWhenTheSpaceRunsOffThePhone() {
        val onPhone = ControlCenterLayout.layout(ControlCenterState(windows = 2))
        assertTrue(onPhone.zones.none { it.item == ControlItem.PhoneScreenOff })
        val onGlasses = ControlCenterLayout.layout(ControlCenterState(windows = 2, phoneScreenOffOffered = true))
        val pill = onGlasses.zones.first { it.item == ControlItem.PhoneScreenOff }
        val keyboard = onGlasses.zones.first { it.item == ControlItem.Keyboard }
        assertTrue("inside the card", pill.left >= 0f && pill.right <= ControlCenterLayout.WIDTH_PX && pill.top >= 0f && pill.bottom <= onGlasses.heightPx)
        assertTrue("left of the keyboard, no overlap", pill.right <= keyboard.left)
        assertEquals(ControlCenterLayout.TITLE_H, pill.bottom - pill.top, 0.01f)
        assertEquals(ControlCenterLayout.PHONE_OFF_W, pill.right - pill.left, 0.01f)
    }

    @Test
    fun aPressAsksToToggleThePhonePanel() {
        val c = ControlCenter()
        c.open(0f, 0f, 0L)
        for (off in listOf(false, true)) {
            val s = ControlCenterState(windows = 2, phoneScreenOffOffered = true, phoneScreenOff = off)
            val l = ControlCenterLayout.layout(s)
            val z = l.zones.first { it.item == ControlItem.PhoneScreenOff }
            val x = (z.left + z.right) / 2f
            val y = (z.top + z.bottom) / 2f
            val yaw = c.yaw + (x / ControlCenterLayout.WIDTH_PX - 0.5f) * ControlCenter.WIDTH_DEG
            val pitch = (0.5f - y / l.heightPx) * c.heightDeg(l)
            assertEquals(ControlCenterAction.TogglePhoneScreenOff, c.press(Ray(Vec3.ZERO, Vec3.direction(yaw, pitch)), l))
            assertTrue("the card stays open for another press", c.isOpen)
            c.open(0f, 0f, 0L)
        }
        assertFalse(ControlCenterLayout.layout(ControlCenterState(windows = 2)).zones.any { it.item == ControlItem.PhoneScreenOff })
    }
}
