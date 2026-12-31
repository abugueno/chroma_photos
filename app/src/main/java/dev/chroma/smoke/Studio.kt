package dev.chroma.smoke

import android.app.Application
import android.graphics.Bitmap
import android.content.res.Resources
import android.net.Uri
import android.provider.DocumentsContract
import androidx.annotation.StringRes
import android.util.Log
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class Album(val images: List<Bitmap>, val uris: List<Uri>, val photos:List<Photo> = analyzeAlbum(images),
    /** Photos that could not be read when the project was opened. */
    val lost:Int=0) {
    fun sources() = if (uris.isEmpty()) images.indices.map { Uri.parse("sample:$it") } else uris
}
// The open project has changes that could not be written, so it cannot be left.
private class UnsavedChanges(cause:Exception):Exception(cause)

data class Draft(val scene: Scene, val style: Int, val round: Int)

// Owns the open project and every long operation, so that both outlive a rotation.
class Studio(app: Application) : AndroidViewModel(app) {
    private companion object {
        val sessions = AtomicInteger()
    }
    val store = Projects.get(app)

    var project by mutableLongStateOf(0L)
    var selected by mutableIntStateOf(-1)
    var album by mutableStateOf<Album?>(null)
    var draft by mutableStateOf<Draft?>(null)
    var page by mutableIntStateOf(0)
    var clipboard by mutableStateOf<Pair<List<Node>,Album>?>(null)
    val redo = mutableStateListOf<Pair<Draft,Album>>()
    val history = mutableStateListOf<Pair<Draft,Album>>()
    var pending by mutableStateOf<List<Uri>>(emptyList())
    var opening by mutableStateOf<String?>(null)
    /** A video that was just chosen and has not been placed yet: its page and the clip. */
    var incoming by mutableStateOf<Pair<Int,VideoClip>?>(null)
    var reference by mutableStateOf<Pair<Bitmap,Reference>?>(null)

    private val inbox = Channel<String>(Channel.UNLIMITED)
    val messages = inbox.receiveAsFlow()
    fun message(@StringRes id: Int,vararg args: Any) { inbox.trySend(text(id,*args)) }
    fun text(@StringRes id: Int,vararg args: Any) = getApplication<Application>().getString(id,*args)

    private val turn = Mutex()
    private var jobs by mutableIntStateOf(0)
    val busy get() = jobs>0

    init { sessions.incrementAndGet() }
    override fun onCleared() { sessions.decrementAndGet() }

