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

    @Test fun newTextContrastsWithTheLayersBelow() {
        val dark=Node(graphic,0f,0f,1f,.5f,kind=Kind.SHAPE,ink=0xff101010.toInt())
        val scene=Scene(2,Color.WHITE,listOf(dark),0,Format.SQUARE)
        val text=Node(graphic,.1f,.1f,.8f,.2f,kind=Kind.TEXT)
        fun ink(node:Node,page:Int=0)=scene.inkOver(node,page) { error("Unexpected photo") }
        assertEquals(-1,ink(text))
        assertNotEquals(-1,ink(text.copy(y=.7f)))
        assertNotEquals(-1,ink(text.copy(x=1.1f),1))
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

    @Test fun exportedArtworkKeepsThePaperClearWhereAWindowIsEmpty() {
        val grid=ResourceCatalog.entries.first { it.id=="grid.diptych.v1" }
        val scene=Scene(1,Color.WHITE,emptyList(),0,Format.SQUARE)
            .insertResource(grid,0).fillSlot(1,Photo(0,1f,0))
        val paper=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
        val photo=Bitmap.createBitmap(16,16,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        renderer.draw(Canvas(paper),100f,scene.forOutput(),1) { photo }
        assertEquals(Color.WHITE,paper.getPixel(30,40))
        assertEquals(Color.RED,paper.getPixel(70,40))
    }

    @Test fun collectionRendersWithWideAndTallPhotoSetsInBothFormats() {
        val templates=WinterCollection.entries.filter { it.category==ResourceCategory.TEMPLATE }
        for(format in listOf(Format.PORTRAIT,Format.STORY)) {
            for((w,h) in listOf(30 to 18,18 to 30)) {
                val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
                for(template in templates) {
                    var design=template.newTemplate(format,ProjectMode.CAROUSEL)
                    design.nodes.indices.filter { design.nodes[it].isPhotoSlot }.forEach { index ->
                        design=design.fillSlot(index,Photo(index,w.toFloat()/h,Color.RED))
                    }
                    val output=design.forOutput()
                    repeat(output.pages) { page ->
                        val frame=Bitmap.createBitmap(96,(96*format.height).toInt(),Bitmap.Config.ARGB_8888)
                        renderer.draw(Canvas(frame),96f,output,page) { bitmap }
                        val pixels=IntArray(frame.width*frame.height)
                        frame.getPixels(pixels,0,frame.width,0,0,frame.width,frame.height)
                        assertTrue(pixels.count { Color.red(it)>180 && Color.green(it)<60 } > 100)
                    }
                }
            }
        }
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

    @Test fun shadowOfATiltedLayerReachesTheNextPage() {
        val red=Bitmap.createBitmap(10,10,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        // Turned on its side, the photo starts exactly where the second page does.
        val node=Node(Photo(0,1f,0),1.125f,.125f,.5f,.75f,tilt=90f,finish=Finish(shadow=1f))
        val out=Bitmap.createBitmap(200,200,Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(out),200f,Scene(2,Color.WHITE,listOf(node),0,Format.SQUARE),0) { red }
        assertTrue((0 until 200).any { Color.red(out.getPixel(199,it))<240 })
        assertEquals(Color.WHITE,out.getPixel(100,100))
    }

    private fun vector(body:String)=File(context.cacheDir,"art.svg").apply {
        writeText("""<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 10 10">$body</svg>""")
    }

    private val shape="""<rect width="10" height="10" fill="%s"/>"""

    // A fixed stack, similar to the one of a background thread on a phone.
    private fun assertTooComplex(file:File) {
        // Java prepares this on first use. If that happens with the stack full, it stays broken for the other tests.
        Throwable().stackTrace
        var failure:Throwable?=null
        Thread(null,{ failure=runCatching { renderVector(file,40) }.exceptionOrNull() },"svg",512L*1024).apply { start(); join() }
        assertTrue("$failure",failure is IllegalArgumentException && failure?.cause is StackOverflowError)
    }

    @Test fun aLoopOfGradientsFailsLikeAnyOtherBadFile() {
        val loop=listOf("a" to "b","b" to "c","c" to "b").joinToString("") { (id,next) ->
            """<linearGradient id="$id" xlink:href="#$next"/>""" }
        assertTooComplex(vector(loop+shape.format("url(#a)")))
    }

    @Test fun thousandsOfNestedGroupsFailLikeAnyOtherBadFile() {
        fun nested(levels:Int)=vector("<g>".repeat(levels)+shape.format("#f00")+"</g>".repeat(levels))
        assertEquals(Color.RED,renderVector(nested(20),40).getPixel(20,20))
        assertTooComplex(nested(5900))
    }

    @Test fun theSmallestRestoredLayersCanBeDrawnAtAnySize() {
        val red=Bitmap.createBitmap(10,10,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val node=Node(Photo(0,1f,0),11.9f,1.2f,1e-5f,1e-5f,grain=1f,vignette=1f,leak=1f,text="Hola",
            finish=Finish(shadow=1f,border=1f,radius=1f))
        val nodes=Frame.entries.map { node.copy(frame=it) }+Cut.entries.map { node.copy(cut=it) }+
            Kind.entries.map { node.copy(kind=it) }+node.copy(y=-100f)+node.copy(y=100f)+node.copy(x=-52f,w=64f,y=99f)
        assertTrue(nodes.all { it.inRange() })
        val scene=Scene(12,0,nodes,0,Format.STORY)
        scene.tryDrawing { red }
        for(width in listOf(333f,1080f,3000f)) renderer.draw(Canvas(red.copy(Bitmap.Config.ARGB_8888,true)),width,scene,11) { red }
        for(hidden in listOf(false,true)) assertThrows(IllegalArgumentException::class.java) {
            scene.copy(nodes=listOf(node.copy(w=1e-9f,hidden=hidden))).tryDrawing { red }
        }
    }
}
