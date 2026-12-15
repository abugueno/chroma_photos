package dev.chroma.smoke

import android.graphics.Bitmap
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
    fun compose(pages: Int, style: Int, round: Int, collage: Boolean = draft?.scene?.collage ?: true,
                strip: Boolean = draft?.scene?.strip ?: false) {
        selected = -1
        save()
        val format = draft?.scene?.format ?: Format.PORTRAIT
        val direction = Editorial.entries.find { it.code == style }
        val prior = draft?.scene
        val scene = if (prior != null && prior.nodes.any { it.locked }) prior.varyUnlocked(round)
            else if (direction != null) editorial(album!!.photos,pages,format,direction,round,draft?.scene)
            else propose(album!!.photos,pages,style,round,format,collage,strip).keepTreatments(prior).protectSubjects().first
        draft = Draft(scene,style,round)
        page = page.coerceAtMost(pages-1)
    }
    fun load(value: Album) {
        project = System.currentTimeMillis()
        album = value
        draft = null
        history.clear(); redo.clear()
        page = 0
        compose(minOf(3,value.photos.size),direct(value.photos).style.code,0)
    }
}

class MainActivity : ComponentActivity() {
    private val studio by viewModels<Studio>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        val scene = vm.draft!!.scene
        work {
            withContext(Dispatchers.IO) {
                context.export(scene,folder) { id ->
                    if (album.uris.isEmpty() || album.uris[id].scheme=="sample") album.images[id] else context.decode(album.uris[id],3000)
                }
            }
            message("Exportación completa · ${scene.pages} JPG en " + if (folder == null) "Pictures/CHROMA" else "la carpeta elegida")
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
    suspend fun openProject(id:Long) = activate(id,withContext(Dispatchers.IO) { store.open(id) })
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
    LaunchedEffect(vm.project,vm.draft,vm.page,vm.album) {
        val draft = vm.draft ?: return@LaunchedEffect
        store.save(vm.project,vm.album!!,draft,vm.page)
    }
    if (library) AlertDialog(onDismissRequest = { library = false },
        title = { Text("Proyectos locales") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Button(onClick={library=false;backup.launch("CHROMA-${vm.project}.zip")}) { Text("Respaldar proyecto actual") }
                OutlinedButton(onClick={library=false;restore.launch(arrayOf("application/zip","application/x-zip-compressed"))}) { Text("Restaurar como copia") }
                Text("El ZIP incluye tus fotos y capas. Guárdalo en una ubicación privada.",fontSize=13.sp)
                HorizontalDivider(Modifier.padding(vertical=12.dp))
                for (id in store.ids()) {
                    val date = android.text.format.DateFormat.format("dd/MM/yyyy · HH:mm:ss",id)
                    TextButton(onClick = {
                        library = false
                        if (vm.project != id) work { openProject(id) }
                    }) { Text(if (id == vm.project) "$date · Actual" else date.toString()) }
                }
            }
        },
        confirmButton = { TextButton(onClick = {
            library = false
            vm.project = System.currentTimeMillis()
            vm.history.clear(); vm.redo.clear()
            message("Copia creada")
        }) { Text("Duplicar actual") } },
        dismissButton = { TextButton(onClick = { library = false }) { Text("Cerrar") } })
    var create by remember { mutableStateOf(false) }
    val draft = vm.draft
    val album = vm.album
    if (draft==null || album==null) {
        Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) { CircularProgressIndicator() }
        return
    }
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
    var view by remember(vm.project) { mutableStateOf(false) }
    var magnification by remember(vm.project,vm.page) { mutableFloatStateOf(1f) }
    var shift by remember(vm.project,vm.page) { mutableStateOf(Offset.Zero) }
    fun collection(i:Int):Set<Int> {
        val n=scene.nodes.getOrNull(i) ?: return emptySet()
        return if(n.group==0) setOf(i) else scene.nodes.indices.filter { scene.nodes[it].group==n.group }.toSet()
    }
    val ids=(collection(index)+extras).filter { it in scene.nodes.indices }.toSet()
    val editable=ids.none { scene.nodes[it].locked }
    fun clear() { vm.selected=-1; extras=emptySet(); multi=false; panel=""; cropTarget=-1 }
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
    fun placePhoto(photo:Photo) {
        val w=minOf(.77f,.76f*scene.format.height*photo.aspect)
        val h=w/photo.aspect
        add(Node(photo,vm.page+(1-w)/2,(scene.format.height-h)/2,w,h))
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
    fun close() { dialog="" }
    when(dialog) {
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
        "text","edit" -> TextInput(if(dialog=="edit") node else null,::close) { text,font,scale ->
            val base=if(dialog=="edit" && node!=null) node else graphicNode(Kind.TEXT,text=text)
            val updated=base.copy(text=text,font=font,w=base.w*scale,h=base.h*scale,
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
            confirmButton={TextButton(onClick={commit(scene.removePage(vm.page));close()}){Text("Eliminar")}},
            dismissButton={TextButton(onClick=::close){Text("Cancelar")}})
    }
    val canGenerate=album.photos.isNotEmpty() && !fixed
    androidx.activity.compose.BackHandler(enabled=panel!="" || node!=null || view) {
        if(panel!="") panel="" else if(crop) cropTarget=-1 else if(view) {view=false;magnification=1f;shift=Offset.Zero} else clear()
    }
    var mode by remember(vm.project) { mutableIntStateOf(2) }
    val count=if(view) 1 else minOf(scene.pages,mode)
    var windowStart by remember(vm.project,count) { mutableIntStateOf(vm.page.coerceAtMost(scene.pages-count)) }
    val start=windowStart.coerceIn(maxOf(0,vm.page-count+1),minOf(vm.page,scene.pages-count))
    SideEffect { windowStart=start }
    val preview=previewImages(album,scene,start,count,index,view || crop)
    fun appendPage() {
        commit(scene.copy(free=true,pages=scene.pages+1))
        vm.page=scene.pages
    }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) },containerColor=CanvasBg) { padding ->
        Column(Modifier.padding(padding).fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(horizontal=8.dp).horizontalScroll(rememberScrollState()),
                verticalAlignment=Alignment.CenterVertically) {
                var menu by remember { mutableStateOf(false) }
                Box {
                    TextButton(onClick={menu=true}) { Text("CHROMA ▾",color=Lime,fontWeight=FontWeight.Black,letterSpacing=1.sp) }
                    DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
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
                    vm.redo.add(draft to album)
                    val prior=vm.history.removeAt(vm.history.lastIndex)
                    vm.draft=prior.first;vm.album=prior.second;clear()
                    vm.page=minOf(vm.page,vm.draft!!.scene.pages-1)
                }){Text("↶",fontSize=26.sp)}
                IconButton(modifier=Modifier.semantics { contentDescription="Rehacer" },enabled=vm.redo.isNotEmpty() && !busy,onClick={
                    vm.history.add(draft to album)
                    val next=vm.redo.removeAt(vm.redo.lastIndex)
                    vm.draft=next.first;vm.album=next.second;clear()
                    vm.page=minOf(vm.page,vm.draft!!.scene.pages-1)
                }){Text("↷",fontSize=26.sp)}
                TextButton(enabled=!busy,onClick={library=true}) { Text("Proyectos",color=Color.White) }
                Button(enabled=!busy,onClick={if(Build.VERSION.SDK_INT>=29) exportTo(null) else tree.launch(null)},
                    contentPadding=PaddingValues(horizontal=12.dp)) {Text("Exportar")}
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=8.dp),
                verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick={dialog="photos"}) { Text("Fotos · ${album.images.size}",color=Lime) }
                TextButton(enabled=scene.pages<12,onClick={view=false;appendPage()}) { Text("+ Página") }
                if(scene.pages>1 && !view) {
                    TextButton(onClick={mode=1}) { Text("Una",color=if(count==1) Lime else Color.White) }
                    TextButton(onClick={mode=2}) { Text("Dos",color=if(count==2) Lime else Color.White) }
                    if(scene.pages>2) TextButton(onClick={mode=12}) { Text("Todas",color=if(count==scene.pages) Lime else Color.White) }
                }
            }
            if(crop && !view) Text("Encuadre · Arrastra o pellizca dentro del marco",color=Lime,fontSize=13.sp)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xff191a1d)).zIndex(1f).then(if(view) Modifier.clipToBounds() else Modifier)
                .then(if(view) Modifier.pointerInput(vm.page) {
                    detectTransformGestures { _,pan,zoom,_ ->
                        magnification=(magnification*zoom).coerceIn(1f,5f)
                        val limit=(magnification-1)/2
                        shift=Offset((shift.x+pan.x).coerceIn(-size.width*limit,size.width*limit),
                            (shift.y+pan.y).coerceIn(-size.height*limit,size.height*limit))
                    }
                } else Modifier).padding(16.dp),contentAlignment=Alignment.Center) {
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
            val navigate by rememberUpdatedState<(Int)->Unit> { step ->
                vm.page=(vm.page+step).coerceIn(0,scene.pages-1)
                clear()
            }
            var canvasHeight by remember { mutableIntStateOf(0) }
            Canvas(Modifier.aspectRatio(count.toFloat()/scene.format.height).onSizeChanged { canvasHeight=it.height }.graphicsLayer {
                scaleX=magnification;scaleY=magnification;translationX=shift.x;translationY=shift.y;clip=true
            }

                .pointerInput(start,count,album,busy,scene.format,grid,view,multi) {
                    val unit=size.width.toFloat()/count
                    fun hit(p:Offset) = vm.draft!!.scene.nodes.indexOfLast {
                        it.contains(p.x/unit+start,p.y/unit)
                    }
                    if (!busy && !view) detectTapGestures(
                        onLongPress={ shortcut(hit(it),true) },
                        onDoubleTap={ shortcut(hit(it),false) },
                        onTap={
                            vm.page=(start+(it.x/unit).toInt()).coerceIn(start,start+count-1)
                            latestSelect(hit(it))
                        })
                }
                .pointerInput(start,count,album,busy,scene.format,grid,view,multi) {
                    if (busy || view) return@pointerInput
                    awaitEachGesture {
                        val unit=size.width.toFloat()/count
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val x = down.position.x / unit + start
                        val y = down.position.y / unit
                        val layers = vm.draft!!.scene.nodes
                        val chosen = latestIds.singleOrNull()
                        val grip = if (!cropMode && !multi && chosen != null)
                            layers[chosen].grip(start,unit,18.dp.toPx()) else null
                        val handle = grip != null && (grip-down.position).getDistance() <= 24.dp.toPx()
                        val id = if (handle) chosen!! else layers.indexOfLast { it.contains(x,y) }
                        if (id < 0) {
                            do {
                                val event=awaitPointerEvent()
                                if(event.changes.size!=1) break
                                val finger=event.changes.first()
                                val distance=finger.position-down.position
                                if(abs(distance.x)>48.dp.toPx() && abs(distance.x)>abs(distance.y)*1.5f) {
                                    finger.consume()
                                    navigate(if(distance.x<0) 1 else -1)
                                    break
                                }
                            } while(finger.pressed)
                            return@awaitEachGesture
                        }
                        val groupId=vm.draft!!.scene.nodes[id].group
                        val groupIds=if(id in latestIds) latestIds else if(groupId==0) setOf(id)
                            else vm.draft!!.scene.nodes.indices.filter { vm.draft!!.scene.nodes[it].group==groupId }.toSet()
                        if(groupIds.any { vm.draft!!.scene.nodes[it].locked }) return@awaitEachGesture
                        val inside = vm.selected == id && cropMode && groupIds.size==1
                        // Keep the unsnapped position so small successive drags can escape a guide.
                        var raw = vm.draft!!.scene.nodes[id]
                        if (raw.locked || (raw.roll>0 && !inside && vm.draft!!.scene.nodes.any { it.roll==raw.roll && it.locked })) return@awaitEachGesture
                        val tolerance = 7.dp.toPx()/unit
                        val center = Offset((raw.x-start+raw.w/2)*unit,(raw.y+raw.h/2)*unit)
                        var canDrop = !handle && !inside && raw.roll==0 && groupIds.size==1
                        var started = false
                        try { do {
                            val event = awaitPointerEvent()
                            val finger = event.changes.firstOrNull { it.id==down.id } ?: break
                            if(started && !finger.pressed && !inside && !handle) {
                                vm.page=(start+(finger.position.x/unit).toInt()).coerceIn(start,start+count-1)
                            }
                            if(event.changes.size>1) { canDrop=false; trash=0 }
                            if(started && canDrop) {
                                val over = abs(finger.position.x-size.width/2)<62.dp.toPx() &&
                                    finger.position.y in (size.height+4.dp.toPx())..(size.height+52.dp.toPx())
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
                                    val match = current.scene.align(id,raw,(raw.x+raw.w/2).toInt().coerceIn(0,current.scene.pages-1),grid,tolerance)
                                    guide = match
                                    nodes[id] = match.node
                                }
                                val updated = if(groupIds.size>1) current.scene.transformSelection(groupIds,id,nodes[id]).nodes
                                    else if (inside || n.roll == 0) nodes else
                                    current.scene.nodes.transformRoll(id,nodes[id],current.scene.pages,current.scene.format.height)
                                vm.draft = current.copy(scene = current.scene.copy(nodes = updated))
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed }) } finally { guide=null;trash=0 }
                    }
                }) {
                val unit=size.width/count
                val canvas=drawContext.canvas.nativeCanvas
                repeat(count) { offset ->
                    canvas.save()
                    canvas.translate(offset*unit,0f)
                    renderer.draw(canvas,unit,scene,start+offset,preview)
                    canvas.restore()
                }
                fun vertical(x: Float,color: Color,stroke: Float) = drawLine(color,Offset(x,0f),Offset(x,size.height),stroke)
                fun horizontal(y: Float,color: Color,stroke: Float) = drawLine(color,Offset(0f,y),Offset(size.width,y),stroke)
                for(cut in 1 until count) {
                    vertical(cut*unit,Color.Black.copy(alpha=.45f),2.dp.toPx())
                    vertical(cut*unit,Color.White.copy(alpha=.85f),1.dp.toPx())
                }
                for (i in 1 until grid) {
                    val x=unit*i/grid
                    val y=size.height*i/grid
                    repeat(count) { vertical(x+it*unit,Color.Black.copy(alpha=.28f),2.dp.toPx()) }
                    horizontal(y,Color.Black.copy(alpha=.28f),2.dp.toPx())
                    repeat(count) { vertical(x+it*unit,Color.White.copy(alpha=.8f),1.dp.toPx()) }
                    horizontal(y,Color.White.copy(alpha=.8f),1.dp.toPx())
                }
                guide?.vertical?.let { vertical((it-start)*unit,Color(0xffed247a),2.dp.toPx()) }
                guide?.horizontal?.let { horizontal(it*unit,Color(0xffed247a),2.dp.toPx()) }
                for (i in ids) scene.nodes.getOrNull(i)?.takeIf { (start until start+count).any(it::visible) }?.let { n ->
                    val c = drawContext.canvas.nativeCanvas
                    c.save()
                    c.clipRect(0f,0f,size.width,size.height)
                    c.rotate(n.tilt,(n.x-start+n.w/2)*unit,(n.y+n.h/2)*unit)
                    drawRect(if (n.locked) Color(0xffffb000) else Color(0xff00bfa5),Offset((n.x-start)*unit,n.y*unit),
                        Size(n.w*unit,n.h*unit),style = Stroke(2.dp.toPx()))
                    c.restore()
                    if (ids.size==1 && !crop && !view && !multi) {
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
            }
            if(count>1 && !view && trash==0) Row(Modifier.fillMaxWidth().offset {
                IntOffset(0,-canvasHeight/2-22.dp.roundToPx())
            }) {
                repeat(count) { offset ->
                    val page=start+offset
                    Box(Modifier.weight(1f).height(38.dp).clickable { vm.page=page;clear() },
                        contentAlignment=Alignment.Center) {
                        Text(if(count>5) "${page+1}" else "Página ${page+1}",fontSize=12.sp,
                            color=if(page==vm.page) Lime else Color.LightGray)
                    }
                }
            }
            if(trash>0) Surface(modifier=Modifier.offset { androidx.compose.ui.unit.IntOffset(0,canvasHeight/2+28.dp.roundToPx()) }
                .size(124.dp,48.dp),shape=CircleShape,color=if(trash==2) Color(0xffbb2340) else Panel) {
                Box(contentAlignment=Alignment.Center) { Text(if(trash==2) "Soltar para borrar" else "Eliminar",color=Color.White,fontSize=12.sp) }
            }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically) {
                if(scene.pages==1) TextButton(enabled=!fixed,onClick={clear();panel="format"}) {Text(scene.format.label,color=Lime)}
                if(scene.pages>1) {
                TextButton(enabled=vm.page>0,onClick={vm.page--;clear()}) { Text("‹",fontSize=24.sp) }
                Text("${vm.page+1} / ${scene.pages}",fontSize=13.sp)
                TextButton(enabled=vm.page+1<scene.pages,onClick={vm.page++;clear()}) { Text("›",fontSize=24.sp) }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick={grid=when(grid){0->3;3->4;else->0}}) {Text(if(grid==0) "Guías" else "${grid}×$grid")}
                TextButton(onClick={clear();view=!view;shift=Offset.Zero;magnification=1f}){Text(if(view) "Salir" else "Vista")}
                TextButton(onClick={dialog="layers"}){Text("Capas")}
            }
            if(scene.pages>1 && panel=="pages" && !view) CarouselStrip(scene,album,vm.page){vm.page=it;clear()}
            Surface(color=Panel,shape=androidx.compose.foundation.shape.RoundedCornerShape(topStart=22.dp,topEnd=22.dp)) {
            Column(Modifier.fillMaxWidth().heightIn(max=210.dp).verticalScroll(rememberScrollState()).padding(vertical=6.dp)) {
                if(view) Text("Pellizca para ampliar y arrastra para recorrer el lienzo.",Modifier.padding(12.dp))
                else if(panel!="" && panel!="more") {
                    Row(Modifier.fillMaxWidth().padding(horizontal=15.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(when(panel) {
                            "format" -> "Formato"; "shape" -> "Formas"; "mask" -> "Máscaras"; "texture" -> "Texturas"
                            "pages" -> "Páginas"; "align" -> "Alinear y distribuir"; "size" -> "Transformar"
                            "bg" -> "Fondo"; "auto" -> "Diseño automático"; "add" -> "Añadir"; else -> "Estudio"
                        },fontWeight=FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick={panel=""}){Text("Listo")}
                    }
                    when(panel) {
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
                        "pages" -> Tools {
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
                                    val choices=Editorial.entries.filter {
                                        when(it) {
                                            Editorial.ARCHIVE -> album.photos.size>=3
                                            Editorial.JOURNAL -> album.photos.size>=2
                                            else -> true
                                        }
                                    }
                                    val nextStyle=if(fixed) draft.style else choices[(choices.indexOfFirst { it.code==draft.style }+1)%choices.size].code
                                    clear();vm.compose(scene.pages,nextStyle,draft.round+1)
                                }
                                listOf("Retícula","Collage","Tira").forEachIndexed { i,name ->
                                    Tool(name,enabled=canGenerate && album.photos.size>i) {
                                        clear();vm.compose(scene.pages,0,draft.round,i>0,i==2)
                                    }
                                }
                                listOf("Papel","Tinta","Croma").forEachIndexed { i,name ->
                                    Tool(name,enabled=canGenerate){clear();vm.compose(scene.pages,i,draft.round)}
                                }
                                Tool("Nuevo automático"){picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))}
                            }
                        }
                    }
                } else if(node!=null) {
                    var effects by remember(vm.project,index){mutableStateOf(false)}
                    if(effects) EffectEditor(scene,index,vm.page,album,{effects=false}){change(it);effects=false}
                    Tools {
                        Tool(if(crop) "Hecho" else "Listo",true){if(crop) cropTarget=-1 else clear()}
                        if(crop) {
                            Tool("Zoom +"){change(node.copy(zoom=(node.zoom+.25f).coerceAtMost(4f)));cropTarget=index}
                            Tool("Zoom −"){change(node.copy(zoom=(node.zoom-.25f).coerceAtLeast(1f)));cropTarget=index}
                            Tool("Centrar"){change(node.copy(panX=0f,panY=0f));cropTarget=index}
                        } else {
                            Tool(if(panel=="more") "Menos" else "Más",panel=="more"){panel=if(panel=="more") "" else "more"}
                            if(editable && ids.size==1) when(node.kind) {
                                Kind.PHOTO -> {
                                    Tool("Recortar"){cropTarget=index;panel=""}
                                    Tool("Efectos"){effects=true}
                                    Tool("Máscara"){panel="mask"}
                                }
                                Kind.TEXT -> {
                                    Tool("Editar texto"){dialog="edit"}
                                    Tool("Color"){dialog="ink"}
                                }
                                else -> Tool("Color"){dialog="ink"}
                            }
                            if(editable) Tool("Transformar"){panel="size"}
                            else Tool("Desbloquear"){commit(scene.copy(nodes=scene.nodes.mapIndexed { i,n -> if(i in ids) n.copy(locked=false) else n }),index)}
                        }
                    }
                    if(panel=="more" && !crop) {
                    Tools {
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
                            Tool("Duplicar"){paste(scene.nodes.filterIndexed { i,_ -> i in ids },album,true)}
                            Tool("Copiar"){vm.clipboard=scene.nodes.filterIndexed { i,_ -> i in ids } to album;message("Copiado en CHROMA")}
                            Tool("Eliminar"){commit(scene.copy(free=true,nodes=scene.nodes.filterIndexed { i,_ -> i !in ids }))}
                        }
                    }
                    if(editable) Tools {
                        if(ids.size==1 && node.kind==Kind.PHOTO) {
                            Tool("Punto focal"){dialog="focus"}
                            Tool("Intercambiar",enabled=scene.nodes.count { it.kind==Kind.PHOTO && !it.locked }>1){dialog="swap"}
                            Tool("Girar 90°"){change(node.copy(turns=(node.turns+1)%4))}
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
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=8.dp)) {
                        DockItem("▤","Páginas",true){panel="pages"}
                        DockItem("▧","Foto"){
                            if(album.images.size>=24) message("Límite de 24 imágenes por proyecto")
                            else insert.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                        }
                        DockItem("◇","SVG"){
                            if(album.images.size>=24) message("Límite de 24 imágenes por proyecto")
                            else vectorPicker.launch(arrayOf("image/svg+xml","application/xml","text/xml"))
                        }
                        DockItem("Tt","Texto"){dialog="text"}
                        DockItem("◯","Forma"){panel="shape"}
                        DockItem("◩","Fondo"){panel="bg"}
                        DockItem("░","Textura"){panel="texture"}
                        vm.clipboard?.let { clip -> DockItem("▣","Pegar"){paste(clip.first,clip.second,false)} }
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

@Composable
private fun CarouselStrip(scene: Scene, album: Album, current: Int, select: (Int) -> Unit) {
    Row(Modifier.padding(top = 6.dp, bottom = 10.dp).widthIn(max = (scene.pages * (56f / scene.format.height).coerceAtMost(135f)).dp)
        .fillMaxWidth()) {
        repeat(scene.pages) { index ->
            Column(Modifier.weight(1f).semantics {
                contentDescription = "Ir a página ${index + 1}"
            }.clickable { select(index) }) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1f / scene.format.height)) {
                    renderer.draw(drawContext.canvas.nativeCanvas, size.width, scene, index, album.images::get)
                }
                Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(3.dp).background(
                    if (current == index) MaterialTheme.colorScheme.primary else Color.DarkGray
                ))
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
