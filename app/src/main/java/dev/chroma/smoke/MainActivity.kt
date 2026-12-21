package dev.chroma.smoke

import android.graphics.Bitmap
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*

import kotlin.math.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.*

data class Album(val images: List<Bitmap>, val uris: List<Uri>, val photos:List<Photo> = analyzeAlbum(images)) {
    fun sources() = if (uris.isEmpty()) images.indices.map { Uri.parse("sample:$it") } else uris
}
data class Draft(val scene: Scene, val style: Int, val round: Int)
class Studio : ViewModel() {
    // A loaded draft is already on disk. Opening it should never rewrite its layers.
    private var persistedId = 0L
    private var persisted: Triple<Album,Draft,Int>? = null
    fun opened(snapshot: Triple<Album,Draft,Int>) {
        persistedId = project
        persisted = snapshot
    }
    fun persist(store: Projects) {
        val resources = album ?: return
        val design = draft ?: return
        val previous = persisted
        if (persistedId == project && previous != null && previous.first === resources &&
            previous.second === design && previous.third == page) return
        store.save(project,resources,design,page)
        opened(Triple(resources,design,page))
    }
    var project by mutableLongStateOf(0L)
    var selected by mutableIntStateOf(-1)
    var album by mutableStateOf<Album?>(null)
    var draft by mutableStateOf<Draft?>(null)
    var page by mutableIntStateOf(0)
    var clipboard by mutableStateOf<Pair<List<Node>,Album>?>(null)
    val redo = mutableStateListOf<Pair<Draft,Album>>()
    val history = mutableStateListOf<Pair<Draft,Album>>()
    fun save(resources:Album?=album) {
        redo.clear()
        draft?.let { history.add(it to requireNotNull(resources)) }
        if (history.size > 40) history.removeAt(0)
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
        draft = Draft(scene,style,round)
        page = page.coerceAtMost(pages-1)
    }
    suspend fun load(value: Album) {
        val pages=minOf(3,value.photos.size)
        val style=direct(value.photos).style
        val initial=withContext(Dispatchers.Default) { editorial(value.photos,pages,Format.PORTRAIT,style,0) }
        project = System.currentTimeMillis()
        album = value
        draft = Draft(initial,style.code,0)
        selected=-1
        history.clear(); redo.clear()
        page = 0
    }
}

class MainActivity : ComponentActivity() {
    private val studio by viewModels<Studio>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ImportedFonts.init(applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary=Lime,onPrimary=Color.Black,background=CanvasBg,surface=Panel,secondaryContainer=Color(0xff41492f),onSecondaryContainer=Lime)) {
                Surface(Modifier.fillMaxSize()) { Workspace(studio) }
            }
        }
    }
}

