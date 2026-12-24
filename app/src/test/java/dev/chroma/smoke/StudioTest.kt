package dev.chroma.smoke

import android.os.Looper
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class StudioTest {
    private lateinit var studio: Studio
    @Before fun setUp() {
        ImportedFonts.init(RuntimeEnvironment.getApplication())
        studio = Studio(RuntimeEnvironment.getApplication())
        studio.start()
        settle()
    }
    private fun settle() {
        val limit = System.currentTimeMillis()+20_000
        do { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) } while (studio.busy && System.currentTimeMillis()<limit)
        assertFalse("still busy",studio.busy)
    }

    @Test fun firstStartIsSaved() {
        assertNotNull(studio.draft)
        assertTrue(studio.project in studio.store.ids())
    }

    @Test fun deletedCurrentProjectDoesNotComeBack() {
        val old = studio.project
        studio.save(); studio.draft = studio.draft!!.copy(round=9)
        var done = false
        studio.delete(studio.store.entries(false).first { it.id==old }) { done=true }
        settle()
        assertTrue(done)
        assertFalse(old in studio.store.ids())
        assertTrue(studio.project in studio.store.ids())
        assertTrue(studio.draft!!.scene.nodes.isEmpty())
    }

    @Test fun choosingAnotherProjectSavesTheCurrentOne() {
        val first = studio.project
        studio.create(studio.album!!,studio.draft!!.scene)
        studio.draft = studio.draft!!.copy(round=42)
        val second = studio.project
        studio.choose(studio.store.entries(false).first { it.id==first })
        settle()
        assertEquals(first,studio.project)
        assertEquals(42,studio.store.open(second).second.round)
    }

    @Test fun pickerResultsWaitForTheirTurn() {
        val gate = CompletableDeferred<Unit>()
        val order = mutableListOf<Int>()
        studio.work { gate.await(); order+=1 }
        studio.work { order+=2 }
        studio.work(queued=true) { order+=3 }
        shadowOf(Looper.getMainLooper()).idle()
        gate.complete(Unit)
        settle()
        assertEquals(listOf(1,3),order)
    }

    @Test fun failuresReleaseTheEditor() {
        studio.work { throw OutOfMemoryError() }
        settle()
        studio.work { throw IllegalStateException() }
        settle()
    }
}
