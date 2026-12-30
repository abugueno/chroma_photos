package dev.chroma.smoke

import android.graphics.*
import java.io.File
import java.nio.ByteBuffer
import java.util.Random
import kotlin.math.*
import org.junit.Assume.assumeNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Draws the same random layers every time, for tools/compare-render.sh. Skipped in normal test runs. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RenderDump {
    @Test fun dump() {
        val target=System.getenv("CHROMA_RENDER_DUMP")
        assumeNotNull(target)
        val random=Random(7)
        val red=Bitmap.createBitmap(20,20,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val kinds=listOf(Kind.PHOTO,Kind.PHOTO,Kind.PHOTO,Kind.SHAPE,Kind.TEXT,Kind.PAPER)
        val side=120
        File(target!!).outputStream().buffered().use { file ->
            repeat(500) { i ->
                val kind=kinds[random.nextInt(kinds.size)]
                val w=.2f+random.nextFloat()*.8f
                val h=.2f+random.nextFloat()*1.05f
                val tilt=if(i%10==0) 0f else random.nextFloat()*720-360
                val a=tilt*PI/180
                val half=(abs(cos(a))*w/2+abs(sin(a))*h/2).toFloat()
                // One edge of the layer lands near the seam between the two pages.
                val edge=1f+(random.nextFloat()-.5f)*.16f
                val x=(if(random.nextBoolean()) edge+half else edge-half)-w/2
                val node=Node(Photo(0,1f,0),x,(1-h)/2,w,h,tilt=tilt,kind=kind,text="Hola",
                    frame=if(kind==Kind.PHOTO) Frame.entries[random.nextInt(Frame.entries.size)] else Frame.NONE,
                    cut=if(kind==Kind.SHAPE || random.nextInt(4)==0) Cut.entries[random.nextInt(Cut.entries.size)] else Cut.RECT,
                    finish=Finish(shadow=if(random.nextBoolean()) 1f else 0f,border=if(random.nextBoolean()) .5f else 0f),
                    opacity=if(random.nextInt(4)==0) .5f else 1f,
                    contour=if(kind==Kind.PHOTO && random.nextInt(8)==0) listOf(Vertex(.1f,.1f),Vertex(.9f,.2f),Vertex(.5f,.9f)) else emptyList(),
                    // A photo split where the pages meet, as when they are reordered.
                    clipMin=if(random.nextInt(8)==0) 1-x else -100f,clipMax=if(random.nextInt(8)==0) 1-x else 100f)
                for(page in 0..1) {
                    val out=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888)
                    renderer.draw(Canvas(out),side.toFloat(),Scene(2,Color.WHITE,listOf(node),0,Format.SQUARE),page) { red }
                    file.write(ByteBuffer.allocate(side*side*4).also(out::copyPixelsToBuffer).array())
                }
            }
        }
    }
}
