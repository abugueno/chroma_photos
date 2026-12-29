package dev.chroma.smoke

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DirectionPicker(album: Album, draft: Draft, close: () -> Unit, choose: (Draft) -> Unit) {
    val brief = remember(album) { direct(album.photos) }
    var round by remember { mutableIntStateOf(draft.round+1) }
    val styles=remember(album) {
        (listOf(brief.style,Editorial.FASHION,Editorial.ZINE,Editorial.SWISS)+Editorial.entries)
            .distinct().filter { it.available(album.photos.size) }
    }
    val options=remember(album,draft,round){ mutableStateListOf<Draft>() }
    val scroll=rememberLazyListState()
    LaunchedEffect(round,album,draft) {
        scroll.scrollToItem(0)
        val seed=round
        for(style in styles) {
            options+=withContext(Dispatchers.Default) {
                Draft(editorial(album.photos,draft.scene.pages,draft.scene.format,style,seed,draft.scene).copy(mode=draft.scene.mode,videos=draft.scene.videos),style.code,seed)
            }
        }
    }
    Dialog(onDismissRequest = close,properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(),color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 18.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Dirección artística",style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = close) { Text("Cerrar") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    brief.palette.forEach { Box(Modifier.padding(end=5.dp).size(20.dp).background(Color(it),CircleShape)) }
                    Text("Paleta de la serie",style = MaterialTheme.typography.labelMedium)
                }
                val faces = album.photos.sumOf { photo -> photo.foci.count { it.face } }
                Text(if (faces == 0) "Encuadre por detalle local" else "Rostros detectados · $faces",
                    style = MaterialTheme.typography.labelMedium)
                Text(brief.reason+".",Modifier.padding(vertical=8.dp))
                if (options.size<styles.size) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(Modifier.weight(1f),state=scroll) {
                    itemsIndexed(options,key={_,d -> d.style}) { index, candidate ->
                        val style = Editorial.entries.first { it.code == candidate.style }
                        val scene = candidate.scene
                        Card(onClick = { choose(candidate) },modifier = Modifier.padding(vertical=6.dp).fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(style.title+if (index==0) "  ·  Recomendada" else "",
                                    style = MaterialTheme.typography.titleMedium)
                                Text(style.description,style = MaterialTheme.typography.bodySmall)
                                Row(Modifier.padding(top=10.dp).widthIn(max=(175f*scene.pages/scene.format.height).dp)
                                    .fillMaxWidth().align(Alignment.CenterHorizontally)) {
                                    repeat(scene.pages) { page ->
                                        Canvas(Modifier.weight(1f).aspectRatio(1f/scene.format.height)) {
                                            renderer.draw(drawContext.canvas.nativeCanvas,size.width,scene,page,album.images::get)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Text("Toca una propuesta para aplicarla. Puedes deshacer el cambio.",
                    style = MaterialTheme.typography.bodySmall)
                TextButton(enabled = options.isNotEmpty(),onClick = { round++ }) {
                    Text("Generar otras propuestas")
                }
            }
        }
    }
}
