package com.hayeco.flipspaces.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Offline stills of the SAO cold-start title card, written to app/build/outputs/panel-shots. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN-w412dp-h915dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SaoBootAnimationShotsTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    private fun shoot(name: String, elapsedMs: Long, w: Int = 610, h: Int = 1328) {
        val view = SaoBootAnimationView(app) {}
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.previewAt(Canvas(bitmap), elapsedMs)
        val dir = File("build/outputs/panel-shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        var lit = 0f
        for (p in pixels) {
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            lit += (r + g + b) / 3f
        }
        assertTrue("frame $name should not be black", lit / pixels.size > 1f)
    }

    @Test
    fun timelineStaysInsideItsCard() {
        assertTrue(SaoBootAnimationView.DURATION_MS >= 1500)
        assertTrue(SaoBootAnimationView.FADE_OUT_MS < SaoBootAnimationView.DURATION_MS)
    }

    @Test
    fun drawBootFrames() {
        // Early rings, title landing, sweep, fade-out.
        shoot("sao-boot-0400", 400)
        shoot("sao-boot-1000", 1000)
        shoot("sao-boot-1600", 1600)
        shoot("sao-boot-2200", 2200)
    }
}