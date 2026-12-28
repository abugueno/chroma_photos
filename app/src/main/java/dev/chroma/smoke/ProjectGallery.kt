package dev.chroma.smoke

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlinx.coroutines.*

data class ProjectEntry(val id:Long,val post:Boolean,val pages:Int,val exported:Boolean,val name:String="",val favorite:Boolean=false,val until:Long=0L) : java.io.Serializable {
    val key get()=if(post) "post:$id" else id.toString()
    val date:String get()=android.text.format.DateFormat.format("dd MMM yyyy · HH:mm",id).toString()
}

@Composable
internal fun Cover(store:Projects,entry:ProjectEntry,page:Int,large:Boolean,modifier:Modifier) {
    var failed by remember(entry,page) { mutableStateOf(false) }
    val image by produceState<Bitmap?>(null,entry,page,large) {
        try {
            value=withContext(Dispatchers.IO) { store.thumbnail(entry,page,if(large) 720 else 240) }
        } catch(e:CancellationException) { throw e }
        catch(_:Exception) { failed=true }
    }
    Box(modifier.background(CanvasBg),contentAlignment=Alignment.Center) {
        val bitmap=image
        if(bitmap!=null) Image(bitmap.asImageBitmap(),"Página ${page+1}",Modifier.fillMaxSize(),
            contentScale=if(large) ContentScale.Fit else ContentScale.Crop)
        else if(failed) Text("Sin vista previa") else CircularProgressIndicator(Modifier.size(22.dp))
    }
}

