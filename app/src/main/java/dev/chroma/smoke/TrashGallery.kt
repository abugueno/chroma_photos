package dev.chroma.smoke

import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
    FullScreen(::back) {
        Surface(Modifier.fillMaxSize(),color=skin.bg) {
            Column(Modifier.safeDrawingPadding().padding(horizontal=16.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(stringResource(R.string.trash_title,list.size),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    TextButton(onClick=::back,enabled=!busy){Text(if(checked.isEmpty()) stringResource(R.string.back) else stringResource(R.string.cancel))}
                }
                Text(stringResource(R.string.trash_expiry_note),fontSize=14.sp)
                if(entries==null || busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(list.isNotEmpty()) Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(stringResource(R.string.selection_count,chosen.size),Modifier.weight(1f),color=skin.accent)
                    TextButton(enabled=!busy,onClick={
                        checked=if(all) arrayListOf() else ArrayList(list.map { it.key })
                    }) { Text(if(all) stringResource(R.string.deselect_all) else stringResource(R.string.select_all)) }
                }
                if(entries!=null && list.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                    Text(stringResource(R.string.trash_empty))
                } else LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    items(list,key={it.key}) { entry ->
                        val marked=entry.key in checked
                        Surface(shape=RoundedCornerShape(14.dp),color=if(marked) skin.soft else skin.panel) {
                            Row(Modifier.fillMaxWidth().toggleable(marked,!busy,Role.Checkbox) {
                                checked=ArrayList(checked).apply { if(it) add(entry.key) else remove(entry.key) }
                            }.padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
                                Cover(store,entry,0,false,Modifier.size(68.dp))
                                Column(Modifier.weight(1f).padding(horizontal=10.dp)) {
                                    val type=if(entry.post) stringResource(R.string.post) else stringResource(R.string.draft)
                                    Text((if(entry.favorite) "★ " else "")+(entry.title(LocalResources.current) ?: entry.date),maxLines=2)
                                    Text("$type · "+if(entry.damaged) stringResource(R.string.label_damaged) else pluralStringResource(R.plurals.page_count_short,entry.pages,entry.pages),fontSize=12.sp)
                                    val days=(entry.until-now+86399999L)/86400000L
                                    Text(if(days==1L) stringResource(R.string.less_than_a_day) else pluralStringResource(R.plurals.days_left,days.toInt(),days.toInt()),color=skin.accent,fontSize=13.sp)
                                }
                                Checkbox(checked=marked,onCheckedChange=null)
                            }
                        }
                    }
                }
                if(start!=revision && chosen.isEmpty()) Text(notice,Modifier.padding(vertical=8.dp),color=skin.accent)
                if(chosen.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(vertical=8.dp),
                    horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    TextButton(enabled=!busy,onClick={confirm=true}) { Text(stringResource(R.string.delete),color=skin.danger) }
                    MainButton(enabled=!busy,onClick={manage(chosen,GalleryAction.RECOVER)}) { Text(stringResource(R.string.restore_count,chosen.size)) }
                }
            }
        }
        if(confirm && chosen.isNotEmpty()) AlertDialog(onDismissRequest={confirm=false},
            title={Text(stringResource(R.string.purge_title))},
            text={Text(stringResource(R.string.purge_note,chosen.size))},
            confirmButton={TextButton(enabled=!busy,onClick={confirm=false;manage(chosen,GalleryAction.PURGE)}) {
                Text(stringResource(R.string.purge),color=skin.danger)
            }},dismissButton={TextButton(onClick={confirm=false}){Text(stringResource(R.string.cancel))}})
    }
}
