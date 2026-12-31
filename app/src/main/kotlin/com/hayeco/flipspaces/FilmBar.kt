package com.hayeco.flipspaces

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.hayeco.flipspaces.spatial.GlassesDisplayControl
import com.hayeco.flipspaces.spatial.SpaceSession

/**
 * Cinema mode (Mike, 29 December 2026: "why cant i resize and move the window?"): an app full screen on the glasses fills
 * their own screen, so what can change is that screen. Buttons at the top of the trackpad while one is open: the
 * Aura's screen size, its distance ("why cant i move the netflix screen further and closer as well?"), and the screen
 * brought to where the user looks. Test build: English only.
 */
@SuppressLint("ViewConstructor", "SetTextI18n")
class FilmBar(context: Context) : FrameLayout(context) {
    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    private val title = TextView(context).apply {
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val buttons = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }

    private fun row() = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
    }

    /**
     * For an app in a window beside the Space's ([SpaceSession.filmBeside]): its size, and Close. Whose windows the pointer
     * is for only shows with a mouse: the trackpad's cursor crosses by itself (Mike, 31 December 2026: "Use windows and Use
     * film button isnt needed anymore"), Android's own mouse arrow does not.
     */
    private val beside = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        visibility = GONE
    }
    private val pointerButton = button("Use film") { SpaceSession.filmButtons?.pointer(!onFilm()) }

    private val fillButton = button("Fill screen") { SpaceSession.filmButtons?.fill() }

    private fun onFilm(): Boolean = SpaceSession.filmBeside?.packageName.let { it != null && it == SpaceSession.dexWindowOver }

    init {
        visibility = GONE
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            background = GradientDrawable().apply {
                cornerRadius = dp(20f).toFloat()
                setColor(Color.rgb(24, 30, 44))
            }
            isClickable = true // a tap on the card's text does not reach the trackpad below
        }
        val row = row()
        val distance = row()
        buttons.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        buttons.addView(distance, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8f) })
        distance.addView(button("Closer") { GlassesDisplayControl.cinemaDistance(further = false) }, params(0f))
        distance.addView(button("Ultrawide") { SpaceSession.filmWide?.invoke() }, params(8f))
        distance.addView(button("Further") { GlassesDisplayControl.cinemaDistance(further = true) }, params(8f))
        val first = row()
        first.addView(pointerButton, params(0f))
        first.addView(button("Close") { SpaceSession.filmButtons?.close() }, params(8f))
        val second = row()
        second.addView(button("Smaller") { SpaceSession.filmButtons?.resize(bigger = false) }, params(0f))
        second.addView(fillButton, params(8f))
        second.addView(button("Bigger") { SpaceSession.filmButtons?.resize(bigger = true) }, params(8f))
        beside.addView(first, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        beside.addView(second, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8f) })
        card.addView(title)
        card.addView(beside, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10f) })
        card.addView(buttons, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10f) })
        row.addView(button("Smaller") { GlassesDisplayControl.cinemaResize(bigger = false) }, params(0f))
        row.addView(button("Bring here") { GlassesDisplayControl.cinemaHere() }, params(8f))
        row.addView(button("Bigger") { GlassesDisplayControl.cinemaResize(bigger = true) }, params(8f))
        addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP).apply { setMargins(dp(12f), dp(12f), dp(12f), 0) })
        setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(0, insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).top, 0, 0)
            insets
        }
    }

    private fun params(start: Float) = LinearLayout.LayoutParams(0, dp(48f), 1f).apply { marginStart = dp(start) }

    private fun button(label: String, press: () -> Unit) = TextView(context).apply {
        text = label
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER
        maxLines = 1
        background = GradientDrawable().apply {
            cornerRadius = dp(24f).toFloat()
            setColor(Color.rgb(24, 30, 44))
            setStroke(dp(1f), Color.rgb(127, 168, 255))
        }
        isClickable = true
        setOnClickListener { press() }
    }

    /** Shown while an app is full screen, and no card is in its place ([covered]); its buttons once the glasses hold it. Main thread. */
    fun refresh(covered: Boolean, mouseConnected: () -> Boolean = com.hayeco.flipspaces.pointer.MouseRoute::mouseConnected) {
        val app = SpaceSession.protectedOver?.let { SpaceSession.protectedLabel ?: it }
        val film = SpaceSession.filmBeside?.takeIf { app == null }
        val next = if ((app != null || film != null) && !covered) VISIBLE else GONE
        if (visibility != next) visibility = next
        if (next == GONE) return
        val besides = if (film != null) VISIBLE else GONE
        if (beside.visibility != besides) beside.visibility = besides
        if (film != null) {
            buttons.visibility = GONE
            val mouse = mouseConnected()
            val turns = if (mouse) VISIBLE else GONE
            if (pointerButton.visibility != turns) pointerButton.visibility = turns
            val said = "${film.label} ${if (SpaceSession.filmFilled) "fills the view" else "beside your windows"}\n" + when {
                mouse -> if (onFilm()) "The mouse is for ${film.label}." else "The mouse is for your windows."
                SpaceSession.filmFilled -> "Press Beside windows to use your windows."
                else -> "The cursor crosses between them by itself."
            }
            if (title.text.toString() != said) title.text = said
            val turn = if (onFilm()) "Use windows" else "Use film"
            if (pointerButton.text.toString() != turn) pointerButton.text = turn
            val fill = if (SpaceSession.filmFilled) "Beside windows" else "Fill screen"
            if (fillButton.text.toString() != fill) fillButton.text = fill
            return
        }
        val line = "Cinema mode: $app\nPress Home to go back to your Space."
        if (title.text.toString() != line) title.text = line
        val held = if (GlassesDisplayControl.cinemaReady) VISIBLE else GONE
        if (buttons.visibility != held) buttons.visibility = held
    }

    /** Taps outside the buttons go on to the trackpad. */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = false
}
