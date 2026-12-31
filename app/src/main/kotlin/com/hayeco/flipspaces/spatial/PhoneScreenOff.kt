package com.hayeco.flipspaces.spatial

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log

/**
 * Unreleased (P0 of "lock-screen playback to save power"): the phone's display black while the Space keeps rendering
 * on the glasses, without letting Android lock.
 *
 * v1.9.8-starv-view.6 turned the built-in panel off through SurfaceFlinger (`SurfaceControl.setDisplayPowerMode(0)`).
 * On phones where that also stops touch input (Sony SO-53B, the same reason "screen power off" apps lose touch), the
 * touch that was meant to light it again never reached [com.hayeco.flipspaces.TrackpadActivity.dispatchTouchEvent],
 * so the phone looked dead until the mode was turned off from the glasses or the Space stopped.
 *
 * v1.9.8-starv-view.10 keeps the display's power mode ON and the screen awake ([SCREEN_DIM_WAKE_LOCK] plus the
 * trackpad's blackout view and lowest window brightness): pixels are black (OLED off) and the touchscreen keeps
 * delivering touches. The trackpad registers [attach]; [set] darkens it, [wakeTemporarily] shows it for
 * [TOUCH_WAKE_MS] on a touch, then [darken] blacks it again. [stop] restores it on Space stop/destroy or unplug.
 * If no trackpad is attached (debug commands), it falls back to the old panel power mode.
 */
object PhoneScreenOff {
    private const val TAG = "PhoneScreenOff"
    private const val WAKE_TAG = "PocketXR:phone-screen-off"
    private const val TOUCH_WAKE_MS = 8_000L

    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()

    @Volatile
    var isOn: Boolean = false
        private set

    /** Whether the phone's screen is showing (normally false while [isOn], true during a touch wake). */
    @Volatile
    private var panelAwake: Boolean = true

    /** The trackpad's blackout listener: true blacks the phone, false shows the trackpad again. Called on the main thread. */
    private var darkener: ((Boolean) -> Unit)? = null
    /** No trackpad attached: the old SurfaceFlinger panel power mode is off instead of a blackout view. */
    private var hostPanelOff = false

    private var wake: PowerManager.WakeLock? = null
    private var appContext: Context? = null

    private val darken = Runnable {
        synchronized(lock) {
            if (!isOn) return@Runnable
            panelAwake = false
            Log.i(TAG, "phone screen dark again after a touch")
        }
        applyDark(true)
    }

    /**
     * The trackpad's blackout view. It is told the current state at once, so a re-created activity is black while the
     * mode is on. Main thread.
     */
    fun attach(listener: (Boolean) -> Unit) {
        var dark = false
        var restoreHost = false
        synchronized(lock) {
            darkener = listener
            dark = isOn && !panelAwake
            restoreHost = hostPanelOff
            hostPanelOff = false
        }
        if (restoreHost) PanelHost.phonePanel(true)
        listener(dark)
    }

    /** The trackpad is going (not being re-created). Main thread. */
    fun detach(listener: (Boolean) -> Unit) {
        synchronized(lock) { if (darkener === listener) darkener = null }
    }

    /**
     * Turns the mode on or off. [context] is only needed to turn it on; [stop] may pass null. Turning it off shows the
     * phone again and releases the wake lock.
     */
    fun set(on: Boolean, context: Context?, why: String) {
        synchronized(lock) {
            if (on == isOn) return
            main.removeCallbacks(darken)
            if (on) {
                val c = context?.applicationContext ?: return
                if (!acquire(c)) return
                appContext = c
                isOn = true
                panelAwake = false
                Log.i(TAG, "phone screen off requested ($why)")
                applyDark(true)
            } else {
                isOn = false
                panelAwake = true
                release()
                appContext = null
                Log.i(TAG, "phone screen restored ($why)")
                applyDark(false)
            }
        }
    }

    /** Lights the phone for [TOUCH_WAKE_MS] when a touch lands while it is dark; true when this touch woke it. */
    fun wakeTemporarily(why: String): Boolean {
        synchronized(lock) {
            if (!isOn) return false
            val wasDark = !panelAwake
            panelAwake = true
            main.removeCallbacks(darken)
            main.postDelayed(darken, TOUCH_WAKE_MS)
            if (wasDark) {
                Log.i(TAG, "phone screen lit for ${TOUCH_WAKE_MS} ms ($why)")
                applyDark(false)
            }
            return wasDark
        }
    }

    fun stop(why: String) = set(false, null, why)

    /** Main thread immediately, any other thread posted: tells the trackpad (or the fallback panel host). */
    private fun applyDark(dark: Boolean) {
        if (Looper.myLooper() == Looper.getMainLooper()) deliverDark(dark)
        else main.post { deliverDark(dark) }
    }

    private fun deliverDark(dark: Boolean) {
        var listener: ((Boolean) -> Unit)? = null
        var wasHostOff = false
        synchronized(lock) {
            listener = darkener
            wasHostOff = hostPanelOff
            hostPanelOff = false
        }
        if (listener != null) {
            if (wasHostOff) PanelHost.phonePanel(true)
            listener(dark)
            return
        }
        // No trackpad to draw the blackout: the old panel power mode is the only way to darken the phone.
        if (dark) {
            synchronized(lock) { hostPanelOff = true }
            if (!wasHostOff) PanelHost.phonePanel(false)
        } else if (wasHostOff) {
            PanelHost.phonePanel(true)
        }
    }

    @Suppress("DEPRECATION")
    private fun acquire(c: Context): Boolean {
        if (wake?.isHeld == true) return true
        return runCatching {
            val power = c.getSystemService(PowerManager::class.java)
            val w = power.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK, WAKE_TAG)
            w.setReferenceCounted(false)
            w.acquire()
            wake = w
            true
        }.getOrElse {
            Log.w(TAG, "could not hold the wake lock: ${it.message}")
            false
        }
    }

    private fun release() {
        val w = wake ?: return
        wake = null
        runCatching { if (w.isHeld) w.release() }.onFailure { Log.w(TAG, "wake lock release failed: ${it.message}") }
    }
}
