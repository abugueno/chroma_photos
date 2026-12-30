package dev.chroma.smoke

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun MaskStudio(node: Node, bitmap: Bitmap, close: ()->Unit, apply: (List<Vertex>)->Unit) {
    var path by rememberSaveable { mutableStateOf(node.contour) }
    var prior by remember { mutableStateOf<List<Vertex>?>(null) }
    var preview by remember { mutableStateOf(false) }
    var drawing by remember { mutableStateOf(false) }
    val valid = validContour(path)
    val box = aperture(node.frame,node.w,node.h)
    val ratio = box.width/box.height
    val scaled = minOf(1f,ratio)
    val sample = node.copy(frame=Frame.NONE,x=0f,y=0f,w=scaled,h=scaled/ratio,
        tilt=0f,opacity=1f,contour=emptyList(),cut=Cut.RECT,clipMin=-100f,clipMax=100f)
    val scene = Scene(1,0xff252528.toInt(),listOf(sample),0,Format.SQUARE)
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=CanvasBg) {
            Column(Modifier.safeDrawingPadding().padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    TextButton(onClick=close){ Text(stringResource(R.string.cancel)) }
                    Text(stringResource(R.string.free_mask))
                    TextButton(onClick={apply(path)},enabled=valid && !drawing){ Text(stringResource(R.string.apply)) }
                }
                Text(if(preview) stringResource(R.string.cutout_preview) else stringResource(R.string.mask_hint),
                    style=MaterialTheme.typography.bodyMedium)
                Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                    Canvas(Modifier.aspectRatio(ratio).pointerInput(preview) {
                        if(preview) return@pointerInput
                        awaitEachGesture {
                            val down=awaitFirstDown()
                            down.consume()
                            fun point(p:Offset)=Vertex((p.x/size.width).coerceIn(0f,1f),(p.y/size.height).coerceIn(0f,1f))
                            val old=path
                            drawing=true
                            path=listOf(point(down.position))
                            var last=down.position
                            do {
                                val event=awaitPointerEvent()
                                val finger=event.changes.firstOrNull { it.id==down.id } ?: break
                                if((finger.position-last).getDistance()>=2.dp.toPx() && path.size<1024) {
                                    path=path+point(finger.position)
                                    last=finger.position
                                }
                                finger.consume()
                            } while(finger.pressed)
                            if(validContour(path)) prior=old else path=old
                            drawing=false
                        }
                    }) {
                        val canvas=drawContext.canvas.nativeCanvas
                        val bounds=RectF(0f,0f,size.width,size.height)
                        canvas.save()
                        canvas.clipRect(bounds)
                        val shape=contourPath(path,bounds)
                        if(preview) canvas.clipPath(shape)
                        renderer.draw(canvas,size.width/scaled,scene,0) { bitmap }
                        canvas.restore()
                        if(!preview && path.size>1) {
                            if(!drawing) {
                                val shade=android.graphics.Path(shape)
                                shade.addRect(bounds,android.graphics.Path.Direction.CW)
                                shade.fillType=android.graphics.Path.FillType.EVEN_ODD
                                drawPath(shade.asComposePath(),Color.Black.copy(alpha=.58f))
                            }
                            drawPath(shape.asComposePath(),Lime,style=Stroke(2.dp.toPx()))
                        }
                    }
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Tool(stringResource(R.string.undo),enabled=prior!=null && !drawing) { path=prior.orEmpty();prior=null;preview=false }
                    Tool(stringResource(R.string.clear),enabled=path.isNotEmpty() && !drawing) { prior=path;path=emptyList();preview=false }
                    Tool(if(preview) stringResource(R.string.draw) else stringResource(R.string.preview),preview,valid && !drawing){preview=!preview}
                }
            }
        }
    }
}
