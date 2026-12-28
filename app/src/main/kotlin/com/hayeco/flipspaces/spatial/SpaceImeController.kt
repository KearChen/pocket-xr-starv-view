package com.hayeco.flipspaces.spatial

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.util.Log

/**
 * Unreleased (spatial keyboard Chinese input): switches Android's default IME to Pocket XR's invisible
 * [SpaceImeService] while the spatial keyboard is typing into a window, and puts the previous IME back as soon as it
 * closes. The switch runs through the panel service's shell (`ime enable` / `ime set`). The previous IME and an
 * "active" flag are kept in preferences so a killed process does not leave the phone without its keyboard.
 */
object SpaceImeController {
    private const val TAG = "FlipSpaces/SpaceImeCtl"
    private const val PREFS = "space_ime"
    private const val KEY_PREVIOUS = "previous_ime"
    private const val KEY_ACTIVE = "active"

    @Volatile private var active = false
    @Volatile private var appContext: Context? = null

    fun component(context: Context): String =
        ComponentName(context, SpaceImeService::class.java).flattenToString()

    /** The spatial keyboard on a window is opening: make Pocket XR's invisible IME the default. */
    fun open(context: Context) {
        val app = context.applicationContext
        appContext = app
        val ours = component(app)
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = Settings.Secure.getString(app.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        if (active || current == ours) {
            active = true
            prefs.edit().putBoolean(KEY_ACTIVE, true).apply()
            return
        }
        active = true
        if (!current.isNullOrEmpty() && current != ours) prefs.edit().putString(KEY_PREVIOUS, current).commit()
        prefs.edit().putBoolean(KEY_ACTIVE, true).commit()
        Log.i(TAG, "switching to the spatial IME (previous: $current)")
        PanelHost.setInputMethod(ours, enable = true) { err ->
            if (err == null) {
                Log.i(TAG, "spatial IME is the default now")
            } else {
                Log.w(TAG, "could not switch to the spatial IME: $err")
                if (active) {
                    active = false
                    prefs.edit().putBoolean(KEY_ACTIVE, false).apply()
                }
            }
        }
    }

    /** The spatial keyboard closed (or switched to the phone / launcher): put the previous IME back. */
    fun close(context: Context? = null) {
        val app = (context?.applicationContext ?: appContext) ?: return
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val wasActive = active || prefs.getBoolean(KEY_ACTIVE, false)
        active = false
        if (!wasActive) return
        val ours = component(app)
        val current = Settings.Secure.getString(app.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        if (!current.isNullOrEmpty() && current != ours) {
            // The wearer already picked another keyboard: leave it alone.
            prefs.edit().putBoolean(KEY_ACTIVE, false).apply()
            Log.i(TAG, "spatial IME was not the current IME ($current); nothing to restore")
            return
        }
        val saved = prefs.getString(KEY_PREVIOUS, null)?.takeIf { it.isNotBlank() && it != ours }
        val previous = saved ?: runCatching {
            // No remembered IME (e.g. preferences were cleared): pick any other enabled one so the phone is not
            // left with only the invisible keyboard.
            Settings.Secure.getString(app.contentResolver, Settings.Secure.ENABLED_INPUT_METHODS)
                ?.split(':')
                ?.firstOrNull { it.isNotBlank() && it != ours }
        }.getOrNull()
        if (previous.isNullOrEmpty()) {
            prefs.edit().putBoolean(KEY_ACTIVE, false).apply()
            Log.w(TAG, "no previous IME was remembered; leaving the system's current choice")
            return
        }
        Log.i(TAG, "restoring the previous IME $previous")
        PanelHost.setInputMethod(previous, enable = false) { err ->
            if (err == null) Log.i(TAG, "previous IME restored")
            else Log.w(TAG, "could not restore the previous IME: $err")
            if (!active) prefs.edit().putBoolean(KEY_ACTIVE, false).apply()
        }
    }

    /** After a crash or reinstall: if the last process left our IME as the default, put the previous one back. */
    fun recoverIfNeeded(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return
        val current = Settings.Secure.getString(app.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        if (current == component(app)) {
            Log.i(TAG, "the last process left the spatial IME active; restoring")
            active = true
            close(app)
        } else {
            prefs.edit().putBoolean(KEY_ACTIVE, false).apply()
        }
    }
}