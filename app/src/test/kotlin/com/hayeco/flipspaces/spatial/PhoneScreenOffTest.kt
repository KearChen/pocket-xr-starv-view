package com.hayeco.flipspaces.spatial

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * v1.9.8-starv-view.10: Screen off playback blackens the trackpad through [PhoneScreenOff.attach] while the display's
 * power mode stays on, so a touch still arrives and lights it for 8 seconds.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PhoneScreenOffTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val states = mutableListOf<Boolean>()
    private val listener: (Boolean) -> Unit = { states += it }

    @After
    fun tearDown() {
        PhoneScreenOff.stop("the test ended")
        PhoneScreenOff.detach(listener)
        states.clear()
    }

    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test
    fun touchLightsTheBlackoutForEightSecondsThenDarkensAgain() {
        PhoneScreenOff.attach(listener)
        states.clear()

        PhoneScreenOff.set(true, app, "test")
        assertTrue(PhoneScreenOff.isOn)
        assertEquals("turning the mode on blacks the phone", listOf(true), states)

        assertTrue("a touch on the dark phone wakes it", PhoneScreenOff.wakeTemporarily("touch"))
        assertEquals("the blackout is removed at once", listOf(true, false), states)

        assertFalse("a touch while lit goes through to the trackpad", PhoneScreenOff.wakeTemporarily("touch"))
        assertEquals("a lit screen is not re-blacked or re-announced", listOf(true, false), states)

        idle(7_999)
        assertEquals("still lit just before 8 s", false, states.last())
        idle(2)
        assertEquals("dark again after 8 s", true, states.last())

        assertTrue("the next touch wakes it again", PhoneScreenOff.wakeTemporarily("touch"))
        assertEquals(false, states.last())

        PhoneScreenOff.stop("test")
        assertFalse(PhoneScreenOff.isOn)
        assertEquals("turning the mode off shows the phone at once", false, states.last())
    }

    @Test
    fun turningTheModeOffBeforeTheTimerKeepsThePhoneLit() {
        PhoneScreenOff.attach(listener)
        PhoneScreenOff.set(true, app, "test")
        PhoneScreenOff.wakeTemporarily("touch")
        PhoneScreenOff.set(false, null, "test")
        val count = states.size
        idle(9_000)
        assertEquals("no darkening after the mode was turned off", count, states.size)
        assertEquals(false, states.last())
    }

    @Test
    fun anActivityAttachedWhileTheModeIsOnStartsBlack() {
        PhoneScreenOff.set(true, app, "test")
        PhoneScreenOff.attach(listener)
        assertEquals(listOf(true), states)
    }
}
