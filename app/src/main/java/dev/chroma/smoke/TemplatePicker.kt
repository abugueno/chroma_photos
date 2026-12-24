package dev.chroma.smoke

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlinx.coroutines.*

@Composable
fun NameDialog(title:String,existing:List<String>,close:()->Unit,save:(String)->Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(onDismissRequest=close,title={Text(title)},text={
        OutlinedTextField(name,{name=it.take(48)},singleLine=true,label={Text("Nombre")},isError=name.trim() in existing)
    },confirmButton={Button(enabled=name.isNotBlank() && name.trim() !in existing,onClick={save(name.trim());close()}){Text("Guardar")}},
        dismissButton={TextButton(onClick=close){Text("Cancelar")}})
}

@Composable
fun TemplatePicker(album:Album,draft:Draft,store:Projects,close:()->Unit,choose:(String)->Unit) {
    val empty=album.images.isEmpty()
    val format=draft.scene.format
    var names by remember { mutableStateOf(store.savedNames("layout")) }
    var stars by remember { mutableStateOf(Preset.entries.filter { store.favorite(it.name) }.toSet()) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var save by rememberSaveable { mutableStateOf(false) }
    var remove by remember { mutableStateOf<String?>(null) }
    val previews by produceState<Pair<Album,List<Scene>>?>(null,album,format) {
        value=withContext(Dispatchers.Default) {
            val resources=if(empty) Album(List(6,::sample),emptyList()) else album
            resources to Preset.entries.map { it.build(resources.photos,format) }
        }
    }
    Dialog(close,DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=CanvasBg) {
            Column(Modifier.safeDrawingPadding().padding(horizontal=14.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Plantillas",Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall)
                    TextButton(onClick=close){Text("Cerrar")}
                }
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    listOf("Colección","★ Favoritas","Mías").forEachIndexed { i,label -> Tool(label,tab==i){tab=i} }
                }
                if(tab==2) Button(enabled=draft.scene.nodes.isNotEmpty(),onClick={save=true},modifier=Modifier.fillMaxWidth()) {Text("Guardar diseño actual")}
                Text(if(empty) "Elige un diseño para añadir fotos." else "Se creará un proyecto nuevo con tus fotos.",fontSize=13.sp)
                val data=previews
                if(data==null) LinearProgressIndicator(Modifier.fillMaxWidth()) else {
                    val (resources,scenes)=data
                    val list=if(tab==2) names else Preset.entries.filter { tab==0 || it in stars }.map { it.name }
                    if(list.isEmpty()) Text(if(tab==1) "Toca la estrella de una plantilla para verla aquí." else "Guarda tu primer diseño para reutilizarlo.",Modifier.padding(vertical=20.dp))
                    key(tab) {
                        LazyColumn(verticalArrangement=Arrangement.spacedBy(18.dp),contentPadding=PaddingValues(vertical=14.dp)) {
                            items(list,key={it}) { name ->
                                val preset=if(tab==2) null else Preset.valueOf(name)
                                val scene=remember(name,resources) { if(preset!=null) scenes[preset.ordinal] else store.layout(name,resources.photos) }
                                val total=scene.nodes.count { it.kind==Kind.PHOTO }
                                Surface(onClick={choose(if(preset==null) "custom:$name" else name)},color=Panel,shape=RoundedCornerShape(14.dp)) {
                                    Column {
                                        SpreadPreview(scene,resources)
                                        Row(Modifier.padding(start=12.dp),verticalAlignment=Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f).padding(vertical=10.dp)) {
                                                Text(preset?.title ?: name,fontWeight=FontWeight.Bold)
                                                Text("${scene.pages} págs. · $total fotos"+if(!empty && total>resources.images.size) " · Con repeticiones" else "",fontSize=12.sp)
                                            }
                                            if(preset!=null) TextButton(onClick={
                                                val value=preset !in stars
                                                store.favorite(name,value)
                                                stars=if(value) stars+preset else stars-preset
                                            }) {Text(if(preset in stars) "★" else "☆",fontSize=24.sp)}
                                            else TextButton(onClick={remove=name}) {Text("Quitar")}
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if(save) NameDialog("Guardar plantilla",names,{save=false}) { name ->
            store.saveLayout(name,album,draft)
            names=store.savedNames("layout")
        }
        remove?.let { name -> AlertDialog(onDismissRequest={remove=null},title={Text("¿Quitar $name?")},
            text={Text("Los proyectos creados con esta plantilla se conservan.")},
            confirmButton={Button(onClick={store.removeSaved("layout",name);names=store.savedNames("layout");remove=null}){Text("Quitar")}},
            dismissButton={TextButton(onClick={remove=null}){Text("Cancelar")}}) }
    }
}
