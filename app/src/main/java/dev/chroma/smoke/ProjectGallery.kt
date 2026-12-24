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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlinx.coroutines.*

data class ProjectEntry(val id:Long,val post:Boolean,val pages:Int,val exported:Boolean,val name:String="",val favorite:Boolean=false) : java.io.Serializable {
    val key get()=if(post) "post:$id" else id.toString()
    val date:String get()=android.text.format.DateFormat.format("dd MMM yyyy · HH:mm",id).toString()
}

@Composable
private fun Cover(store:Projects,entry:ProjectEntry,page:Int,large:Boolean,modifier:Modifier) {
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
                   delete:(ProjectEntry,()->Unit)->Unit,archive:()->Long,backup:()->Unit,restore:()->Unit,duplicate:()->Unit) {
    var posts by rememberSaveable { mutableStateOf(false) }
    var starred by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<ProjectEntry?>(null) }
    var selected by rememberSaveable { mutableStateOf<ProjectEntry?>(null) }
    var refresh by remember { mutableLongStateOf(0L) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    val entries by produceState<List<ProjectEntry>?>(null,posts,refresh) {
        value=null
        value=withContext(Dispatchers.IO) { store.entries(posts) }
    }
    fun back() { if(selected!=null) selected=null else close() }
    Dialog(::back,DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=CanvasBg) {
            Column(Modifier.safeDrawingPadding().padding(horizontal=16.dp)) {
                val item=selected
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(if(item==null) "Proyectos" else if(item.post) "Mis posts" else "Borrador",Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall)
                    TextButton(onClick=::back){Text(if(item==null) "Cerrar" else "Volver")}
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
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Tool("★",starred){starred=!starred}
                        Tool("Borradores",!posts){posts=false}
                        Tool("Mis posts",posts){posts=true}
                    }
                    if(posts) {
                        Text("Aquí se guarda cada exportación. También puedes guardar una versión sin exportar.",fontSize=14.sp)
                        Button(modifier=Modifier.fillMaxWidth().padding(vertical=8.dp),enabled=!saving,onClick={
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
                        Text("Proyecto actual",color=Lime,fontSize=12.sp,modifier=Modifier.padding(top=6.dp))
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                            TextButton(onClick=backup){Text("Respaldar")}
                            TextButton(onClick=restore){Text("Restaurar")}
                            TextButton(onClick=duplicate){Text("Duplicar")}
                        }
                    }
                    val list=entries?.filter { !starred || it.favorite }
                    if(list==null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else if(list.isEmpty()) Text("No hay elementos en esta vista.",Modifier.padding(vertical=24.dp))
                    else key(posts,refresh) {
                        LazyVerticalGrid(GridCells.Fixed(2),Modifier.weight(1f),
                            horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(12.dp),
                            contentPadding=PaddingValues(vertical=10.dp)) {
                            items(list,key={it.id}) { entry ->
                                Surface(onClick={selected=entry},color=Panel,
                                    shape=RoundedCornerShape(14.dp)) {
                                    Column(if(!entry.post && entry.id==current)
                                        Modifier.border(2.dp,Lime,RoundedCornerShape(14.dp)) else Modifier) {
                                        Cover(store,entry,0,false,Modifier.fillMaxWidth().aspectRatio(1f))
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
                                                TextButton(onClick={editing=entry},contentPadding=PaddingValues(0.dp),modifier=Modifier.width(38.dp)){ Text("•••") }
                                            }
                                            Text("${entry.pages} pág. · $label",fontSize=11.sp)
                                            Text(entry.date,fontSize=11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        editing?.let { entry ->
            var name by rememberSaveable(entry) { mutableStateOf(entry.name) }
            var favorite by rememberSaveable(entry) { mutableStateOf(entry.favorite) }
            var deleting by rememberSaveable(entry) { mutableStateOf(false) }
            AlertDialog(onDismissRequest={editing=null},title={Text(if(deleting) "¿Eliminar este trabajo?" else "Organizar")},
                text={
                    if(deleting) Text("Se eliminará esta versión local. También se borran sus copias privadas de las fotos si ningún otro trabajo las usa. Tus originales de la galería y las demás versiones se conservan.")
                    else Column {
                        OutlinedTextField(name,{name=it.take(60)},singleLine=true,label={Text("Nombre")})
                        TextButton(onClick={favorite=!favorite}) { Text(if(favorite) "★ Favorito" else "☆ Añadir a favoritos") }
                        TextButton(onClick={deleting=true}) { Text("Eliminar") }
                    }
                },confirmButton={Button(onClick={
                    editing=null
                    if(deleting) delete(entry) { refresh++ }
                    else { store.describe(entry,name,favorite);refresh++ }
                }) {Text(if(deleting) "Sí, eliminar" else "Guardar")}},
                dismissButton={TextButton(onClick={editing=null}){Text("Cancelar")}})
        }
    }
}
