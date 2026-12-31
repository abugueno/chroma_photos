package dev.chroma.smoke

import android.graphics.Bitmap
import java.io.IOException
import java.io.OutputStream
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FullPhoneTest {
    @Test fun aPhotoPageThatDoesNotFitAsksForSpace() {
        val full=object:OutputStream() {
            override fun write(b:Int)=throw IOException("write failed: ENOSPC (No space left on device)")
            override fun write(b:ByteArray,off:Int,len:Int)=throw IOException("write failed: ENOSPC (No space left on device)")
        }
        val failure=assertThrows(PageExportFailure::class.java) {
            ExportProgress(0,1,0,false).atStage(ExportStage.RENDER) {
                Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888).writeJpeg(full)
            }
        }
        assertEquals(R.string.export_no_space,failure.reason)
    }
}
