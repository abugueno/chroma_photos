package dev.chroma.smoke

import java.io.IOException
import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test

class ExportProgressTest {
    private val clip=VideoClip("file:///qa.mp4",8000,1.5f,true)
    private val scene=Scene(12,0,emptyList(),0,Format.PORTRAIT,videos=mapOf(11 to clip,5 to clip))

    @Test fun preparingAMixedExportReportsItsActualPageAndFormat() {
        val steps=scene.exportSteps(null)
        assertEquals(12,steps.size)
        assertEquals(ExportProgress(11,12,0,true),steps.first())
        assertEquals(ExportProgress(10,12,1,false),steps[1])
        assertEquals(ExportProgress(5,12,6,true),steps[6])
        assertEquals("JPG",steps.last().format)
        assertEquals(listOf(ExportProgress(5,1,0,true)),scene.exportSteps(5))
    }

    @Test fun failuresKeepThePageAndTheReasonAndCancellationStaysCancellation() {
        val step=scene.exportSteps(null).first()
        val failure=assertThrows(PageExportFailure::class.java) {
            step.atStage(ExportStage.SAVE) { throw IOException("write failed: ENOSPC") }
        }
        assertEquals(step,failure.progress)
        assertEquals(R.string.export_no_space,failure.reason)
        val hdr=assertThrows(PageExportFailure::class.java) {
            step.atStage(ExportStage.CHECK) { throw UnsupportedHdrVideo() }
        }
        assertEquals(R.string.hdr_unsupported,hdr.reason)
        val cancel=CancellationException("cancelled")
        assertSame(cancel,assertThrows(CancellationException::class.java) {
            step.atStage(ExportStage.RENDER) { throw cancel }
        })
    }

    @Test fun posterRequestsIncludeOnlyVisiblePagesAndChangeWhenTheClipIsTrimmed() {
        assertTrue(scene.posterRequests(0..4).isEmpty())
        val key=scene.posterRequests(4..6).getValue(5)
        assertEquals(setOf(5),scene.posterRequests(4..6).keys)
        assertEquals(setOf(11),scene.posterRequests(10..11).keys)
        assertEquals(key,scene.posterRequests(5..5).getValue(5))
        val trimmed=scene.copy(videos=scene.videos+(5 to clip.copy(startMs=2000)))
        assertNotEquals(key,trimmed.posterRequests(5..5).getValue(5))
    }
}
