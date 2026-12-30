package dev.chroma.smoke

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt

@Composable
fun EffectEditor(scene: Scene, index: Int, page: Int, album: Album, close: () -> Unit, apply: (Node) -> Unit) {
    val context=androidx.compose.ui.platform.LocalContext.current
    val store=remember { Projects.get(context) }
    var names by remember { mutableStateOf(store.savedNames("style")) }
    var save by rememberSaveable { mutableStateOf(false) }
    val original = scene.nodes[index]
    // The canvas may have moved to another page since the photo was selected.
    val shown = (listOf(page)+(0 until scene.pages)).firstOrNull(original::visible) ?: page
    var edit by rememberSaveable(original) { mutableStateOf(original) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(),color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = close) { Text(stringResource(R.string.cancel)) }
                    Text(stringResource(R.string.effects),style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { apply(edit) }) { Text(stringResource(R.string.apply)) }
                }
                Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment = Alignment.Center) {
                    Canvas(Modifier.aspectRatio(1f/scene.format.height)) {
                        val preview = scene.copy(nodes = scene.nodes.toMutableList().apply { set(index,edit) })
                        renderer.draw(drawContext.canvas.nativeCanvas,size.width,preview,shown,album.images::get)
                        // With several photos on the page, show which one is being edited. Not in Borders: it would cover thin ones.
                        if(tab!=2 && !edit.hidden && scene.nodes.count { it.kind==Kind.PHOTO && !it.hidden && it.visible(shown) }>1) {
                            val unit=size.width
                            val corner=Offset((edit.x-shown)*unit,edit.y*unit)
                            val area=Size(edit.w*unit,edit.h*unit)
                            clipRect { rotate(edit.tilt,corner+Offset(area.width/2,area.height/2)) {
                                drawRect(Color(0xff00bfa5),corner,area,style=Stroke(2.dp.toPx()))
                            } }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(stringResource(R.string.filters),stringResource(R.string.adjust),stringResource(R.string.borders),stringResource(R.string.textures),stringResource(R.string.frames),stringResource(R.string.my_styles)).forEachIndexed { i,name ->
                        FilterChip(selected = tab == i,onClick = { tab = i },label = { Text(name) })
                    }
                }
                Column(Modifier.fillMaxWidth().heightIn(max = 210.dp).verticalScroll(rememberScrollState())) {
                    when(tab) {
                        0 -> {
                            Choices(Look.entries.map { stringResource(it.label) },edit.look.ordinal) {
                                edit = edit.copy(look = Look.entries[it])
                            }
                            if (edit.look != Look.ORIGINAL) Amount(stringResource(R.string.strength),edit.strength) { edit = edit.copy(strength = it) }
                        }
                        1 -> {
                            Amount(stringResource(R.string.exposure),edit.finish.exposure,true){edit=edit.copy(finish=edit.finish.copy(exposure=it))}
                            Amount(stringResource(R.string.contrast),edit.finish.contrast,true){edit=edit.copy(finish=edit.finish.copy(contrast=it))}
                            Amount(stringResource(R.string.warmth),edit.finish.warmth,true){edit=edit.copy(finish=edit.finish.copy(warmth=it))}
                        }
                        2 -> {
                            Amount(stringResource(R.string.shadow),edit.finish.shadow){edit=edit.copy(finish=edit.finish.copy(shadow=it))}
                            Amount(stringResource(R.string.border),edit.finish.border){edit=edit.copy(finish=edit.finish.copy(border=it))}
                            Amount(stringResource(R.string.corners),edit.finish.radius){edit=edit.copy(finish=edit.finish.copy(radius=it))}
                            val colors=listOf(-1,0xff111111.toInt(),0xfff1e4ce.toInt(),0xff9f3c28.toInt(),0xff324637.toInt(),0xff445579.toInt())
                            Choices(listOf(stringResource(R.string.white),stringResource(R.string.black),stringResource(R.string.cream),stringResource(R.string.terracotta),stringResource(R.string.olive),stringResource(R.string.blue)),colors.indexOf(edit.finish.borderColor)) {
                                edit=edit.copy(finish=edit.finish.copy(borderColor=colors[it]))
                            }
                        }
                        3 -> {
                            Amount(stringResource(R.string.grain),edit.grain) { edit = edit.copy(grain = it) }
                            Amount(stringResource(R.string.vignette),edit.vignette) { edit = edit.copy(vignette = it) }
                            Amount(stringResource(R.string.light_leak),edit.leak) { edit = edit.copy(leak = it) }
                        }
                        5 -> {
                            Button(onClick={save=true}){Text(stringResource(R.string.save_current_style))}
                            names.forEach { name ->
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    TextButton(modifier=Modifier.weight(1f),onClick={edit=store.applyStyle(name,edit)}){Text(name)}
                                    TextButton(onClick={store.removeSaved("style",name);names=store.savedNames("style")}){Text(stringResource(R.string.remove))}
                                }
                            }
                        }
                        else -> if (edit.roll != 0) Text(stringResource(R.string.strip_frame_note))
                        else Choices(listOf(stringResource(R.string.no_frame),stringResource(R.string.frame_print),stringResource(R.string.frame_negative),stringResource(R.string.frame_crt),"VHS"),edit.frame.ordinal) {
                            edit = edit.copy(frame = Frame.entries[it])
                        }
                    }
                }
                if(save) NameDialog(stringResource(R.string.save_style),names,{save=false}) { name ->
                    store.saveStyle(name,edit);names=store.savedNames("style")
                }
                TextButton(onClick = {
                    edit = original.copy(finish=Finish(),look = Look.ORIGINAL,strength = 1f,grain = 0f,vignette = 0f,leak = 0f,
                        frame = if (original.roll == 0) Frame.NONE else original.frame)
                }) { Text(stringResource(R.string.remove_effects)) }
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
private fun Amount(name: String, value: Float, signed:Boolean=false, change: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
        Text(name,Modifier.width(100.dp))
        Slider(value = value,valueRange=if(signed) -1f..1f else 0f..1f,onValueChange = change,modifier = Modifier.weight(1f))
        Text(stringResource(R.string.percent,(100*value).roundToInt()),Modifier.width(55.dp))
    }
}
