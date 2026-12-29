package dev.chroma.smoke

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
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

data class Album(val images: List<Bitmap>, val uris: List<Uri>, val photos:List<Photo> = analyzeAlbum(images)) {
    fun sources() = if (uris.isEmpty()) images.indices.map { Uri.parse("sample:$it") } else uris
}
data class Draft(val scene: Scene, val style: Int, val round: Int)

// Owns the open project and every long operation, so that both outlive a rotation.
class Studio(app: Application) : AndroidViewModel(app) {
    private companion object { val sessions = AtomicInteger() }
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
    var reference by mutableStateOf<Pair<Bitmap,Reference>?>(null)

    private val inbox = Channel<String>(Channel.UNLIMITED)
    val messages = inbox.receiveAsFlow()
    fun message(text: String) { inbox.trySend(text) }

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
        message("No se pudo completar. Comprueba los archivos y el espacio disponible.")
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
            message("No se pudieron guardar los cambios. Revisa el espacio disponible.")
        }
    }

    fun save(resources:Album?=album) {
        redo.clear()
        draft?.let { history.add(it to requireNotNull(resources)) }
        if (history.size > 40) history.removeAt(0)
    }

    fun activate(id: Long, loaded: Triple<Album,Draft,Int>) {
        project = id
        album = loaded.first
        draft = loaded.second
        page = loaded.third
        selected = -1
        reference = null
        history.clear(); redo.clear()
    }
    fun create(resources: Album, scene: Scene) = activate(store.newId(),Triple(resources,Draft(scene,0,0),0))

    var ready by mutableStateOf(false)
        private set
    private var started = false
    fun start() {
        if (started) return
        started = true
        work {
            val last = withContext(Dispatchers.IO) {
                val ids = store.ids()
                store.last.takeIf { it in ids } ?: store.nextDesign() ?: 0L
            }
            if (last != 0L) try { open(last) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                Log.e("CHROMA","Proyecto ilegible",e)
                message("No se pudo recuperar el proyecto. Sigue en Proyectos.")
            }
            if (album == null && !store.initialized && last==0L) load(withContext(Dispatchers.Default) { Album(List(6,::sample),emptyList()) })
            ready=true
            persist()
            cleanup()
        }
    }

    private suspend fun open(id: Long) {
        val loaded = withContext(Dispatchers.IO) { store.open(id) }
        activate(id,loaded)
        opened(loaded)
        store.markOpened(id)
    }
    private suspend fun load(value: Album) {
        val (style,scene) = withContext(Dispatchers.Default) {
            val style = direct(value.photos).style
            style to editorial(value.photos,minOf(3,value.photos.size),Format.PORTRAIT,style,0)
        }
        activate(store.newId(),Triple(value,Draft(scene,style.code,0),0))
    }

    fun import(files: List<Uri>) = work(true) { load(withContext(Dispatchers.IO) { store.importAlbum(files) }) }

    fun choose(entry: ProjectEntry) = work {
        val title = entry.name.ifBlank { entry.date }
        opening = title
        try {
            persist()
            if (entry.post) {
                activate(store.newId(),withContext(Dispatchers.IO) { store.copyPost(entry) })
                message("Copia editable creada")
            } else {
                open(entry.id)
                message("Abierto · $title")
            }
        } finally { opening = null }
    }

    var batchRevision by mutableIntStateOf(0)
        private set
    var batchNotice by mutableStateOf("")
        private set

    fun manage(entries: List<ProjectEntry>, action: GalleryAction) = work(true) {
        try {
            val count = changeLibrary(entries,action)
            if (action == GalleryAction.PURGE) cleanup()
            batchNotice = when(action) {
                GalleryAction.DELETE -> "En la papelera · $count"
                GalleryAction.RECOVER -> "Restaurados · $count"
                GalleryAction.PURGE -> "Eliminados definitivamente · $count"
                GalleryAction.STAR -> "Añadidos a favoritos · $count"
                GalleryAction.UNSTAR -> "Quitados de favoritos · $count"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("CHROMA","Gestión de proyectos",e)
            batchNotice = "No se completó la operación. Revisa la lista actualizada."
        } finally {
            batchRevision++
        }
    }

    private suspend fun changeLibrary(entries:List<ProjectEntry>, action:GalleryAction):Int {
        val leaving = action==GalleryAction.DELETE && entries.any { !it.post && it.id==project }
        if(leaving) {
            // Finish the last edit before detaching the editor. Never persist a placeholder.
            persist()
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
        try {
            return saving.withLock {
                withContext(Dispatchers.IO) { store.manage(entries,project,action) }
            }
        } finally {
            if(leaving || (project==0L && action==GalleryAction.RECOVER)) {
                val next=withContext(Dispatchers.IO) { store.nextDesign() }
                if(next!=null) open(next)
            }
        }
    }

    fun delete(entry: ProjectEntry, done: () -> Unit) = work(true) {
        changeLibrary(listOf(entry), GalleryAction.DELETE)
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
            try { store.sweep(live) }
            catch (e: Exception) { Log.w("CHROMA","No se pudieron revisar las copias sin uso",e) }
        }
    }

    fun backup(destination: Uri) = work(true) {
        persist()
        val id = project
        withContext(Dispatchers.IO) { store.backup(id,destination) }
        message("Respaldo guardado con sus archivos")
    }
    fun restore(source: Uri) = work(true) {
        persist()
        activate(store.newId(),withContext(Dispatchers.IO) { store.restore(source) })
        message("Restaurado como proyecto nuevo")
    }

    private var exportJob by mutableStateOf<Job?>(null)
    val exporting get() = exportJob!=null
    fun cancelExport() {
        exportJob?.cancel()
        message("Exportación cancelada")
    }
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun export(folder: Uri?,pageIndex:Int?=null) = work(true) {
        val resources = album ?: return@work
        val design = draft ?: return@work
        val context = getApplication<Application>()
        exportJob=currentCoroutineContext()[Job]
        try {
            withContext(Dispatchers.IO) {
                context.export(design.scene,folder,pageIndex,reusing { context.originalPhoto(resources,it) })
            }
        } finally { exportJob=null }
        if(pageIndex!=null) {
            message("Página ${pageIndex+1} exportada")
            return@work
        }
        try {
            withContext(Dispatchers.IO) { store.archive(resources,design,true) }
            message("${design.scene.pages} archivos exportados · Guardado en Mis posts")
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            Log.e("CHROMA","Archivo fallido",e)
            message("Archivos exportados. No se pudo guardar la copia en Mis posts.")
        }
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
