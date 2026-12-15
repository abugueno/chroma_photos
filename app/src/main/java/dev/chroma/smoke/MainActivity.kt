package dev.chroma.smoke

import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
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
    val photos = images.mapIndexed(analyzer::analyze)
}
data class Draft(val scene: Scene, val style: Int, val round: Int)
class Studio : ViewModel() {
    var album by mutableStateOf<Album?>(null)
    var draft by mutableStateOf<Draft?>(null)
    var page by mutableIntStateOf(0)
    val history = mutableStateListOf<Draft>()
    fun save() {
        draft?.let { history.add(it) }
        if (history.size > 40) history.removeAt(0)
    }
    fun compose(pages: Int, style: Int, round: Int) {
        save()
        draft = Draft(propose(album!!.photos,pages,style,round),style,round)
        page = page.coerceAtMost(pages-1)
    }
    fun load(value: Album) {
        album = value
        draft = null
        history.clear()
        page = 0
        compose(minOf(3,value.photos.size),0,0)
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
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var busy by remember { mutableStateOf(false) }
    var replace by remember { mutableStateOf(false) }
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
    val picker = rememberLauncherForActivityResult(OpenMultipleDocuments()) { files ->
        if (files.size > 12) message("Selecciona de 1 a 12 fotos. Se conserva el diseño actual.")
        else if (files.isNotEmpty()) work {
            vm.load(withContext(Dispatchers.IO) { Album(files.map { context.decode(it,900) }, files) })
        }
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
    LaunchedEffect(Unit) {
        if (vm.album == null) vm.load(withContext(Dispatchers.Default) { Album(List(6,::sample),emptyList()) })
    }
    if (replace) AlertDialog(onDismissRequest = { replace = false },
        title = { Text("¿Cambiar de fotos?") },
        text = { Text("Al elegir otras fotos se perderá la composición actual. Exporta antes si quieres conservarla.") },
        confirmButton = { TextButton(onClick = { replace = false; picker.launch(arrayOf("image/*")) }) { Text("Elegir fotos") } },
        dismissButton = { TextButton(onClick = { replace = false }) { Text("Cancelar") } })
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("CHROMA", fontSize = 23.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                Spacer(Modifier.weight(1f))
                TextButton(enabled = !busy, onClick = {
                    if (vm.album?.uris?.isNotEmpty() == true || vm.history.isNotEmpty()) replace = true
                    else picker.launch(arrayOf("image/*"))
                }) { Text("＋ Importar fotos") }
            }
            val draft = vm.draft
            val album = vm.album
            if (draft == null || album == null) { CircularProgressIndicator(); return@Column }
            val scene = draft.scene
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (album.uris.isEmpty()) "MUESTRA" else if (album.photos.size == 1) "1 FOTO" else "${album.photos.size} FOTOS",
                    fontSize = 11.sp, letterSpacing = 1.sp)
                Spacer(Modifier.width(10.dp))
                album.photos.forEach { Box(Modifier.padding(end = 3.dp).size(12.dp).background(Color(it.color),CircleShape)) }
                Spacer(Modifier.weight(1f))
                Text("4:5",fontSize = 12.sp)
            }
            Canvas(Modifier.widthIn(max = 350.dp).fillMaxWidth().aspectRatio(1f/HEIGHT)
                .pointerInput(vm.page, album, busy) {
                    if (busy) return@pointerInput
                    var id = -1
                    detectDragGestures(onDragStart = { point ->
                        val x = point.x / size.width + vm.page
                        val y = point.y / size.width
                        id = vm.draft!!.scene.nodes.indexOfLast { x in it.x..it.x+it.w && y in it.y..it.y+it.h }
                        if (id >= 0) vm.save()
                    }) { change, delta ->
                        if (id >= 0) {
                            change.consume()
                            val current = vm.draft!!
                            val nodes = current.scene.nodes.toMutableList()
                            nodes[id] = nodes[id].move(delta.x/size.width,delta.y/size.width,current.scene.pages)
                            vm.draft = current.copy(scene = current.scene.copy(nodes = nodes))
                        }
                    }
                }) {
                renderer.draw(drawContext.canvas.nativeCanvas,size.width,scene,vm.page,album.images::get)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = vm.page > 0, onClick = { vm.page-- }) { Text("‹",fontSize = 22.sp) }
                Text("Página ${vm.page+1} de ${scene.pages}",fontSize = 14.sp)
                TextButton(enabled = vm.page+1 < scene.pages, onClick = { vm.page++ }) { Text("›",fontSize = 22.sp) }
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                Text("Páginas")
                TextButton(enabled = !busy && scene.pages>1, onClick = { vm.compose(scene.pages-1,draft.style,draft.round) }) { Text("−") }
                Text(scene.pages.toString())
                TextButton(enabled = !busy && scene.pages<6, onClick = { vm.compose(scene.pages+1,draft.style,draft.round) }) { Text("+") }
                Spacer(Modifier.weight(1f))
                TextButton(enabled = !busy && vm.history.isNotEmpty(), onClick = {
                    vm.draft = vm.history.removeAt(vm.history.lastIndex)
                    vm.page = minOf(vm.page,vm.draft!!.scene.pages-1)
                }) { Text("Deshacer") }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf("Papel","Tinta","Croma").forEachIndexed { index, name ->
                    FilterChip(selected = index == draft.style,enabled = !busy,
                        onClick = { vm.compose(scene.pages,index,draft.round) },label = { Text(name) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(modifier = Modifier.weight(1f), enabled = !busy && album.photos.size>1,
                    onClick = { vm.compose(scene.pages,draft.style,draft.round+1) }) { Text("Otra versión") }
                Button(modifier = Modifier.weight(1f), enabled = !busy, onClick = {
                    if (Build.VERSION.SDK_INT >= 29) exportTo(null) else tree.launch(null)
                }) { Text("Exportar") }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Arrastra las fotos para moverlas. Cambiar el estilo o las páginas recompone el diseño. Exporta antes de salir.",
                fontSize = 13.sp,lineHeight = 18.sp,color = Color.DarkGray)
        }
    }
}
