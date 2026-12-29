package com.hayeco.flipspaces.core.spatial

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixed screen mode: no head tracking at all, windows locked in front; offered as a fourth tracking mode. */
class FixedModeTest {
    @After
    fun tearDown() {
        SixDof.live = false
    }

    @Test
    fun followedByStoredNameAndAlwaysAvailable() {
        assertTrue(FollowMode.FIXED.available)
        assertEquals(FollowMode.FIXED, FollowDefault.of("FIXED", 0x1301))
        assertEquals("FIXED", FollowMode.FIXED.inUse.name)
    }

    @Test
    fun fixedIgnoresTheHeadPoseEvenWhenOneArrives() {
        val v = FollowView().apply { mode = FollowMode.FIXED }
        val turned = Quat.fromYawPitch(35f, 5f)
        repeat(60) { i -> v.update(turned, i * 16L) }
        assertNull(v.relative(turned))
        assertNull(v.relative(null))
        // Leaving Fixed restores normal head-tracked drawing.
        v.mode = FollowMode.BODY_ANCHOR
        assertEquals(turned, v.relative(turned))
    }

    @Test
    fun controlCenterOffersFourSeparateTrackingSegmentsAndPressSelectsFixed() {
        val c = ControlCenter()
        c.open(0f, 0f, 0L)
        val s = ControlCenterState(follow = FollowMode.BODY_ANCHOR)
        val l = ControlCenterLayout.layout(s)
        val zones = l.zones.filter { (it.item as? ControlItem.Follow) != null }
        assertEquals(4, zones.size)
        // The four tracking segments sit side by side in enum order, sharing edges without overlapping.
        assertEquals(listOf("SMOOTH_FOLLOW", "BODY_ANCHOR", "FIXED", "SPACE_LOCKED"), zones.map { (it.item as ControlItem.Follow).mode.name })
        for (i in 0 until zones.size - 1) {
            assertTrue(zones[i].right <= zones[i + 1].left + 0.01f)
        }
        val fixed = zones.first { it.item == ControlItem.Follow(FollowMode.FIXED) }
        assertTrue(fixed.enabled)
        val x = (fixed.left + fixed.right) / 2f
        val y = (fixed.top + fixed.bottom) / 2f
        val h = c.heightDeg(l)
        val yaw = c.yaw + (x / ControlCenterLayout.WIDTH_PX - 0.5f) * ControlCenter.WIDTH_DEG
        val pitch = c.pitch + (0.5f - y / l.heightPx) * h
        val ray = Ray(Vec3.ZERO, Vec3.direction(yaw, pitch))
        assertEquals(ControlCenterAction.SetFollow(FollowMode.FIXED), c.press(ray, l))
        assertTrue(c.isOpen)
    }

    @Test
    fun verdictSaysFixedIsIntentionallyUntracked() {
        val line = TrackingVerdict.of(FollowMode.FIXED, HeadTrackingStatus.Off, 0.0, null)
        assertTrue(line.startsWith("ok: Fixed"))
        assertTrue(line.contains("not read"))
    }

    @Test
    fun glassesCheckPointsAtFixedInsteadOfSmoothFollow() {
        val turn = GlassesCheck.Turn(20f, 20f)
        val res = GlassesCheck.result(SetupFamily.ONE_SERIES, SetupHost.PHONE, turn, GlassesCheck.Answers(false, GlassesCheck.Moved.STUCK), FollowMode.FIXED)!!
        assertEquals(GlassesCheck.Fix.POCKET_FIXED, res.fix)
        assertFalse(res.passed)
        assertTrue(res.text.contains("Fixed"))
    }
}