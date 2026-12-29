package com.hayeco.flipspaces.spatial

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log

/**
 * Unreleased (P0 of "lock-screen playback to save power"): the phone's own panel off while the Space keeps rendering
 * on the glasses, without letting Android lock.
 *
 * The same trick PC VR and OpenXR games already use ([com.hayeco.flipspaces.pcvr.PcVrSession]): hold a dim wake lock
 * so the phone stays interactive and [PanelHost.phonePanel] turns only the built-in display off through
 * SurfaceControl.setDisplayPowerMode; external displays (the glasses) stay on. A touch on the phone lights the panel
 * for [TOUCH_WAKE_MS], then it goes dark again. [stop] restores the panel on Space stop/destroy or unplug.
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

    /** Whether the phone panel is currently lit (normally false while [isOn], true during a touch wake). */
    @Volatile
    private var panelAwake: Boolean = true

    private var wake: PowerManager.WakeLock? = null
    private var appContext: Context? = null

    private val darken = Runnable {
        synchronized(lock) {
            if (!isOn) return@Runnable
            panelAwake = false
            PanelHost.phonePanel(false)
            Log.i(TAG, "phone panel dark again after a touch")
        }
    }

    /**
     * Turns the mode on or off. [context] is only needed to turn it on; [stop] may pass null. Turning it off restores
     * the phone panel and releases the wake lock.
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
                PanelHost.phonePanel(false)
                Log.i(TAG, "phone panel off requested ($why)")
            } else {
                val restore = isOn || !panelAwake
                isOn = false
                panelAwake = true
                release()
                if (restore) PanelHost.phonePanel(true)
                appContext = null
                Log.i(TAG, "phone panel restored ($why)")
            }
        }
    }

    /** Lights the phone panel for [TOUCH_WAKE_MS] when a touch lands while it is dark; true when this touch woke it. */
    fun wakeTemporarily(why: String): Boolean {
        synchronized(lock) {
            if (!isOn) return false
            val wasDark = !panelAwake
            panelAwake = true
            main.removeCallbacks(darken)
            if (wasDark) PanelHost.phonePanel(true)
            main.postDelayed(darken, TOUCH_WAKE_MS)
            if (wasDark) Log.i(TAG, "phone panel lit for ${TOUCH_WAKE_MS} ms ($why)")
            return wasDark
        }
    }

    fun stop(why: String) = set(false, null, why)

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