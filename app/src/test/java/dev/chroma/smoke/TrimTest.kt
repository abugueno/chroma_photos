package dev.chroma.smoke

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class TrimTest {
    private val long=VideoClip("file:///long",60_000,1f,true)
    private val short=VideoClip("file:///short",5_000,1f,true)

    // Trims the long clip, saves the screen as Android does, and opens it again with [next].
    private fun reopened(next:VideoClip):Trim {
        lateinit var trim:Trim
        fun show(activity:ComponentActivity,clip:VideoClip) {
            activity.setContent { trim=rememberTrim(clip,listOf(0,1)) }
            shadowOf(Looper.getMainLooper()).idle()
        }
        val state=android.os.Bundle()
        Robolectric.buildActivity(ComponentActivity::class.java).setup().use {
            show(it.get(),long)
            trim.start.longValue=20_000
            trim.end.longValue=30_000
            trim.muted.value=true
            it.saveInstanceState(state)
        }
        Robolectric.buildActivity(ComponentActivity::class.java).create(state).start().restoreInstanceState(state).resume().visible().use {
            show(it.get(),next)
        }
        return trim
    }

    @Test fun theSameClipKeepsItsTrim() {
        val trim=reopened(long)
        assertEquals(listOf(20_000L,30_000L,true),listOf(trim.start.longValue,trim.end.longValue,trim.muted.value))
    }

    @Test fun anotherClipNeverReceivesIt() {
        val trim=reopened(short)
        assertEquals(listOf(0L,5_000L,false),listOf(trim.start.longValue,trim.end.longValue,trim.muted.value))
    }
}
