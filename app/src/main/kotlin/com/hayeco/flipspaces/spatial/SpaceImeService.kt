package com.hayeco.flipspaces.spatial

import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout

/**
 * Unreleased (spatial keyboard Chinese input): Pocket XR's invisible input method. It has no keyboard of its own
 * (the text is typed on the spatial keyboard in the glasses); while it is the default IME and the focused panel's
 * display lets IMEs connect locally, Android hands it the focused app's InputConnection, and [SpaceIme] commits
 * Chinese words through that connection. It is switched in only while the spatial keyboard is up and restored when
 * it closes ([SpaceImeController]).
 */
class SpaceImeService : InputMethodService() {
    override fun onCreate() {
        super.onCreate()
        SpaceIme.attach(this)
    }

    override fun onDestroy() {
        SpaceIme.detach(this)
        super.onDestroy()
    }

    /** Never draw a keyboard window: the spatial keyboard is the only keyboard the wearer sees. */
    override fun onCreateInputView(): View = FrameLayout(this)

    override fun onEvaluateInputViewShown(): Boolean = false

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        SpaceIme.started(this, attribute, restarting)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        SpaceIme.started(this, info, restarting)
    }

    override fun onFinishInput() {
        SpaceIme.finished(this)
        super.onFinishInput()
    }
}

/** The bridge between the spatial keyboard and the focused app's InputConnection held by [SpaceImeService]. */
object SpaceIme {
    const val TAG = "FlipSpaces/SpaceIme"
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var service: SpaceImeService? = null
    @Volatile private var inputActive = false
    @Volatile private var connectedPackage: String? = null
    @Volatile private var connectedAtMs = 0L

    fun attach(s: SpaceImeService) {
        service = s
        Log.i(TAG, "service attached")
    }

    fun detach(s: SpaceImeService) {
        if (service === s) {
            service = null
            inputActive = false
            connectedPackage = null
            Log.i(TAG, "service detached")
        }
    }

    fun started(s: SpaceImeService, info: EditorInfo?, restarting: Boolean) {
        if (service !== s) return
        inputActive = info != null
        connectedPackage = info?.packageName
        connectedAtMs = SystemClock.uptimeMillis()
        Log.i(TAG, "input started: package=${info?.packageName} type=${info?.inputType} restarting=$restarting")
    }

    fun finished(s: SpaceImeService) {
        if (service !== s) return
        inputActive = false
        connectedPackage = null
        Log.i(TAG, "input finished")
    }

    fun currentPackage(): String? = connectedPackage

    fun isConnected(packageName: String? = null): Boolean =
        inputActive && (packageName == null || connectedPackage == packageName)

    /**
     * Commits [text] into the focused field when it belongs to [packageName] (the window the spatial keyboard is
     * under). Returns false when no matching connection is active; the caller may then fall back to pasting.
     */
    fun commit(text: String, packageName: String? = null): Boolean {
        val s = service ?: return false
        if (!inputActive) return false
        if (packageName != null && connectedPackage != packageName) {
            Log.w(TAG, "commit skipped: IME is connected to ${connectedPackage}, keyboard is for $packageName")
            return false
        }
        main.post {
            val ic = s.currentInputConnection
            if (ic == null) {
                Log.w(TAG, "commit failed: no input connection")
                return@post
            }
            ic.finishComposingText()
            ic.commitText(text, 1)
            Log.i(TAG, "committed '${text.take(24)}' (${text.length} chars) to ${connectedPackage ?: "?"}")
        }
        return true
    }

    /** Deletes [count] code points before the cursor, for a Chinese word made of surrogate or BMP characters. */
    fun deleteBackward(count: Int = 1, packageName: String? = null): Boolean {
        val s = service ?: return false
        if (!inputActive) return false
        if (packageName != null && connectedPackage != packageName) return false
        main.post {
            val ic = s.currentInputConnection ?: return@post
            ic.deleteSurroundingTextInCodePoints(count, 0)
        }
        return true
    }
}