package dev.chroma.smoke

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import java.io.File
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A folder of the phone. The id of each document is its path. */
class FakeFolder:ContentProvider() {
    val root get()=File(context!!.cacheDir,"chosen").apply { mkdirs() }
    var onCreateFile:(String)->Unit={}
    var onOpen:()->Unit={}
    private fun file(uri:Uri)=File(root,DocumentsContract.getDocumentId(uri).removePrefix("root"))
    override fun onCreate()=true
    override fun call(method:String,arg:String?,extras:Bundle?):Bundle {
        @Suppress("DEPRECATION") val uri=extras!!.getParcelable<Uri>("uri")!!
        if(method=="android:deleteDocument") { file(uri).deleteRecursively();return Bundle() }
        val name=extras.getString("_display_name")!!
        val made=File(file(uri),name)
        if(extras.getString("mime_type")==DocumentsContract.Document.MIME_TYPE_DIR) made.mkdirs() else { onCreateFile(name);made.createNewFile() }
        return Bundle().apply { putParcelable("uri",
            DocumentsContract.buildDocumentUriUsingTree(uri,"${DocumentsContract.getDocumentId(uri)}/$name")) }
    }
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor {
        onOpen()
        return ParcelFileDescriptor.open(file(uri),ParcelFileDescriptor.parseMode(mode))
    }
    override fun query(uri:Uri,columns:Array<out String>?,where:String?,args:Array<out String>?,order:String?) =
        MatrixCursor(arrayOf("_display_name")).apply { addRow(arrayOf(file(uri).name)) }
    override fun insert(uri:Uri,values:ContentValues?)=null
    override fun update(uri:Uri,values:ContentValues?,where:String?,args:Array<out String>?)=0
    override fun delete(uri:Uri,where:String?,args:Array<out String>?)=0
    override fun getType(uri:Uri)="application/zip"
}

