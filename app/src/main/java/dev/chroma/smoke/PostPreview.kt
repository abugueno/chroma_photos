package dev.chroma.smoke

import android.graphics.Bitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

// Serialize full-size decodes even during a rapid sequence of swipes.
private val renderLock = Mutex()

@Composable
private fun Slide(scene: Scene, album: Album, page: Int) {
    val context = LocalContext.current
    var reduced by remember(scene,album,page) { mutableStateOf(false) }
    val frame by produceState<ImageBitmap?>(null,scene,album,page) {
        value = withContext(Dispatchers.IO) {
            renderLock.withLock {
                val format = scene.format
                val output = Bitmap.createBitmap(format.widthPx,format.heightPx,Bitmap.Config.ARGB_8888)
                renderer.draw(android.graphics.Canvas(output),output.width.toFloat(),scene,page,reusing { id ->
                    ensureActive()
                    try {
                        context.originalPhoto(album,id)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        reduced = true
                        album.images[id]
                    }
                })
                output.asImageBitmap()
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        val image = frame
        if (image == null) {
            Canvas(Modifier.fillMaxSize()) {
                renderer.draw(drawContext.canvas.nativeCanvas,size.width,scene,page,album.images::get)
            }
        } else Image(image,stringResource(R.string.page_number,page+1),Modifier.fillMaxSize(),contentScale=ContentScale.FillBounds)
        if (reduced) Text(stringResource(R.string.reduced_quality),Modifier.align(Alignment.BottomStart)
            .padding(8.dp).background(Color.Black.copy(.7f),CircleShape).padding(8.dp),color=Color.White)
    }
}

@Composable
internal fun PostPreview(scene: Scene, album: Album, close: () -> Unit, start:Int=0) {
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        var dark by remember { mutableStateOf(false) }
        var liked by remember { mutableStateOf(false) }
        var saved by remember { mutableStateOf(false) }
        val pager = rememberPagerState(initialPage=start.coerceIn(0,scene.pages-1),pageCount={scene.pages})
        val ink = if (dark) Color.White else Color(0xff141414)
        val paper = if (dark) Color(0xff101010) else Color.White
        val blue = Color(0xff328afa)
        Surface(Modifier.fillMaxSize(),color=paper,contentColor=ink) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically) {
                    TextButton(onClick=close) { Text(stringResource(R.string.back_editor_short),color=ink,fontSize=16.sp) }
                    Text(stringResource(R.string.preview),Modifier.weight(1f).wrapContentWidth(),fontWeight=FontWeight.Bold)
                    TextButton(onClick={dark=!dark}) { Text(if(dark) stringResource(R.string.light) else stringResource(R.string.dark),color=ink) }
                }
                HorizontalDivider(color=ink.copy(.12f))
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(38.dp).background(Brush.linearGradient(listOf(Color(0xff913ffc),
                            Color(0xffff3264),Color(0xffffbe39))),CircleShape).padding(2.dp)
                            .background(paper,CircleShape).padding(2.dp).background(Color.Black,CircleShape),
                            contentAlignment=Alignment.Center) {
                            Text("C",color=Color(0xffcaff4a),fontWeight=FontWeight.Black)
                        }
                        Text("chroma.studio",Modifier.padding(start=10.dp).weight(1f),fontWeight=FontWeight.Bold,fontSize=14.sp)
                        Text("•••",letterSpacing=2.sp)
                    }
                    Box(Modifier.fillMaxWidth().aspectRatio(1f/scene.format.height)) {
                        HorizontalPager(pager,Modifier.fillMaxSize().pointerInput(Unit) {
                            detectTapGestures(onDoubleTap={ liked=true })
                        },beyondViewportPageCount=1) { page ->
                            if(page in scene.videos && page==pager.settledPage) ClipPreview(scene,album,page)
                            else if(page in scene.videos) {
                                val posters=rememberVideoPosters(scene.copy(videos=mapOf(page to scene.videos.getValue(page))))
                                Canvas(Modifier.fillMaxSize()) {
                                    drawVideoPage(drawContext.canvas.nativeCanvas,size.width,scene,page,posters[page],album.images::get)
                                }
                            } else Slide(scene,album,page)
                        }
                        if(scene.pages>1) Text("${pager.currentPage+1}/${scene.pages}",
                            Modifier.align(Alignment.TopEnd).padding(12.dp).background(Color.Black.copy(.68f),CircleShape)
                                .padding(horizontal=10.dp,vertical=4.dp),color=Color.White,fontSize=13.sp)
                    }
                    Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            IconToggleButton(liked,{liked=it},Modifier.described(R.string.sample_like)) {
                                PostIcon(0,if(liked) Color(0xffff3040) else ink,liked)
                            }
                            PostIcon(1,ink)
                            Spacer(Modifier.width(16.dp))
                            PostIcon(2,ink)
                            Spacer(Modifier.weight(1f))
                            IconToggleButton(saved,{saved=it},Modifier.described(R.string.sample_save)) {
                                PostIcon(3,ink,saved)
                            }
                        }
                        if(scene.pages>1) Row(horizontalArrangement=Arrangement.spacedBy(4.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            val start=(pager.currentPage-3).coerceIn(0,maxOf(0,scene.pages-7))
                            for(i in start until minOf(start+7,scene.pages)) {
                                val distance=abs(i-pager.currentPage)
                                Box(Modifier.size(if(distance>2) 4.dp else 6.dp)
                                    .background(if(distance==0) blue else ink.copy(.22f),CircleShape))
                            }
                        }
                    }
                    Text(stringResource(R.string.simulation_note),Modifier.padding(horizontal=14.dp,vertical=6.dp),
                        fontSize=13.sp,color=ink.copy(.66f))
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun PostIcon(index: Int, ink: Color, filled: Boolean=false) {
    Canvas(Modifier.size(24.dp)) {
        val unit=size.width/24f
        val path=Path().apply {
            when(index) {
                0 -> {
                    moveTo(12f,22f)
                    cubicTo(-8f,9f,5f,-4f,12f,6f)
                    cubicTo(19f,-4f,32f,9f,12f,22f)
                }
                1 -> {
                    moveTo(17f,21f)
                    cubicTo(6f,26f,-4f,12f,5f,4f)
                    cubicTo(14f,-4f,27f,7f,21f,17f)
                    lineTo(22f,22f)
                }
                2 -> { moveTo(1f,3f); lineTo(23f,3f); lineTo(13f,22f); lineTo(10f,12f) }
                else -> { moveTo(4f,2f); lineTo(20f,2f); lineTo(20f,22f); lineTo(12f,16f); lineTo(4f,22f) }
            }
            close()
            if(index==2) { moveTo(10f,12f); lineTo(23f,3f) }
            transform(Matrix().apply { scale(unit,unit) })
        }
        if(filled) drawPath(path,ink)
        drawPath(path,ink,style=Stroke(1.9f*unit,join=StrokeJoin.Round))
    }
}

