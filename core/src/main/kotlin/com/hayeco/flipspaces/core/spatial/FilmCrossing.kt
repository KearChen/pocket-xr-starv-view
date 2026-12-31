package com.hayeco.flipspaces.core.spatial

import com.hayeco.flipspaces.core.pointer.PadSignal
import com.hayeco.flipspaces.core.pointer.Phase
import com.hayeco.flipspaces.core.pointer.Point
import com.hayeco.flipspaces.core.pointer.PointerSignal

/**
 * One cursor over the Space's windows and an app's window beside them ([FilmBeside]). Android has the app's window, so two
 * pointers take turns: the Space's ray and the add-on's cursor. The trackpad's button was the only way from one to the other
 * (Mike, 31 December 2026: "its annoying to have to click that button to go back and forth"); now the one that has the
 * trackpad hands it on where the cursor crosses the app's edge, at the same spot. Only the user's own move or press does it, never the
 * windows sliding under a resting cursor. All in pixels of the glasses' display.
 */
object FilmCrossing {
    /** So far inside the app's window, the app takes the cursor; so far outside, the Space does. Apart, so an edge never flickers. */
    const val IN_PX = 4f
    const val OUT_PX = 12f

    /** Where the Space's cursor is put, left of the app, when the button gives it back from over the app. */
    const val BESIDE_PX = 40f

    fun enters(at: Point, film: FilmBeside.Box): Boolean =
        at.x >= film.left + IN_PX && at.x <= film.right - IN_PX && at.y >= film.top + IN_PX && at.y <= film.bottom - IN_PX

    fun leaves(at: Point, film: FilmBeside.Box): Boolean =
        at.x < film.left - OUT_PX || at.x > film.right + OUT_PX || at.y < film.top - OUT_PX || at.y > film.bottom + OUT_PX

    /** The trackpad (or the phone, on Spatial Mouse) moved the cursor: looked at after the move. Hands aim by themselves. */
    fun moves(s: PointerSignal): Boolean = s is PadSignal.Move || s is PadSignal.Aim || s is PointerSignal.MoveBy

    /** Something begins where the cursor is: looked at before it does. */
    fun begins(s: PointerSignal): Boolean = s is PointerSignal.Down || s == PointerSignal.SecondaryTap ||
        s is PadSignal.Scroll && s.phase == Phase.BEGIN || s is PointerSignal.Scroll && s.phase == Phase.BEGIN

    /** Goes on to whichever has the cursor; anything else (Home, the window buttons) is the Space's. */
    fun follows(s: PointerSignal): Boolean = moves(s) || begins(s) || s is PointerSignal.Up || s is PadSignal.Scroll || s is PointerSignal.Scroll
}