@Composable
fun Workspace(vm: Studio) {
    val context = LocalContext.current
    val host=androidx.compose.ui.platform.LocalView.current
    fun tick() { host.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
    val store = remember { Projects(context.applicationContext) }
    var library by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<List<Uri>>(emptyList()) }
    fun message(text: String) { scope.launch { snackbar.showSnackbar(text) } }
    fun work(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                android.util.Log.e("CHROMA","Operación fallida",e)
                message("No se pudo completar. Comprueba los archivos y el espacio disponible.")
            } finally { busy = false }
        }
    }
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia(12)) { files ->
        if (files.size > 12) message("Selecciona de 1 a 12 fotos. Se conserva el diseño actual.")
        else pending = files
    }
    if (pending.isNotEmpty()) {
        val files = pending
        val count = if (files.size == 1) "1 foto" else "${files.size} fotos"
        AlertDialog(
            onDismissRequest = { pending = emptyList() },
            title = { Text("¿Importar $count?") },
            text = { Text("Se creará un proyecto nuevo con copias locales. El anterior seguirá en Proyectos.") },
            confirmButton = {
                Button(onClick = {
                    pending = emptyList()
                    work {
                        vm.load(withContext(Dispatchers.IO) {
                            store.importAlbum(files)
                        })
                    }
                }) { Text("Importar") }
            },
            dismissButton = {
                TextButton(onClick = { pending = emptyList() }) { Text("Volver al editor") }
            }
        )
    }
    fun exportTo(folder: Uri?) {
        val album = vm.album ?: return
        val exportedDraft=vm.draft!!
        val scene = exportedDraft.scene
        work {
            withContext(Dispatchers.IO) {
                context.export(scene,folder) { id ->
                    context.originalPhoto(album,id)
                }
            }
            try {
                withContext(Dispatchers.IO) { store.archive(album,exportedDraft,true) }
                message("${scene.pages} JPG exportados · Guardado en Mis posts")
            } catch(e:Exception) {
                if(e is CancellationException) throw e
                message("JPG exportados. No se pudo guardar la copia en Mis posts.")
            }
        }
    }
    val tree = rememberLauncherForActivityResult(OpenDocumentTree()) { if (it != null) exportTo(it) }
    fun activate(id:Long, loaded:Triple<Album,Draft,Int>) {
        val (album,draft,page) = loaded
        vm.project = id
        vm.album = album
        vm.draft = draft
        vm.page = page
        vm.selected = -1
        vm.history.clear(); vm.redo.clear()
    }
    var opening by remember { mutableStateOf<String?>(null) }
    suspend fun openProject(id:Long) {
        val loaded = withContext(Dispatchers.IO) { store.open(id) }
        activate(id,loaded)
        vm.opened(loaded)
        store.markOpened(id)
    }
    val backup = rememberLauncherForActivityResult(CreateDocument("application/zip")) { uri ->
        if(uri!=null) work {
            val id=vm.project
            withContext(Dispatchers.IO) { store.backup(id,uri) }
            message("Respaldo guardado con sus imágenes")
        }
    }
    val restore = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if(uri!=null) work {
            val loaded=withContext(Dispatchers.IO) { store.restore(uri) }
            var id=System.currentTimeMillis()
            while(id in store.ids()) id++
            activate(id,loaded)
            message("Restaurado como proyecto nuevo")
        }
    }
    LaunchedEffect(Unit) {
        if (vm.album == null) {
            if (store.last != 0L) try {
                openProject(store.last)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                message("No se pudo recuperar el proyecto. Sigue en Proyectos.")
            }
            if (vm.album == null) vm.load(withContext(Dispatchers.Default) { Album(List(6,::sample),emptyList()) })
        }
    }
    var transforming by remember { mutableStateOf(false) }
    if(!transforming) LaunchedEffect(vm.project,vm.draft,vm.page,vm.album) {
        vm.persist(store)
    }
    if(library) ProjectGallery(store,vm.project,
        close={library=false},
        choose={entry ->
            library=false
            if(entry.post || vm.project!=entry.id) work {
                val title=entry.name.ifBlank { entry.date }
                opening=title
                try {
                    vm.persist(store)
                    if(entry.post) {
                        val loaded=withContext(Dispatchers.IO) { store.copyPost(entry) }
                        var id=System.currentTimeMillis()
                        while(id in store.ids()) id++
                        activate(id,loaded)
                        vm.persist(store)
                        message("Copia editable creada")
                    } else {
                        openProject(entry.id)
                        message("Abierto · $title")
                    }
                } finally { opening=null }
            }
        },
        deletedCurrent={
            library=false
            activate(System.currentTimeMillis(),Triple(Album(emptyList(),emptyList(),emptyList()),
                Draft(Scene(1,0xfffffcf4.toInt(),emptyList(),0,Format.PORTRAIT,free=true),0,0),0))
        },
        archive={store.archive(requireNotNull(vm.album),requireNotNull(vm.draft),false)},
        backup={library=false;backup.launch("CHROMA-${vm.project}.zip")},
        restore={library=false;restore.launch(arrayOf("application/zip","application/x-zip-compressed"))},
        duplicate={
            library=false
            vm.project=System.currentTimeMillis()
            vm.history.clear();vm.redo.clear()
            message("Copia creada")
        })
    var create by remember { mutableStateOf(false) }
    val draft = vm.draft
    val album = vm.album
    if (draft==null || album==null) {
        Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if(opening!=null) {
        androidx.activity.compose.BackHandler { }
        Column(Modifier.fillMaxSize().background(CanvasBg),horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.Center) {
            CircularProgressIndicator(color=Lime)
            Text("Abriendo proyecto",Modifier.padding(16.dp),fontWeight=FontWeight.Bold)
            Text(opening.orEmpty(),color=Lime)
        }
        return
    }
    key(vm.project) {
    val scene=draft.scene
    val fixed=scene.nodes.any { it.locked }
    val index=vm.selected
    val node=scene.nodes.getOrNull(index)
    var panel by remember(vm.project) { mutableStateOf("") }
    var dialog by remember(vm.project) { mutableStateOf("") }
    var grid by remember { mutableIntStateOf(0) }
    var guide by remember(vm.page,vm.project) { mutableStateOf<SnapResult?>(null) }
    var cropTarget by remember(vm.project) { mutableIntStateOf(-1) }
    val crop=index>=0 && cropTarget==index
    val cropMode by rememberUpdatedState(crop)
    var multi by remember(vm.project) { mutableStateOf(false) }
    var extras by remember(vm.project) { mutableStateOf(emptySet<Int>()) }
    fun collection(i:Int):Set<Int> {
        val n=scene.nodes.getOrNull(i) ?: return emptySet()
        return if(n.group==0) setOf(i) else scene.nodes.indices.filter { scene.nodes[it].group==n.group }.toSet()
    }
    val ids=(collection(index)+extras).filter { it in scene.nodes.indices }.toSet()
    val editable=ids.none { scene.nodes[it].locked }
    fun clear() { vm.selected=-1; extras=emptySet(); multi=false; panel=""; cropTarget=-1 }
    fun travel(redo:Boolean) {
        val from=if(redo) vm.redo else vm.history
        if(from.isEmpty() || busy) return
        val to=if(redo) vm.history else vm.redo
        to.add(vm.draft!! to vm.album!!)
        val (design,resources)=from.removeAt(from.lastIndex)
        vm.draft=design;vm.album=resources;clear()
        vm.page=minOf(vm.page,design.scene.pages-1)
    }
    fun select(i:Int) {
        if(i!=index) cropTarget=-1
        if (multi && i>=0) {
            val group=collection(i)
            val chosen=if(i in ids) ids-group else ids+group
            vm.selected=chosen.lastOrNull() ?: -1
            extras=chosen-vm.selected
        } else {
            extras=emptySet()
            vm.selected=i
            panel=""
        }
    }
    fun removeUnused(previous:Scene, next:Scene):Scene {
        val lost=previous.nodes.filter { it.kind==Kind.PHOTO }.map { it.photo.id }.toSet() -
            next.nodes.map { it.photo.id }.toSet()
        if(lost.isEmpty()) return next
        val (resources,updated)=vm.album!!.without(lost,next)
        vm.album=resources
        return updated
    }
    fun commit(next:Scene,selected:Int=-1) {
        vm.save(album)
        vm.draft=draft.copy(scene=removeUnused(scene,next))
        clear()
        vm.selected=selected
        vm.page=vm.page.coerceAtMost(next.pages-1)
    }
    fun add(n:Node) { commit(scene.copy(free=true,nodes=scene.nodes+n),scene.nodes.size) }
    fun change(n:Node) {
        val list=scene.nodes.toMutableList()
        list[index]=n
        commit(scene.copy(nodes=list),index)
    }
    fun edit(block:(Node)->Node) {
        if(!editable) return
        val list=scene.nodes.mapIndexed { i,n -> if (i in ids) block(n) else n }
        vm.save()
        vm.draft=draft.copy(scene=scene.copy(nodes=list))
    }
    fun graphicNode(kind:Kind,cut:Cut=Cut.RECT,text:String=""):Node {
        val h=scene.format.height
        val width=when(kind) { Kind.TEXT -> .8f; Kind.PAPER -> 1f; else -> minOf(.48f,h*.65f) }
        val height=when(kind) { Kind.TEXT -> h*.22f; Kind.PAPER -> h; else -> width }
        return Node(graphic,vm.page+(1-width)/2,(h-height)/2,width,height,kind=kind,text=text,cut=cut,
            ink=if(kind==Kind.SHAPE) 0xfffc613f.toInt() else if((scene.backgrounds[vm.page] ?: scene.background) and 255 < 100) -1 else 0xff18191b.toInt(),
            opacity=if(kind==Kind.PAPER) .28f else 1f)
    }
    fun paste(items:List<Node>,source:Album,duplicate:Boolean) {
        if(items.isEmpty()) return
        val images=album.images.toMutableList()
        val files=album.sources().toMutableList()
        val photos=album.photos.toMutableList()
        val left=items.minOf { it.x }
        val top=items.minOf { it.y }
        val group=if(items.size>1) (scene.nodes.maxOfOrNull { it.group } ?: 0)+1 else 0
        val copies=items.map { n ->
            val photo=if(n.kind!=Kind.PHOTO) graphic else {
                val uri=source.sources()[n.photo.id]
                if(uri !in files) {
                    photos+=n.photo.copy(id=files.size)
                    files+=uri
                    images+=source.images[n.photo.id]
                }
                photos[files.indexOf(uri)]
            }
            n.copy(photo=photo,roll=0,group=group,locked=false,hidden=false)
                .move(if(duplicate) .04f else vm.page+.08f-left,if(duplicate) .04f else .08f-top,scene.pages,scene.format)
        }
        if(files.size>24) { message("Límite de 24 imágenes por proyecto"); return }
        vm.album=Album(images,files,photos)
        commit(scene.copy(free=true,nodes=scene.nodes+copies),scene.nodes.size)
    }
    fun insertResource(uri: Uri?,vector:Boolean) {
        if(uri!=null) work {
            val incoming=try { withContext(Dispatchers.IO) { store.importAlbum(listOf(uri),vector) } }
            catch(e:Exception) {
                if(!vector || e is CancellationException) throw e
                message("SVG no compatible. Usa un SVG estático de hasta 2 MB, con los objetos convertidos a trazados.")
                return@work
            }
            val photo=incoming.photos.first().copy(id=album.photos.size)
            val width=minOf(.77f,.76f*scene.format.height*photo.aspect)
            val h=width/photo.aspect
            vm.album=Album(album.images+incoming.images,album.sources()+incoming.uris,album.photos+photo)
            add(Node(photo,vm.page+(1-width)/2,(scene.format.height-h)/2,width,h))
        }
    }
    val insert=rememberLauncherForActivityResult(PickVisualMedia()) { insertResource(it,false) }
    val vectorPicker=rememberLauncherForActivityResult(OpenDocument()) { insertResource(it,true) }
    if(create) NewStudio({create=false}) { format,pages ->
        create=false
        vm.project=System.currentTimeMillis()
        vm.history.clear(); vm.redo.clear()
        vm.album=Album(emptyList(),emptyList())
        vm.draft=Draft(Scene(pages,0xfffffcf4.toInt(),emptyList(),0,format,free=true),0,0)
        vm.page=0
        clear()
    }
    fun placePhoto(photo:Photo,point:Offset?=null) {
        val w=minOf(.77f,.76f*scene.format.height*photo.aspect)
        val h=w/photo.aspect
        val at=point ?: Offset(vm.page+.5f,scene.format.height/2)
        add(Node(photo,at.x-w/2,at.y-h/2,w,h).move(0f,0f,scene.pages,scene.format))
    }
    val addPhotos=rememberLauncherForActivityResult(PickMultipleVisualMedia(24)) { files ->
        if(files.size+album.images.size>24) message("Puedes añadir hasta ${24-album.images.size} fotos.")
        else if(files.isNotEmpty()) work {
            val imported=withContext(Dispatchers.IO) { store.importAlbum(files) }
            val photos=imported.photos.mapIndexed { i,photo -> photo.copy(id=album.photos.size+i) }
            vm.save()
            vm.album=Album(album.images+imported.images,album.sources()+imported.uris,album.photos+photos)
            dialog="photos"
        }
    }
    var pendingTemplate by rememberSaveable { mutableStateOf<String?>(null) }
    fun createTemplate(preset:Preset,resources:Album) {
        val design=preset.build(resources.photos,scene.format)
        var id=System.currentTimeMillis()
        while(id in store.ids()) id++
        activate(id,Triple(resources,Draft(design,0,0),0))
        message("Nuevo proyecto · ${preset.title}")
    }
    val templatePhotos=rememberLauncherForActivityResult(PickMultipleVisualMedia(24)) { files ->
        val preset=pendingTemplate
        pendingTemplate=null
        if(files.isNotEmpty() && preset!=null) work {
            val resources=withContext(Dispatchers.IO) { store.importAlbum(files.take(24)) }
            if(preset.startsWith("custom:")) {
                val design=store.layout(preset.removePrefix("custom:"),resources.photos)
                activate(System.currentTimeMillis(),Triple(resources,Draft(design,0,0),0))
            } else createTemplate(Preset.valueOf(preset),resources)
        }
    }
    var reference by remember(vm.project) { mutableStateOf<Pair<Bitmap,Reference>?>(null) }
    val referencePicker=rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if(uri!=null) work {
            reference=withContext(Dispatchers.IO) {
                val bitmap=context.decode(uri,1200)
                bitmap to bitmap.reference()
            }
        }
    }
    fun chooseReference() {
        if(album.images.isEmpty()) { message("Añade primero tus fotos al proyecto.");dialog="photos" }
        else referencePicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
    }
    reference?.let { (bitmap,analysis) ->
        ReferencePicker(bitmap,analysis,album,scene.format,scene.pages,{reference=null}) { design ->
            reference=null
            activate(System.currentTimeMillis(),Triple(album,Draft(design,0,0),0))
            message("Nuevo proyecto inspirado en la referencia")
        }
    }
    fun close() { dialog="" }
    when(dialog) {
        "preview" -> PostPreview(scene,album,::close)
        "gestures" -> AlertDialog(onDismissRequest=::close,title={Text("Gestos del editor")},
            text={Text("Un dedo mueve la capa. Arrastra la esquina para girar y escalar.\n\nDos dedos recorren o amplían el lienzo. En Recortar ajustan la foto.\n\nToque breve con dos dedos para deshacer y con tres para rehacer.\n\nElige Cambiar y arrastra hasta otra foto para intercambiarlas.")},
            confirmButton={TextButton(onClick=::close){Text("Listo")}})
        "templates" -> TemplatePicker(album,draft,store,::close) { preset ->
            close()
            if(album.images.isEmpty()) {
                pendingTemplate=preset
                templatePhotos.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            } else if(preset.startsWith("custom:")) {
                val design=store.layout(preset.removePrefix("custom:"),album.photos)
                activate(System.currentTimeMillis(),Triple(album,Draft(design,0,0),0))
            } else createTemplate(Preset.valueOf(preset),album)
        }
        "photos" -> ProjectPhotos(album,scene,vm.page,::close,{
            close();addPhotos.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        },{placePhoto(it);close()}) { id ->
            val (resources,updated)=album.without(setOf(id),scene)
            vm.save()
            vm.album=resources
            vm.draft=draft.copy(scene=updated)
            clear()
        }
        "draw" -> if(node!=null) MaskStudio(node,album.images[node.photo.id],::close) { path ->
            change(node.copy(cut=Cut.RECT,contour=path))
            close()
        }
        "layers","swap" -> LayerPicker(scene,album,if(dialog=="swap") index else null,::close) { i ->
            if(dialog=="swap") commit(scene.swap(index,i),index)
            else {
                select(i)
                if(!scene.nodes[i].visible(vm.page)) vm.page=(0 until scene.pages).firstOrNull { scene.nodes[i].visible(it) } ?: 0
            }
            close()
        }
        "effects" -> if(node!=null) EffectEditor(scene,index,vm.page,album,::close) { change(it); close() }
        "focus" -> if(node!=null) FocusPicker(node,album,::close) { value ->
            change(if(value.manual!=null) value else node.photo.foci.firstOrNull()?.let { value.focusAt(it).copy(manual=null) } ?: value)
            close()
        }
        "text","edit" -> TextInput(if(dialog=="edit") node else null,::close) { text,font,scale,typeKey ->
            val base=if(dialog=="edit" && node!=null) node else graphicNode(Kind.TEXT,text=text)
            val updated=base.copy(text=text,font=font,typeKey=typeKey,w=base.w*scale,h=base.h*scale,
                x=base.x+base.w*(1-scale)/2,y=base.y+base.h*(1-scale)/2).move(0f,0f,scene.pages,scene.format)
            if(dialog=="edit") change(updated) else add(updated)
            close()
        }
        "bg","pageColor","ink" -> Colors(when(dialog) {
                "bg" -> scene.background
                "pageColor" -> scene.backgrounds[vm.page] ?: scene.background
                else -> node?.ink ?: -1
            },
            if(dialog=="bg") "Fondo del carrusel" else if(dialog=="pageColor") "Fondo de página" else "Color",::close) {
            when(dialog) {
                "bg" -> commit(scene.copy(background=it,backgrounds=emptyMap()))
                "pageColor" -> commit(scene.copy(backgrounds=scene.backgrounds+(vm.page to it)))
                else -> edit { n -> n.copy(ink=it) }
            }
            close()
        }
        "direction" -> DirectionPicker(album,draft,::close) { chosen ->
            vm.save(); clear(); vm.page=0; vm.draft=chosen; close()
        }
        "remove" -> AlertDialog(onDismissRequest=::close,title={Text("¿Eliminar página ${vm.page+1}?")},
            text={Text("Se quitarán los elementos exclusivos de esta página. Puedes deshacerlo.")},
            confirmButton={TextButton(onClick={commit(scene.sequence((0 until scene.pages).filterNot { it==vm.page }));close()}){Text("Eliminar")}},
            dismissButton={TextButton(onClick=::close){Text("Cancelar")}})
    }
    val canGenerate=album.photos.isNotEmpty() && !fixed
    androidx.activity.compose.BackHandler(enabled=panel!="" || node!=null) {
        if(panel!="") panel="" else if(crop) cropTarget=-1 else clear()
    }
    var stripDrag by remember(vm.project,panel) { mutableStateOf<Pair<Photo,Offset>?>(null) }
    var canvasOrigin by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize(1,1)) }
    val ratio=scene.format.height
    var camera by remember(vm.project,scene.format) {
        mutableStateOf(CarouselCamera(vm.page+.5f,ratio/2,if(scene.pages==1) 1f else .68f))
    }
    fun frame()=camera.frame(viewport.width.toFloat(),viewport.height.toFloat(),scene.pages,ratio)
    val visible=frame()
    val preview=previewImages(album,scene,visible.first,visible.last-visible.first+1,index,visible.unit>visible.w || crop)
    fun jump(page:Int) {
        clear()
        vm.page=page
        camera=CarouselCamera(page+.5f,ratio/2,maxOf(.68f,camera.scale))
    }
    LaunchedEffect(vm.page,scene.pages) {
        val f=frame()
        if(vm.page !in f.first..f.last) camera=camera.copy(x=vm.page+.5f)
    }
    fun appendPage() {
        commit(scene.copy(free=true,pages=scene.pages+1))
        jump(scene.pages)
    }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) },containerColor=CanvasBg) { padding ->
        Column(Modifier.padding(padding).fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(horizontal=8.dp).horizontalScroll(rememberScrollState()),
                verticalAlignment=Alignment.CenterVertically) {
                var menu by remember { mutableStateOf(false) }
                Box {
                    TextButton(onClick={menu=true}) { Text("CHROMA ▾",color=Lime,fontWeight=FontWeight.Black,letterSpacing=1.sp) }
                    DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                        DropdownMenuItem(text={Text("Gestos del editor")},onClick={menu=false;dialog="gestures"})
                        DropdownMenuItem(text={Text("Formato · ${scene.format.label}")},enabled=!fixed,onClick={menu=false;clear();panel="format"})
                        DropdownMenuItem(text={Text("Diseño editorial")},onClick={menu=false;clear();panel="auto"})
                        DropdownMenuItem(text={Text("Nuevo Free Studio")},onClick={menu=false;create=true})
                        DropdownMenuItem(text={Text("Nuevo proyecto automático")},onClick={
                            menu=false; picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                        })
                        if(!scene.free) DropdownMenuItem(text={Text("Editar en Free Studio")},onClick={menu=false;commit(scene.copy(free=true))})
                    }
                }

                IconButton(modifier=Modifier.semantics { contentDescription="Deshacer" },enabled=vm.history.isNotEmpty() && !busy,onClick={
                    travel(false)
                }){Text("↶",fontSize=26.sp)}
                IconButton(modifier=Modifier.semantics { contentDescription="Rehacer" },enabled=vm.redo.isNotEmpty() && !busy,onClick={
                    travel(true)
                }){Text("↷",fontSize=26.sp)}
                TextButton(enabled=!busy,onClick={vm.persist(store);library=true}) { Text("Proyectos",color=Color.White) }
                Button(enabled=!busy,onClick={if(Build.VERSION.SDK_INT>=29) exportTo(null) else tree.launch(null)},
                    contentPadding=PaddingValues(horizontal=12.dp)) {Text("Exportar")}
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=8.dp),
                verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick={dialog="photos"}) { Text("Fotos · ${album.images.size}",color=Lime) }
                TextButton(onClick={dialog="preview"}) { Text("Vista previa") }
                TextButton(enabled=scene.pages<12,onClick={appendPage()}) { Text("+ Página") }
                TextButton(onClick={dialog="templates"}) { Text("Plantillas") }
                TextButton(onClick={chooseReference()}) { Text("Referencia") }
            }
            if(crop) Text("Encuadre · Arrastra o pellizca dentro del marco",color=Lime,fontSize=13.sp)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xff191a1d)).clipToBounds()
                .padding(horizontal=10.dp,vertical=8.dp),contentAlignment=Alignment.Center) {
            val swapping=panel=="exchange" && node!=null
            var swapTarget by remember(swapping) { mutableIntStateOf(-1) }
            val exchange by rememberUpdatedState<(Int)->Unit> { target ->
                if(target!=index && target in scene.nodes.indices && scene.nodes[target].kind==Kind.PHOTO && !scene.nodes[target].locked) {
                    commit(scene.swap(index,target),target)
                    tick()
                }
            }
            var angleLabel by remember { mutableStateOf<String?>(null) }
            var trash by remember { mutableIntStateOf(0) }
            val latestSelect by rememberUpdatedState<(Int)->Unit> { select(it) }
            val latestIds by rememberUpdatedState(ids)
            val shortcut by rememberUpdatedState<(Int,Boolean)->Unit> { i,hold ->
                select(i)
                val target=scene.nodes.getOrNull(i)
                if(target!=null && !multi) {
                    if(hold) {cropTarget=-1;panel="more"}
                    else if(!target.locked && target.group==0) {
                        if(target.kind==Kind.PHOTO) cropTarget=if(crop && index==i) -1 else i
                        if(target.kind==Kind.TEXT) dialog="edit"
                    }
                }
            }
            val currentFrame by rememberUpdatedState<()->CarouselFrame> { frame() }
            val key=scene.pages to scene.format
            Canvas(Modifier.fillMaxSize().onGloballyPositioned { canvasOrigin=it.positionInRoot() }.onSizeChanged { viewport=it }
                .pointerInput(key,album,busy,grid,multi,vm.project,swapping) {
                    if(busy || swapping) return@pointerInput
                    fun hit(p:Offset):Int {
                        val f=currentFrame()
                        val x=f.worldX(p.x);val y=f.worldY(p.y)
                        if(x !in 0f..f.pages.toFloat() || y !in 0f..f.ratio) return -1
                        vm.page=f.page(p.x)
                        return vm.draft!!.scene.nodes.indexOfLast { it.contains(x,y) }
                    }
                    detectTapGestures(onLongPress={ shortcut(hit(it),true) },
                        onDoubleTap={ shortcut(hit(it),false) },onTap={latestSelect(hit(it))})
                }
                .pointerInput(key,album,busy,grid,multi,vm.project,swapping) {
                    if(busy) return@pointerInput
                    awaitEachGesture {
                        val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
                        val f=currentFrame()
                        val unit=f.unit
                        val x=f.worldX(down.position.x)
                        val y=f.worldY(down.position.y)
                        val layers = vm.draft!!.scene.nodes
                        val chosen = latestIds.singleOrNull()
                        val grip = if (!cropMode && !multi && chosen != null)
                            layers[chosen].grip(0,unit,18.dp.toPx())?.plus(Offset(f.left,f.top)) else null
                        val handle = grip != null && (grip-down.position).getDistance() <= 24.dp.toPx()
                        val id = if(handle) chosen!! else if(x in 0f..f.pages.toFloat() && y in 0f..f.ratio)
                            layers.indexOfLast { it.contains(x,y) } else -1
                        if(swapping) {
                            try {
                                do {
                                    val event=awaitPointerEvent(PointerEventPass.Initial)
                                    if(event.changes.size!=1) break
                                    val pointer=event.changes.first()
                                    val px=f.worldX(pointer.position.x)
                                    val py=f.worldY(pointer.position.y)
                                    val target=layers.indices.lastOrNull { i ->
                                        i!=chosen && layers[i].kind==Kind.PHOTO && !layers[i].locked && layers[i].contains(px,py)
                                    } ?: -1
                                    if(target>=0 && target!=swapTarget) tick()
                                    swapTarget=target
                                    pointer.consume()
                                    if(!pointer.pressed && pointer.previousPressed && target>=0) exchange(target)
                                } while(pointer.pressed)
                            } finally { swapTarget=-1 }
                            return@awaitEachGesture
                        }
                        suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.panCanvas(
                            initial:androidx.compose.ui.input.pointer.PointerEvent?=null
                        ) {
                            var pending=initial
                            var active=initial!=null
                            var peak=1
                            var moved=transforming
                            val origins=mutableMapOf(down.id to down.position)
                            do {
                                val e=pending ?: awaitPointerEvent(PointerEventPass.Initial)
                                pending=null
                                val fingers=e.changes.count { it.pressed }
                                peak=maxOf(peak,fingers)
                                for(change in e.changes) {
                                    val origin=origins.getOrPut(change.id) { change.position }
                                    if((change.position-origin).getDistance()>viewConfiguration.touchSlop) moved=true
                                }
                                if(e.changes.first().uptimeMillis-down.uptimeMillis>240L) moved=true
                                if(!active && (fingers>1 || (e.changes.first().position-down.position).getDistance()>viewConfiguration.touchSlop)) active=true
                                if(active) {
                                    val center=e.calculateCentroid(useCurrent=false)
                                    if(moved && center!=Offset.Unspecified && fingers>0) {
                                        val pan=e.calculatePan()
                                        camera=currentFrame().transform(center.x,center.y,pan.x,pan.y,e.calculateZoom())
                                    }
                                    e.changes.forEach { it.consume() }
                                }
                            } while(e.changes.any { it.pressed })
                            if(!moved && peak in 2..3) travel(peak==3)
                            else if(active) vm.page=currentFrame().let { it.page(it.w/2) }
                        }
                        if(id<0 || layers[id].locked) {panCanvas();return@awaitEachGesture}
                        val groupId=vm.draft!!.scene.nodes[id].group
                        val groupIds=if(id in latestIds) latestIds else if(groupId==0) setOf(id)
                            else vm.draft!!.scene.nodes.indices.filter { vm.draft!!.scene.nodes[it].group==groupId }.toSet()
                        if(groupIds.any { vm.draft!!.scene.nodes[it].locked }) {panCanvas();return@awaitEachGesture}
                        val inside = vm.selected == id && cropMode && groupIds.size==1
                        // Keep the unsnapped position so small successive drags can escape a guide.
                        var raw = vm.draft!!.scene.nodes[id]
                        if (raw.locked || (raw.roll>0 && !inside && vm.draft!!.scene.nodes.any { it.roll==raw.roll && it.locked })) return@awaitEachGesture
                        val tolerance = 7.dp.toPx()/unit
                        val center = Offset(f.left+(raw.x+raw.w/2)*unit,f.top+(raw.y+raw.h/2)*unit)
                        var canDrop = !handle && !inside && raw.roll==0 && groupIds.size==1
                        var started = false
                        var snappedAngle:Float?=null
                        var lastTick=0L
                        try { do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if(!inside && event.changes.count { it.pressed }>1) {
                                guide=null;trash=0
                                panCanvas(event)
                                break
                            }
                            val finger = event.changes.firstOrNull { it.id==down.id } ?: break
                            if(started && !finger.pressed && !inside && !handle) {
                                vm.page=f.page(finger.position.x)
                            }
                            if(event.changes.size>1) { canDrop=false; trash=0 }
                            if(started && canDrop) {
                                val over = abs(finger.position.x-size.width/2)<62.dp.toPx() &&
                                    finger.position.y in (size.height-52.dp.toPx())..size.height.toFloat()
                                trash=if(over) 2 else 1
                                if(over && !finger.pressed && finger.previousPressed && !finger.isConsumed) {
                                    val current=vm.draft!!
                                    vm.draft=current.copy(scene=removeUnused(current.scene,current.scene.copy(free=true,
                                        nodes=current.scene.nodes.filterIndexed { i,_ -> i!=id })))
                                    clear()
                                    finger.consume()
                                    break
                                }
                            }
                            if (!started && event.changes.size==1 &&
                                (finger.position-down.position).getDistance()<viewConfiguration.touchSlop) continue
                            val from = (if(started) finger.previousPosition else down.position)-center
                            val to = finger.position-center
                            val delta = if(handle) Offset.Zero else if(!started && event.changes.size==1)
                                finger.position-down.position else event.calculatePan()
                            val scale = if(handle) to.getDistance()/from.getDistance().coerceAtLeast(1f)
                                else event.calculateZoom()
                            val turn = when {
                                inside || groupIds.size>1 || raw.roll!=0 -> 0f
                                handle -> Math.toDegrees(atan2(from.x*to.y-from.y*to.x,
                                    from.x*to.x+from.y*to.y).toDouble()).toFloat()
                                else -> event.calculateRotation()
                            }
                            if (delta != Offset.Zero || scale != 1f || turn != 0f) {
                                if (!started) {
                                    if(vm.selected!=id) {cropTarget=-1;panel=""}
                                    vm.selected = id
                                    extras=groupIds-id
                                    vm.save()
                                    transforming=true
                                    started = true
                                }
                                val current = vm.draft!!
                                val nodes = current.scene.nodes.toMutableList()
                                val n = if (inside) nodes[id] else raw
                                val dx = delta.x/unit
                                val dy = delta.y/unit
                                nodes[id] = if (inside) n.copy(
                                    zoom = (n.zoom*scale).coerceIn(1f,4f),
                                    panX = (n.panX+2*dx/n.w).coerceIn(-1f,1f),
                                    panY = (n.panY+2*dy/n.h).coerceIn(-1f,1f)
                                ) else {
                                    val factor = scale.coerceIn(minOf(1f,.05f/minOf(n.w,n.h)),maxOf(1f,6f/maxOf(n.w,n.h)))
                                    val w = n.w*factor
                                    val h = n.h*factor
                                    n.copy(w=w,h=h,tilt=(n.tilt+turn)%360f).move(dx+(n.w-w)/2,dy+(n.h-h)/2,
                                        current.scene.pages,current.scene.format)
                                }
                                if (!inside) {
                                    raw = nodes[id]
                                    val angle=if(handle) magneticAngle(raw.tilt) else raw.tilt
                                    val snapped=if(handle && angle%45f==0f) angle else null
                                    if(handle) angleLabel="${angle.roundToInt()}°"
                                    val match = current.scene.align(id,raw.copy(tilt=angle),(raw.x+raw.w/2).toInt().coerceIn(0,current.scene.pages-1),grid,tolerance)
                                    val was=guide
                                    val entering=if(handle) snapped!=null && snapped!=snappedAngle else
                                        (match.vertical!=null && match.vertical!=was?.vertical) ||
                                        (match.horizontal!=null && match.horizontal!=was?.horizontal) ||
                                        (match.gaps.isNotEmpty() && was?.gaps.isNullOrEmpty())
                                    if(entering && finger.uptimeMillis-lastTick>90L) {tick();lastTick=finger.uptimeMillis}
                                    snappedAngle=snapped
                                    guide = match
                                    nodes[id] = match.node
                                }
                                val updated = if(groupIds.size>1) current.scene.transformSelection(groupIds,id,nodes[id]).nodes
                                    else if (inside || n.roll == 0) nodes else
                                    current.scene.nodes.transformRoll(id,nodes[id],current.scene.pages,current.scene.format.height)
                                vm.draft = current.copy(scene = current.scene.copy(nodes = updated))
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed }) } finally { transforming=false;guide=null;trash=0;angleLabel=null }
                    }
                }) {
                val f=currentFrame()
                val unit=f.unit
                val start=f.first
                val count=f.last-start+1
                val canvas=drawContext.canvas.nativeCanvas
                canvas.save()
                canvas.translate(f.left+start*unit,f.top)
                val width=count*unit
                val height=unit*f.ratio
                canvas.clipRect(0f,0f,width,height)
                repeat(count) { offset ->
                    canvas.save()
                    canvas.translate(offset*unit,0f)
                    renderer.draw(canvas,unit,scene,start+offset,preview)
                    canvas.restore()
                }
                fun vertical(x: Float,color: Color,stroke: Float) = drawLine(color,Offset(x,0f),Offset(x,height),stroke)
                fun horizontal(y: Float,color: Color,stroke: Float) = drawLine(color,Offset(0f,y),Offset(width,y),stroke)
                for(cut in 1 until count) {
                    vertical(cut*unit,Color.Black.copy(alpha=.45f),2.dp.toPx())
                    vertical(cut*unit,Color.White.copy(alpha=.85f),1.dp.toPx())
                }
                for (i in 1 until grid) {
                    val x=unit*i/grid
                    val y=height*i/grid
                    repeat(count) { vertical(x+it*unit,Color.Black.copy(alpha=.28f),2.dp.toPx()) }
                    horizontal(y,Color.Black.copy(alpha=.28f),2.dp.toPx())
                    repeat(count) { vertical(x+it*unit,Color.White.copy(alpha=.8f),1.dp.toPx()) }
                    horizontal(y,Color.White.copy(alpha=.8f),1.dp.toPx())
                }
                guide?.vertical?.let { vertical((it-start)*unit,Color(0xffed247a),2.dp.toPx()) }
                guide?.horizontal?.let { horizontal(it*unit,Color(0xffed247a),2.dp.toPx()) }
                guide?.gaps?.forEach { gap ->
                    fun pos(t:Float)=if(gap.vertical) Offset((gap.cross-start)*unit,t*unit) else Offset((t-start)*unit,gap.cross*unit)
                    val mark=if(gap.vertical) Offset(4.dp.toPx(),0f) else Offset(0f,4.dp.toPx())
                    val ink=Color(0xffed247a)
                    drawLine(ink,pos(gap.start),pos(gap.end),2.dp.toPx())
                    for(t in listOf(gap.start,gap.end)) drawLine(ink,pos(t)-mark,pos(t)+mark,2.dp.toPx())
                }
                scene.nodes.getOrNull(swapTarget)?.let { target ->
                    canvas.save()
                    canvas.rotate(target.tilt,(target.x-start+target.w/2)*unit,(target.y+target.h/2)*unit)
                    drawRect(Lime.copy(alpha=.35f),Offset((target.x-start)*unit,target.y*unit),Size(target.w*unit,target.h*unit))
                    canvas.restore()
                }
                for (i in ids) scene.nodes.getOrNull(i)?.takeIf { (start until start+count).any(it::visible) }?.let { n ->
                    val c = drawContext.canvas.nativeCanvas
                    c.save()
                    c.clipRect(0f,0f,width,height)
                    c.rotate(n.tilt,(n.x-start+n.w/2)*unit,(n.y+n.h/2)*unit)
                    drawRect(if (n.locked) Color(0xffffb000) else Color(0xff00bfa5),Offset((n.x-start)*unit,n.y*unit),
                        Size(n.w*unit,n.h*unit),style = Stroke(2.dp.toPx()))
                    c.restore()
                    if (ids.size==1 && !crop && !multi) {
                        n.grip(start,unit,18.dp.toPx())?.let { pos ->
                            drawCircle(Color(0xff191a1d),16.dp.toPx(),pos)
                            drawCircle(Color(0xffdaff68),14.dp.toPx(),pos)
                            val d=6.dp.toPx()
                            fun line(a:Float,b:Float,x:Float,y:Float) = drawLine(Color.Black,
                                pos+Offset(a*d,b*d),pos+Offset(x*d,y*d),2.dp.toPx())
                            line(-1f,1f,1f,-1f)
                            line(0f,-1f,1f,-1f); line(1f,-1f,1f,0f)
                            line(-1f,0f,-1f,1f); line(-1f,1f,0f,1f)
                        }
                    }
                }
                canvas.restore()
            }
            stripDrag?.let { (photo,position) ->
                val p=position-canvasOrigin
                Image(album.images[photo.id].asImageBitmap(),null,Modifier.align(Alignment.TopStart)
                    .offset { IntOffset(p.x.roundToInt()-44.dp.roundToPx(),p.y.roundToInt()-44.dp.roundToPx()) }
                    .size(88.dp).border(2.dp,Lime),contentScale=androidx.compose.ui.layout.ContentScale.Crop)
            }
            angleLabel?.let { label ->
                Surface(Modifier.align(Alignment.TopCenter),shape=CircleShape,color=Lime) {
                    Text(label,Modifier.padding(horizontal=16.dp,vertical=6.dp),color=Color.Black)
                }
            }
            if(trash>0) Surface(modifier=Modifier.align(Alignment.BottomCenter)
                .size(124.dp,48.dp),shape=CircleShape,color=if(trash==2) Color(0xffbb2340) else Panel) {
                Box(contentAlignment=Alignment.Center) { Text(if(trash==2) "Soltar para borrar" else "Eliminar",color=Color.White,fontSize=12.sp) }
            }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically) {
                if(scene.pages==1) TextButton(enabled=!fixed,onClick={clear();panel="format"}) {Text(scene.format.label,color=Lime)}
                if(scene.pages>1) {
                TextButton(enabled=vm.page>0,onClick={jump(vm.page-1)}) { Text("‹",fontSize=24.sp) }
                Text("${vm.page+1} / ${scene.pages}",fontSize=13.sp)
                TextButton(enabled=vm.page+1<scene.pages,onClick={jump(vm.page+1)}) { Text("›",fontSize=24.sp) }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick={grid=when(grid){0->3;3->4;else->0}}) {Text(if(grid==0) "Guías" else "${grid}×$grid")}
                TextButton(onClick={camera=CarouselCamera(scene.pages/2f,ratio/2,1f/scene.pages)}){Text("Ajustar")}
                TextButton(onClick={dialog="layers"}){Text("Capas")}
            }
            if(panel=="pages") CarouselStrip(scene,album,vm.page,!fixed,{vm.page=it;camera=camera.copy(x=it+.5f)}) { from,to ->
                val order=(0 until scene.pages).toMutableList()
                order.add(to,order.removeAt(from))
                commit(scene.sequence(order));jump(to);panel="pages"
            }
            Surface(color=Panel,shape=androidx.compose.foundation.shape.RoundedCornerShape(topStart=22.dp,topEnd=22.dp)) {
            Column(Modifier.fillMaxWidth().heightIn(max=210.dp).verticalScroll(rememberScrollState()).padding(vertical=6.dp)) {
                if(panel!="" && panel!="more") {
                    Row(Modifier.fillMaxWidth().padding(horizontal=15.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(when(panel) {
                            "decor" -> "Recortes y stickers"; "format" -> "Formato"; "shape" -> "Formas"; "mask" -> "Máscaras"; "texture" -> "Texturas"
                            "strip" -> "Álbum"; "exchange" -> "Intercambiar"; "pages" -> "Páginas"; "align" -> "Alinear y distribuir"; "size" -> "Transformar"
                            "bg" -> "Fondo"; "auto" -> "Diseño automático"; "add" -> "Añadir"; else -> "Estudio"
                        },fontWeight=FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick={panel=""}){Text("Listo")}
                    }
                    when(panel) {
                        "decor" -> Tools {
                            listOf(Cut.TORN,Cut.TAPE,Cut.BURST,Cut.HEART,Cut.SPARK,Cut.STAR).forEach { shape ->
                                Tool(shape.title) {
                                    val base=graphicNode(Kind.SHAPE,shape)
                                    val paper=shape==Cut.TORN || shape==Cut.TAPE
                                    val w=if(paper) .6f else .26f
                                    val h=when(shape){Cut.TAPE->.13f;Cut.TORN->.27f;else->w}
                                    add(base.copy(x=vm.page+.5f-w/2,y=(scene.format.height-h)/2,w=w,h=h,
                                        ink=if(paper) 0xfff4e3bf.toInt() else base.ink,opacity=if(shape==Cut.TAPE) .72f else 1f,tilt=if(paper) -7f else 0f))
                                }
                            }
                        }
                        "bg" -> Tools {
                            Tool("Esta página",true){dialog="pageColor"}
                            Tool("Todo el carrusel"){dialog="bg"}
                            Tool("Textura"){panel="texture"}
                        }
                        "format" -> Tools { Format.entries.forEach { f -> Tool(f.label,scene.format==f,!fixed) { commit(scene.reframe(f)) } } }
                        "shape","mask" -> Tools {
                            if(panel=="mask" && node?.kind==Kind.PHOTO && ids.size==1) {
                                Tool("Dibujar",true){dialog="draw"}
                                if(node.contour.isNotEmpty()) Tool("Quitar máscara"){change(node.copy(contour=emptyList()))}
                            }
                            Cut.entries.forEach { cut ->
                            Tool(cut.title,panel=="mask" && node?.cut==cut && node.contour.isEmpty()) {
                                if(panel=="shape") add(graphicNode(Kind.SHAPE,cut)) else edit { it.copy(cut=cut,contour=emptyList()) }
                            }
                        } }
                        "texture" -> Tools { listOf("Papel","Rayado","Arañazos").forEachIndexed { i,name ->
                            Tool(name){add(graphicNode(Kind.PAPER).copy(font=i))}
                        } }
                        "strip" -> AlbumStrip(album,{placePhoto(it)},{photo,pos ->
                            if(stripDrag==null) tick()
                            stripDrag=photo to pos
                        }) { dropped ->
                            val current=stripDrag
                            stripDrag=null
                            if(dropped && current!=null) {
                                val p=current.second-canvasOrigin
                                val f=frame()
                                val at=Offset(f.worldX(p.x),f.worldY(p.y))
                                if(p.x in 0f..f.w && p.y in 0f..f.h && at.x in 0f..scene.pages.toFloat() && at.y in 0f..ratio) {
                                    vm.page=f.page(p.x)
                                    placePhoto(current.first,at)
                                    tick()
                                }
                            }
                        }
                        "exchange" -> Text("Arrastra sobre otra foto o tócala para intercambiar. Se conservan los marcos.",
                            Modifier.padding(horizontal=16.dp),fontSize=13.sp,lineHeight=17.sp)
                        "pages" -> Tools {
                            Tool("Duplicar",enabled=scene.pages<12 && !fixed) {
                                val order=(0 until scene.pages).toMutableList()
                                val dest=vm.page+1
                                order.add(dest,vm.page)
                                commit(scene.sequence(order));jump(dest);panel="pages"
                            }
                            Tool("Añadir al final",enabled=scene.pages<12) {
                                appendPage()
                            }
                            Tool("Eliminar actual",enabled=scene.pages>1 && !fixed) {dialog="remove"}
                            Tool("Formato",enabled=!fixed){panel="format"}
                        }
                        "align" -> Tools {
                            listOf("Izquierda","Centro X","Derecha","Arriba","Centro Y","Abajo","Distribuir X","Distribuir Y").forEach { mode ->
                                Tool(mode,enabled=!mode.startsWith("Distribuir") || ids.size>2) {
                                    vm.save();vm.draft=draft.copy(scene=scene.arrange(ids,mode,vm.page))
                                }
                            }
                        }
                        "size" -> if(node!=null) {
                            Tools {
                                Tool("−5°"){edit { it.copy(tilt=it.tilt-5f) }}
                                Tool("+5°"){edit { it.copy(tilt=it.tilt+5f) }}
                                Tool("Más ancho"){edit { it.copy(w=(it.w*1.1f).coerceAtMost(12f)) }}
                                Tool("Menos ancho"){edit { it.copy(w=(it.w/1.1f).coerceAtLeast(.03f)) }}
                                Tool("Más alto"){edit { it.copy(h=(it.h*1.1f).coerceAtMost(4f)) }}
                                Tool("Menos alto"){edit { it.copy(h=(it.h/1.1f).coerceAtLeast(.03f)) }}
                            }
                            var alpha by remember(index,node.opacity){mutableFloatStateOf(node.opacity)}
                            Row(Modifier.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                                Text("Opacidad  ${(alpha*100).toInt()} %",fontSize=13.sp)
                                Slider(alpha,{alpha=it},Modifier.weight(1f),onValueChangeFinished={edit { it.copy(opacity=alpha) }})
                            }
                        }
                        "auto" -> {
                            Text(if(fixed) "Desbloquea las capas para recomponer." else if(album.photos.isEmpty()) "Añade una foto al lienzo."
                                else "Recompone las fotos del proyecto. Sustituye el diseño y los gráficos. Puedes deshacerlo.",
                                Modifier.padding(horizontal=16.dp),fontSize=12.sp,lineHeight=16.sp)
                            Tools {
                                Tool("Dirección artística",true,canGenerate){dialog="direction"}
                                Tool("Otra versión",enabled=if(fixed) !scene.free && scene.nodes.count { !it.locked }>1 else canGenerate){
                                    val choices=Editorial.entries.filter { it.available(album.photos.size) }
                                    val nextStyle=if(fixed) draft.style else choices[(choices.indexOfFirst { it.code==draft.style }+1)%choices.size].code
                                    clear();work { vm.compose(scene.pages,nextStyle,draft.round+1) }
                                }
                                listOf("Retícula","Collage","Tira").forEachIndexed { i,name ->
                                    Tool(name,enabled=canGenerate && album.photos.size>i) {
                                        clear();work { vm.compose(scene.pages,0,draft.round,i>0,i==2) }
                                    }
                                }
                                listOf("Papel","Tinta","Croma").forEachIndexed { i,name ->
                                    Tool(name,enabled=canGenerate){clear();work { vm.compose(scene.pages,i,draft.round) }}
                                }
                                Tool("Nuevo automático"){picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))}
                            }
                        }
                    }
                } else if(node!=null) {
                    var effects by remember(vm.project,index){mutableStateOf(false)}
                    if(effects) EffectEditor(scene,index,vm.page,album,{effects=false}){change(it);effects=false}
                    val singlePhoto=editable && ids.size==1 && node.kind==Kind.PHOTO
                    val canSwap=singlePhoto && scene.nodes.count { it.kind==Kind.PHOTO && !it.hidden && !it.locked }>1
                    Dock {
                        DockItem(Glyph.Done,if(crop) "Hecho" else "Listo",true){if(crop) cropTarget=-1 else clear()}
                        if(crop) {
                            DockItem(Glyph.Plus,"Acercar"){change(node.copy(zoom=(node.zoom+.25f).coerceAtMost(4f)));cropTarget=index}
                            DockItem(Glyph.Minus,"Alejar"){change(node.copy(zoom=(node.zoom-.25f).coerceAtLeast(1f)));cropTarget=index}
                            DockItem(Glyph.Center,"Centrar"){change(node.copy(panX=0f,panY=0f));cropTarget=index}
                        } else {
                            if(singlePhoto) {
                                DockItem(Glyph.Crop,"Recortar"){cropTarget=index;panel=""}
                                DockItem(Glyph.Adjust,"Efectos"){effects=true}
                                if(canSwap) DockItem(Glyph.Swap,"Cambiar"){panel="exchange"}
                                else DockItem(Glyph.Rotate,"Girar"){change(node.copy(turns=(node.turns+1)%4))}
                            } else if(editable) {
                                if(ids.size==1) {
                                    if(node.kind==Kind.TEXT) DockItem(Glyph.Type,"Editar"){dialog="edit"}
                                    DockItem(Glyph.Color,"Color"){dialog="ink"}
                                }
                                DockItem(Glyph.Move,"Ajustes"){panel="size"}
                            } else DockItem(Glyph.Unlock,"Desbloquear"){
                                commit(scene.copy(nodes=scene.nodes.mapIndexed { i,n -> if(i in ids) n.copy(locked=false) else n }),index)
                            }
                            DockItem(Glyph.More,if(panel=="more") "Menos" else "Más",panel=="more"){
                                panel=if(panel=="more") "" else "more"
                            }
                        }
                    }
                    if(panel=="more" && !crop) {
                    if(editable) Dock {
                        if(singlePhoto) {
                            if(canSwap) DockItem(Glyph.Rotate,"Girar"){change(node.copy(turns=(node.turns+1)%4))}
                            DockItem(Glyph.Mask,"Máscara"){panel="mask"}
                            DockItem(Glyph.Move,"Ajustes"){panel="size"}
                        }
                        DockItem(Glyph.Copy,"Duplicar"){paste(scene.nodes.filterIndexed { i,_ -> i in ids },album,true)}
                        DockItem(Glyph.Trash,"Eliminar"){commit(scene.copy(free=true,nodes=scene.nodes.filterIndexed { i,_ -> i !in ids }))}
                    }
                    FlowRow(Modifier.padding(horizontal=8.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        Tool(if(multi) "Selección · ${ids.size}" else "Selección",multi){multi=!multi;extras=emptySet()}
                        if(ids.size>1 && editable) {
                            val grouped=node.group!=0 && ids.all { scene.nodes[it].group==node.group }
                            Tool(if(grouped) "Desagrupar" else "Agrupar") {
                                val group=if(grouped) 0 else (scene.nodes.maxOfOrNull { it.group } ?: 0)+1
                                edit { it.copy(group=group) }
                                multi=false; extras=emptySet()
                            }
                        }
                        Tool(if(!editable) "Desbloquear" else "Bloquear"){
                            val layers=scene.nodes.mapIndexed { i,n -> if(i in ids) n.copy(locked=editable) else n }
                            commit(scene.copy(nodes=layers),index)
                        }
                        if(editable) {
                            Tool(if(node.hidden) "Mostrar" else "Ocultar"){edit { it.copy(hidden=!it.hidden) }}
                            Tool("Copiar"){vm.clipboard=scene.nodes.filterIndexed { i,_ -> i in ids } to album;message("Copiado en CHROMA")}
                        }
                    }
                    if(editable) FlowRow(Modifier.padding(horizontal=8.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        if(ids.size==1 && node.kind==Kind.PHOTO) {
                            Tool("Punto focal"){dialog="focus"}
                            Tool("Intercambiar",enabled=scene.nodes.count { it.kind==Kind.PHOTO && !it.locked }>1){dialog="swap"}
                        } else if(ids.size==1) {

                            Tool("Color"){dialog="ink"}
                            if(node.kind==Kind.SHAPE) Tool("Forma"){panel="mask"}
                        }
                        Tool("Alinear"){panel="align"}
                        Tool("Al frente",enabled=!fixed){commit(scene.copy(nodes=scene.nodes.filterIndexed { i,_ -> i !in ids }+scene.nodes.filterIndexed { i,_ -> i in ids }))}
                        Tool("Al fondo",enabled=!fixed){commit(scene.copy(nodes=scene.nodes.filterIndexed { i,_ -> i in ids }+scene.nodes.filterIndexed { i,_ -> i !in ids }))}
                    }
                    }
                } else {
                    Dock {
                        DockItem(Glyph.Photo,"Foto",true){
                            if(album.images.size>=24) message("Límite de 24 imágenes por proyecto")
                            else insert.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                        }
                        if(album.images.isNotEmpty()) DockItem(Glyph.Album,"Álbum"){panel="strip"}
                        DockItem(Glyph.Type,"Texto"){dialog="text"}
                        DockItem(Glyph.Pages,"Páginas"){panel="pages"}
                        DockItem(Glyph.More,if(panel=="more") "Menos" else "Más",panel=="more"){
                            panel=if(panel=="more") "" else "more"
                        }
                    }
                    if(panel=="more") {
                        Dock {
                            DockItem(Glyph.Sticker,"Stickers"){panel="decor"}
                            DockItem(Glyph.Shapes,"Forma"){panel="shape"}
                            DockItem(Glyph.Color,"Fondo"){panel="bg"}
                            DockItem(Glyph.Texture,"Textura"){panel="texture"}
                            DockItem(Glyph.Vector,"SVG"){
                                if(album.images.size>=24) message("Límite de 24 imágenes por proyecto")
                                else vectorPicker.launch(arrayOf("image/svg+xml","application/xml","text/xml"))
                            }
                        }
                        Tools {
                            Tool("Diseño editorial"){panel="auto"}
                            vm.clipboard?.let { clip -> Tool("Pegar"){paste(clip.first,clip.second,false)} }
                        }
                    }
                }
            }
            }
        }
        if(busy) Box(Modifier.fillMaxSize().clickable { },contentAlignment=Alignment.Center) {
            CircularProgressIndicator()
        }
    }
    }
}

