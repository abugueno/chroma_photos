package dev.chroma.smoke

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlinx.coroutines.*

fun Bitmap.reference():Reference {
    val w=(width*192/maxOf(width,height)).coerceAtLeast(1)
    val h=(height*192/maxOf(width,height)).coerceAtLeast(1)
    val image=Bitmap.createScaledBitmap(this,w,h,true)
    val raw=IntArray(w*h)
    image.getPixels(raw,0,w,0,0,w,h)
    return analyzeReference(raw,w,h)
}

@Composable
fun ReferencePicker(bitmap:Bitmap,original:Reference,album:Album,format:Format,initial:Int,close:()->Unit,choose:(Scene)->Unit) {
    var crop by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(bitmap) }
    var ref by remember { mutableStateOf(original) }
    val scope=rememberCoroutineScope()
    var pages by remember { mutableIntStateOf(initial) }
    val versions by produceState<List<Scene>>(emptyList(),pages,ref) {
        value=emptyList()
        val n=pages
        value=withContext(Dispatchers.Default) { List(3) { ref.compose(album.photos,format,n,it) } }
    }
    Dialog(close,DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=CanvasBg) {
            Column(Modifier.safeDrawingPadding().padding(horizontal=16.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Desde una referencia",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    TextButton(onClick=close){Text("Cerrar")}
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Image(working.asImageBitmap(),"Referencia",Modifier.size(88.dp).clickable { crop=true })
                    Column(Modifier.padding(start=12.dp)) {
                        Text(if(ref.inset!=null) "Marco superpuesto detectado" else if(ref.regions.size==1) "Sin divisiones claras. Usamos el color y las proporciones." else "Zonas detectadas · ${ref.regions.size}",fontSize=13.sp)
                        Row { ref.palette.forEach { Box(Modifier.padding(3.dp).size(24.dp).background(Color(it),CircleShape)) } }
                    }
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    TextButton(onClick={crop=true}){Text("Recortar")}
                    Text("Páginas",Modifier.weight(1f))
                    TextButton(enabled=pages>1,onClick={pages--}){Text("−")}
                    Text("$pages")
                    TextButton(enabled=pages<12,onClick={pages++}){Text("+")}
                }
                Text("Elige una propuesta para crear una copia editable. Si faltan fotos, se repetirán.",fontSize=13.sp)
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    versions.forEachIndexed { i,scene ->
                        Card(onClick={choose(scene)},modifier=Modifier.padding(vertical=8.dp)) {
                            Text(listOf("Distribución","Galería invertida","Copias en papel")[i],Modifier.padding(12.dp))
                            SpreadPreview(scene,album)
                        }
                    }
                }
            }
        }
        if(crop) {
            var a by remember { mutableStateOf(Offset.Zero) }
            var b by remember { mutableStateOf(Offset(1f,1f)) }
            val l=minOf(a.x,b.x);val t=minOf(a.y,b.y)
            val w=kotlin.math.abs(a.x-b.x);val h=kotlin.math.abs(a.y-b.y)
            Dialog({crop=false},DialogProperties(usePlatformDefaultWidth=false)) {
                Surface(Modifier.fillMaxSize(),color=CanvasBg) {
                    Column(Modifier.safeDrawingPadding().padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        Text("Arrastra de una esquina a la opuesta para aislar el diseño.")
                        Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                            Box(Modifier.aspectRatio(bitmap.width.toFloat()/bitmap.height)) {
                                Image(bitmap.asImageBitmap(),null,Modifier.fillMaxSize())
                                Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
                                    fun point(p:Offset)=Offset((p.x/size.width).coerceIn(0f,1f),(p.y/size.height).coerceIn(0f,1f))
                                    detectDragGestures(onDragStart={a=point(it);b=a}) { change,_ ->
                                        change.consume();b=point(change.position)
                                    }
                                }) {
                                    val start=Offset(l*size.width,t*size.height)
                                    val area=Size(w*size.width,h*size.height)
                                    drawRect(Lime.copy(alpha=.12f),start,area)
                                    drawRect(Lime,start,area,style=Stroke(2.dp.toPx()))
                                }
                            }
                        }
                        Row {
                            TextButton(onClick={working=bitmap;ref=original;crop=false}){Text("Original")}
                            Button(enabled=w>.05f && h>.05f,onClick={
                                val x=(l*bitmap.width).toInt();val y=(t*bitmap.height).toInt()
                                val part=Bitmap.createBitmap(bitmap,x,y,(w*bitmap.width).toInt().coerceIn(1,bitmap.width-x),
                                    (h*bitmap.height).toInt().coerceIn(1,bitmap.height-y))
                                scope.launch {
                                    ref=withContext(Dispatchers.Default) { part.reference() }
                                    working=part;crop=false
                                }
                            }){Text("Usar recorte")}
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SpreadPreview(scene:Scene,album:Album) {
    Canvas(Modifier.fillMaxWidth().aspectRatio(scene.pages/scene.format.height)) {
        val canvas=drawContext.canvas.nativeCanvas
        val w=size.width/scene.pages
        repeat(scene.pages) { page ->
            canvas.save()
            canvas.translate(w*page,0f)
            renderer.draw(canvas,w,scene,page,album.images::get)
            canvas.restore()
        }
    }
}
