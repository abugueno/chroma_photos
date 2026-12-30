package dev.chroma.smoke

import android.graphics.Bitmap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlinx.coroutines.*

fun Album.without(ids:Set<Int>, scene:Scene): Pair<Album,Scene> {
    val keep=images.indices.filterNot(ids::contains)
    val mapping=keep.withIndex().associate { it.value to photos[it.value].copy(id=it.index) }
    val files=sources()
    val next=Album(keep.map(images::get),keep.map(files::get),keep.map(mapping::getValue))
    val retained=scene.nodes.mapIndexedNotNull { index,node ->
        val updated=if(node.kind!=Kind.PHOTO) node else mapping[node.photo.id]?.let { node.copy(photo=it) }
            ?: node.takeIf { it.isPhotoSlot }?.copy(kind=Kind.SLOT,photo=graphic)
        updated?.let { IndexedValue(index,it) }
    }
    return next to scene.withRetainedLayers(retained)
}

@Composable
fun ProjectPhotos(album:Album,scene:Scene,page:Int,close:()->Unit,add:()->Unit,place:(Photo)->Unit,window:Boolean=false,remove:(Int)->Unit={}) {
    var deleting by remember { mutableIntStateOf(-1) }
    val uses=scene.nodes.filter { it.kind==Kind.PHOTO }.groupBy { it.photo.id }
    Dialog(close,DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=CanvasBg) {
            Column(Modifier.safeDrawingPadding().padding(horizontal=16.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text(if(window) stringResource(R.string.choose_for_slot) else stringResource(R.string.project_photos),style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
                    TextButton(onClick=close){Text(stringResource(R.string.done))}
                }
                if(!window) Text(stringResource(R.string.project_photos_note,page+1),fontSize=14.sp)
                Button(onClick=add,enabled=album.images.size<24,modifier=Modifier.fillMaxWidth().padding(vertical=12.dp)) {
                    Text(if(window) stringResource(R.string.choose_from_phone,album.images.size) else stringResource(R.string.add_photos_count,album.images.size))
                }
                LazyVerticalGrid(GridCells.Adaptive(135.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),
                    verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    items(album.images.size) { i ->
                        val copies=uses[i].orEmpty()
                        Column(Modifier.clip(RoundedCornerShape(14.dp)).background(Panel)) {
                            Image(album.images[i].asImageBitmap(),stringResource(R.string.place_photo_number,i+1),Modifier.fillMaxWidth().aspectRatio(1f)
                                .clickable { place(album.photos[i]) },contentScale=ContentScale.Crop)
                            if(!window) Row(verticalAlignment=Alignment.CenterVertically) {
                                Text(if(copies.isEmpty()) stringResource(R.string.unused) else pluralStringResource(R.plurals.photo_uses,copies.size,copies.size),
                                    Modifier.weight(1f).padding(start=10.dp),fontSize=12.sp)
                                val locked=copies.any { it.locked }
                                TextButton(onClick={deleting=i},enabled=!locked){Text(if(locked) stringResource(R.string.locked) else stringResource(R.string.remove))}
                            }
                        }
                    }
                }
            }
        }
        if(deleting>=0) AlertDialog(onDismissRequest={deleting=-1},title={Text(stringResource(R.string.remove_photo_title))},
            text={Text(stringResource(R.string.remove_photo_note,uses[deleting].orEmpty().size))},
            confirmButton={Button(onClick={val id=deleting;deleting=-1;remove(id)}){Text(stringResource(R.string.remove))}},
            dismissButton={TextButton(onClick={deleting=-1}){Text(stringResource(R.string.cancel))}})
    }
}

// Keep thumbnails for all assets and load only the largest visible photos at display resolution.
@Composable
fun previewImages(album:Album,scene:Scene,start:Int,count:Int,selected:Int,zoomed:Boolean): (Int)->Bitmap {
    val context=LocalContext.current
    val priority=scene.nodes.withIndex().filter { (_,n) -> n.kind==Kind.PHOTO && !n.hidden &&
        (start until start+count).any(n::visible) && album.uris.getOrNull(n.photo.id)?.scheme=="file" }
        .sortedByDescending { (i,n)-> if(i==selected) Float.MAX_VALUE else n.w*n.h*n.zoom }
        .map { it.value.photo.id }.distinct().take(if(zoomed) 1 else 3)
    val limit=if(zoomed) 2560 else if(count>1) 1360 else 1792
    val cache=remember(album,limit){ mutableStateMapOf<Int,Bitmap>() }
    val recent=remember(album) {
        object:android.util.LruCache<Pair<Int,Int>,Bitmap>((Runtime.getRuntime().maxMemory()/10).coerceIn(8L shl 20,32L shl 20).toInt()) {
            override fun sizeOf(key:Pair<Int,Int>,value:Bitmap)=value.allocationByteCount
        }
    }
    LaunchedEffect(album,limit,priority) {
        cache.keys.toList().filterNot(priority::contains).forEach { cache.remove(it) }
        for(id in priority) recent.get(id to limit)?.let { cache[id]=it }
        if(priority.all(cache::containsKey)) return@LaunchedEffect
        delay(110)
        for(id in priority) if(id !in cache) {
            try {
                val image=withContext(Dispatchers.IO) { context.decode(album.uris[id],limit,true) }
                recent.put(id to limit,image)
                cache[id]=image
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { /* Keep the existing thumbnail if the original cannot be read. */ }
        }
    }
    return { id -> cache[id] ?: album.images[id] }
}

@Composable
fun AlbumStrip(album:Album,place:(Photo)->Unit,drag:(Photo,Offset)->Unit,finish:(Boolean)->Unit) {
    Text(stringResource(R.string.album_hint),Modifier.padding(horizontal=14.dp),fontSize=13.sp)
    LazyRow(Modifier.padding(vertical=8.dp),contentPadding=PaddingValues(horizontal=12.dp),
        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        items(album.images.size) { id ->
            val photo=album.photos[id]
            var origin by remember { mutableStateOf(Offset.Zero) }
            val latestDrag by rememberUpdatedState(drag)
            val latestFinish by rememberUpdatedState(finish)
            Image(album.images[id].asImageBitmap(),stringResource(R.string.photo_number,id+1),Modifier.size(76.dp).clip(RoundedCornerShape(10.dp))
                .onGloballyPositioned { origin=it.positionInRoot() }
                .clickable { place(photo) }
                .pointerInput(album,id) {
                    detectDragGesturesAfterLongPress(
                        onDragStart={latestDrag(photo,origin+it)},
                        onDragEnd={latestFinish(true)},onDragCancel={latestFinish(false)}
                    ) { change,_ ->
                        change.consume()
                        latestDrag(photo,origin+change.position)
                    }
                },contentScale=ContentScale.Crop)
        }
    }
}
