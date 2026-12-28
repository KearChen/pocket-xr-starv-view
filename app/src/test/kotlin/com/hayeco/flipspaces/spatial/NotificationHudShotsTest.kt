package com.hayeco.flipspaces.spatial

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.test.core.app.ApplicationProvider
import com.hayeco.flipspaces.core.spatial.NoteRow
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Offline pictures of the StarV View spatial notification HUD, written to app/build/outputs/panel-shots. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NotificationHudShotsTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    private fun fakeIcon(): Bitmap {
        val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.rgb(18, 183, 106)
        c.drawCircle(48f, 48f, 48f, p)
        p.color = Color.WHITE
        c.drawOval(RectF(20f, 24f, 76f, 64f), p)
        p.color = Color.rgb(18, 183, 106)
        c.drawCircle(36f, 44f, 5f, p)
        c.drawCircle(48f, 44f, 5f, p)
        c.drawCircle(60f, 44f, 5f, p)
        return bmp
    }

    private fun shoot(name: String, note: NoteRow, icon: Bitmap?, labels: NotificationHudPainter.Labels) {
        com.hayeco.flipspaces.ui.LookType.init(app)
        val w = NotificationHudPainter.WIDTH
        val h = NotificationHudPainter.HEIGHT
        val card = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        NotificationHudPainter.paint(Canvas(card), note, icon, labels)
        assertTrue("card glass should be opaque near its left edge", card.getPixel(22, h / 2) ushr 24 > 180)

        // Preview over a dark app-like backdrop, as the glasses composite the transparent card.
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val bg = Paint()
        bg.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), Color.rgb(14, 20, 34), Color.rgb(48, 31, 24), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        c.drawBitmap(card, 0f, 0f, null)
        val dir = File("build/outputs/panel-shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun drawChineseHud() {
        val note = NoteRow("n1", "微信", "com.tencent.mm", "陈坤", "今晚 8 点上线前把 GBase 月差异核对表再发我一份，顺便看一下 OneLink 接口。", System.currentTimeMillis(), true)
        shoot("note-hud", note, fakeIcon(), NotificationHudPainter.Labels("新通知接入", "点击打开", "关闭", "+2 条排队"))
        shoot("note-hud-no-icon", NoteRow("n2", "日历", "com.android.calendar", "10 分钟后站会", "10:50 – 11:05 · 会议室 A", System.currentTimeMillis(), true), null,
            NotificationHudPainter.Labels("新通知接入", "点击打开", "关闭", null))
    }

    @Test
    fun drawEnglishHud() {
        val note = NoteRow("n3", "Messages", "com.google.android.apps.messaging", "Sam", "Are we still on for tonight? I booked the table for 7.", System.currentTimeMillis(), true)
        shoot("note-hud-en", note, fakeIcon(), NotificationHudPainter.Labels("INCOMING SIGNAL", "TAP TO OPEN", "DISMISS", null))
    }
}