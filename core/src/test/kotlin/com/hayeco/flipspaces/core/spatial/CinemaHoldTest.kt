package com.hayeco.flipspaces.core.spatial

import com.hayeco.flipspaces.core.spatial.CinemaHold.Send
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CinemaHoldTest {
    private val follow = GlassesControl.SPACE_FOLLOW
    private val hover = GlassesControl.SPACE_HOVER
    private fun CinemaHold.at(ms: Long, mode: Int?, film: Boolean = true, ready: Boolean = true, user: Boolean = false) =
        step(CinemaHold.Now(film, ready, mode, user, ms))

    @Test
    fun theAnchorGoesOnOnceForTheFilmAndOffAfterIt() {
        val c = CinemaHold()
        assertEquals(Send.NOTHING, c.at(0, follow, film = false))
        assertEquals(Send.NOTHING, c.at(50, follow, ready = false))
        assertTrue(c.active)
        assertEquals(Send.HOVER, c.at(100, follow))
        assertEquals(Send.NOTHING, c.at(150, follow))
        assertEquals(Send.NOTHING, c.at(1_100, hover))
        assertEquals(Send.RESET_FOLLOW, c.at(9_000, hover, film = false))
        assertFalse(c.active)
        assertEquals(Send.NOTHING, c.at(9_050, hover, film = false))
    }

    @Test
    fun theUsersButtonWinsDuringTheFilm() {
        val c = CinemaHold()
        c.at(0, follow)
        c.at(1_000, hover)
        // They press it off: it is not put back on.
        assertEquals(Send.NOTHING, c.at(60_000, follow))
        assertEquals(Send.NOTHING, c.at(120_000, follow))
    }

    @Test
    fun theUsersOwnAnchorIsLeftAsItWas() {
        val c = CinemaHold()
        assertEquals(Send.NOTHING, c.at(0, hover, user = true))
        assertEquals(Send.NOTHING, c.at(5_000, hover, film = false, user = true))
    }

    @Test
    fun hoverLeftOverFromBeforeIsEndedAfterTheFilm() {
        val c = CinemaHold()
        assertEquals(Send.NOTHING, c.at(0, hover))
        assertEquals(Send.RESET_FOLLOW, c.at(5_000, hover, film = false))
    }

    @Test
    fun glassesThatDoNotTakeItAreAskedThreeTimes() {
        val c = CinemaHold()
        val sent = (0L..60_000L step 50).count { c.at(it, follow) == Send.HOVER }
        assertEquals(CinemaHold.TRIES, sent)
        // It may have been taken late, so follow is still made sure of.
        assertEquals(Send.RESET_FOLLOW, c.at(61_000, follow, film = false))
    }

    @Test
    fun aNewLinkKeepsWhatIsOursAndTheUsersOff() {
        val c = CinemaHold()
        c.at(0, follow)
        c.at(1_000, hover)
        c.linkClosed()
        assertEquals(Send.NOTHING, c.at(5_000, null))
        assertEquals(Send.NOTHING, c.at(6_000, follow))
        assertEquals(Send.RESET_FOLLOW, c.at(7_000, hover, film = false))
    }

    @Test
    fun anAskLostWithItsLinkIsMadeAgain() {
        val c = CinemaHold()
        assertEquals(Send.HOVER, c.at(0, follow))
        c.linkClosed()
        assertEquals(Send.HOVER, c.at(500, follow))
    }
}
