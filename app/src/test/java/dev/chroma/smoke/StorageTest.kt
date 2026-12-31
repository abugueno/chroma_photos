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
import org.robolectric.annotation.GraphicsMode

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

    @Test fun aPartiallyFilledRollSurvivesSavingAndRemovingItsPhoto() {
        val album=store.importAlbum(listOf(picture("roll")))
        val roll=ResourceCatalog.entries.single { it.id=="roll.vertical.v1" }
        val scene=Scene(1,7,emptyList(),0,Format.STORY)
            .insertResource(roll,0).fillSlot(1,album.photos.single())
        store.save(11,album,Draft(scene,0,0),0)
        val (loaded,draft)=Projects(context).open(11)
        assertEquals(listOf(Kind.SLOT,Kind.PHOTO,Kind.SLOT),draft.scene.nodes.map { it.kind })
        assertTrue(draft.scene.nodes.all { it.isPhotoSlot && it.frame==Frame.FILM })
        assertEquals(scene.nodes.map { it.group },draft.scene.nodes.map { it.group })
        val (remaining,updated)=loaded.without(setOf(0),draft.scene)
        assertTrue(remaining.images.isEmpty())
        assertEquals(3,updated.nodes.count { it.kind==Kind.SLOT })
    }

    @Test fun storyModeSurvivesReorderingReopeningAndBackupWhileLegacy916RemainsCarousel() {
        val album=Album(emptyList(),emptyList(),emptyList())
        val old=Scene(2,7,emptyList(),0,Format.STORY,free=true,backgrounds=mapOf(0 to 8,1 to 9))
        store.save(12,album,Draft(old,0,0),0)
        val manifest=File(context.filesDir,"projects/12.json").readText()
        assertFalse(org.json.JSONObject(manifest).has("mode"))
        assertEquals(ProjectMode.CAROUSEL,Projects(context).open(12).second.scene.mode)
        val scene=old.copy(mode=ProjectMode.STORY).sequence(listOf(1,0))
        assertSame(scene,scene.reframe(Format.SQUARE))
        store.save(13,album,Draft(scene,0,0),1)
        assertEquals(scene,Projects(context).open(13).second.scene)
        val zip=Uri.fromFile(File(context.cacheDir,"stories.zip"))
        store.backup(13,zip)
        val (_,restored,page)=store.restore(zip)
        assertEquals(scene,restored.scene)
        assertEquals(mapOf(0 to 9,1 to 8),restored.scene.backgrounds)
        assertEquals(1,page)
    }

    @Test fun videosAreKeptByDraftsAndTrashAndIncludedInBackups() {
        val dir=File(context.filesDir,"photos/video-test").apply { mkdirs() }
        val file=File(dir,"clip").apply { writeBytes(byteArrayOf(8,3,7)) }
        val clip=VideoClip(Uri.fromFile(file).toString(),31_000,4f/3,true,500,30_500,true,0)
        val scene=Scene(2,7,emptyList(),0,Format.STORY,mode=ProjectMode.STORY,
            videos=mapOf(0 to clip)).sequence(listOf(1,0))
        val album=Album(emptyList(),emptyList(),emptyList())
        store.save(42,album,Draft(scene,0,0),1)
        assertEquals(42L,store.designs().firstOrNull())
        assertEquals(mapOf(1 to clip),store.open(42).second.scene.videos)
        assertEquals(0,store.sweep(emptyList()))
        val zip=File(context.cacheDir,"video.zip")
        store.backup(42,Uri.fromFile(zip))
        java.util.zip.ZipFile(zip).use { archive ->
            val json=org.json.JSONObject(archive.getInputStream(archive.getEntry("project.json")).reader().readText())
            assertEquals(2,json.getInt("version"))
            assertEquals("video/1",decodeVideos(json).getValue(1).source)
            assertArrayEquals(file.readBytes(),archive.getInputStream(archive.getEntry("video/1")).readBytes())
        }
        store.manage(listOf(entry(42)),0,GalleryAction.DELETE)
        assertEquals(0,store.sweep(emptyList()))
        assertTrue(file.exists())
    }

    @Test fun backupsRoundTripEmptyAndFilledWindowsAndWinterDecorations() {
        val album=store.importAlbum(listOf(picture("winter")))
        val grid=ResourceCatalog.entries.first { it.id=="grid.diptych.v1" }
        val template=WinterCollection.entries.first()
        val scenes=listOf(
            Scene(1,7,emptyList(),0,Format.PORTRAIT).insertResource(grid,0),
            template.newTemplate(Format.STORY,ProjectMode.STORY).fillSlot(1,album.photos.single())
        )
        scenes.forEachIndexed { index,scene ->
            val id=20L+index
            val decorated=scene.insertResource(WinterCollection.entries.last(),0)
            store.save(id,album,Draft(decorated,0,0),0)
            val zip=Uri.fromFile(File(context.cacheDir,"winter-$id.zip"))
            store.backup(id,zip)
            val (restored,design)=store.restore(zip)
            assertEquals(1,restored.images.size)
            assertEquals(scene.mode,design.scene.mode)
            assertEquals(decorated.nodes.map { it.copy(photo=graphic) },design.scene.nodes.map { it.copy(photo=graphic) })
        }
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

    @Test fun recoverAcrossRestartOneMillisecondBeforeExpiry() {
        var clock=1000L
        store=Projects(context) { clock }
        val album=store.importAlbum(listOf(picture("old")))
        store.save(42,album,design(album),1)
        val post=store.archive(album,design(album),true)
        store.describe(entry(42),"Viaje",true)
        store.delete(entry(42))
        store.delete(entry(post,true))
        clock+=Projects.RETENTION-1
        store=Projects(context) { clock }
        assertEquals(0,store.sweep(emptyList()))
        val removed=store.trashEntries()
        assertEquals(2,removed.size)
        assertTrue(store.ids().isEmpty())
        assertEquals(2,store.manage(removed,0,GalleryAction.RECOVER))
        assertTrue(store.trashEntries().isEmpty())
        assertEquals("Viaje",entry(42).name)
        assertTrue(entry(42).favorite)
        assertTrue(entry(post,true).exported)
        val (resources,draft,page)=store.open(42)
        assertEquals(1,page)
        assertEquals(album.uris,resources.uris)
        assertEquals("ñ 0",draft.scene.nodes.single().text)
        assertEquals(1,store.copyPost(entry(post,true)).first.images.size)
    }

    @Test fun expiryIsPerItemAndNeverDeletesSharedOriginals() {
        var clock=1000L
        store=Projects(context) { clock }
        val album=store.importAlbum(listOf(picture("one")))
        store.save(12,album,design(album),0)
        val post=store.archive(album,design(album),true)
        store.delete(entry(12))
        val stale=store.trashEntries()
        clock+=100
        store.delete(entry(post,true))
        clock=1000+Projects.RETENTION
        assertThrows(IllegalArgumentException::class.java) {
            store.manage(stale,0,GalleryAction.RECOVER)
        }
        assertEquals(0,store.sweep(emptyList()))
        assertEquals(post,store.trashEntries().single().id)
        clock+=100
        assertEquals(1,store.sweep(emptyList()))
        assertTrue(store.trashEntries().isEmpty())
        assertEquals(0,files())
    }

    @Test fun oldSelectionCannotPurgeNewTrashEntry() {
        var clock=1000L
        store=Projects(context) { clock }
        val album=store.importAlbum(listOf(picture("one")))
        store.save(12,album,design(album),0)
        store.delete(entry(12))
        val stale=store.trashEntries()
        store.manage(stale,0,GalleryAction.RECOVER)
        clock++
        store.delete(entry(12))
        assertThrows(IllegalArgumentException::class.java) {
            store.manage(stale,0,GalleryAction.PURGE)
        }
        assertEquals(1,store.trashEntries().size)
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
        assertEquals(0,store.sweep(open.uris))
        store.manage(store.trashEntries(),0,GalleryAction.PURGE)
        assertEquals(2,store.sweep(open.uris))
        assertEquals(2,files())
        store.copyPost(entry(post,true))
        store.delete(entry(post,true))
        store.manage(store.trashEntries(),0,GalleryAction.PURGE)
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

    @Test fun aDamagedProjectIsListedAndCanBeRemoved() {
        val album = store.importAlbum(listOf(picture("a")))
        store.save(50,album,design(album),0)
        store.save(51,album,design(album),0)
        store.delete(entry(51))
        File(context.filesDir,"projects/50.json").writeText("{broken")
        assertTrue(entry(50).damaged)
        // What had expired in the trash goes away even if the photos cannot be checked yet.
        val later = Projects(context) { System.currentTimeMillis()+Projects.RETENTION+60_000 }
        assertThrows(Exception::class.java) { later.sweep(emptyList()) }
        assertEquals(emptyList<ProjectEntry>(),store.trashEntries())
        store.delete(entry(50))
        val removed = store.trashEntries().single()
        assertTrue(removed.damaged)
        store.manage(listOf(removed),0,GalleryAction.PURGE)
        store.sweep(emptyList())
        assertEquals(0,files())
    }

    @Test fun backupsKeepTheName() {
        val album = store.importAlbum(listOf(picture("a")))
        store.save(60,album,design(album),0)
        store.describe(entry(60),"Lisboa",true)
        val zip = Uri.fromFile(File(context.cacheDir,"named.zip"))
        store.backup(60,zip)
        assertEquals("Lisboa",store.restore(zip).name)
    }

    /** Copies a backup after changing its project data. */
    private fun altered(zip: Uri, change: (org.json.JSONObject) -> Unit): Uri {
        val copy = File(context.cacheDir,"altered.zip")
        java.util.zip.ZipInputStream(File(zip.path!!).inputStream()).use { from ->
            java.util.zip.ZipOutputStream(copy.outputStream()).use { to ->
                generateSequence { from.nextEntry }.forEach { item ->
                    to.putNextEntry(java.util.zip.ZipEntry(item.name))
                    val bytes = from.readBytes()
                    to.write(if(item.name!="project.json") bytes else
                        org.json.JSONObject(String(bytes)).also(change).toString().toByteArray())
                }
            }
        }
        return Uri.fromFile(copy)
    }

    @Test fun aBackupThatFailsHalfwayKeepsTheOlderFile() {
        val clip = File(File(context.filesDir,"photos/half").apply { mkdirs() },"clip").apply { writeBytes(ByteArray(5000)) }
        val scene = Scene(1,7,emptyList(),0,Format.STORY,mode=ProjectMode.STORY,
            videos=mapOf(0 to VideoClip(Uri.fromFile(clip).toString(),9000,1f,false)))
        store.save(60,Album(emptyList(),emptyList(),emptyList()),Draft(scene,0,0),0)
        val zip = File(context.cacheDir,"older.zip")
        store.backup(60,Uri.fromFile(zip))
        val older = zip.readBytes()
        assertTrue(clip.setReadable(false))
        try { assertThrows(java.io.IOException::class.java) { store.backup(60,Uri.fromFile(zip)) } }
        finally { clip.setReadable(true) }
        assertArrayEquals(older,zip.readBytes())
        assertTrue(context.cacheDir.list()!!.none { it.startsWith("chroma-backup-") })
        store.backup(60,Uri.fromFile(zip))
        java.util.zip.ZipFile(zip).use { assertNotNull("it can be replaced later",it.getEntry("complete")) }
    }

    @Test fun aProjectOverTheLimitSaysSoAndKeepsTheOlderFile() {
        val album = store.importAlbum(listOf(picture("big")))
        store.save(61,album,design(album),0)
        java.io.RandomAccessFile(album.uris[0].path!!,"rw").use { it.setLength(MAX_BACKUP_BYTES+1) }
        val zip = File(context.cacheDir,"limit.zip").apply { writeText("older") }
        assertThrows(BackupTooBig::class.java) { store.backup(61,Uri.fromFile(zip)) }
        assertEquals("older",zip.readText())
        File(album.uris[0].path!!).delete()
    }

    @Test fun aFullDestinationIsReportedAsLackOfSpace() {
        val album = store.importAlbum(listOf(picture("full")))
        store.save(62,album,design(album),0)
        val destination = Uri.parse("content://full/backup.zip")
        org.robolectric.Shadows.shadowOf(context.contentResolver).registerOutputStream(destination,object:java.io.OutputStream() {
            override fun write(b:Int):Unit = throw java.io.IOException("write failed: ENOSPC (No space left on device)")
        })
        assertThrows(BackupNoSpace::class.java) { store.backup(62,destination) }
    }

    @Test fun aBackupWithEndlessListsIsRejected() {
        val zip = File(context.cacheDir,"deep.zip")
        java.util.zip.ZipOutputStream(zip.outputStream()).use {
            it.putNextEntry(java.util.zip.ZipEntry("project.json"))
            it.write(("{\"a\":"+"[".repeat(100_000)).toByteArray())
        }
        val before = File(context.filesDir,"photos").list().orEmpty().size
        assertThrows(IllegalArgumentException::class.java) { store.restore(Uri.fromFile(zip)) }
        assertEquals(before,File(context.filesDir,"photos").list().orEmpty().size)
    }

    @Test fun leftoversOfAnInterruptedExportAreRemoved() {
        val left = File(context.cacheDir,"chroma-export-1.mp4").apply { writeText("x") }
        val other = File(context.cacheDir,"other").apply { writeText("x") }
        store.clearTemporary()
        assertFalse(left.exists())
        assertTrue(other.exists())
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun aBackupThatCannotBeDrawnIsRejected() {
        val album = store.importAlbum(listOf(picture("a")))
        store.save(50,album,Draft(Scene(2,7,listOf(Node(album.photos[0],.1f,.1f,.4f,.3f)),0,Format.SQUARE),0,0),0)
        val zip = Uri.fromFile(File(context.cacheDir,"whole.zip"))
        store.backup(50,zip)
        val before = files()
        fun broken(vararg values: Pair<Int,Any>) = altered(zip) { data ->
            val layer = data.getJSONArray("layers").getJSONArray(0)
            values.forEach { (field,value) -> layer.put(field,value) }
        }
        // Positions in the saved layer: 1 to 5 are x, y, w, h and zoom, 17 is the light leak and 26 hides it.
        val cases = listOf(arrayOf<Pair<Int,Any>>(3 to 1e-9,17 to 1),arrayOf(3 to 1e-9,17 to 1,26 to true),
            arrayOf(4 to 1e-9),arrayOf(3 to 65),arrayOf(1 to 1e9),arrayOf(2 to "NaN"),arrayOf(5 to 1e9),arrayOf(8 to 3),
            arrayOf(10 to 1e30),arrayOf(14 to "NaN"),arrayOf(17 to 2),arrayOf(25 to -1),arrayOf(32 to "NaN"),
            arrayOf(30 to org.json.JSONArray(listOf("NaN"))))
        for(case in cases) assertThrows(case.joinToString(),IllegalArgumentException::class.java) { store.restore(broken(*case)) }
        assertEquals("nothing is left behind",before,files())
        store.restore(broken())
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun aRichBackupStillRestores() {
        val svg = File(context.cacheDir,"art.svg").apply { writeText("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 9 9"><circle cx="4" cy="4" r="4"/></svg>""") }
        val photo = store.importAlbum(listOf(picture("a")))
        val album = Album(photo.images+store.importAlbum(listOf(Uri.fromFile(svg)),true).images,
            photo.uris+store.importAlbum(listOf(Uri.fromFile(svg)),true).uris)
        val node = Node(album.photos[0],.1f,.1f,.4f,.3f,zoom=4f,turns=3,panX=-1f,panY=1f,look=Look.MONO,strength=.5f,
            grain=1f,vignette=1f,leak=1f,opacity=.5f,manual=Focus(.2f,1f),finish=Finish(-1f,1f,-1f,1f,1f,1f,8))
        val nodes = Frame.entries.map { node.copy(frame=it,tilt=1085f) }+Cut.entries.map { node.copy(cut=it) }+listOf(
            node.copy(photo=album.photos[1],x=-.3f,w=12f,h=6f),
            // A small layer inside a group that was made much smaller.
            node.copy(w=.00025f,h=.0001f,group=1),
            node.copy(x=2.5f,hidden=true,opacity=0f), node.copy(x=-60f,w=64f),
            node.copy(clipMin=.1f,clipMax=.3f,contour=listOf(Vertex(.1f,.1f),Vertex(.9f,.2f),Vertex(.5f,.9f))),
            node.copy(photo=graphic,kind=Kind.TEXT,text="ñ\nHola",font=Lettering.entries.lastIndex),
            node.copy(photo=graphic,kind=Kind.PAPER,font=2), node.copy(photo=graphic,kind=Kind.SLOT,typeKey="chroma.photo-slot"))
        val scene = Scene(2,7,nodes,0,Format.STORY,free=true,backgrounds=mapOf(1 to 9)).insertResource(WinterCollection.entries.last(),1)
        store.save(51,album,Draft(scene,4,5),1)
        val zip = Uri.fromFile(File(context.cacheDir,"rich.zip"))
        store.backup(51,zip)
        val draft = store.restore(zip).draft
        assertEquals(scene.nodes.map { it.copy(photo=graphic) },draft.scene.nodes.map { it.copy(photo=graphic) })
        // The first versions only saved the photo, its place, the zoom and the turns.
        val old = store.restore(altered(zip) { data ->
            val layers = data.getJSONArray("layers")
            for(i in 0 until layers.length()) layers.put(i,org.json.JSONArray(listOf(0,.1,.1,.4,.3,1,1)))
        }).draft.scene.nodes
        assertEquals(scene.nodes.size,old.size)
        assertTrue(old.all { it.opacity==1f && it.turns==1 })
    }
}
