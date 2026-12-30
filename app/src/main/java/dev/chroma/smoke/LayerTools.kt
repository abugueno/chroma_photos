package dev.chroma.smoke

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

@Composable
fun FocusPicker(node: Node, album: Album, close: () -> Unit, apply: (Node) -> Unit) {
    var point by remember { mutableStateOf(node.manual) }
    AlertDialog(onDismissRequest=close,title={ Text("Punto focal") },text={
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            Text("Toca la zona que quieres conservar en el encuadre.")
            Box(Modifier.padding(vertical=12.dp).heightIn(max=320.dp).fillMaxWidth(),contentAlignment=Alignment.Center) {
                Box(Modifier.aspectRatio(node.photo.aspect).pointerInput(Unit) {
                    detectTapGestures { point=Focus(it.x/size.width,it.y/size.height) }
                }) {
                    Image(album.images[node.photo.id].asImageBitmap(),"Foto completa",Modifier.fillMaxSize())
                    Canvas(Modifier.matchParentSize()) {
                        point?.let {
                            val center=Offset(size.width*it.x,size.height*it.y)
                            drawCircle(Color.Black,12.dp.toPx(),center,style=Stroke(5.dp.toPx()))
                            drawCircle(Color.White,12.dp.toPx(),center,style=Stroke(2.dp.toPx()))
                            drawCircle(Color.White,3.dp.toPx(),center)
                        }
                    }
                }
            }
            TextButton(onClick={ point=null }) { Text("Usar enfoque automático") }
        }
    },confirmButton={ Button(onClick={
        apply(point?.let { node.focusAt(it) } ?: node.copy(manual=null,panX=0f,panY=0f))
    }) { Text("Aplicar") } },dismissButton={ TextButton(onClick=close) { Text("Cancelar") } })
}

@Composable
fun LayerPicker(scene: Scene, album: Album, source: Int?, close: () -> Unit, select: (Int) -> Unit) {
    AlertDialog(onDismissRequest=close,title={ Text(if (source==null) "Capas" else "Intercambiar con…") },
        text={ Column(Modifier.verticalScroll(rememberScrollState())) {
            for (i in scene.nodes.indices.reversed()) {
                val n=scene.nodes[i]
                if (i==source || (source!=null && n.kind!=Kind.PHOTO)) continue
                val pages=(0 until scene.pages).filter { n.visible(it) }.joinToString(", ") { (it+1).toString() }
                Row(Modifier.fillMaxWidth().clickable(enabled=source==null || !n.locked) { select(i) }
                    .padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                    if(n.kind==Kind.PHOTO) Image(album.images[n.photo.id].asImageBitmap(),null,Modifier.size(58.dp))
                    Column(Modifier.padding(start=12.dp)) {
                        Text((if(n.kind==Kind.PHOTO) "Foto ${n.photo.id+1}" else n.text.take(20).ifBlank { stringResource(n.kind.title) })+" · Pág. $pages")
                        if(n.hidden) Text("Oculta")
                        if (n.locked) Text("Bloqueada")
                    }
                }
            }
        } },confirmButton={ TextButton(onClick=close) { Text("Cerrar") } })
}
