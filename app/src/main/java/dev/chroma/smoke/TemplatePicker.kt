package dev.chroma.smoke

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import android.graphics.Bitmap
import androidx.compose.ui.window.*
import kotlinx.coroutines.*

@Composable
fun NameDialog(title:String,existing:List<String>,close:()->Unit,save:(String)->Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(onDismissRequest=close,title={Text(title)},text={
        OutlinedTextField(name,{name=it.take(48)},singleLine=true,label={Text(stringResource(R.string.name))},isError=name.trim() in existing)
    },confirmButton={Button(enabled=name.isNotBlank() && name.trim() !in existing,onClick={save(name.trim());close()}){Text(stringResource(R.string.save))}},
        dismissButton={TextButton(onClick=close){Text(stringResource(R.string.cancel))}})
}

@Composable
fun TemplatePicker(album:Album,draft:Draft,store:Projects,close:()->Unit,insert:(CreativeResource)->Unit,choose:(String)->Unit) {
    val empty=album.images.isEmpty()
    val format=draft.scene.format
    var names by remember { mutableStateOf(store.savedNames("layout")) }
    val catalog=remember(format) { ResourceCatalog.entries.filter { format in it.formats } }
    fun favoriteKey(resource:CreativeResource) = "resource:${resource.id}"
    var stars by remember(catalog) {
        mutableStateOf(catalog.filter {
            store.favorite(favoriteKey(it)) || it.preset?.let { preset -> store.favorite(preset.name) } == true
        }.map { it.id }.toSet())
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var save by rememberSaveable { mutableStateOf(false) }
    var remove by remember { mutableStateOf<String?>(null) }
    var preview by remember(album,format) { mutableStateOf<String?>(null) }
    val reduced by produceState<Pair<Album,Album>?>(null,album) {
        value=withContext(Dispatchers.Default) {
            album to (if(empty) Album(List(6,::sample),emptyList()) else album.copy(images=album.images.map { bitmap ->
                ensureActive()
                val scale=320f/maxOf(bitmap.width,bitmap.height)
                if(scale>=1f) bitmap else Bitmap.createScaledBitmap(bitmap,
                    (bitmap.width*scale).toInt().coerceAtLeast(1),
                    (bitmap.height*scale).toInt().coerceAtLeast(1),true)
            }))
        }
    }
    val previewAlbum=reduced?.takeIf { it.first === album }?.second
    Dialog(close,DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=CanvasBg) {
            Column(Modifier.safeDrawingPadding().padding(horizontal=14.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(stringResource(R.string.library),Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall)
                    TextButton(onClick=close){Text(stringResource(R.string.close))}
                }
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    listOf(0 to stringResource(R.string.templates),5 to stringResource(R.string.winter_title),1 to stringResource(R.string.grids),2 to stringResource(R.string.frames),
                        6 to stringResource(R.string.sticker_resources),3 to stringResource(R.string.favorites),4 to stringResource(R.string.my_templates)).forEach { (i,label) ->
                        Tool(label,tab==i,selected=tab==i) { tab=i }
                    }
                }
                val personal=tab==4
                if(personal) Button(enabled=draft.scene.nodes.isNotEmpty(),onClick={save=true},
                    modifier=Modifier.fillMaxWidth()) { Text(stringResource(R.string.save_current_design)) }
                if(tab==5 && format !in setOf(Format.PORTRAIT,Format.STORY)) {
                    Text(stringResource(R.string.winter_formats),
                        Modifier.padding(vertical=12.dp),fontSize=13.sp)
                }
                val entries=catalog.filter {
                    when(tab) {
                        0 -> it.category==ResourceCategory.TEMPLATE
                        1 -> it.category==ResourceCategory.GRID
                        2 -> it.category==ResourceCategory.FRAME
                        3 -> it.id in stars
                        5 -> it.collection==WinterCollection.ID
                        6 -> it.category==ResourceCategory.STICKER
                        else -> false
                    }
                }
                if(tab==3 && entries.isEmpty()) Text(stringResource(R.string.star_hint),
                    Modifier.padding(vertical=16.dp))
                LazyColumn(verticalArrangement=Arrangement.spacedBy(14.dp),
                    contentPadding=PaddingValues(vertical=14.dp)) {
                    if(personal) items(names,key={it}) { name ->
                        LibraryCard(name,previewAlbum,format,{store.layout(name,it.photos)},null,
                            {preview="custom:$name"},{TextButton(onClick={remove=name}) {Text(stringResource(R.string.remove))}})
                    }
                    else items(entries,key={it.id}) { resource ->
                        val preset=resource.preset
                        LibraryCard(stringResource(resource.title),previewAlbum,format,
                            preset?.let { { resources -> it.build(resources.photos,format) } },resource,
                            {preview=resource.id},{
                                val starred=resource.id in stars
                                TextButton(onClick={
                                    store.favorite(favoriteKey(resource),!starred)
                                    preset?.let { store.favorite(it.name,!starred) }
                                    stars=if(starred) stars-resource.id else stars+resource.id
                                },modifier=Modifier.described(if(starred) R.string.remove_favorite else R.string.add_favorite)) { Text(if(starred) "★" else "☆",fontSize=24.sp) }
                            })
                    }
                }
            }
        }
        preview?.let { id ->
            val resource=catalog.firstOrNull { it.id==id }
            val name=id.removePrefix("custom:")
            val preset=resource?.preset
            val choice=preset?.name ?: id.takeIf { it.startsWith("custom:") }
            AlertDialog(onDismissRequest={preview=null},title={Text(resource?.let { stringResource(it.title) } ?: name)},text={
                ResourcePreview(previewAlbum,format,resource,
                    if(preset!=null) ({ preset.build(it.photos,format) })
                    else if(choice!=null) ({ store.layout(name,it.photos) }) else null)
                if(resource?.category==ResourceCategory.GRID && draft.scene.pages>=12)
                    Text(stringResource(R.string.page_limit))
            },confirmButton={
                if(choice!=null) Button(onClick={choose(choice)}) {
                    Text(if(empty) stringResource(R.string.choose_photos) else stringResource(R.string.create_project))
                } else if(resource!=null) Button(onClick={preview=null;insert(resource)},
                    enabled=resource.category!=ResourceCategory.GRID || draft.scene.pages<12) {
                    Text(when(resource.category) {
                        ResourceCategory.GRID -> stringResource(R.string.add_page)
                        ResourceCategory.TEMPLATE -> stringResource(R.string.create_project)
                        ResourceCategory.STICKER -> stringResource(R.string.insert_sticker)
                        ResourceCategory.FRAME -> stringResource(R.string.insert_frame)
                    })
                }
            },dismissButton={ TextButton(onClick={preview=null}) {Text(stringResource(R.string.cancel))} })
        }
        if(save) NameDialog(stringResource(R.string.save_template),names,{save=false}) { name ->
            store.saveLayout(name,album,draft)
            names=store.savedNames("layout")
        }
        remove?.let { name -> AlertDialog(onDismissRequest={remove=null},title={Text(stringResource(R.string.remove_named,name))},
            text={Text(stringResource(R.string.remove_template_note))},
            confirmButton={Button(onClick={store.removeSaved("layout",name);names=store.savedNames("layout");remove=null}){Text(stringResource(R.string.remove))}},
            dismissButton={TextButton(onClick={remove=null}){Text(stringResource(R.string.cancel))}}) }
    }
}

