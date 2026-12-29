package dev.chroma.smoke

import android.graphics.*
import android.net.Uri
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RenderTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test fun exportKeepsUpTo3000Pixels() {
        for ((side,expected) in listOf(4032 to 3000,3024 to 3000,6048 to 3000,2000 to 2000)) {
            val file = File(context.cacheDir,"$side.jpg")
            Bitmap.createBitmap(side,64,Bitmap.Config.ARGB_8888).let { b ->
                file.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG,80,it) }
            }
            val album = Album(listOf(sample(0)),listOf(Uri.fromFile(file)),listOf(Photo(0,1f,0)))
            assertEquals("source $side",expected.toFloat(),context.originalPhoto(album,0).width.toFloat(),2f)
        }
    }

    @Test fun clippedLayerDrawsOnlyItsPart() {
        val red = Bitmap.createBitmap(10,10,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val node = Node(Photo(0,1f,0),0f,0f,.5f,.5f,clipMax=.25f).resized(1f,1f)
        val out = Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(out),100f,Scene(1,Color.WHITE,listOf(node),0,Format.SQUARE),0) { red }
        assertEquals(Color.RED,out.getPixel(45,50))
        assertEquals(Color.WHITE,out.getPixel(55,50))
    }

    @Test fun aRollWindowRendersAcrossPageEdgesAndEmptyWindowsNeverLoadPhotos() {
        val roll=ResourceCatalog.entries.single { it.id=="roll.vertical.v1" }
        val original=Scene(2,Color.WHITE,emptyList(),0,Format.SQUARE)
            .insertResource(roll,0).fillSlot(1,Photo(0,1f,0))
        val scene=original.copy(nodes=original.nodes.map { it.copy(x=.65f) })
        val red=Bitmap.createBitmap(10,10,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val pages=List(2) { page ->
            Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888).also { bitmap ->
                renderer.draw(Canvas(bitmap),100f,scene,page) { id -> assertEquals(0,id); red }
            }
        }
        assertEquals(Color.RED,pages[0].getPixel(99,50))
        assertEquals(Color.RED,pages[1].getPixel(0,50))
    }

    @Test fun photosAreDecodedOnceWhileTheyFit() {
        var loads = 0
        val image = Bitmap.createBitmap(10,10,Bitmap.Config.ARGB_8888)
        val cached = reusing(1000) { loads++; image }
        cached(1); cached(1); cached(2); cached(2)
        assertEquals(2,loads)
        cached(3); cached(1)
        assertEquals("the oldest is evicted",4,loads)
    }
}
