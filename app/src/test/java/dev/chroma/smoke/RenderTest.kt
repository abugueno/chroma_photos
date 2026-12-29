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

    @Test fun storyOutputsUseIndividual916PagesAndKeepGalleryOrder() {
        val format=Format.STORY
        val scene=Scene(2,Color.WHITE,emptyList(),0,format,
            backgrounds=mapOf(0 to Color.RED,1 to Color.BLUE),mode=ProjectMode.STORY)
        assertEquals(listOf(1,0),scene.exportPages(null).toList())
        val page=scene.exportPages(1).single()
        val out=Bitmap.createBitmap(format.widthPx,format.heightPx,Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(out),out.width.toFloat(),scene,page) { error("Unexpected photo") }
        val jpeg=java.io.ByteArrayOutputStream()
        assertTrue(out.compress(Bitmap.CompressFormat.JPEG,95,jpeg))
        val bytes=jpeg.toByteArray()
        val decoded=BitmapFactory.decodeByteArray(bytes,0,bytes.size)
        assertEquals(1080,decoded.width)
        assertEquals(1920,decoded.height)
        for(y in listOf(0,269,960,1536,1919)) {
            val pixel=decoded.getPixel(540,y)
            assertTrue(Color.blue(pixel)>245 && Color.red(pixel)<10)
        }
    }

    @Test fun videoPosterUsesTheSameLayerBoundaryAsTheVideoPage() {
        val clip=VideoClip("file:///clip",30_000,2f,true,layer=1)
        val lower=Node(graphic,0f,.15f,1f,.7f,kind=Kind.SHAPE,ink=Color.RED)
        val upper=Node(graphic,.65f,.2f,.25f,.6f,kind=Kind.SHAPE,ink=Color.BLUE)
        val scene=Scene(1,Color.WHITE,listOf(lower,upper),0,Format.SQUARE,videos=mapOf(0 to clip))
        val poster=Bitmap.createBitmap(32,16,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        val result=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
        drawVideoPage(Canvas(result),100f,scene,0,poster) { error("Unexpected photo") }
        assertEquals(Color.RED,result.getPixel(40,20))
        assertEquals(Color.GREEN,result.getPixel(40,50))
        assertEquals(Color.BLUE,result.getPixel(70,50))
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