@Config(qualifiers="es")
@RunWith(RobolectricTestRunner::class)
class BackupAllTest {
    private val app get()=RuntimeEnvironment.getApplication()
    private val tree=DocumentsContract.buildTreeDocumentUri("folder.test","root")
    private lateinit var folder:FakeFolder
    private lateinit var studio:Studio
    @Before fun setUp() {
        ImportedFonts.init(app)
        folder=Robolectric.buildContentProvider(FakeFolder::class.java).create("folder.test").get()
        studio=Studio(app)
        studio.start();settle()
        val file=File(app.cacheDir,"p.png")
        file.outputStream().use { Bitmap.createBitmap(9,9,Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG,100,it) }
        // Two drafts and a post, with a name and a star.
        studio.import(listOf(Uri.fromFile(file)));settle()
        name(studio.project,false,"Lisboa",true)
        name(studio.store.archive(studio.album!!,studio.draft!!,true),true,"Oporto",true)
        studio.duplicate();settle()
        messages()
    }
    private fun name(id:Long,post:Boolean,name:String,star:Boolean) = studio.store.describe(ProjectEntry(id,post,1,false),name,star)
    private fun settle() {
        val limit=System.currentTimeMillis()+20_000
        do { shadowOf(Looper.getMainLooper()).idle();Thread.sleep(5) } while(studio.busy && System.currentTimeMillis()<limit)
        assertFalse("still busy",studio.busy)
    }
    private fun messages():List<String> {
        val told=mutableListOf<String>()
        kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(100) { studio.messages.collect { told+=it } } }
        return told
    }
    private fun files()=folder.root.walk().filter { it.isFile }.toList()
    private fun uris()=files().shuffled().map {
        DocumentsContract.buildDocumentUriUsingTree(tree,"root/"+it.relativeTo(folder.root).path) }
    private fun everything()=(studio.store.entries(false)+studio.store.entries(true))

    @Test fun everythingComesBackWhereItWas() {
        studio.backupAll(tree);settle()
        assertEquals(listOf("3 proyectos respaldados"),messages())
        assertNull(studio.bulkReport)
        assertEquals(3,files().size)
        assertEquals("one folder per backup",1,folder.root.list()!!.size)
        val saved=uris()
        val open=studio.project
        val before=everything().map { it.key }.toSet()
        studio.restore(saved);settle()
        assertEquals(listOf("Restaurados · 3"),messages())
        assertEquals("the open project stays open",open,studio.project)
        val back=everything().filter { it.key !in before }
        assertEquals(listOf(false,false,true),back.map { it.post })
        val drafts=back.filter { !it.post }.sortedBy { it.id }
        assertEquals("oldest first","Lisboa",drafts.first().name)
        assertTrue(drafts.first().favorite)
        assertFalse(drafts.last().favorite)
        val post=back.single { it.post }
        assertEquals(listOf("Oporto",true,true),listOf(post.name,post.favorite,post.exported))
        assertEquals(1,studio.store.copyPost(post).first.images.size)
    }

    @Test fun aSinglePostGoesBackToPosts() {
        studio.backupAll(tree);settle()
        val post=studio.store.entries(true).single()
        val open=studio.project
        val drafts=studio.store.entries(false).size
        studio.restore(uris().filter { it.toString().contains("${post.id}") });settle()
        assertEquals(2,studio.store.entries(true).size)
        assertEquals(drafts,studio.store.entries(false).size)
        assertEquals(open,studio.project)
    }

    @Test fun oneThatFailsDoesNotStopTheRest() {
        val lisbon=studio.store.entries(false).single { it.name=="Lisboa" }
        File(app.filesDir,"projects/${lisbon.id}.json").writeText("{broken")
        studio.backupAll(tree);settle()
        assertEquals("2 proyectos respaldados" to "No se pudieron respaldar: Lisboa",studio.bulkReport)
        assertEquals("no half file stays",2,files().size)
        files().first().writeText("no")
        val bad=files().first().name
        studio.restore(uris());settle()
        assertEquals("Restaurados · 1" to "No se pudieron restaurar: $bad",studio.bulkReport)
    }

    @Test fun cancellingKeepsWhatIsDone() {
        var made=0
        folder.onCreateFile={ if(++made==2) studio.cancelBulk() }
        studio.backupAll(tree);settle()
        assertEquals(listOf("1 proyecto respaldado"),messages())
        assertEquals(1,files().size)
        assertNull(studio.bulk)
    }

    @Test fun cancellingAtOnceLeavesNoFolder() {
        folder.onCreateFile={ studio.cancelBulk() }
        studio.backupAll(tree);settle()
        assertEquals(emptyList<String>(),messages())
        assertEquals(0,folder.root.list()!!.size)
    }

    private fun photos()=File(app.filesDir,"photos").walk().filter { it.isFile }.count()
    /** Moves everything to the trash, so that no project is open. */
    private fun empty() {
        studio.manage(studio.store.entries(true),GalleryAction.DELETE);settle()
        studio.manage(studio.store.entries(false),GalleryAction.DELETE);settle()
        assertEquals(0L,studio.project)
        messages()
    }

    @Test fun missingPhotosAreToldByProject() {
        File(studio.album!!.uris[0].path!!).delete()
        studio.backupAll(tree);settle()
        val (title,text)=studio.bulkReport!!
        assertEquals("3 proyectos respaldados",title)
        assertTrue(text,text.startsWith("No se pudieron leer algunas fotos de: ") && "Lisboa" in text && "Oporto" in text)
    }

    @Test fun withNothingOpenTheNewestDraftOpensAlsoAfterCancelling() {
        studio.backupAll(tree);settle()
        val saved=uris()
        empty()
        studio.restore(saved);settle()
        assertNotEquals(0L,studio.project)
        empty()
        // The second file is only read once the first one is saved.
        var opened=0
        folder.onOpen={ if(++opened==2) studio.cancelBulk() }
        val before=photos()
        studio.restore(saved);settle()
        assertEquals(1,studio.store.entries(false).size)
        assertEquals("the cancelled one leaves nothing",before+1,photos())
        assertNotEquals(0L,studio.project)
    }

    @Test fun aRestoredProjectThatCannotBeSavedLeavesNoPhotos() {
        studio.backupAll(tree);settle()
        val restored=studio.store.restore(uris().first())
        val before=photos()
        assertThrows(IllegalStateException::class.java) { studio.store.add(restored) { error("stop") } }
        assertEquals(before-1,photos())
    }
}
