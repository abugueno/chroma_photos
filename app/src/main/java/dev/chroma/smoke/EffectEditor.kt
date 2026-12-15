package dev.chroma.smoke

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt

@Composable
fun EffectEditor(scene: Scene, index: Int, page: Int, album: Album, close: () -> Unit, apply: (Node) -> Unit) {
    val original = scene.nodes[index]
    var edit by remember(original) { mutableStateOf(original) }
    var tab by remember { mutableIntStateOf(0) }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(),color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = close) { Text("Cancelar") }
                    Text("Efectos",style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { apply(edit) }) { Text("Aplicar") }
                }
                Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment = Alignment.Center) {
                    Canvas(Modifier.aspectRatio(1f/scene.format.height)) {
                        val preview = scene.copy(nodes = scene.nodes.toMutableList().apply { set(index,edit) })
                        renderer.draw(drawContext.canvas.nativeCanvas,size.width,preview,page,album.images::get)
                    }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("Filtros","Texturas","Marcos").forEachIndexed { i,name ->
                        FilterChip(selected = tab == i,onClick = { tab = i },label = { Text(name) })
                    }
                }
                Column(Modifier.fillMaxWidth().heightIn(max = 210.dp).verticalScroll(rememberScrollState())) {
                    when(tab) {
                        0 -> {
                            Choices(Look.entries.map { it.label },edit.look.ordinal) {
                                edit = edit.copy(look = Look.entries[it])
                            }
                            if (edit.look != Look.ORIGINAL) Amount("Intensidad",edit.strength) { edit = edit.copy(strength = it) }
                        }
                        1 -> {
                            Amount("Grano",edit.grain) { edit = edit.copy(grain = it) }
                            Amount("Viñeta",edit.vignette) { edit = edit.copy(vignette = it) }
                            Amount("Fuga de luz",edit.leak) { edit = edit.copy(leak = it) }
                        }
                        else -> if (edit.roll != 0) Text("Este fotograma forma parte de una tira. Usa Collage para elegir marcos individuales.")
                        else Choices(listOf("Sin marco","Instantánea","Negativo","TV CRT","VHS"),edit.frame.ordinal) {
                            edit = edit.copy(frame = Frame.entries[it])
                        }
                    }
                }
                TextButton(onClick = {
                    edit = original.copy(look = Look.ORIGINAL,strength = 1f,grain = 0f,vignette = 0f,leak = 0f,
                        frame = if (original.roll == 0) Frame.NONE else original.frame)
                }) { Text("Quitar efectos y marco") }
            }
        }
    }
}

@Composable
private fun Choices(labels: List<String>, current: Int, select: (Int) -> Unit) {
    labels.chunked(3).forEachIndexed { row, values ->
        Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceEvenly) {
            values.forEachIndexed { col, name ->
                val i = row*3+col
                FilterChip(selected = current == i,onClick = { select(i) },label = { Text(name) })
            }
        }
    }
}

@Composable
private fun Amount(name: String, value: Float, change: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
        Text(name,Modifier.width(100.dp))
        Slider(value = value,onValueChange = change,modifier = Modifier.weight(1f))
        Text("${(100*value).roundToInt()} %",Modifier.width(55.dp))
    }
}