@Composable
fun ProjectGallery(store:Projects,current:Long,close:()->Unit,choose:(ProjectEntry)->Unit,
                   busy:Boolean,revision:Int,notice:String,manage:(List<ProjectEntry>,GalleryAction)->Unit,
                   delete:(ProjectEntry,()->Unit)->Unit,archive:()->Long,backup:()->Unit,restore:()->Unit,duplicate:()->Unit) {
    var posts by rememberSaveable { mutableStateOf(false) }
    var trash by rememberSaveable { mutableStateOf(false) }
    var starred by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<ProjectEntry?>(null) }
    var selected by rememberSaveable { mutableStateOf<ProjectEntry?>(null) }
    var refresh by remember { mutableLongStateOf(0L) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    var selecting by rememberSaveable(revision) { mutableStateOf(false) }
    var checked by rememberSaveable(revision) { mutableStateOf(longArrayOf()) }
    var confirm by rememberSaveable(revision) { mutableStateOf(false) }
    var seen by rememberSaveable { mutableIntStateOf(revision) }
    val entries by produceState<List<ProjectEntry>?>(null,posts,refresh,revision) {
        value=null
        val tab=posts
        value=withContext(Dispatchers.IO) { store.entries(tab) }
    }
    val list=entries?.filter { it.post==posts && (!starred || it.favorite) }
    val eligible=list.orEmpty()
    val ids=checked.toSet()
    val chosen=eligible.filter { it.id in ids }
    val all=eligible.isNotEmpty() && chosen.size==eligible.size
    fun finishSelection() { selecting=false;checked=longArrayOf();confirm=false }
    fun toggle(entry:ProjectEntry) {
        if(busy || saving || entry !in eligible) return
        selecting=true
        checked=(if(entry.id in ids) ids-entry.id else ids+entry.id).toLongArray()
    }
    fun back() {
        if(busy) return
        if(selecting) finishSelection() else if(selected!=null) selected=null else close()
    }
    if(trash) {
        TrashGallery(store,busy,revision,notice,manage) { trash=false;seen=revision;refresh++ }
        return
    }
    Dialog(::back,DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=CanvasBg) {
            Column(Modifier.safeDrawingPadding().padding(horizontal=16.dp)) {
                val item=selected
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(if(selecting) "Selección · ${chosen.size}" else if(item==null) "Proyectos" else if(item.post) "Mis posts" else "Borrador",
                        Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    if(!selecting && item==null) TextButton(onClick={selecting=true;seen=revision},
                        enabled=!saving && !busy && eligible.isNotEmpty()){Text("Seleccionar")}
                    TextButton(onClick=::back){Text(if(selecting) "Cancelar" else if(item==null) "Cerrar" else "Volver")}
                }
                if(item!=null) {
                    val pager=rememberPagerState(pageCount={item.pages})
                    Text(item.name.ifBlank { item.date },fontWeight=androidx.compose.ui.text.font.FontWeight.Bold)
                    if(!item.post) Text(if(item.id==current) "Estás editando este proyecto" else
                        "El proyecto actual queda guardado por separado.",fontSize=13.sp)
                    HorizontalPager(pager,Modifier.weight(1f).fillMaxWidth()) { page ->
                        Cover(store,item,page,true,Modifier.fillMaxSize())
                    }
                    Text("${pager.currentPage+1} / ${item.pages}",Modifier.align(Alignment.CenterHorizontally))
                    Button(onClick={choose(item)},modifier=Modifier.fillMaxWidth().padding(vertical=12.dp)){Text(if(item.post) "Editar copia" else if(item.id==current) "Volver al editor" else "Abrir proyecto")}
                } else {
                    if(selecting) {
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Text((if(posts) "Mis posts" else "Borradores") + if(starred) " · Favoritos" else "",
                                Modifier.weight(1f),color=Lime)
                            TextButton(enabled=!busy && eligible.isNotEmpty(),onClick={
                                checked=if(all) longArrayOf() else eligible.map { it.id }.toLongArray()
                            }) { Text(if(all) "Desmarcar todos" else "Seleccionar todos") }
                        }
                        if(chosen.any { !it.post && it.id==current }) Text("Incluye el borrador abierto",color=Lime,fontSize=12.sp)
                    } else {
                        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Tool("★",starred){starred=!starred}
                            Tool("Borradores",!posts){posts=false}
                            Tool("Mis posts",posts){posts=true}
                            Tool("Papelera",enabled=!busy && !saving){trash=true}
                        }
                        if(posts) {
                            Text("Aquí se guarda cada exportación. También puedes guardar una versión sin exportar.",fontSize=14.sp)
                            if(current!=0L) Button(modifier=Modifier.fillMaxWidth().padding(vertical=8.dp),enabled=!saving,onClick={
                                saving=true
                                scope.launch {
                                    try {
                                        error=false
                                        refresh=withContext(Dispatchers.IO) { archive() }
                                    } catch(e:CancellationException) { throw e }
                                    catch(_:Exception) { error=true }
                                    finally { saving=false }
                                }
                            }) { Text("Guardar versión actual") }
                            if(error) Text("No se pudo guardar. Revisa el espacio disponible.")
                        } else {
                            if(current!=0L) Text("Proyecto actual",color=Lime,fontSize=12.sp,modifier=Modifier.padding(top=6.dp))
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                                if(current!=0L) TextButton(onClick=backup){Text("Respaldar")}
                                TextButton(onClick=restore){Text("Restaurar")}
                                if(current!=0L) TextButton(onClick=duplicate){Text("Duplicar")}
                            }
                        }
                    }
                    if(list==null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else if(list.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                        Text(if(starred) "No hay favoritos. Toca ★ para ver todos."
                            else if(posts) "Aquí aparecerán tus publicaciones guardadas."
                            else "Aún no hay borradores.",fontSize=14.sp)
                    }
                    else key(posts,refresh) {
                        LazyVerticalGrid(GridCells.Fixed(2),Modifier.weight(1f),
                            horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(12.dp),
                            contentPadding=PaddingValues(vertical=10.dp)) {
                            items(list,key={it.id}) { entry ->
                                val active=!entry.post && entry.id==current
                                val marked=selecting && entry.id in ids
                                val shape=RoundedCornerShape(14.dp)
                                Surface(color=Panel,shape=shape,modifier=Modifier
                                    .then(if(marked || (active && !selecting)) Modifier.border(2.dp,Lime,shape) else Modifier)
                                    .semantics { if(selecting) this.selected=marked }
                                    .combinedClickable(enabled=!busy && !saving,
                                        onLongClickLabel="Seleccionar",
                                        onLongClick={ toggle(entry) },
                                        onClick={if(selecting) toggle(entry) else selected=entry})) {
                                    Column {
                                        Box {
                                            Cover(store,entry,0,false,Modifier.fillMaxWidth().aspectRatio(1f))
                                            if(selecting) {
                                                if(active || marked) Box(Modifier.matchParentSize().background(
                                                    if(active) Color.Black.copy(.65f) else Lime.copy(.18f)))
                                                if(active) Text("En edición",Modifier.align(Alignment.Center),color=Lime)
                                                Checkbox(checked=marked,onCheckedChange=null,modifier=Modifier
                                                    .align(Alignment.TopEnd).padding(10.dp)
                                                    .background(CanvasBg,RoundedCornerShape(5.dp)))
                                            }
                                        }
                                        Column(Modifier.padding(10.dp)) {
                                            val label=when {
                                                entry.exported -> "Exportado"
                                                entry.post -> "Guardado"
                                                entry.id==current -> "Actual"
                                                else -> "Borrador"
                                            }
                                            Row(verticalAlignment=Alignment.CenterVertically) {
                                                Text((if(entry.favorite) "★ " else "")+entry.name.ifBlank { label },
                                                    Modifier.weight(1f),fontSize=13.sp,color=Lime,maxLines=2)
                                                if(!selecting) TextButton(onClick={editing=entry},contentPadding=PaddingValues(0.dp),modifier=Modifier.width(48.dp).semantics { contentDescription="Organizar" }){ Text("•••") }
                                            }
                                            Text("${entry.pages} pág. · $label",fontSize=11.sp)
                                            Text(entry.date,fontSize=11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if(!selecting && seen!=revision && notice.isNotBlank()) {
                        LaunchedEffect(revision) { delay(4000); seen=revision }
                        Text(notice,Modifier.padding(vertical=10.dp),color=Lime,fontSize=13.sp)
                    }
                    if(selecting) {
                        HorizontalDivider()
                        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        val removeStar=chosen.isNotEmpty() && chosen.all { it.favorite }
                        Row(Modifier.fillMaxWidth().padding(vertical=8.dp),
                            horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                            TextButton(enabled=chosen.isNotEmpty() && !busy,onClick={
                                manage(chosen,if(removeStar) GalleryAction.UNSTAR else GalleryAction.STAR)
                            }) { Text(if(removeStar) "Quitar de favoritos" else "★ Favoritos") }
                            Button(enabled=chosen.isNotEmpty() && !busy,onClick={confirm=true},
                                colors=ButtonDefaults.buttonColors(containerColor=Color(0xffac243b),contentColor=Color.White)) {
                                Text("Papelera (${chosen.size})")
                            }
                        }
                    }
                }
            }
        }
        if(confirm && chosen.isNotEmpty()) {
            val count=chosen.size
            val stars=chosen.count { it.favorite }
            val noun=if(posts) (if(count==1) "post" else "posts") else (if(count==1) "borrador" else "borradores")
            AlertDialog(onDismissRequest={confirm=false},title={Text("¿Mover $count $noun a la papelera?")},
                text={Column {
                    if(chosen.any { !it.post && it.id==current }) Text("Se cerrará el borrador abierto.",color=Lime)
                    if(stars>0) Text("Favoritos incluidos · $stars",color=Lime)
                    Text("Podrás recuperarlos durante 30 días. Tus originales de la galería se conservan.")
                }},
                confirmButton={TextButton(enabled=!busy,onClick={confirm=false;manage(chosen,GalleryAction.DELETE)}) {
                    Text("Mover $count",color=Color(0xffff929d))
                }},
                dismissButton={TextButton(onClick={confirm=false}){Text("Cancelar")}})
        }
        editing?.let { entry ->
            var name by rememberSaveable(entry) { mutableStateOf(entry.name) }
            var favorite by rememberSaveable(entry) { mutableStateOf(entry.favorite) }
            var deleting by rememberSaveable(entry) { mutableStateOf(false) }
            AlertDialog(onDismissRequest={editing=null},title={Text(if(deleting) "¿Mover a la papelera?" else "Organizar")},
                text={
                    if(deleting) Text("Puedes recuperarlo en Proyectos → Papelera durante 30 días.")
                    else Column {
                        OutlinedTextField(name,{name=it.take(60)},singleLine=true,label={Text("Nombre")})
                        TextButton(onClick={favorite=!favorite}) { Text(if(favorite) "★ Favorito" else "☆ Añadir a favoritos") }
                        TextButton(onClick={deleting=true}) { Text("Mover a la papelera") }
                    }
                },confirmButton={Button(onClick={
                    editing=null
                    if(deleting) delete(entry) { refresh++ }
                    else { store.describe(entry,name,favorite);refresh++ }
                }) {Text(if(deleting) "Mover" else "Guardar")}},
                dismissButton={TextButton(onClick={editing=null}){Text("Cancelar")}})
        }
    }
}
