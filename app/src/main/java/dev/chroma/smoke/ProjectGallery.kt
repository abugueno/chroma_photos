package dev.chroma.smoke

import android.graphics.Bitmap
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlinx.coroutines.*

data class ProjectEntry(val id:Long,val post:Boolean,val pages:Int,val exported:Boolean,val name:String="",val favorite:Boolean=false,val until:Long=0L,val number:Int=0,
    /** Its file cannot be read. It can only be moved to the trash. */
    val damaged:Boolean=false) : java.io.Serializable {
    /** The name given by the user or the draft number, or null for posts and older drafts without a name. */
    fun title(resources:android.content.res.Resources):String? = name.ifBlank {
        if(number>0) resources.getString(R.string.draft_number,number) else null
    }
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
    Box(modifier.background(skin.bg),contentAlignment=Alignment.Center) {
        val bitmap=image
        if(bitmap!=null) Image(bitmap.asImageBitmap(),stringResource(R.string.page_number,page+1),Modifier.fillMaxSize(),
            contentScale=if(large) ContentScale.Fit else ContentScale.Crop)
        else if(failed) Text(stringResource(R.string.no_preview)) else CircularProgressIndicator(Modifier.size(22.dp))
    }
}

@Composable
fun ProjectGallery(store:Projects,current:Long,close:()->Unit,choose:(ProjectEntry)->Unit,
                   busy:Boolean,revision:Int,notice:String,manage:(List<ProjectEntry>,GalleryAction)->Unit,
                   delete:(ProjectEntry,()->Unit)->Unit,archive:()->Long,backup:()->Unit,backupAll:()->Unit,restore:()->Unit,duplicate:()->Unit) {
    var posts by rememberSaveable { mutableStateOf(false) }
    var trash by rememberSaveable { mutableStateOf(false) }
    var starred by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<ProjectEntry?>(null) }
    var selected by rememberSaveable { mutableStateOf<ProjectEntry?>(null) }
    var refresh by remember { mutableLongStateOf(0L) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    var backing by rememberSaveable { mutableStateOf(false) }
    val total by produceState<Int?>(null,refresh,revision) {
        value=withContext(Dispatchers.IO) { runCatching { store.count() }.getOrDefault(0) }
    }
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
    FullScreen(::back) {
        Surface(Modifier.fillMaxSize(),color=skin.bg) {
            Column(Modifier.safeDrawingPadding().padding(horizontal=16.dp)) {
                val item=selected
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(if(selecting) stringResource(R.string.selection_count,chosen.size) else if(item==null) stringResource(R.string.projects) else if(item.post) stringResource(R.string.my_posts) else stringResource(R.string.draft),
                        Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    if(!selecting && item==null) TextButton(onClick={selecting=true;seen=revision},
                        enabled=!saving && !busy && eligible.isNotEmpty()){Text(stringResource(R.string.select))}
                    TextButton(onClick=::back){Text(if(selecting) stringResource(R.string.cancel) else if(item==null) stringResource(R.string.close) else stringResource(R.string.back))}
                }
                if(item!=null) {
                    val pager=rememberPagerState(pageCount={item.pages})
                    Text(item.title(LocalResources.current) ?: item.date,fontWeight=androidx.compose.ui.text.font.FontWeight.Bold)
                    if(!item.post) Text(if(item.id==current) stringResource(R.string.editing_this) else
                        stringResource(R.string.current_kept),fontSize=13.sp)
                    HorizontalPager(pager,Modifier.weight(1f).fillMaxWidth()) { page ->
                        Cover(store,item,page,true,Modifier.fillMaxSize())
                    }
                    Text("${pager.currentPage+1} / ${item.pages}",Modifier.align(Alignment.CenterHorizontally))
                    MainButton(onClick={choose(item)},modifier=Modifier.fillMaxWidth().padding(vertical=12.dp)){Text(if(item.post) stringResource(R.string.edit_copy) else if(item.id==current) stringResource(R.string.back_to_editor) else stringResource(R.string.open_project))}
                } else {
                    if(selecting) {
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Text(stringResource(if(posts) R.string.my_posts else R.string.drafts).let { if(starred) stringResource(R.string.with_favorites,it) else it },
                                Modifier.weight(1f),color=skin.accent)
                            TextButton(enabled=!busy && eligible.isNotEmpty(),onClick={
                                checked=if(all) longArrayOf() else eligible.map { it.id }.toLongArray()
                            }) { Text(if(all) stringResource(R.string.deselect_all) else stringResource(R.string.select_all)) }
                        }
                        if(chosen.any { !it.post && it.id==current }) Text(stringResource(R.string.includes_open_draft),color=skin.accent,fontSize=12.sp)
                    } else {
                        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Tool("★",starred,selected=starred,spoken=stringResource(R.string.favorites)){starred=!starred}
                            Tool(stringResource(R.string.drafts),!posts,selected=!posts){posts=false}
                            Tool(stringResource(R.string.my_posts),posts,selected=posts){posts=true}
                            Tool(stringResource(R.string.trash),enabled=!busy && !saving){trash=true}
                        }
                        if(posts) {
                            Text(stringResource(R.string.posts_note),fontSize=14.sp)
                            if(current!=0L) MainButton(modifier=Modifier.fillMaxWidth().padding(vertical=8.dp),enabled=!saving,onClick={
                                saving=true
                                scope.launch {
                                    try {
                                        error=false
                                        refresh=withContext(Dispatchers.IO) { archive() }
                                    } catch(e:CancellationException) { throw e }
                                    catch(_:Exception) { error=true }
                                    finally { saving=false }
                                }
                            }) { Text(stringResource(R.string.save_current_version)) }
                            if(error) Text(stringResource(R.string.save_failed))
                        } else {
                            if(current!=0L) Text(stringResource(R.string.current_project),color=skin.accent,fontSize=12.sp,modifier=Modifier.padding(top=6.dp))
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                                // With only the open project there is nothing to choose.
                                if(current!=0L || (total ?: 0)>0) TextButton(enabled=total!=null,
                                    onClick={if(current!=0L && (total ?: 0)<=1) backup() else backing=true}){Text(stringResource(R.string.back_up))}
                                TextButton(onClick=restore){Text(stringResource(R.string.restore))}
                                if(current!=0L) TextButton(onClick=duplicate){Text(stringResource(R.string.duplicate))}
                            }
                        }
                    }
                    if(list==null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else if(list.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                        Text(if(starred) stringResource(R.string.no_favorites)
                            else if(posts) stringResource(R.string.no_posts)
                            else stringResource(R.string.no_drafts),fontSize=14.sp)
                    }
                    else key(posts,refresh) {
                        LazyVerticalGrid(GridCells.Fixed(2),Modifier.weight(1f),
                            horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(12.dp),
                            contentPadding=PaddingValues(vertical=10.dp)) {
                            items(list,key={it.id}) { entry ->
                                val active=!entry.post && entry.id==current
                                val marked=selecting && entry.id in ids
                                val shape=RoundedCornerShape(14.dp)
                                Surface(color=skin.panel,shape=shape,modifier=Modifier
                                    .then(if(marked || (active && !selecting)) Modifier.border(2.dp,skin.accent,shape) else Modifier)
                                    .semantics { if(selecting) this.selected=marked }
                                    .combinedClickable(enabled=!busy && !saving,
                                        onLongClickLabel=stringResource(R.string.select),
                                        onLongClick={ toggle(entry) },
                                        onClick={if(selecting) toggle(entry) else if(entry.damaged) editing=entry else selected=entry})) {
                                    Column {
                                        Box {
                                            Cover(store,entry,0,false,Modifier.fillMaxWidth().aspectRatio(1f))
                                            if(selecting) {
                                                if(active || marked) Box(Modifier.matchParentSize().background(
                                                    if(active) Color.Black.copy(.65f) else Mark.copy(.18f)))
                                                if(active) Text(stringResource(R.string.being_edited),Modifier.align(Alignment.Center),color=Color.White)
                                                Checkbox(checked=marked,onCheckedChange=null,modifier=Modifier
                                                    .align(Alignment.TopEnd).padding(10.dp)
                                                    .background(skin.bg,RoundedCornerShape(5.dp)))
                                            }
                                        }
                                        Column(Modifier.padding(10.dp)) {
                                            val label=when {
                                                entry.damaged -> stringResource(R.string.label_damaged)
                                                entry.exported -> stringResource(R.string.label_exported)
                                                entry.post -> stringResource(R.string.label_saved)
                                                entry.id==current -> stringResource(R.string.label_current)
                                                else -> stringResource(R.string.draft)
                                            }
                                            Row(verticalAlignment=Alignment.CenterVertically) {
                                                Text((if(entry.favorite) "★ " else "")+(entry.title(LocalResources.current) ?: label),
                                                    Modifier.weight(1f),fontSize=13.sp,color=skin.accent,maxLines=2)
                                                if(!selecting) TextButton(onClick={editing=entry},contentPadding=PaddingValues(0.dp),modifier=Modifier.width(48.dp).described(R.string.organize)){ Text("•••") }
                                            }
                                            Text(if(entry.damaged) label else pluralStringResource(R.plurals.page_count_short,entry.pages,entry.pages)+" · $label",fontSize=11.sp)
                                            Text(entry.date,fontSize=11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if(!selecting && seen!=revision && notice.isNotBlank()) {
                        LaunchedEffect(revision) { delay(4000); seen=revision }
                        Text(notice,Modifier.padding(vertical=10.dp),color=skin.accent,fontSize=13.sp)
                    }
                    if(selecting) {
                        HorizontalDivider()
                        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        val removeStar=chosen.isNotEmpty() && chosen.all { it.favorite }
                        Row(Modifier.fillMaxWidth().padding(vertical=8.dp),
                            horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                            TextButton(enabled=chosen.isNotEmpty() && !busy,onClick={
                                manage(chosen,if(removeStar) GalleryAction.UNSTAR else GalleryAction.STAR)
                            }) { Text(if(removeStar) stringResource(R.string.remove_favorite) else stringResource(R.string.star_favorites)) }
                            Button(enabled=chosen.isNotEmpty() && !busy,onClick={confirm=true},
                                colors=ButtonDefaults.buttonColors(containerColor=Color(0xffac243b),contentColor=Color.White)) {
                                Text(stringResource(R.string.trash_count,chosen.size))
                            }
                        }
                    }
                }
            }
        }
        val count=total
        if(backing && count!=null) AlertDialog(onDismissRequest={backing=false},title={Text(stringResource(R.string.back_up))},
            text={Column {
                if(current!=0L) TextButton(onClick={backing=false;backup()}) { Text(stringResource(R.string.this_project)) }
                TextButton(onClick={backing=false;backupAll()}) { Text(stringResource(R.string.all_projects,count)) }
            }},confirmButton={TextButton(onClick={backing=false}) { Text(stringResource(R.string.cancel)) }})
        if(confirm && chosen.isNotEmpty()) {
            val count=chosen.size
            val stars=chosen.count { it.favorite }
            AlertDialog(onDismissRequest={confirm=false},title={Text(pluralStringResource(if(posts) R.plurals.trash_posts_title else R.plurals.trash_drafts_title,count,count))},
                text={Column {
                    if(chosen.any { !it.post && it.id==current }) Text(stringResource(R.string.open_draft_closes),color=skin.accent)
                    if(stars>0) Text(stringResource(R.string.favorites_included,stars),color=skin.accent)
                    Text(stringResource(R.string.trash_note))
                }},
                confirmButton={TextButton(enabled=!busy,onClick={confirm=false;manage(chosen,GalleryAction.DELETE)}) {
                    Text(stringResource(R.string.move_count,count),color=skin.danger)
                }},
                dismissButton={TextButton(onClick={confirm=false}){Text(stringResource(R.string.cancel))}})
        }
        editing?.let { entry ->
            var name by rememberSaveable(entry) { mutableStateOf(entry.name) }
            var favorite by rememberSaveable(entry) { mutableStateOf(entry.favorite) }
            var deleting by rememberSaveable(entry) { mutableStateOf(false) }
            AlertDialog(onDismissRequest={editing=null},title={Text(if(deleting) stringResource(R.string.move_to_trash_title) else stringResource(R.string.organize))},
                text={
                    if(deleting) Text(stringResource(R.string.move_to_trash_note))
                    else Column {
                        if(entry.damaged) Text(stringResource(R.string.damaged_note),Modifier.padding(bottom=8.dp))
                        OutlinedTextField(name,{name=it.take(60)},singleLine=true,label={Text(stringResource(R.string.name))})
                        TextButton(onClick={favorite=!favorite}) { Text(if(favorite) stringResource(R.string.star_favorite) else stringResource(R.string.star_add_favorite)) }
                        TextButton(onClick={deleting=true}) { Text(stringResource(R.string.move_to_trash)) }
                    }
                },confirmButton={MainButton(onClick={
                    editing=null
                    if(deleting) delete(entry) { refresh++ }
                    else { store.describe(entry,name,favorite);refresh++ }
                }) {Text(if(deleting) stringResource(R.string.move) else stringResource(R.string.save))}},
                dismissButton={TextButton(onClick={editing=null}){Text(stringResource(R.string.cancel))}})
        }
    }
}