    // One operation at a time. Results coming back from a system picker wait instead of being dropped.
    fun work(queued: Boolean = false, action: suspend () -> Unit) {
        if (busy && !queued) return
        jobs++
        viewModelScope.launch {
            try { turn.withLock { action(); persist() } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { failed(e) }
            catch (e: OutOfMemoryError) { failed(e) }
            finally { jobs-- }
        }
    }
    private fun failed(e: Throwable) {
        Log.e("CHROMA","Operación fallida",e)
        when(e) {
            is PageExportFailure -> message(R.string.export_failed_page,
                e.progress.page+1,e.progress.format,text(e.reason))
            is UnsupportedHdrVideo -> message(R.string.hdr_unsupported)
            is BackupTooBig, is BackupNoSpace -> inbox.trySend(backupProblem(e))
            is UnsavedChanges -> message(R.string.changes_unsaved)
            else -> message(R.string.operation_failed)
        }
    }

    // A loaded draft is already on disk. Opening it should never rewrite its layers.
    private var persistedId = 0L
    private var persisted: Triple<Album,Draft,Int>? = null
    private val saving = Mutex()
    private fun opened(snapshot: Triple<Album,Draft,Int>) {
        persistedId = project
        persisted = snapshot
    }
    // Takes the snapshot now and writes in call order. Throws if the project could not be written.
    suspend fun persist() {
        val resources = album ?: return
        val design = draft ?: return
        val id = project
        val at = page
        withContext(NonCancellable) { saving.withLock {
            if (project!=id && project==0L) return@withLock
            val previous = persisted
            if (persistedId==id && previous!=null && previous.first===resources &&
                previous.second===design && previous.third==at) return@withLock
            withContext(Dispatchers.IO) { store.save(id,resources,design,at) }
            persistedId = id
            persisted = Triple(resources,design,at)
        } }
    }
    suspend fun autosave() {
        try { persist() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            Log.e("CHROMA","Guardado fallido",e)
            message(R.string.changes_unsaved)
        }
    }

    fun save(resources:Album?=album) {
        redo.clear()
        draft?.let { history.add(it to requireNotNull(resources)) }
        if (history.size > 40) history.removeAt(0)
    }

    private fun activate(id: Long, loaded: Triple<Album,Draft,Int>) {
        project = id
        album = loaded.first
        draft = loaded.second
        page = loaded.third
        selected = -1
        reference = null
        incoming = null
        history.clear(); redo.clear()
    }
    // Nothing else holds the last edit, so every way out of a project goes through here.
    private suspend fun leave() {
        try { persist() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { throw UnsavedChanges(e) }
    }
    private suspend fun begin(loaded: Triple<Album,Draft,Int>) { leave(); activate(store.newDraft(),loaded) }
    /** Opens a new project. Call it inside [work]: it throws, and changes nothing, if the open one cannot be saved. */
    suspend fun create(resources: Album, scene: Scene) = begin(Triple(resources,Draft(scene,0,0),0))
    fun duplicate() = work {
        begin(Triple(album ?: return@work,draft ?: return@work,page))
        message(R.string.copy_created)
    }
    private fun tellLost(count: Int) {
        if (count>0) inbox.trySend(getApplication<Application>().resources.getQuantityString(R.plurals.photos_unreadable,count,count))
    }

    var ready by mutableStateOf(false)
        private set
    private var started = false
    fun start() {
        if (started) return
        started = true
        // Queued, so that it still runs when something else got in first.
        work(true) {
            // Whatever fails here, the start screen has to give access to the other projects.
            try {
                val ids = withContext(Dispatchers.IO) { store.ids() }
                val last = store.last.takeIf { it in ids }
                if (last != null) try { open(last) }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    Log.e("CHROMA","Proyecto ilegible",e)
                    message(R.string.project_unreadable)
                }
                else openNext()
            } finally { ready=true }
            persist()
            cleanup()
        }
    }

    private suspend fun open(id: Long) {
        val loaded = withContext(Dispatchers.IO) { store.open(id) }
        activate(id,loaded)
        opened(loaded)
        store.markOpened(id)
        tellLost(loaded.first.lost)
    }
    // Opens the newest design that can be read. A damaged one must not hide the rest.
    private suspend fun openNext(): Boolean {
        val designs = withContext(Dispatchers.IO) { store.designs() }.iterator()
        while (withContext(Dispatchers.IO) { designs.hasNext() }) {
            val id = designs.next()
            try { open(id); return true }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { Log.e("CHROMA","Proyecto ilegible",e) }
            catch (e: OutOfMemoryError) { Log.e("CHROMA","Proyecto ilegible",e) }
        }
        return false
    }
    private suspend fun load(value: Album) {
        val (style,scene) = withContext(Dispatchers.Default) {
            val style = direct(value.photos).style
            style to editorial(value.photos,minOf(3,value.photos.size),Format.PORTRAIT,style,0)
        }
        begin(Triple(value,Draft(scene,style.code,0),0))
    }

    fun example() = work { load(withContext(Dispatchers.Default) { Album(List(6,::sample),emptyList()) }) }
    fun import(files: List<Uri>) = work(true) { load(withContext(Dispatchers.IO) { store.importAlbum(files) }) }

    fun choose(entry: ProjectEntry) = work {
        val title = entry.title(getApplication<Application>().resources) ?: entry.date
        opening = title
        try {
            leave()
            if (entry.post) {
                val copy = withContext(Dispatchers.IO) { store.copyPost(entry) }
                activate(store.newDraft(),copy)
                message(R.string.editable_copy_created)
                tellLost(copy.first.lost)
            } else {
                open(entry.id)
                message(R.string.opened_project,title)
            }
        } finally { opening = null }
    }

    var batchRevision by mutableIntStateOf(0)
        private set
    var batchNotice by mutableStateOf("")
        private set

    fun manage(entries: List<ProjectEntry>, action: GalleryAction) = work(true) {
        try {
            val (count,unsaved) = changeLibrary(entries,action)
            if (action == GalleryAction.PURGE) cleanup()
            batchNotice = when(action) {
                GalleryAction.DELETE -> text(if(unsaved) R.string.batch_trashed_unsaved else R.string.batch_trashed,count)
                GalleryAction.RECOVER -> text(R.string.batch_restored,count)
                GalleryAction.PURGE -> text(R.string.batch_purged,count)
                GalleryAction.STAR -> text(R.string.batch_starred,count)
                GalleryAction.UNSTAR -> text(R.string.batch_unstarred,count)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("CHROMA","Gestión de proyectos",e)
            batchNotice = text(R.string.batch_failed)
        } finally {
            batchRevision++
        }
    }

    // Returns how many entries changed and whether the open draft lost an edit that could not be written.
    private suspend fun changeLibrary(entries:List<ProjectEntry>, action:GalleryAction):Pair<Int,Boolean> {
        val leaving = action==GalleryAction.DELETE && entries.any { !it.post && it.id==project }
        val current = project
        var unsaved = false
        var reattach = {}
        if(leaving) {
            // Finish the last edit before detaching the editor. Never persist a placeholder.
            // With a full disk the saved version can still be moved to the trash.
            try { persist() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { Log.e("CHROMA","Guardado fallido",e); unsaved = true }
            val open = Triple(requireNotNull(album),requireNotNull(draft),page)
            val written = persisted.takeIf { persistedId==current }
            val undo = history.toList()
            val again = redo.toList()
            reattach = {
                activate(current,open)
                persisted = written
                persistedId = if(written==null) 0L else current
                history.addAll(undo)
                redo.addAll(again)
            }
            project=0L
            draft=null
            album=null
            page=0
            selected=-1
            persisted=null
            persistedId=0L
            history.clear()
            redo.clear()
        }
        val count = try {
            saving.withLock {
                withContext(Dispatchers.IO) { store.manage(entries,project,action) }
            }
        } catch (e: Exception) {
            // Nothing else holds the unsaved edit, so keep it unless the draft did reach the trash.
            if(leaving) withContext(NonCancellable) {
                val kept = withContext(Dispatchers.IO) { runCatching { current in store.ids() }.getOrDefault(true) }
                if(kept) reattach() else openNext()
            }
            throw e
        }
        if(project==0L && (leaving || action==GalleryAction.RECOVER)) openNext()
        return count to unsaved
    }

    fun delete(entry: ProjectEntry, done: () -> Unit) = work(true) {
        val (_,unsaved) = changeLibrary(listOf(entry), GalleryAction.DELETE)
        if(unsaved) message(R.string.last_change_unsaved)
        done()
    }

    // Only runs inside work, so no import is in progress. Undo history and clipboard still need their photos.
    private suspend fun cleanup() {
        if (sessions.get()>1) return
        val live = (listOfNotNull(album,clipboard?.second)+history.map { it.second }+redo.map { it.second })
            .distinctBy { System.identityHashCode(it) }.flatMap { it.uris } +
            (listOfNotNull(draft)+history.map { it.first }+redo.map { it.first })
                .flatMap { it.scene.videos.values }.map { Uri.parse(it.source) }
        withContext(Dispatchers.IO) {
            store.clearTemporary()
            try { store.sweep(live) }
            catch (e: Exception) { Log.w("CHROMA","No se pudieron revisar las copias sin uso",e) }
        }
    }

    fun backup(destination: Uri) = work(true) {
        persist()
        val id = project
        val lost = withContext(Dispatchers.IO) { store.backup(id,destination) }
        if (lost==0) message(R.string.backup_saved)
        else inbox.trySend(getApplication<Application>().resources.getQuantityString(R.plurals.backup_incomplete,lost,lost))
    }
    fun restore(files: List<Uri>) = work(true) {
        leave()
        if (files.size==1) {
            val restored = withContext(Dispatchers.IO) { store.restore(files.single()) }
            if (restored.post) {
                withContext(Dispatchers.IO) { store.add(restored) }
                message(R.string.batch_restored,1)
            } else {
                begin(Triple(restored.album,restored.draft,restored.page))
                if (restored.name.isNotEmpty() || restored.favorite)
                    store.describe(ProjectEntry(project,false,restored.draft.scene.pages,false),restored.name,restored.favorite)
                message(R.string.restored_as_new)
            }
            tellLost(restored.album.lost)
            return@work
        }
        val context = getApplication<Application>()
        // The names start with the date of the project, so the list keeps its order.
        val sorted = withContext(Dispatchers.IO) { files.map { it to context.documentName(it) }.sortedBy { it.second } }
        try {
            oneByOne(true,sorted,{ it.second }) { (file,_),check ->
                val restored = store.restore(file,check)
                store.add(restored,check)
                restored.album.lost
            }
        } finally {
            // Also after cancelling, if some were restored.
            if (project==0L && viewModelScope.isActive) withContext(NonCancellable) { openNext() }
        }
    }

    /** Saves every draft and post, each in its own file, inside a new folder with the date. */
    fun backupAll(folder: Uri) = work(true) {
        leave()
        val context = getApplication<Application>()
        val entries = withContext(Dispatchers.IO) { store.entries(false)+store.entries(true) }
        if (entries.isEmpty()) return@work
        val day = java.text.SimpleDateFormat("yyyy-MM-dd HH.mm",java.util.Locale.ROOT).format(java.util.Date())
        val target = withContext(Dispatchers.IO) { context.newDocument(context.root(folder),DocumentsContract.Document.MIME_TYPE_DIR,"CHROMA $day") }
        var saved = 0
        try {
            oneByOne(false,entries,{ it.title(context.resources) ?: it.date }) { entry,check ->
                val file = context.newDocument(target,"application/zip","CHROMA-${entry.id}.zip")
                try { store.backup(entry.id,file,entry.post,check).also { saved++ } }
                catch (e: Throwable) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver,file) }
                    throw e
                }
            }
        } finally {
            if (saved==0) withContext(NonCancellable+Dispatchers.IO) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver,target) }
            }
        }
    }

    private var bulkJob: Job? = null
    internal var bulk by mutableStateOf<BulkProgress?>(null)
        private set
    /** Title and details, only when something went wrong. */
    var bulkReport by mutableStateOf<Pair<String,String>?>(null)
    fun cancelBulk() { bulkJob?.cancel() }

    // One that fails does not stop the rest. What is already done stays when the user cancels.
    private suspend fun <T> oneByOne(restoring: Boolean, items: List<T>, name: (T)->String, action: (T,()->Unit)->Int) {
        val job = requireNotNull(currentCoroutineContext()[Job])
        val failed = mutableListOf<Pair<String,Throwable>>()
        var done = 0
        val lost = mutableListOf<Pair<String,Int>>()
        bulkJob = job
        try {
            withContext(Dispatchers.IO) {
                items.forEachIndexed { i,item ->
                    job.ensureActive()
                    bulk = BulkProgress(restoring,i+1,items.size)
                    try {
                        val count = action(item) { job.ensureActive() }
                        done++
                        if (count>0) lost += name(item) to count
                    }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { Log.e("CHROMA","Operación fallida",e); failed += name(item) to e }
                    catch (e: OutOfMemoryError) { Log.e("CHROMA","Operación fallida",e); failed += name(item) to e }
                }
            }
        } finally {
            bulk = null
            bulkJob = null
            tellBulk(restoring,done,lost,failed)
        }
    }
    private fun tellBulk(restoring: Boolean, done: Int, lost: List<Pair<String,Int>>, failed: List<Pair<String,Throwable>>) {
        val resources = getApplication<Application>().resources
        val title = if (restoring) text(R.string.batch_restored,done) else resources.getQuantityString(R.plurals.projects_backed_up,done,done)
        if (failed.isEmpty() && lost.isEmpty()) {
            if (done>0) inbox.trySend(title)
            return
        }
        val (known,other) = failed.partition { it.second is BackupTooBig || it.second is BackupNoSpace }
        bulkReport = title to listOfNotNull(
            other.takeIf { it.isNotEmpty() }?.let { list ->
                text(if (restoring) R.string.not_restored else R.string.not_backed_up,list.joinToString { it.first })
            },
            *known.map { (name,e) -> "$name: "+backupProblem(e) }.toTypedArray(),
            if (lost.isEmpty()) null
            else if (restoring) lost.sumOf { it.second }.let { resources.getQuantityString(R.plurals.photos_unreadable,it,it) }
            else text(R.string.backed_up_without_photos,lost.joinToString { it.first })
        ).joinToString("\n\n")
    }
    private fun backupProblem(e: Throwable) = if (e is BackupTooBig) text(R.string.backup_too_big,
        android.text.format.Formatter.formatShortFileSize(getApplication(),e.bytes)) else text(R.string.backup_no_space)

    private var exportJob by mutableStateOf<Job?>(null)
    internal var exportProgress by mutableStateOf<ExportProgress?>(null)
        private set
    fun cancelExport() {
        exportJob?.cancel()
        message(R.string.export_cancelled)
    }
    var exported by mutableStateOf<Exported?>(null)
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    /** The folder may arrive before the project is open again, so [from] is checked once it is its turn. */
    fun export(folder: Uri?,pageIndex:Int?=null,from:Long=project) = work(true) {
        if (from!=project) return@work
        val resources = album ?: return@work
        val design = draft ?: return@work
        val context = getApplication<Application>()
        val firstPage=design.scene.exportSteps(pageIndex).first()
        exportJob=currentCoroutineContext()[Job]
        exportProgress=firstPage
        val files=try {
            withContext(Dispatchers.IO) {
                context.export(design.scene,folder,pageIndex,reusing { context.originalPhoto(resources,it) }) { progress ->
                    withContext(Dispatchers.Main.immediate) { exportProgress=progress }
                }
            }
        } finally {
            exportProgress=null
            exportJob=null
        }
        val videos=design.scene.exportPages(pageIndex).count { it in design.scene.videos }
        val copy=if(pageIndex!=null) null else try {
            withContext(Dispatchers.IO) { store.archive(resources,design,true) }
            true
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            Log.e("CHROMA","Archivo fallido",e)
            false
        }
        exported=Exported(files,videos,folder!=null,copy)
    }

    suspend fun compose(pages: Int, style: Int, round: Int, collage: Boolean = draft?.scene?.collage ?: true,
                strip: Boolean = draft?.scene?.strip ?: false) {
        val photos=requireNotNull(album).photos
        val format = draft?.scene?.format ?: Format.PORTRAIT
        val direction = Editorial.entries.find { it.code == style }
        val prior = draft?.scene
        val scene = withContext(Dispatchers.Default) {
            if (prior != null && prior.nodes.any { it.locked }) prior.varyUnlocked(round)
            else if (direction != null) editorial(photos,pages,format,direction,round,prior)
            else propose(photos,pages,style,round,format,collage,strip).keepTreatments(prior).protectSubjects().first
        }
        selected=-1
        save()
        draft = Draft(scene.copy(mode=prior?.mode ?: ProjectMode.CAROUSEL, videos=prior?.videos.orEmpty().filterKeys { it<scene.pages }),style,round)
        page = page.coerceAtMost(pages-1)
    }
}

/** A finished export. [copy] tells if Mis posts kept an editable copy, or null when a single page was exported. */
data class Exported(val files:List<Uri>,val videos:Int,val chosenFolder:Boolean,val copy:Boolean?) {
    val mime get()=when(videos) { 0 -> "image/jpeg"; files.size -> "video/mp4"; else -> "*/*" }
    fun message(resources:Resources):String {
        val count=resources.getQuantityString(R.plurals.files_saved,files.size,files.size)
        val saved=when {
            chosenFolder -> resources.getString(R.string.saved_in_folder,count)
            videos==0 -> resources.getString(R.string.saved_in,count,"Pictures/CHROMA")
            videos==files.size -> resources.getString(R.string.saved_in,count,"Movies/CHROMA")
            else -> resources.getString(R.string.saved_in_both,count,"Pictures/CHROMA","Movies/CHROMA")
        }
        val kept=copy?.let { resources.getString(if(it) R.string.copy_kept else R.string.copy_failed) }
        return listOfNotNull(saved,kept).joinToString("\n\n")
    }
}
