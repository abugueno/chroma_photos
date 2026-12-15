package dev.chroma.smoke

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlinx.coroutines.*

@Composable
fun TemplatePicker(album:Album,format:Format,close:()->Unit,choose:(Preset)->Unit) {
    val empty=album.images.isEmpty()
    val previews by produceState<Pair<Album,List<Scene>>?>(null,album,format) {
        value=withContext(Dispatchers.Default) {
            val resources=if(empty) Album(List(6,::sample),emptyList()) else album
            resources to Preset.entries.map { it.build(resources.photos,format) }
        }
    }
    Dialog(close,DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=CanvasBg) {
            Column(Modifier.safeDrawingPadding().padding(horizontal=16.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Plantillas",Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall)
                    TextButton(onClick=close){Text("Cerrar")}
                }
                Text(if(empty) "Vista de muestra. Elige un diseño y añade tus fotos." else
                    "Con tus fotos · ${format.label}. Cada plantilla crea un proyecto nuevo y editable.",fontSize=14.sp)
                val data=previews
                if(data==null) LinearProgressIndicator(Modifier.fillMaxWidth()) else {
                    val (resources,scenes)=data
                    LazyColumn(verticalArrangement=Arrangement.spacedBy(14.dp),contentPadding=PaddingValues(vertical=14.dp)) {
                        itemsIndexed(scenes) { i,scene ->
                            val preset=Preset.entries[i]
                            Surface(onClick={choose(preset)},color=Panel,shape=RoundedCornerShape(16.dp)) {
                                Column(Modifier.padding(12.dp)) {
                                    Row(verticalAlignment=Alignment.CenterVertically) {
                                        Text(preset.title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                                        Text("${preset.pages} págs. · ${preset.slots} fotos",fontSize=12.sp)
                                    }
                                    Canvas(Modifier.padding(vertical=10.dp).fillMaxWidth().aspectRatio(scene.pages/format.height)) {
                                        val canvas=drawContext.canvas.nativeCanvas
                                        val w=size.width/scene.pages
                                        repeat(scene.pages) { page ->
                                            canvas.save()
                                            canvas.translate(w*page,0f)
                                            renderer.draw(canvas,w,scene,page,resources.images::get)
                                            canvas.restore()
                                        }
                                    }
                                    Text(when {
                                        empty -> "Elegir fotos  →"
                                        preset.slots>album.images.size -> "Crear con fotos repetidas  →"
                                        else -> "Crear proyecto  →"
                                    },color=Lime,fontSize=14.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