@Composable
private fun LibraryCard(title:String,album:Album?,format:Format,
    build:((Album)->Scene)?,resource:CreativeResource?,open:()->Unit,action:@Composable ()->Unit) {
    Surface(color=Panel,shape=RoundedCornerShape(14.dp)) {
        Column {
            Column(Modifier.clickable(onClickLabel=stringResource(R.string.preview_named,title),onClick=open)) {
                ResourcePreview(album,format,resource,build)
            }
            Row(Modifier.padding(start=12.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(onClickLabel=stringResource(R.string.preview_named,title),onClick=open).padding(vertical=10.dp)) {
                    Text(title,fontWeight=FontWeight.Bold)
                    resource?.let {
                        if(it.category!=ResourceCategory.STICKER) Text(pluralStringResource(R.plurals.page_count_short,it.pages,it.pages)+" · "+pluralStringResource(R.plurals.slot_count,it.requiredSources,it.requiredSources),fontSize=12.sp)
                    }
                }
                action()
            }
        }
    }
}

@Composable
private fun ResourcePreview(album:Album?,format:Format,resource:CreativeResource?,
    build:((Album)->Scene)?) {
    if(build==null && resource!=null && resource.collection==WinterCollection.ID) {
        val scene=remember(resource,format) {
            if(resource.category==ResourceCategory.TEMPLATE) resource.newTemplate(format,ProjectMode.CAROUSEL)
            else Scene(1,WINTER_PAPER,emptyList(),0,format,free=true).insertResource(resource,0)
        }
        Box(Modifier.fillMaxWidth().heightIn(max=180.dp),contentAlignment=Alignment.Center) {
            val width=minOf(if(scene.pages>1) 340.dp else 118.dp,174.dp*(scene.pages/format.height))
            Box(Modifier.width(width)) { SpreadPreview(scene,remember { Album(emptyList(),emptyList(),emptyList()) }) }
        }
        return
    }
    if(build==null && resource!=null) {
        val frame=resource.category==ResourceCategory.FRAME
        Canvas(Modifier.fillMaxWidth().height(132.dp)) {
            val height=size.height
            val width=minOf(size.width,height/format.height)
            val left=(size.width-width)/2
            drawRect(if(frame) Color(0xff19191b) else Color(0xffede8df),Offset(left,0f),Size(width,height))
            resource.slots.forEach { slot ->
                drawRect(Color(0xff918f8c),Offset(left+slot.x*width,slot.y*height),
                    Size(slot.width*width,slot.height*height))
            }
            if(frame) repeat(14) { index ->
                listOf(.035f,.925f).forEach { x ->
                    drawRect(Color.LightGray,Offset(left+x*width,(.025f+index*.069f)*height),Size(.04f*width,.03f*height))
                }
            }
        }
        return
    }
    if(build==null) return
    key(album,format) {
        val result by produceState<Scene?>(null) {
            if(album!=null) value=withContext(Dispatchers.Default) { build(album) }
        }
        val scene=result
        if(scene==null || album==null) Box(Modifier.fillMaxWidth().height(100.dp),contentAlignment=Alignment.Center) {
            CircularProgressIndicator(Modifier.size(24.dp))
        } else SpreadPreview(scene,album)
    }
}