@Composable
internal fun StoryPreview(scene:Scene,album:Album,start:Int,close:()->Unit) {
    var page by androidx.compose.runtime.saveable.rememberSaveable {
        mutableIntStateOf(start.coerceIn(0,scene.pages-1))
    }
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=Color.Black,contentColor=Color.White) {
            Column(Modifier.safeDrawingPadding().padding(horizontal=12.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    TextButton(onClick=close) { Text(stringResource(R.string.back_to_editor)) }
                    Text(stringResource(R.string.story_position,page+1,scene.pages),Modifier.weight(1f).wrapContentWidth(Alignment.End))
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    repeat(scene.pages) { index ->
                        Box(Modifier.weight(1f).height(3.dp)
                            .background(if(index<=page) Color.White else Color.White.copy(.34f),CircleShape))
                    }
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical=8.dp),
                    contentAlignment=Alignment.Center) {
                    val width=minOf(maxWidth,maxHeight/scene.format.height)
                    Box(Modifier.width(width).aspectRatio(1f/scene.format.height)) {
                        key(page) {
                            if(page in scene.videos) ClipPreview(scene,album,page) else Slide(scene,album,page)
                        }
                        if(page !in scene.videos) Row(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(1f).fillMaxHeight().clickable(enabled=page>0,
                                onClickLabel=stringResource(R.string.previous_story)) { page-- })
                            Box(Modifier.weight(1f).fillMaxHeight().clickable(enabled=page<scene.pages-1,
                                onClickLabel=stringResource(R.string.next_story)) { page++ })
                        }
                    }
                }
                Row(horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                    TextButton(enabled=page>0,onClick={page--}) { Text(stringResource(R.string.previous)) }
                    TextButton(enabled=page<scene.pages-1,onClick={page++}) { Text(stringResource(R.string.next)) }
                }
            }
        }
    }
}