@Composable
private fun CarouselStrip(scene:Scene,album:Album,current:Int,enabled:Boolean,select:(Int)->Unit,move:(Int,Int)->Unit) {
    var target by remember(scene) { mutableIntStateOf(-1) }
    Column(horizontalAlignment=Alignment.CenterHorizontally) {
        Text(if(enabled) "Mantén pulsada una página y arrástrala" else "Desbloquea las capas para reordenar",fontSize=12.sp)
        Row(Modifier.padding(8.dp).fillMaxWidth().pointerInput(scene,enabled) {
            if(!enabled) return@pointerInput
            var from=-1
            fun page(x:Float)=(x*scene.pages/size.width).toInt().coerceIn(0,scene.pages-1)
            detectDragGesturesAfterLongPress(onDragStart={from=page(it.x);target=from},
                onDragCancel={target=-1},onDragEnd={
                    if(from>=0 && target>=0 && from!=target) move(from,target)
                    target=-1
                }) { change,_ -> change.consume();target=page(change.position.x) }
        }) {
            repeat(scene.pages) { index ->
                Column(Modifier.weight(1f).clickable { select(index) },horizontalAlignment=Alignment.CenterHorizontally) {
                    Canvas(Modifier.heightIn(max=76.dp).aspectRatio(1f/scene.format.height)) {
                        renderer.draw(drawContext.canvas.nativeCanvas,size.width,scene,index,album.images::get)
                    }
                    Text("${index+1}",color=if(target==index) Color.Magenta else if(current==index) Lime else Color.White,fontSize=12.sp)
                }
            }
        }
    }
}

private fun Node.grip(page:Int, width:Float, inset:Float): Offset? {
    if (hidden || locked || roll != 0 || min(w,h)*width < inset*3) return null
    val a = tilt*PI/180
    val dx = w*width/2-inset
    val dy = h*width/2-inset
    return Offset((x-page+w/2)*width+(dx*cos(a)-dy*sin(a)).toFloat(),
        (y+h/2)*width+(dx*sin(a)+dy*cos(a)).toFloat())
}
