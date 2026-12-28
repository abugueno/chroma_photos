package dev.chroma.smoke

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import java.io.File
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class StorageTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var store: Projects
    @Before fun setUp() { ImportedFonts.init(context); store = Projects(context) }

    private fun picture(name: String): Uri {
        val file = File(context.cacheDir,name)
        val image = Bitmap.createBitmap(60,40,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) }
        return Uri.fromFile(file)
    }
    private fun design(album: Album) = Draft(Scene(2,7,album.photos.mapIndexed { i,p ->
        Node(p,i*.5f,.1f,.4f,.3f,turns=i%4,text="ñ $i",clipMax=.3f) },3,Format.SQUARE,free=true),4,5)
    private fun files() = File(context.filesDir,"photos").walk().filter { it.isFile }.count()
    private fun entry(id: Long, post: Boolean=false) = store.entries(post).first { it.id==id }

    @Test fun projectSurvivesARoundTrip() {
        val album = store.importAlbum(listOf(picture("a"),picture("b")))
        val draft = design(album)
        store.save(10,album,draft,1)
        val (loaded,restored,page) = Projects(context).open(10)
        assertEquals(1,page)
        assertEquals(10,store.last)
        assertEquals(album.uris,loaded.uris)
        assertEquals(draft.copy(scene=draft.scene.copy(nodes=emptyList())),restored.copy(scene=restored.scene.copy(nodes=emptyList())))
        draft.scene.nodes.zip(restored.scene.nodes).forEach { (a,b) -> assertEquals(a.copy(photo=graphic),b.copy(photo=graphic)) }
    }

    @Test fun legacyPreferencesMoveToFiles() {
        val album = store.importAlbum(listOf(picture("a")))
        store.save(20,album,design(album),0)
        val text = File(context.filesDir,"projects/20.json").readText()
        val prefs = context.getSharedPreferences("projects-v1",Context.MODE_PRIVATE)
        prefs.edit().putString("30",text).putString("post:31",text).putString("20","stale").putLong("last",30).commit()
        val fresh = Projects(context)
        assertEquals(listOf(30L,20L),fresh.ids())
        assertEquals(listOf(31L),fresh.entries(true).map { it.id })
        assertEquals(1,fresh.open(30).first.images.size)
        assertEquals("an existing file is newer than its preference",text,File(context.filesDir,"projects/20.json").readText())
        assertEquals(setOf("last"),prefs.all.keys)
        assertEquals(30L,fresh.last)
    }

    @Test fun failedWriteKeepsThePreviousVersion() {
        val dir = File(context.filesDir,"docs")
        val documents = Documents(dir)
        documents.write(1,"one")
        File(dir,"1.tmp").mkdirs()
        File(dir,"1.tmp/block").writeText("")
        assertThrows(Exception::class.java) { documents.write(1,"two") }
        assertEquals("one",documents.read(1))
        assertEquals(listOf(1L),documents.ids())
    }

    @Test fun batchSelectionRejectsOpenMixedAndStaleEntriesBeforeDeletion() {
        val album = store.importAlbum(listOf(picture("shared")))
        for(id in 1L..3L) store.save(id,album,design(album),0)
        val saved = store.archive(album,design(album),false)
        val first = entry(1)
        for(other in listOf(entry(3),entry(saved,true),first.copy(id=9876))) {
            assertThrows(IllegalArgumentException::class.java) {
                store.manage(listOf(first,other),3,GalleryAction.DELETE)
            }
            assertEquals(listOf(3L,2L,1L),store.ids())
        }
        assertEquals(2,store.manage(listOf(first,first,entry(2)),3,GalleryAction.DELETE))
        assertEquals(listOf(3L),store.ids())
        assertEquals(0,store.sweep(emptyList()))
        store.open(3)
        store.copyPost(entry(saved,true))
    }

    @Test fun batchFavoritesKeepNamesAndSeparatePostsFromDrafts() {
        val album = store.importAlbum(listOf(picture("shared")))
        val ids = List(2) { store.archive(album,design(album),false) }
        val posts = ids.map { entry(it,true) }
        store.save(ids.first(),album,design(album),0)
        store.describe(posts.first(),"Viaje",false)
        store.manage(posts,ids.first(),GalleryAction.STAR)
        assertTrue(store.entries(true).all { it.favorite })
        assertFalse(entry(ids.first()).favorite)
        store.manage(posts,ids.first(),GalleryAction.UNSTAR)
        assertTrue(store.entries(true).none { it.favorite })
        assertEquals("Viaje",entry(ids.first(),true).name)
        store.manage(posts,ids.first(),GalleryAction.DELETE)
        assertTrue(store.entries(true).isEmpty())
        assertEquals(0,store.sweep(emptyList()))
        store.open(ids.first())
    }

    @Test fun deletingRemovesOnlyPhotosNobodyUses() {
        val shared = store.importAlbum(listOf(picture("a")))
        val own = store.importAlbum(listOf(picture("b"),picture("c")))
        val open = store.importAlbum(listOf(picture("d")))
        store.save(1,shared,design(shared),0)
        val post = store.archive(shared,design(shared),true)
        store.save(2,own,design(own),0)
        assertEquals(4,files())
        store.delete(entry(1)); store.delete(entry(2))
        assertEquals(2,store.sweep(open.uris))
        assertEquals(2,files())
        store.copyPost(entry(post,true))
        store.delete(entry(post,true))
        assertEquals(2,store.sweep(emptyList()))
        assertEquals(0,File(context.filesDir,"photos").list()!!.size)
    }

    @Test fun unreadableProjectBlocksCleanup() {
        store.importAlbum(listOf(picture("a")))
        File(context.filesDir,"projects").mkdirs()
        File(context.filesDir,"projects/5.json").writeText("{broken")
        assertThrows(Exception::class.java) { store.sweep(emptyList()) }
        assertEquals(1,files())
    }

    @Test fun backupRestoresWithItsImages() {
        val album = store.importAlbum(listOf(picture("a"),picture("b")))
        store.save(40,album,design(album),1)
        val zip = Uri.fromFile(File(context.cacheDir,"backup.zip"))
        store.backup(40,zip)
        store.delete(entry(40)); store.sweep(emptyList())
        val (restored,draft,page) = store.restore(zip)
        assertEquals(2,restored.images.size)
        assertEquals(1,page)
        assertEquals("ñ 1",draft.scene.nodes[1].text)
        File(zip.path!!).let { it.writeBytes(it.readBytes().copyOf(it.length().toInt()/2)) }
        val before = files()
        assertThrows(Exception::class.java) { store.restore(zip) }
        assertEquals("a failed restore leaves nothing behind",before,files())
    }

    @Test fun templatesDoNotReuseTheOldPhotoOrientation() {
        val album = store.importAlbum(listOf(picture("a")))
        val node = Node(album.photos[0],0f,0f,1f,1f,turns=1,zoom=3f)
        store.saveLayout("Mía",album,Draft(Scene(1,0,listOf(node),0,Format.SQUARE),0,0))
        val built = store.layout("Mía",listOf(Photo(0,1f,0))).nodes.single()
        assertEquals(0,built.turns)
        assertEquals(1f,built.zoom)
    }
}
