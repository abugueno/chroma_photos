package dev.chroma.smoke

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlinx.coroutines.*

@Composable
internal fun TrashGallery(store:Projects, busy:Boolean, revision:Int, notice:String,
                         manage:(List<ProjectEntry>,GalleryAction)->Unit, close:()->Unit) {
    var checked by rememberSaveable(revision) { mutableStateOf(arrayListOf<String>()) }
    var confirm by rememberSaveable(revision) { mutableStateOf(false) }
    val start=rememberSaveable { revision }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while(isActive) { delay(60000); now=System.currentTimeMillis() }
    }
    val entries by produceState<List<ProjectEntry>?>(null,revision) {
        value=null
        value=withContext(Dispatchers.IO) { store.trashEntries() }
    }
    val list=entries.orEmpty().filter { it.until>now }
    val chosen=list.filter { it.key in checked }
    val all=chosen.size==list.size
    fun back() {
        if(busy) return
        if(checked.isEmpty()) close() else checked=arrayListOf()
    }
    Dialog(::back,DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=CanvasBg) {
            Column(Modifier.safeDrawingPadding().padding(horizontal=16.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Papelera · ${list.size}",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    TextButton(onClick=::back,enabled=!busy){Text(if(checked.isEmpty()) "Volver" else "Cancelar")}
                }
                Text("Los trabajos se eliminan definitivamente a los 30 días. Las fotos de tu galería se conservan.",fontSize=14.sp)
                if(entries==null || busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(list.isNotEmpty()) Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Selección · ${chosen.size}",Modifier.weight(1f),color=Lime)
                    TextButton(enabled=!busy,onClick={
                        checked=if(all) arrayListOf() else ArrayList(list.map { it.key })
                    }) { Text(if(all) "Desmarcar todos" else "Seleccionar todos") }
                }
                if(entries!=null && list.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                    Text("La papelera está vacía")
                } else LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    items(list,key={it.key}) { entry ->
                        val marked=entry.key in checked
                        Surface(shape=RoundedCornerShape(14.dp),color=if(marked) Lime.copy(.14f) else Panel) {
                            Row(Modifier.fillMaxWidth().toggleable(marked,!busy,Role.Checkbox) {
                                checked=ArrayList(checked).apply { if(it) add(entry.key) else remove(entry.key) }
                            }.padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
                                Cover(store,entry,0,false,Modifier.size(68.dp))
                                Column(Modifier.weight(1f).padding(horizontal=10.dp)) {
                                    val type=if(entry.post) "Post" else "Borrador"
                                    Text((if(entry.favorite) "★ " else "")+entry.name.ifBlank { entry.date },maxLines=2)
                                    Text("$type · ${entry.pages} pág.",fontSize=12.sp)
                                    val days=(entry.until-now+86399999L)/86400000L
                                    Text(if(days==1L) "Menos de 24 h" else "Quedan $days días",color=Lime,fontSize=13.sp)
                                }
                                Checkbox(checked=marked,onCheckedChange=null)
                            }
                        }
                    }
                }
                if(start!=revision && chosen.isEmpty()) Text(notice,Modifier.padding(vertical=8.dp),color=Lime)
                if(chosen.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(vertical=8.dp),
                    horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    TextButton(enabled=!busy,onClick={confirm=true}) { Text("Eliminar",color=Color(0xffff929d)) }
                    Button(enabled=!busy,onClick={manage(chosen,GalleryAction.RECOVER)}) { Text("Restaurar (${chosen.size})") }
                }
            }
        }
        if(confirm && chosen.isNotEmpty()) AlertDialog(onDismissRequest={confirm=false},
            title={Text("¿Eliminar definitivamente?")},
            text={Text("Trabajos seleccionados: ${chosen.size}. Esta acción no se puede deshacer. Las fotos usadas por otros proyectos se conservan.")},
            confirmButton={TextButton(enabled=!busy,onClick={confirm=false;manage(chosen,GalleryAction.PURGE)}) {
                Text("Eliminar para siempre",color=Color(0xffff929d))
            }},dismissButton={TextButton(onClick={confirm=false}){Text("Cancelar")}})
    }
}
