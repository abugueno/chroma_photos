package dev.chroma.smoke

import android.graphics.Bitmap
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

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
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

data class Album(val images: List<Bitmap>, val uris: List<Uri>) {
    val photos = analyzeAlbum(images)
}
data class Draft(val scene: Scene, val style: Int, val round: Int)
class Studio : ViewModel() {
    var project by mutableLongStateOf(0L)
    var selected by mutableIntStateOf(-1)
    var album by mutableStateOf<Album?>(null)
    var draft by mutableStateOf<Draft?>(null)
    var page by mutableIntStateOf(0)
    val history = mutableStateListOf<Draft>()
    fun save() {
        draft?.let { history.add(it) }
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
        history.clear()
        page = 0
        compose(minOf(3,value.photos.size),direct(value.photos).style.code,0)
    }
}

class MainActivity : ComponentActivity() {
    private val studio by viewModels<Studio>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xff273b32),
                background = Color(0xfff5f4ef), surface = Color(0xfff5f4ef))) {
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
                    if (album.uris.isEmpty()) album.images[id] else context.decode(album.uris[id],3000)
                }
            }
            message("Exportación completa · ${scene.pages} JPG en " + if (folder == null) "Pictures/CHROMA" else "la carpeta elegida")
        }
    }
    val tree = rememberLauncherForActivityResult(OpenDocumentTree()) { if (it != null) exportTo(it) }
    suspend fun openProject(id: Long) {
        val (album,draft,page) = withContext(Dispatchers.IO) { store.open(id) }
        vm.project = id
        vm.album = album
        vm.draft = draft
        vm.page = page
        vm.selected = -1
        vm.history.clear()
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
    LaunchedEffect(vm.project,vm.draft,vm.page) {
        val draft = vm.draft ?: return@LaunchedEffect
        store.save(vm.project,vm.album!!,draft,vm.page)
    }
    if (library) AlertDialog(onDismissRequest = { library = false },
        title = { Text("Proyectos locales") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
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
            vm.history.clear()
            message("Copia creada")
        }) { Text("Duplicar actual") } },
        dismissButton = { TextButton(onClick = { library = false }) { Text("Cerrar") } })
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("CHROMA", fontSize = 18.sp, fontWeight = FontWeight.Black)
                TextButton(enabled = !busy && vm.album != null, onClick = { library = true }) { Text("Proyectos") }
                Spacer(Modifier.weight(1f))
                TextButton(enabled = !busy, onClick = {
                    picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                }) { Text("＋ Fotos") }
            }
            val draft = vm.draft
            val album = vm.album
            if (draft == null || album == null) { CircularProgressIndicator(); return@Column }
            val scene = draft.scene
            val fixed = scene.nodes.any { it.locked }
            var grid by remember { mutableIntStateOf(0) }
            var guide by remember(vm.page,vm.project) { mutableStateOf<SnapResult?>(null) }
            var showLayers by remember { mutableStateOf(false) }
            if (showLayers) LayerPicker(scene,album,null,{ showLayers=false }) { i ->
                vm.selected=i
                if (!scene.nodes[i].visible(vm.page)) vm.page=(0 until scene.pages).firstOrNull { scene.nodes[i].visible(it) } ?: 0
                showLayers=false
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (album.uris.isEmpty()) "MUESTRA" else if (album.photos.size == 1) "1 FOTO" else "${album.photos.size} FOTOS",
                    fontSize = 11.sp, letterSpacing = 1.sp)
                Spacer(Modifier.width(10.dp))
                album.photos.forEach { Box(Modifier.padding(end = 3.dp).size(12.dp).background(Color(it.color),CircleShape)) }
                Spacer(Modifier.weight(1f))
                var menu by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(enabled = !busy && !fixed, onClick = { menu = true }) {
                        Text("${scene.format.label}  ▾")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        Format.entries.forEach { option ->
                            DropdownMenuItem(text = {
                                Text("${option.label}    ${option.widthPx} × ${option.heightPx} px")
                            }, onClick = {
                                menu = false
                                if (option != scene.format) {
                                    vm.save()
                                    vm.draft = draft.copy(scene = scene.reframe(option))
                                }
                            })
                        }
                    }
                }
            }
            var directions by remember { mutableStateOf(false) }
            val currentStyle = Editorial.entries.find { it.code == draft.style }
            TextButton(enabled = !busy && !fixed,onClick = { directions = true }) {
                Text("Dirección artística · ${currentStyle?.title ?: "Explorar"}  ▾")
            }
            if (directions) DirectionPicker(album,draft,{ directions = false }) { chosen ->
                vm.save()
                vm.selected = -1
                vm.page = 0
                vm.draft = chosen
                directions = false
            }
            var crop by remember(vm.project,vm.selected) { mutableStateOf(false) }
            val cropMode by rememberUpdatedState(crop)
            if (album.photos.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Retícula","Collage","Tira").take(if (album.photos.size>=3) 3 else 2).forEachIndexed { i,label ->
                    val active = i == (if (scene.strip) 2 else if (scene.collage) 1 else 0)
                    FilterChip(selected = active, enabled = !busy && !fixed, label = { Text(label) }, onClick = {
                        if (!active) vm.compose(scene.pages,draft.style.takeIf { it < 3 } ?: 0,draft.round,i > 0,i == 2)
                    })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { grid = when(grid) { 0 -> 3; 3 -> 4; else -> 0 } }) {
                    Text(if (grid==0) "Cuadrícula · No" else "Cuadrícula · ${grid}×$grid")
                }
                TextButton(enabled = !busy,onClick = { showLayers=true }) { Text("Capas") }
            }
            if (fixed) Text("Hay capas bloqueadas. Otra versión solo intercambia fotos libres.",
                style=MaterialTheme.typography.bodySmall)
            if (scene.pages > 1) {
                CarouselStrip(scene, album, vm.page) { vm.page = it }
            }
            Canvas(Modifier.widthIn(max = ((if (scene.pages > 1) 353f else 438f) / scene.format.height).coerceAtMost(480f).dp).fillMaxWidth().aspectRatio(1f/scene.format.height)
                .pointerInput(vm.page, album, busy, scene.format,grid) {
                    if (!busy) detectTapGestures { point ->
                        val x = point.x / size.width + vm.page
                        val y = point.y / size.width
                        vm.selected = vm.draft!!.scene.nodes.indexOfLast { it.contains(x,y) }
                    }
                }
                .pointerInput(vm.page, album, busy, scene.format,grid) {
                    if (busy) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val x = down.position.x / size.width + vm.page
                        val y = down.position.y / size.width
                        val id = vm.draft!!.scene.nodes.indexOfLast { it.contains(x,y) }
                        if (id < 0) return@awaitEachGesture
                        val inside = vm.selected == id && cropMode
                        // Keep the unsnapped position so small successive drags can escape a guide.
                        var raw = vm.draft!!.scene.nodes[id]
                        if (raw.locked || (raw.roll>0 && !inside && vm.draft!!.scene.nodes.any { it.roll==raw.roll && it.locked })) return@awaitEachGesture
                        val tolerance = 7.dp.toPx()/size.width
                        var started = false
                        try { do {
                            val event = awaitPointerEvent()
                            val delta = event.calculatePan()
                            val scale = event.calculateZoom()
                            if (delta != Offset.Zero || scale != 1f) {
                                if (!started) {
                                    vm.selected = id
                                    vm.save()
                                    started = true
                                }
                                val current = vm.draft!!
                                val nodes = current.scene.nodes.toMutableList()
                                val n = if (inside) nodes[id] else raw
                                val dx = delta.x/size.width
                                val dy = delta.y/size.width
                                nodes[id] = if (inside) n.copy(
                                    zoom = (n.zoom*scale).coerceIn(1f,4f),
                                    panX = (n.panX+2*dx/n.w).coerceIn(-1f,1f),
                                    panY = (n.panY+2*dy/n.h).coerceIn(-1f,1f)
                                ) else {
                                    val factor = scale.coerceIn(minOf(1f,.05f/minOf(n.w,n.h)),maxOf(1f,6f/maxOf(n.w,n.h)))
                                    val w = n.w*factor
                                    val h = n.h*factor
                                    n.copy(w=w,h=h).move(dx+(n.w-w)/2,dy+(n.h-h)/2,
                                        current.scene.pages,current.scene.format)
                                }
                                if (!inside) {
                                    raw = nodes[id]
                                    val match = current.scene.align(id,raw,vm.page,grid,tolerance)
                                    guide = match
                                    nodes[id] = match.node
                                }
                                val updated = if (inside || n.roll == 0) nodes else
                                    current.scene.nodes.transformRoll(id,nodes[id],current.scene.pages,current.scene.format.height)
                                vm.draft = current.copy(scene = current.scene.copy(nodes = updated))
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed }) } finally { guide=null }
                    }
                }) {
                renderer.draw(drawContext.canvas.nativeCanvas,size.width,scene,vm.page,album.images::get)
                fun vertical(x: Float,color: Color,stroke: Float) = drawLine(color,Offset(x,0f),Offset(x,size.height),stroke)
                fun horizontal(y: Float,color: Color,stroke: Float) = drawLine(color,Offset(0f,y),Offset(size.width,y),stroke)
                for (i in 1 until grid) {
                    val x=size.width*i/grid
                    val y=size.height*i/grid
                    vertical(x,Color.Black.copy(alpha=.28f),2.dp.toPx())
                    horizontal(y,Color.Black.copy(alpha=.28f),2.dp.toPx())
                    vertical(x,Color.White.copy(alpha=.8f),1.dp.toPx())
                    horizontal(y,Color.White.copy(alpha=.8f),1.dp.toPx())
                }
                guide?.vertical?.let { vertical((it-vm.page)*size.width,Color(0xffed247a),2.dp.toPx()) }
                guide?.horizontal?.let { horizontal(it*size.width,Color(0xffed247a),2.dp.toPx()) }
                scene.nodes.getOrNull(vm.selected)?.takeIf { it.visible(vm.page) }?.let { n ->
                    val c = drawContext.canvas.nativeCanvas
                    c.save()
                    c.clipRect(0f,0f,size.width,size.height)
                    c.rotate(n.tilt,(n.x-vm.page+n.w/2)*size.width,(n.y+n.h/2)*size.width)
                    drawRect(if (n.locked) Color(0xffffb000) else Color(0xff00bfa5),Offset((n.x-vm.page)*size.width,n.y*size.width),
                        Size(n.w*size.width,n.h*size.width),style = Stroke(2.dp.toPx()))
                    c.restore()
                }
            }
            val index = vm.selected
            val node = scene.nodes.getOrNull(index)
            if (node != null && node.visible(vm.page)) {
                fun change(value: Node, target: Int = index) {
                    vm.save()
                    val layers = scene.nodes.toMutableList()
                    layers.removeAt(index)
                    layers.add(target,value)
                    vm.selected = target
                    vm.draft = draft.copy(scene = scene.copy(nodes = layers))
                }
                var focus by remember(vm.project,index) { mutableStateOf(false) }
                var swap by remember(vm.project,index) { mutableStateOf(false) }
                if (focus) FocusPicker(node,album,{ focus=false }) { value ->
                    val result = if (value.manual==null) scene.copy(nodes=scene.nodes.toMutableList().apply {
                        set(index,value.copy(turns=0,zoom=1f))
                    }).protectSubjects().first.nodes[index].let { value.copy(panX=it.panX,panY=it.panY) } else value
                    change(result)
                    focus=false
                }
                if (swap) LayerPicker(scene,album,index,{ swap=false }) { other ->
                    vm.save()
                    vm.draft=draft.copy(scene=scene.swap(index,other))
                    swap=false
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(enabled = !busy,onClick = { change(node.copy(locked=!node.locked)) }) {
                        Text(if (node.locked) "Desbloquear" else "Bloquear")
                    }
                    if (!node.locked) {
                        TextButton(enabled = !busy,onClick = { focus=true }) { Text(if(node.manual==null) "Punto focal" else "Foco manual") }
                        TextButton(enabled = !busy && scene.nodes.count { !it.locked }>1,onClick = { swap=true }) { Text("Intercambiar") }
                    }
                }
                if (!node.locked) {
                var effects by remember(vm.project,index) { mutableStateOf(false) }
                if (effects) EffectEditor(scene,index,vm.page,album,{ effects = false }) {
                    if (it != node) change(it)
                    effects = false
                }
                Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(enabled = !busy,onClick = { effects = true }) { Text("Efectos") }
                    FilterChip(selected = crop, onClick = { crop = !crop },label = { Text(if (crop) "Recortando" else "Recortar") })
                    if (node.roll == 0) TextButton(enabled = !busy,onClick = {
                        change(node.copy(tilt = if (node.tilt >= 9f) -9f else node.tilt+3f))
                    }) { Text("Inclinar") }
                    if (node.roll == 0) TextButton(enabled = !busy,onClick = {
                        change(node.copy(frame = Frame.entries[(node.frame.ordinal+1)%Frame.entries.size]))
                    }) { Text("Marco") }
                    TextButton(enabled = !busy && node.zoom > 1f,onClick = { change(node.copy(zoom = (node.zoom-.25f).coerceAtLeast(1f))) }) { Text("−") }
                    Text("${(node.zoom*100).toInt()} %")
                    TextButton(enabled = !busy && node.zoom < 4f,onClick = { change(node.copy(zoom = (node.zoom+.25f).coerceAtMost(4f))) }) { Text("+") }
                    TextButton(enabled = !busy,onClick = { change(node.copy(turns = (node.turns+1)%4)) }) { Text("Girar 90°") }
                    TextButton(enabled = !busy && !fixed && node.roll == 0 && index < scene.nodes.lastIndex,onClick = { change(node,scene.nodes.lastIndex) }) { Text("Al frente") }
                    TextButton(enabled = !busy && !fixed && node.roll == 0 && index > 0,onClick = { change(node,0) }) { Text("Al fondo") }
                }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = vm.page > 0, onClick = { vm.page-- }) { Text("‹",fontSize = 22.sp) }
                Text("Página ${vm.page+1} de ${scene.pages}",fontSize = 14.sp)
                TextButton(enabled = vm.page+1 < scene.pages, onClick = { vm.page++ }) { Text("›",fontSize = 22.sp) }
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                Text("Páginas")
                TextButton(enabled = !busy && !fixed && scene.pages>1, onClick = { vm.compose(scene.pages-1,draft.style,draft.round) }) { Text("−") }
                Text(scene.pages.toString())
                TextButton(enabled = !busy && !fixed && scene.pages<6, onClick = { vm.compose(scene.pages+1,draft.style,draft.round) }) { Text("+") }
                Spacer(Modifier.weight(1f))
                TextButton(enabled = !busy && vm.history.isNotEmpty(), onClick = {
                    vm.selected = -1
                    vm.draft = vm.history.removeAt(vm.history.lastIndex)
                    vm.page = minOf(vm.page,vm.draft!!.scene.pages-1)
                }) { Text("Deshacer") }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf("Papel","Tinta","Croma").forEachIndexed { index, name ->
                    FilterChip(selected = index == draft.style,enabled = !busy && !fixed,
                        onClick = { vm.compose(scene.pages,index,draft.round) },label = { Text(name) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(modifier = Modifier.weight(1f), enabled = !busy && scene.nodes.count { !it.locked }>1,
                    onClick = { vm.compose(scene.pages,draft.style,draft.round+1) }) { Text("Otra versión") }
                Button(modifier = Modifier.weight(1f), enabled = !busy, onClick = {
                    if (Build.VERSION.SDK_INT >= 29) exportTo(null) else tree.launch(null)
                }) { Text("Exportar") }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Pellizca para cambiar el tamaño. En Recortar, arrastra o pellizca la imagen dentro del marco. Guardado automático local. Cambiar estilo o páginas recompone el diseño.",
                fontSize = 13.sp,lineHeight = 18.sp,color = Color.DarkGray)
        }
    }
}

@Composable
private fun CarouselStrip(scene: Scene, album: Album, current: Int, select: (Int) -> Unit) {
    val seams = (1 until scene.pages).filter { cut ->
        scene.nodes.any { it.visible(cut - 1) && it.visible(cut) }
    }
    val label = seams.joinToString(" · ") { "$it–${it+1}" }
    Text(if (seams.isEmpty()) "Vista continua" else "Foto compartida entre páginas $label",
        fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
    Row(Modifier.padding(top = 6.dp, bottom = 10.dp).widthIn(max = (scene.pages * (102f / scene.format.height).coerceAtMost(135f)).dp)
        .fillMaxWidth()) {
        repeat(scene.pages) { index ->
            Column(Modifier.weight(1f).semantics {
                contentDescription = "Ir a página ${index + 1}"
            }.clickable { select(index) }) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1f / scene.format.height)) {
                    renderer.draw(drawContext.canvas.nativeCanvas, size.width, scene, index, album.images::get)
                }
                Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(3.dp).background(
                    if (current == index) MaterialTheme.colorScheme.primary else Color.LightGray
                ))
            }
        }
    }
}
