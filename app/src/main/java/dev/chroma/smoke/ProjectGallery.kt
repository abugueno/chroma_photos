package dev.chroma.smoke

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlinx.coroutines.*

data class ProjectEntry(val id:Long,val post:Boolean,val pages:Int,val exported:Boolean) {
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
                   archive:()->Long,backup:()->Unit,restore:()->Unit,duplicate:()->Unit) {
    var posts by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<ProjectEntry?>(null) }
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
                    Text(if(item==null) "Proyectos" else "Mis posts",Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall)
                    TextButton(onClick=::back){Text(if(item==null) "Cerrar" else "Volver")}
                }
                if(item!=null) {
                    val pager=rememberPagerState(pageCount={item.pages})
                    Text(item.date)
                    HorizontalPager(pager,Modifier.weight(1f).fillMaxWidth()) { page ->
                        Cover(store,item,page,true,Modifier.fillMaxSize())
                    }
                    Text("${pager.currentPage+1} / ${item.pages}",Modifier.align(Alignment.CenterHorizontally))
                    Button(onClick={choose(item)},modifier=Modifier.fillMaxWidth().padding(vertical=12.dp)){Text("Editar copia")}
                } else {
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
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
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            TextButton(onClick=backup){Text("Respaldar actual")}
                            TextButton(onClick=restore){Text("Restaurar")}
                            TextButton(onClick=duplicate){Text("Duplicar actual")}
                        }
                    }
                    val list=entries
                    if(list==null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else if(list.isEmpty()) Text("Todavía no hay posts guardados.",Modifier.padding(vertical=24.dp))
                    else key(posts,refresh) {
                        LazyVerticalGrid(GridCells.Fixed(2),Modifier.weight(1f),
                            horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(12.dp),
                            contentPadding=PaddingValues(vertical=10.dp)) {
                            items(list,key={it.id}) { entry ->
                                Surface(onClick={if(entry.post) selected=entry else choose(entry)},color=Panel,
                                    shape=RoundedCornerShape(14.dp)) {
                                    Column {
                                        Cover(store,entry,0,false,Modifier.fillMaxWidth().aspectRatio(1f))
                                        Column(Modifier.padding(10.dp)) {
                                            val label=when {
                                                entry.exported -> "Exportado"
                                                entry.post -> "Guardado"
                                                entry.id==current -> "Actual"
                                                else -> "Borrador"
                                            }
                                            Text("$label · ${entry.pages} pág.",fontSize=13.sp,color=Lime)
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
    }
}
