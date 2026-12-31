package dev.chroma.smoke

import android.graphics.Bitmap
import android.net.Uri
import android.os.Looper
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

// The messages are checked in Spanish.
@Config(qualifiers="es")
@RunWith(RobolectricTestRunner::class)
class StudioTest {
    private lateinit var studio: Studio
    @Before fun setUp() {
        ImportedFonts.init(RuntimeEnvironment.getApplication())
        studio = Studio(RuntimeEnvironment.getApplication())
        studio.start()
        settle()
        assertNull("the first start asks what to create",studio.draft)
        studio.example()
        settle()
    }
    private fun settle() {
        val limit = System.currentTimeMillis()+20_000
        do { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) } while (studio.busy && System.currentTimeMillis()<limit)
        assertFalse("still busy",studio.busy)
    }

    @Test fun exportMessagesTellWhatHappened() {
        val resources=RuntimeEnvironment.getApplication().resources
        val file=Uri.EMPTY
        assertEquals("1 archivo guardado en Pictures/CHROMA.",Exported(listOf(file),0,false,null).message(resources))
        val mixed=Exported(listOf(file,file),1,false,true)
        assertEquals("*/*",mixed.mime)
        assertEquals("2 archivos guardados en Pictures/CHROMA y Movies/CHROMA.\n\nHay una copia editable en Mis posts.",mixed.message(resources))
        assertEquals("video/mp4",mixed.copy(videos=2).mime)
        assertEquals("2 archivos guardados en la carpeta elegida.\n\nNo se pudo guardar la copia editable en Mis posts.",
            mixed.copy(chosenFolder=true,copy=false).message(resources))
        assertEquals("Páginas vacías: 2, 3.\n\nHay 1 espacio sin foto y no aparecerá en la exportación.",
            ExportGaps(listOf(2,3),1).message(resources))
        assertEquals("La página 1 está vacía.\n\nHay 2 espacios sin foto y no aparecerán en la exportación.",
            ExportGaps(listOf(1),2).message(resources))
    }

    @Test @Config(qualifiers="en") fun exportMessagesAreInEnglishElsewhere() {
        val resources=RuntimeEnvironment.getApplication().resources
        assertEquals("1 file saved in Pictures/CHROMA.",Exported(listOf(Uri.EMPTY),0,false,null).message(resources))
        assertEquals("Blank pages: 2, 3.\n\n2 photo slots are empty and won’t appear in the export.",
            ExportGaps(listOf(2,3),2).message(resources))
    }

    @Test fun draftsAreNumberedUntilTheyGetAName() {
        val resources=RuntimeEnvironment.getApplication().resources
        fun titles()=studio.store.entries(false).sortedBy { it.id }.map { it.title(resources) }
        studio.work { studio.create(studio.album!!,studio.draft!!.scene) }; settle()
        studio.work { studio.persist() }
        settle()
        assertEquals(listOf("Borrador 1","Borrador 2"),titles())
        // A backup that cannot be read must not use up a number.
        val broken=File(RuntimeEnvironment.getApplication().cacheDir,"broken.zip").apply { writeText("no") }
        studio.restore(listOf(Uri.fromFile(broken)))
        settle()
        assertEquals(2,titles().size)
        studio.store.describe(studio.store.entries(false).minBy { it.id },"Lisboa",false)
        studio.work { studio.create(studio.album!!,studio.draft!!.scene) }; settle()
        studio.work { studio.persist() }
        settle()
        assertEquals(listOf("Lisboa","Borrador 2","Borrador 3"),titles())
        // Drafts from earlier versions have no number.
        studio.store.save(5,studio.album!!,studio.draft!!,0)
        assertNull(studio.store.entries(false).first { it.id==5L }.title(resources))
        studio.store.archive(studio.album!!,studio.draft!!,true)
        assertNull(studio.store.entries(true).single().title(resources))
    }

    @Test fun startupRunsEvenIfAPickerResultGetsAhead() {
        val late=Studio(RuntimeEnvironment.getApplication())
        // Queued like an import, but it ends only when told, so the order never depends on timing.
        val picked=CompletableDeferred<Unit>()
        late.work(true) { picked.await() }
        assertTrue(late.busy)
        late.start()
        assertFalse(late.ready)
        picked.complete(Unit)
        val limit=System.currentTimeMillis()+20_000
        do { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) } while(late.busy && System.currentTimeMillis()<limit)
        assertTrue(late.ready)
        assertEquals(studio.project,late.project)
        assertNotNull(late.draft)
    }

    @Test fun exampleIsSaved() {
        assertNotNull(studio.draft)
        assertTrue(studio.project in studio.store.ids())
    }

    @Test fun deletedCurrentProjectDoesNotComeBack() {
        val old = studio.project
        studio.save(); studio.draft = studio.draft!!.copy(round=9)
        var done = false
        studio.delete(studio.store.entries(false).first { it.id==old }) { done=true }
        settle()
        assertTrue(done)
        assertFalse(old in studio.store.ids())
        assertEquals(0L,studio.project)
        assertNull(studio.draft)
        assertTrue(studio.store.ids().isEmpty())
        assertEquals(old,studio.store.trashEntries().single().id)
        studio=Studio(RuntimeEnvironment.getApplication())
        studio.start()
        settle()
        assertTrue(studio.ready)
        assertTrue(studio.store.ids().isEmpty())
        assertNull(studio.draft)
        studio.manage(studio.store.trashEntries(),GalleryAction.RECOVER)
        settle()
        assertEquals(old,studio.project)
        assertEquals(9,studio.draft!!.round)
    }

    @Test fun deletingActiveBatchReturnsToSurvivingDesign() {
        val original=studio.project
        val album=studio.album!!
        val scene=studio.draft!!.scene
        repeat(2) {
            studio.work { studio.create(album,scene) }; settle()
            studio.work { studio.persist() }
            settle()
        }
        studio.manage(studio.store.entries(false).filterNot { it.id==original },GalleryAction.DELETE)
        settle()
        assertEquals(original,studio.project)
        assertEquals(listOf(original),studio.store.ids())
        assertEquals(2,studio.store.trashEntries().size)
        assertTrue(studio.draft!!.scene.nodes.isNotEmpty())
    }

    @Test fun clearAllKeepsPostsAndDoesNotSaveABlankPage() {
        val album=studio.album!!
        val scene=studio.draft!!.scene
        val post=studio.store.archive(album,studio.draft!!,false)
        studio.work { studio.create(album,scene) }; settle()
        studio.work { studio.persist() }
        settle()
        studio.manage(studio.store.entries(false),GalleryAction.DELETE)
        settle()
        assertNull(studio.draft)
        assertTrue(studio.store.ids().isEmpty())
        assertEquals(2,studio.store.trashEntries().size)
        assertEquals(post,studio.store.entries(true).single().id)
        studio.choose(studio.store.entries(true).single())
        settle()
        assertEquals(1,studio.store.ids().size)
        assertTrue(studio.draft!!.scene.nodes.isNotEmpty())
    }

    @Test fun choosingAnotherProjectSavesTheCurrentOne() {
        val first = studio.project
        studio.work { studio.create(studio.album!!,studio.draft!!.scene) }; settle()
        studio.draft = studio.draft!!.copy(round=42)
        val second = studio.project
        studio.choose(studio.store.entries(false).first { it.id==first })
        settle()
        assertEquals(first,studio.project)
        assertEquals(42,studio.store.open(second).second.round)
    }

    @Test fun pickerResultsWaitForTheirTurn() {
        val gate = CompletableDeferred<Unit>()
        val order = mutableListOf<Int>()
        studio.work { gate.await(); order+=1 }
        studio.work { order+=2 }
        studio.work(queued=true) { order+=3 }
        shadowOf(Looper.getMainLooper()).idle()
        gate.complete(Unit)
        settle()
        assertEquals(listOf(1,3),order)
    }

    @Test fun failuresReleaseTheEditor() {
        studio.work { throw OutOfMemoryError() }
        settle()
        studio.work { throw IllegalStateException() }
        settle()
    }

    private val files get() = RuntimeEnvironment.getApplication().filesDir
    private fun saved(album: Album, scene: Scene): Long {
        studio.work { studio.create(album,scene) }; settle()
        studio.work { studio.persist() }
        settle()
        return studio.project
    }
    // A healthy draft, a newer one that cannot be opened and the open one.
    private fun damagedNeighbour(): Pair<Long,Long> {
        val healthy = studio.project
        val album = studio.album!!
        val scene = studio.draft!!.scene
        val broken = saved(album,scene)
        val file = File(files,"projects/$broken.json")
        file.writeText(org.json.JSONObject(file.readText()).put("version",99).toString())
        return healthy to saved(album,scene)
    }

    @Test fun trashingSkipsADamagedNeighbour() {
        val (healthy,open) = damagedNeighbour()
        studio.manage(studio.store.entries(false).filter { it.id==open },GalleryAction.DELETE)
        settle()
        assertEquals("En la papelera · 1",studio.batchNotice)
        assertEquals(open,studio.store.trashEntries().single().id)
        assertEquals(healthy,studio.project)
    }

    @Test fun menuTrashFinishesWithADamagedNeighbour() {
        val (healthy,open) = damagedNeighbour()
        var done = false
        studio.delete(studio.store.entries(false).first { it.id==open }) { done=true }
        settle()
        assertTrue(done)
        assertEquals(healthy,studio.project)
    }

    @Test fun startupFailureStillShowsTheStartScreen() {
        val projects = File(files,"projects")
        assertTrue(projects.deleteRecursively())
        projects.writeText("not a folder")
        studio = Studio(RuntimeEnvironment.getApplication())
        studio.start()
        settle()
        assertTrue(studio.ready)
        assertNull(studio.draft)
    }

    private fun blockSaving(id: Long) {
        assertTrue(File(files,"projects/$id.tmp").mkdirs())
        File(files,"projects/$id.tmp/block").writeText("")
    }

    @Test fun openDraftCanBeTrashedWhenItsLastEditCannotBeSaved() {
        val id = studio.project
        val round = studio.draft!!.round
        blockSaving(id)
        studio.draft = studio.draft!!.copy(round=9)
        studio.manage(studio.store.entries(false),GalleryAction.DELETE)
        settle()
        assertEquals(id,studio.store.trashEntries().single().id)
        assertEquals("En la papelera · 1. No se pudo guardar el último cambio.",studio.batchNotice)
        studio.manage(studio.store.trashEntries(),GalleryAction.RECOVER)
        settle()
        assertEquals(round,studio.draft!!.round)
    }

    @Test fun failedTrashKeepsTheOpenDraftAndItsEdits() {
        val id = studio.project
        blockSaving(id)
        studio.save(); studio.draft = studio.draft!!.copy(round=9)
        val open = studio.store.entries(false).single()
        studio.manage(listOf(open,open.copy(id=9876)),GalleryAction.DELETE)
        settle()
        assertEquals("No se completó la operación. Revisa la lista actualizada.",studio.batchNotice)
        assertEquals(id,studio.project)
        assertEquals(9,studio.draft!!.round)
        assertEquals(1,studio.history.size)
        assertTrue(studio.store.trashEntries().isEmpty())
    }

    // The ways to open a new project that do not go through a dialog, while the last edit cannot be written.
    @Test fun leavingAProjectNeverDropsAnEditThatCannotBeSaved() {
        val id = studio.project
        val zip = Uri.fromFile(File(files,"copy.zip"))
        studio.store.backup(id,zip)
        blockSaving(id)
        studio.save(); studio.draft = studio.draft!!.copy(round=9)
        val image = File(files,"new.png").apply { outputStream().use { sample(0).compress(Bitmap.CompressFormat.PNG,100,it) } }
        val ways = listOf<Pair<String,()->Unit>>(
            "canvas" to { studio.work { studio.create(Album(emptyList(),emptyList()),Scene(1,0,emptyList(),0,Format.SQUARE)) } },
            "photos" to { studio.import(listOf(Uri.fromFile(image))) },
            "restore" to { studio.restore(listOf(zip)) },
            "example" to { studio.example() },
            "duplicate" to { studio.duplicate() })
        for ((name,leave) in ways) {
            leave()
            settle()
            assertEquals(name,id,studio.project)
            assertEquals(name,9,studio.draft!!.round)
            assertEquals(name,1,studio.history.size)
        }
        assertTrue(File(files,"projects/$id.tmp").deleteRecursively())
        studio.duplicate()
        settle()
        assertNotEquals(id,studio.project)
        assertEquals(9,studio.store.open(id).second.round)
    }

    // Two windows would each save their own version of the same project.
    @Test fun onlyOneWindow() {
        val app = RuntimeEnvironment.getApplication()
        val info = app.packageManager.getActivityInfo(android.content.ComponentName(app,MainActivity::class.java),0)
        assertEquals(android.content.pm.ActivityInfo.LAUNCH_SINGLE_TASK,info.launchMode)
    }

    @Test fun anExportFolderThatArrivesEarlyWaitsForItsProject() {
        val app=RuntimeEnvironment.getApplication()
        val id=studio.project
        val again=Studio(app)
        again.start()
        assertEquals("not open yet",0L,again.project)
        again.export(Uri.parse("content://nowhere/tree/x"),null,id)
        studio=again
        settle()
        val told=mutableListOf<String>()
        kotlinx.coroutines.runBlocking {
            kotlinx.coroutines.withTimeoutOrNull(500) { again.messages.collect { told+=it } }
        }
        assertEquals(id,again.project)
        assertTrue("it was tried: $told",again.exported!=null || told.isNotEmpty())
    }

    @Test fun anExportFolderForAnotherProjectIsIgnored() {
        studio.export(Uri.parse("content://nowhere/tree/x"),null,studio.project+1)
        settle()
        assertNull(studio.exported)
        assertNull(studio.exportProgress)
    }
}
