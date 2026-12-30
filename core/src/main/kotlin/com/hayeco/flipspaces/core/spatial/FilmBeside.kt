package com.hayeco.flipspaces.core.spatial

/**
 * Netflix beside other windows (test build; Mike, 30 December 2026: "users will want to watch netflix while also having
 * other windows open they are working on"). In Steady mode the glasses hold one flat canvas in the room by themselves, so
 * nothing on it is redrawn as the head turns. A protected app can then be an ordinary Android window on the glasses' own
 * display, over the Space, on the right half; the Space's windows share the left half.
 */
object FilmBeside {
    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int)

    /** The app's window on a canvas of [width] by [height] pixels: 16:9 at the right edge, half the canvas at most. */
    fun box(width: Int, height: Int): Box {
        val w = minOf(width / 2, height * 16 / 9)
        val h = w * 9 / 16
        val top = (height - h) / 2
        return Box(width - w, top, width, top + h)
    }

    /** Where the Space's windows go meanwhile, for a canvas [viewWDeg] wide centred on [yawDeg]: its left half's centre and width. */
    fun left(yawDeg: Float, viewWDeg: Float): Pair<Float, Float> = yawDeg - viewWDeg / 4f to viewWDeg / 2f
}
