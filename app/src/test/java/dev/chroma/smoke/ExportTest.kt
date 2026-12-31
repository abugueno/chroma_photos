package dev.chroma.smoke

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** Stands in for the gallery of the phone. */
class FakeGallery:ContentProvider() {
    val rows=linkedMapOf<Long,ContentValues>()
    fun file(id:Long)=File(context!!.cacheDir,"gallery-$id")
    override fun onCreate()=true
    override fun insert(uri:Uri,values:ContentValues?):Uri {
        val id=rows.size+1L
        rows[id]=ContentValues(values)
        return android.content.ContentUris.withAppendedId(uri,id)
    }
    private fun id(uri:Uri)=uri.lastPathSegment!!.toLong()
    override fun update(uri:Uri,values:ContentValues?,where:String?,args:Array<out String>?):Int {
        rows.getValue(id(uri)).putAll(values)
        return 1
    }
    override fun delete(uri:Uri,where:String?,args:Array<out String>?)=if(rows.remove(id(uri))!=null) 1 else 0
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor =
        ParcelFileDescriptor.open(file(id(uri)),ParcelFileDescriptor.parseMode(mode))
    override fun query(uri:Uri,columns:Array<out String>?,where:String?,args:Array<out String>?,order:String?):Cursor?=null
    override fun getType(uri:Uri)="image/jpeg"
}

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class ExportTest {
    private val context:Context get()=RuntimeEnvironment.getApplication()
    private lateinit var gallery:FakeGallery
    @Before fun setUp() {
        gallery=Robolectric.buildContentProvider(FakeGallery::class.java).create(MediaStore.AUTHORITY).get()
    }
    private val red=Bitmap.createBitmap(40,40,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
    private val blue=Bitmap.createBitmap(40,40,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
    // One photo fills each page.
    private val scene=Scene(2,7,List(2) { Node(Photo(it,1f,Color.RED),it.toFloat(),0f,1f,1f) },0,Format.SQUARE,free=true)
    private fun leftovers()=context.cacheDir.list()!!.filter { it.startsWith("chroma-export-") }

    @Test fun everyPageReachesTheGalleryInOrder() {
        val steps=mutableListOf<ExportProgress>()
        val files=runBlocking { context.export(scene,null,image={ if(it==0) red else blue }) { steps+=it } }
        assertEquals(2,files.size)
        assertEquals(listOf(1,0),steps.map { it.page })
        files.forEachIndexed { page,uri ->
            val id=uri.lastPathSegment!!.toLong()
            val row=gallery.rows.getValue(id)
            assertTrue(row.getAsString(MediaStore.MediaColumns.DISPLAY_NAME).endsWith("_0${page+1}.jpg"))
            assertEquals("Pictures/CHROMA",row.getAsString(MediaStore.MediaColumns.RELATIVE_PATH))
            assertEquals("visible to other apps",0,row.getAsInteger(MediaStore.MediaColumns.IS_PENDING))
            val picture=BitmapFactory.decodeFile(gallery.file(id).path)
            assertEquals(Format.SQUARE.widthPx to Format.SQUARE.heightPx,picture.width to picture.height)
            val color=picture.getPixel(picture.width/2,picture.height/2)
            assertTrue("page ${page+1}",if(page==0) Color.red(color)>200 && Color.blue(color)<60 else Color.blue(color)>200 && Color.red(color)<60)
        }
        assertEquals(emptyList<String>(),leftovers())
    }

    @Test fun aFailureLeavesNothingInTheGallery() {
        val failure=assertThrows(PageExportFailure::class.java) {
            runBlocking { context.export(scene,null,image={ if(it==0) error("unreadable") else blue }) }
        }
        assertEquals(0,failure.progress.page)
        assertEquals(ExportStage.RENDER,failure.stage)
        assertTrue(gallery.rows.isEmpty())
        assertEquals(emptyList<String>(),leftovers())
    }
}
