package com.hayeco.flipspaces.core.spatial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationHudTest {
    private fun note(key: String, posted: Long = 1_000L, text: String = "hello") =
        NoteRow(key, "Messages", "com.example.messages", "Sam", text, posted, true)

    @Test
    fun trackerPrimesThenOnlyAlertsFreshRows() {
        val tracker = NotificationAlertTracker()
        val old = note("old", 10L)
        assertTrue(tracker.newlyPosted(listOf(old)).isEmpty())
        // An in-place update of the same notification is not new.
        assertTrue(tracker.newlyPosted(listOf(old.copy(text = "edited"))).isEmpty())
        val fresh = note("new", 20L)
        assertEquals(listOf(fresh), tracker.newlyPosted(listOf(fresh, old)).filter { it.key == "new" })
        // Repeat snapshots do not re-alert.
        assertTrue(tracker.newlyPosted(listOf(fresh, old)).isEmpty())
    }

    @Test
    fun trackerHandlesRemovedAndReposted() {
        val tracker = NotificationAlertTracker()
        val first = note("chat", 100L)
        tracker.newlyPosted(listOf(first))
        // Cleared, then posted again with a fresh post time: new again.
        tracker.newlyPosted(emptyList())
        val repost = note("chat", 200L)
        assertEquals(listOf(repost), tracker.newlyPosted(listOf(repost)))
        // Listener reconnect resurfacing the same active post: quiet.
        tracker.newlyPosted(listOf(repost))
        tracker.newlyPosted(emptyList())
        assertTrue(tracker.newlyPosted(listOf(repost)).isEmpty())
        // A genuinely new notification after the reconnect still alerts.
        val reconnect = note("other", 300L)
        assertEquals(listOf(reconnect), tracker.newlyPosted(listOf(repost, reconnect)))
    }

    @Test
    fun resetMakesTheNextSnapshotPrimeInsteadOfPoppingEverything() {
        val tracker = NotificationAlertTracker()
        assertTrue(tracker.newlyPosted(emptyList()).isEmpty()) // listener not connected yet: no rows
        tracker.reset() // listener went off; the reconnect snapshot follows
        val active = listOf(note("a", 10L), note("b", 20L))
        assertTrue("active notifications on reconnect must not pop", tracker.newlyPosted(active).isEmpty())
        val fresh = note("c", 30L)
        assertEquals(listOf(fresh), tracker.newlyPosted(active + fresh))
    }

    @Test
    fun hudShowsInOrderWithFadeAndQueueCap() {
        val hud = NotificationHud(durationMs = 4_000L, enterMs = 200L, exitMs = 400L, maxQueued = 2)
        hud.offer(note("a"))
        hud.offer(note("b"))
        hud.offer(note("c"))
        hud.offer(note("d"))
        assertEquals(2, hud.pendingCount()) // waiting queue capped at 2; the overflow notes are dropped

        val start = hud.update(1_000L)!!
        assertEquals("a", start.note.key)
        assertEquals(0f, start.alpha, 0.001f)
        assertEquals(1, start.queued)

        val mid = hud.update(1_100L)!!
        assertEquals("a", mid.note.key)
        assertEquals(0.5f, mid.alpha, 0.01f)
        assertTrue(mid.appear > 0f)

        val full = hud.update(1_400L)!!
        assertEquals(1f, full.alpha, 0.001f)

        // Still the same note just before its time is up.
        assertEquals("a", hud.update(4_999L)!!.note.key)
        // Expiry promotes the next waiting note.
        val next = hud.update(5_000L)!!
        assertEquals("b", next.note.key)
        assertEquals(0, next.queued)
        // Dismiss removes it at once; nothing is left to show.
        hud.dismissCurrent()
        assertNull(hud.update(5_100L))
        assertNull(hud.update(9_100L))

        // A removed phone notification withdraws its showing banner or queued entry.
        hud.offer(note("x"))
        hud.offer(note("y"))
        hud.update(20_000L)
        hud.withdraw("y")
        assertEquals(1, hud.pendingCount())
        hud.withdraw("x")
        assertNull(hud.update(20_100L))
        assertEquals(0, hud.pendingCount())
    }

    @Test
    fun hudRefreshesShowingNoteWithoutResettingTimer() {
        val hud = NotificationHud(durationMs = 4_000L, enterMs = 200L, exitMs = 400L)
        hud.offer(note("a", text = "first"))
        hud.update(0L)
        hud.offer(note("a", text = "second"))
        val f = hud.update(500L)!!
        assertEquals("second", f.note.text)
        assertEquals(500L, f.elapsedMs)
    }

    @Test
    fun panelHitTestMatchesHudBoundsAndCloseStrip() {
        val panel = NotificationHudLayout.panel()
        val centreRay = Ray(Vec3.ZERO, panel.centreDir)
        val centre = PanelHitTester.hit(centreRay, panel)
        assertNotNull(centre)
        assertEquals(PanelZone.BODY, centre!!.zone)
        assertEquals(0.5f, centre.u, 0.01f)
        assertEquals(0.5f, centre.v, 0.01f)
        assertTrue(centre.u < NotificationHudLayout.CLOSE_U)

        // 25 degrees to the right is well outside the 32-degree-wide card (even past its grab band).
        assertNull(PanelHitTester.hit(Ray(Vec3.ZERO, Vec3.direction(25f, NotificationHudLayout.PITCH_DEG)), panel))
        // 8 degrees down from its centre is outside the 9-degree-tall card.
        assertNull(PanelHitTester.hit(Ray(Vec3.ZERO, Vec3.direction(0f, NotificationHudLayout.PITCH_DEG - 8f)), panel))

        // A ray near the right edge lands in the close strip.
        val closePoint = panel.centre + panel.right * (panel.widthM * (0.93f - 0.5f))
        val closeHit = PanelHitTester.hit(Ray(Vec3.ZERO, closePoint.normalized()), panel)
        assertNotNull(closeHit)
        assertTrue(closeHit!!.u > NotificationHudLayout.CLOSE_U)
        assertFalse(closeHit.u > 1.02f)
    }
}