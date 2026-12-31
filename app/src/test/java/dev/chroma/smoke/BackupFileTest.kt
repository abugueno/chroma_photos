package dev.chroma.smoke

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Stands in for the app that keeps the chosen file. */
class FakeDocuments:ContentProvider() {
    val file get()=File(context!!.filesDir,"document.zip")
    var deleted=false
    var beforeOpening:()->Unit={}
    override fun onCreate()=true
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor {
        beforeOpening()
        return ParcelFileDescriptor.open(file,ParcelFileDescriptor.parseMode(mode))
    }
    override fun call(method:String,arg:String?,extras:Bundle?):Bundle {
        if(method=="android:deleteDocument") { deleted=true;file.delete() }
        return Bundle()
    }
    override fun insert(uri:Uri,values:ContentValues?)=null
    override fun update(uri:Uri,values:ContentValues?,where:String?,args:Array<out String>?)=0
    override fun delete(uri:Uri,where:String?,args:Array<out String>?)=0
    override fun query(uri:Uri,columns:Array<out String>?,where:String?,args:Array<out String>?,order:String?)=null
    override fun getType(uri:Uri)="application/zip"
}

@RunWith(RobolectricTestRunner::class)
class BackupFileTest {
    private val context:Context get()=RuntimeEnvironment.getApplication()
    private val destination=Uri.parse("content://documents.test/document/1")
    private lateinit var documents:FakeDocuments
    private lateinit var store:Projects
    private lateinit var clip:File
    @Before fun setUp() {
        ImportedFonts.init(context)
        store=Projects(context)
        documents=Robolectric.buildContentProvider(FakeDocuments::class.java).create("documents.test").get()
        clip=File(File(context.filesDir,"photos/one").apply { mkdirs() },"clip").apply { writeBytes(ByteArray(5000)) }
        val scene=Scene(1,7,emptyList(),0,Format.STORY,mode=ProjectMode.STORY,
            videos=mapOf(0 to VideoClip(Uri.fromFile(clip).toString(),9000,1f,false)))
        store.save(1,Album(emptyList(),emptyList(),emptyList()),Draft(scene,0,0),0)
    }
    private fun complete()=ZipFile(documents.file).use { it.getEntry("complete")!=null }
    private fun failing() {
        assertTrue(clip.setReadable(false))
        try { assertThrows(IOException::class.java) { store.backup(1,destination) } } finally { clip.setReadable(true) }
    }

    @Test fun aNewFileThatFailsIsRemoved() {
        documents.file.writeText("")
        failing()
        assertTrue(documents.deleted)
    }

    @Test fun aNewFileForAProjectOverTheLimitIsRemoved() {
        documents.file.writeText("")
        val album=store.importAlbum(listOf(Uri.fromFile(File(context.cacheDir,"p.png").apply {
            outputStream().use { android.graphics.Bitmap.createBitmap(9,9,android.graphics.Bitmap.Config.ARGB_8888)
                .compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
        })))
        store.save(2,album,Draft(Scene(1,7,emptyList(),0,Format.SQUARE),0,0),0)
        val photo=File(album.uris[0].path!!)
        java.io.RandomAccessFile(photo,"rw").use { it.setLength(MAX_BACKUP_BYTES+1) }
        assertThrows(BackupTooBig::class.java) { store.backup(2,destination) }
        photo.delete()
        assertTrue(documents.deleted)
    }

    @Test fun anOlderFileSurvivesAFailureAndCanBeReplaced() {
        documents.file.writeText("older")
        failing()
        assertFalse(documents.deleted)
        assertEquals("older",documents.file.readText())
        store.backup(1,destination)
        assertTrue(complete())
    }

    @Test fun clearingTheCacheMeanwhileDoesNotSpoilTheBackup() {
        documents.file.writeText("older")
        documents.beforeOpening={ context.cacheDir.listFiles()!!.forEach { it.delete() } }
        store.backup(1,destination)
        assertTrue(complete())
    }

    @Test fun spaceIsOnlyTrustedForRealFiles() {
        assertEquals(150L,spaceFor(50,1000,100))
        assertEquals(100L,spaceFor(0,1000,100))
        assertNull("a pipe has no size",spaceFor(-1,0,0))
        assertNull(spaceFor(0,0,0))
    }
}
