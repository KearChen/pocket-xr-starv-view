package com.hayeco.flipspaces.spatial

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.opengl.GLES30
import android.provider.MediaStore
import com.hayeco.flipspaces.Log
import com.hayeco.flipspaces.R
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 0.5.68 (the visual redesign, docs/VISUAL-DIRECTION.md): `adb shell screencap` of the glasses' display comes back black
 * apart from DeX's corner icons, so the Space's look could not be reviewed off the glasses. This saves the finished
 * frame, both eyes as the glasses get them, to a PNG:
 *
 *     adb shell touch /sdcard/Android/data/com.hayeco.flipspaces/files/snapshot
 *     adb pull /sdcard/Android/data/com.hayeco.flipspaces/files/snapshots/
 *
 * Unreleased (Control Center Screenshot): a press asks for the same finished frame and saves it to the phone's gallery,
 * `Pictures/Pocket XR`, through MediaStore (no storage permission on Android 10+). The Control Center is closed before
 * the capture, so only the Space and its windows are in the picture.
 *
 * A daemon thread looks for the flag file once a second (no file check on the render thread); a gallery request comes
 * straight from [request] on the render thread. The render thread then reads the frame back once (one stalled frame,
 * only when asked) and the PNG is written off it.
 */
internal class SpaceCapture(context: Context) {
    private val appContext = context.applicationContext
    private val dir: File? = appContext.getExternalFilesDir(null)
    private val flag: File? = dir?.let { File(it, "snapshot") }

    @Volatile private var requestedGallery = false
    @Volatile private var requestedDebug = false
    @Volatile private var running = true

    init {
        if (flag != null) Thread({
            while (running) {
                if (!requestedDebug && flag.exists()) {
                    flag.delete()
                    requestedDebug = true
                }
                try { Thread.sleep(1000) } catch (_: InterruptedException) { return@Thread }
            }
        }, "space-snapshot").apply { isDaemon = true }.start()
    }

    /** Render thread: take the next finished frame and save it to Pictures/Pocket XR. */
    fun request() {
        requestedGallery = true
    }

    /**
     * Render thread, after the frame's last pass and before its swap: reads the window's [width] by [height] when
     * asked. The gallery copy is the left eye ([galleryWidth] wide) when the window holds both eyes, as the recording
     * is; the debug snapshot keeps both eyes.
     */
    fun maybeTake(width: Int, height: Int, galleryWidth: Int = width) {
        val gallery = requestedGallery
        val debug = requestedDebug
        if (!gallery && !debug) return
        requestedGallery = false
        requestedDebug = false
        if (width <= 0 || height <= 0) return
        val out = dir
        if (debug && out == null && !gallery) return
        val buf = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 0)
        GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
        Thread({ write(out, buf, width, height, galleryWidth.coerceIn(1, width), debug, gallery) }, "space-snapshot-write").start()
    }

    fun stop() {
        running = false
    }

    private fun write(out: File?, buf: ByteBuffer, width: Int, height: Int, galleryWidth: Int, debug: Boolean, gallery: Boolean) {
        var bitmap: Bitmap? = null
        var cropped: Bitmap? = null
        try {
            // GL's rows run bottom up; a bitmap's top down.
            val row = width * 4
            val flipped = ByteBuffer.allocateDirect(buf.capacity()).order(ByteOrder.nativeOrder())
            val line = ByteArray(row)
            for (y in height - 1 downTo 0) {
                buf.position(y * row)
                buf.get(line)
                flipped.put(line)
            }
            flipped.rewind()
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap = bmp
            bmp.copyPixelsFromBuffer(flipped)
            if (debug && out != null) {
                val shots = File(out, "snapshots").apply { mkdirs() }
                val file = File(shots, "space-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date()) + ".png")
                file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                Log.i(TAG, "Space snapshot ${width}x$height: ${file.absolutePath}")
            }
            if (gallery) {
                val shot = if (galleryWidth == width) bmp else {
                    val row = width * 4
                    val left = ByteBuffer.allocateDirect(galleryWidth * 4 * height).order(ByteOrder.nativeOrder())
                    val one = ByteArray(galleryWidth * 4)
                    for (y in 0 until height) {
                        flipped.position(y * row)
                        flipped.get(one)
                        left.put(one)
                    }
                    left.rewind()
                    Bitmap.createBitmap(galleryWidth, height, Bitmap.Config.ARGB_8888).also { it.copyPixelsFromBuffer(left); cropped = it }
                }
                val saved = saveToGallery(shot, galleryWidth, height)
                SpaceSession.screenshotSaved = appContext.getString(if (saved) R.string.space_screenshot_saved else R.string.space_screenshot_failed)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Space snapshot failed: ${e.javaClass.simpleName}: ${e.message}")
            if (gallery) SpaceSession.screenshotSaved = appContext.getString(R.string.space_screenshot_failed)
        } finally {
            cropped?.recycle()
            bitmap?.recycle()
        }
    }

    /** Writes [bmp] as a PNG to the phone's gallery (Pictures/Pocket XR) through MediaStore; false if it could not. */
    private fun saveToGallery(bmp: Bitmap, width: Int, height: Int): Boolean {
        val name = "PocketXR_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date()) + ".png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Pocket XR")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = appContext.contentResolver
        var uri: Uri? = null
        return try {
            val target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("MediaStore gave no place for the screenshot")
            uri = target
            val stream = resolver.openOutputStream(target) ?: error("the screenshot file could not be opened")
            stream.use {
                if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) error("PNG encoding failed")
            }
            resolver.update(target, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            Log.i(TAG, "Space screenshot ${width}x$height saved to Pictures/Pocket XR/$name")
            true
        } catch (e: Exception) {
            Log.w(TAG, "Space screenshot could not be saved: ${e.javaClass.simpleName}: ${e.message}")
            uri?.let { runCatching { resolver.delete(it, null, null) } }
            false
        }
    }

    private companion object {
        const val TAG = "FlipSpaces"
    }
}
