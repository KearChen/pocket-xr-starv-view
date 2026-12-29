package com.hayeco.flipspaces.spatial

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.hayeco.flipspaces.core.spatial.HeadTrackingStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Fixed screen mode: [HeadTracker.setFixedMode] stops the reader at once, keeps it stopped across acquire calls (the
 * Space starting in Fixed does not read the glasses), and resumes when the mode is left without changing Settings.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FixedModeHeadTrackerTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        HeadTracker.stopForExit()
        SpaceStore(app).headTracking = true
    }

    @Test
    fun fixedStopsTheReaderAndAcquireDoesNotRestartIt() {
        HeadTracker.acquire(app)
        val worker = HeadTracker.worker
        assertNotNull("head tracking did not start", worker)
        assertTrue(SpaceStore(app).headTracking)

        HeadTracker.setFixedMode(app, true)
        assertTrue(HeadTracker.fixedModeForTest)
        assertNull(HeadTracker.worker)
        worker!!.join(5_000)
        assertFalse("the tracker thread still runs in Fixed mode", worker.isAlive)
        assertEquals(HeadTrackingStatus.Off, HeadTracker.status.value)
        // Fixed is not Settings' switch: the preference stays on, ready to resume when the mode is left.
        assertTrue(SpaceStore(app).headTracking)

        // A Space (re)start asks for tracking: nothing starts while Fixed holds it.
        HeadTracker.release()
        HeadTracker.acquire(app)
        assertNull(HeadTracker.worker)
        assertEquals(HeadTrackingStatus.Off, HeadTracker.status.value)
    }

    @Test
    fun leavingFixedResumesTheReaderWithoutTurningSettingsOn() {
        HeadTracker.acquire(app)
        HeadTracker.setFixedMode(app, true)
        HeadTracker.setFixedMode(app, false)
        assertFalse(HeadTracker.fixedModeForTest)
        val resumed = HeadTracker.worker
        assertNotNull("head tracking did not resume after leaving Fixed", resumed)
        assertTrue(resumed!!.isAlive)
        HeadTracker.release()
    }
}