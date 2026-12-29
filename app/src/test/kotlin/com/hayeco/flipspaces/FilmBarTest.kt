package com.hayeco.flipspaces

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.hayeco.flipspaces.spatial.SpaceSession
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FilmBarTest {
    @After fun tearDown() {
        SpaceSession.protectedOver = null
        SpaceSession.protectedLabel = null
    }

    private fun texts(v: View): List<String> = when (v) {
        is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        is TextView -> listOf(v.text.toString())
        else -> emptyList()
    }

    @Test fun theBarNamesTheAppOnlyWhileItIsFullScreen() {
        val bar = FilmBar(ApplicationProvider.getApplicationContext())
        bar.refresh(covered = false)
        assertEquals(View.GONE, bar.visibility)
        SpaceSession.protectedLabel = "Netflix"
        SpaceSession.protectedOver = "com.netflix.mediaclient"
        bar.refresh(covered = false)
        assertEquals(View.VISIBLE, bar.visibility)
        assertTrue(texts(bar).any { it.startsWith("Cinema mode: Netflix") })
        bar.refresh(covered = true)
        assertEquals(View.GONE, bar.visibility)
    }
}
