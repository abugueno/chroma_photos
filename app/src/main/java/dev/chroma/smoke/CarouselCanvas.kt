package dev.chroma.smoke

import android.graphics.Bitmap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.*
import kotlin.math.*

// Continuous canvas with selection, transform, crop, exchange and camera gestures.
@Composable
fun BoxScope.CarouselCanvas(editor:Editor,preview:(Int)->Bitmap,modifier:Modifier=Modifier) {
    with(editor) {
        val cropMode by rememberUpdatedState(crop)
        val swapping=panel=="exchange" && node?.kind==Kind.PHOTO && !node.locked
        var swapTarget by remember(swapping) { mutableIntStateOf(-1) }
        val exchange by rememberUpdatedState<(Int)->Unit> { target ->
            if(target!=index && target in scene.nodes.indices && scene.nodes[target].kind==Kind.PHOTO && !scene.nodes[target].locked) {
                commit(scene.swap(index,target),target)
                tick()
            }
        }
        var angleLabel by remember { mutableStateOf<String?>(null) }
        var trash by remember { mutableIntStateOf(0) }
        val latestSelect by rememberUpdatedState<(Int)->Unit> { selected ->
            if(!multi && scene.nodes.getOrNull(selected)?.kind==Kind.SLOT && scene.nodes[selected].isPhotoSlot &&
                collection(selected).none { scene.nodes[it].locked }) {
                select(selected)
                dialog="slot"
            } else select(selected)
        }
        val latestIds by rememberUpdatedState(ids)
        val shortcut by rememberUpdatedState<(Int,Boolean)->Unit> { i,hold ->
            select(i)
            val target=scene.nodes.getOrNull(i)
            if(target!=null && !multi) {
                if(hold) {cropTarget=-1;panel="more"}
                else if(target.isPhotoSlot && target.kind==Kind.SLOT && !target.locked &&
                    scene.nodes.none { target.group!=0 && it.group==target.group && it.locked }) {
                    dialog="slot"
                } else if(!target.locked && target.group==0) {
                    if(target.kind==Kind.PHOTO) cropTarget=if(crop && index==i) -1 else i
                    if(target.kind==Kind.TEXT) dialog="edit"
                }
            }
        }
        val currentFrame by rememberUpdatedState<()->CarouselFrame> { frame() }
        val visible by remember { derivedStateOf { currentFrame().let { it.first..it.last } } }
        val videoPosters=rememberVideoPosters(scene,visible)
        val key=scene.pages to scene.format
        val onPage=scene.nodes.count { it.visible(vm.page) && !it.hidden }
        val description=stringResource(R.string.canvas_description,vm.page+1,scene.pages,
            pluralStringResource(R.plurals.layer_count,onPage,onPage))
        val inset=with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.roundToPx() }
        Canvas(modifier.fillMaxSize().semantics { contentDescription=description }.onGloballyPositioned { canvasOrigin=it.positionInRoot() }.onSizeChanged { viewport=it;ui.inset=min(inset,it.height/3) }
            .pointerInput(key,album,busy,grid,multi,vm.project,swapping) {
                if(busy || swapping) return@pointerInput
                fun hit(p:Offset):Int {
                    val f=currentFrame()
                    val x=f.worldX(p.x);val y=f.worldY(p.y)
                    if(x !in 0f..f.pages.toFloat() || y !in 0f..f.ratio) return -1
                    vm.page=f.page(p.x)
                    return vm.draft!!.scene.nodes.indexOfLast { it.contains(x,y) }
                }
                detectTapGestures(onLongPress={ shortcut(hit(it),true) },
                    onDoubleTap={ shortcut(hit(it),false) },onTap={latestSelect(hit(it))})
            }
            .pointerInput(key,album,busy,grid,multi,vm.project,swapping) {
                if(busy) return@pointerInput
                awaitEachGesture {
                    val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
                    val f=currentFrame()
                    val unit=f.unit
                    val x=f.worldX(down.position.x)
                    val y=f.worldY(down.position.y)
                    val layers = vm.draft!!.scene.nodes
                    val chosen = latestIds.singleOrNull()
                    val grip = if (!cropMode && !multi && chosen != null)
                        layers[chosen].grip(0,unit,18.dp.toPx())?.plus(Offset(f.left,f.top)) else null
                    val handle = grip != null && (grip-down.position).getDistance() <= 24.dp.toPx()
                    val id = if(handle) chosen!! else if(x in 0f..f.pages.toFloat() && y in 0f..f.ratio)
                        layers.indexOfLast { it.contains(x,y) } else -1
                    if(swapping) {
                        try {
                            do {
                                val event=awaitPointerEvent(PointerEventPass.Initial)
                                if(event.changes.size!=1) break
                                val pointer=event.changes.first()
                                val px=f.worldX(pointer.position.x)
                                val py=f.worldY(pointer.position.y)
                                val target=layers.indices.lastOrNull { i ->
                                    // Template photos are selected with their whole group, so "chosen" can be empty.
                                    i!=vm.selected && layers[i].kind==Kind.PHOTO && !layers[i].locked && layers[i].contains(px,py)
                                } ?: -1
                                if(target>=0 && target!=swapTarget) tick()
                                swapTarget=target
                                pointer.consume()
                                if(!pointer.pressed && pointer.previousPressed && target>=0) exchange(target)
                            } while(pointer.pressed)
                        } finally { swapTarget=-1 }
                        return@awaitEachGesture
                    }
                    suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.panCanvas(
                        initial:androidx.compose.ui.input.pointer.PointerEvent?=null
                    ) {
                        var pending=initial
                        var active=initial!=null
                        var peak=1
                        var moved=transforming
                        val origins=mutableMapOf(down.id to down.position)
                        do {
                            val e=pending ?: awaitPointerEvent(PointerEventPass.Initial)
                            pending=null
                            val fingers=e.changes.count { it.pressed }
                            peak=maxOf(peak,fingers)
                            for(change in e.changes) {
                                val origin=origins.getOrPut(change.id) { change.position }
                                if((change.position-origin).getDistance()>viewConfiguration.touchSlop) moved=true
                            }
                            if(e.changes.first().uptimeMillis-down.uptimeMillis>240L) moved=true
                            if(!active && (fingers>1 || (e.changes.first().position-down.position).getDistance()>viewConfiguration.touchSlop)) active=true
                            if(active) {
                                val center=e.calculateCentroid(useCurrent=false)
                                if(moved && center!=Offset.Unspecified && fingers>0) {
                                    val pan=e.calculatePan()
                                    camera=currentFrame().transform(center.x,center.y,pan.x,pan.y,e.calculateZoom())
                                }
                                e.changes.forEach { it.consume() }
                            }
                        } while(e.changes.any { it.pressed })
                        if(!moved && peak in 2..3) travel(peak==3)
                        else if(active) vm.page=currentFrame().let { it.page(it.w/2) }
                    }
                    if(id<0 || layers[id].locked) {panCanvas();return@awaitEachGesture}
                    val groupId=vm.draft!!.scene.nodes[id].group
                    val groupIds=if(id in latestIds) latestIds else if(groupId==0) setOf(id)
                        else vm.draft!!.scene.nodes.indices.filter { vm.draft!!.scene.nodes[it].group==groupId }.toSet()
                    if(groupIds.any { vm.draft!!.scene.nodes[it].locked }) {panCanvas();return@awaitEachGesture}
                    val inside = vm.selected == id && cropMode && (groupIds.size==1 || layers[id].isPhotoSlot)
                    // Keep the unsnapped position so small successive drags can escape a guide.
                    var raw = vm.draft!!.scene.nodes[id]
                    if (raw.locked || (raw.roll>0 && !inside && vm.draft!!.scene.nodes.any { it.roll==raw.roll && it.locked })) return@awaitEachGesture
                    val tolerance = 7.dp.toPx()/unit
                    val center = Offset(f.left+(raw.x+raw.w/2)*unit,f.top+(raw.y+raw.h/2)*unit)
                    var canDrop = !handle && !inside && raw.roll==0 && groupIds.size==1
                    var started = false
                    var snappedAngle:Float?=null
                    var lastTick=0L
                    try { do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if(!inside && event.changes.count { it.pressed }>1) {
                            guide=null;trash=0
                            panCanvas(event)
                            break
                        }
                        val finger = event.changes.firstOrNull { it.id==down.id } ?: break
                        if(started && !finger.pressed && !inside && !handle) {
                            vm.page=f.page(finger.position.x)
                        }
                        if(event.changes.size>1) { canDrop=false; trash=0 }
                        if(started && canDrop) {
                            val over = abs(finger.position.x-size.width/2)<62.dp.toPx() &&
                                finger.position.y in (size.height-52.dp.toPx())..size.height.toFloat()
                            trash=if(over) 2 else 1
                            if(over && !finger.pressed && finger.previousPressed && !finger.isConsumed) {
                                val current=vm.draft!!
                                vm.draft=current.copy(scene=removeUnused(current.scene,current.scene.withoutLayers(setOf(id)).copy(free=true)))
                                clear()
                                finger.consume()
                                break
                            }
                        }
                        if (!started && event.changes.size==1 &&
                            (finger.position-down.position).getDistance()<viewConfiguration.touchSlop) continue
                        val from = (if(started) finger.previousPosition else down.position)-center
                        val to = finger.position-center
                        val delta = if(handle) Offset.Zero else if(!started && event.changes.size==1)
                            finger.position-down.position else event.calculatePan()
                        val scale = if(handle) to.getDistance()/from.getDistance().coerceAtLeast(1f)
                            else event.calculateZoom()
                        val turn = when {
                            inside || (groupIds.size>1 && !raw.isPhotoSlot) || raw.roll!=0 -> 0f
                            handle -> Math.toDegrees(atan2(from.x*to.y-from.y*to.x,
                                from.x*to.x+from.y*to.y).toDouble()).toFloat()
                            else -> event.calculateRotation()
                        }
                        if (delta != Offset.Zero || scale != 1f || turn != 0f) {
                            if (!started) {
                                if(vm.selected!=id) {cropTarget=-1;panel=""}
                                vm.selected = id
                                extras=groupIds-id
                                vm.save()
                                transforming=true
                                started = true
                            }
                            val current = vm.draft!!
                            val nodes = current.scene.nodes.toMutableList()
                            val n = if (inside) nodes[id] else raw
                            val dx = delta.x/unit
                            val dy = delta.y/unit
                            nodes[id] = if (inside) n.copy(
                                zoom = (n.zoom*scale).coerceIn(1f,4f),
                                panX = (n.panX+2*dx/n.w).coerceIn(-1f,1f),
                                panY = (n.panY+2*dy/n.h).coerceIn(-1f,1f)
                            ) else {
                                val factor = scale.coerceIn(minOf(1f,.05f/minOf(n.w,n.h)),maxOf(1f,6f/maxOf(n.w,n.h)))
                                val w = n.w*factor
                                val h = n.h*factor
                                n.resized(w,h).copy(tilt=(n.tilt+turn)%360f).move(dx+(n.w-w)/2,dy+(n.h-h)/2,
                                    current.scene.pages,current.scene.format)
                            }
                            if (!inside) {
                                raw = nodes[id]
                                val angle=if(handle) magneticAngle(raw.tilt) else raw.tilt
                                val snapped=if(handle && angle%45f==0f) angle else null
                                if(handle) angleLabel="${angle.roundToInt()}°"
                                val match = current.scene.align(id,raw.copy(tilt=angle),(raw.x+raw.w/2).toInt().coerceIn(0,current.scene.pages-1),grid,tolerance)
                                val was=guide
                                val entering=if(handle) snapped!=null && snapped!=snappedAngle else
                                    (match.vertical!=null && match.vertical!=was?.vertical) ||
                                    (match.horizontal!=null && match.horizontal!=was?.horizontal) ||
                                    (match.gaps.isNotEmpty() && was?.gaps.isNullOrEmpty())
                                if(entering && finger.uptimeMillis-lastTick>90L) {tick();lastTick=finger.uptimeMillis}
                                snappedAngle=snapped
                                guide = match
                                nodes[id] = match.node
                            }
                            val updated = if(groupIds.size>1 && !inside) current.scene.transformSelection(groupIds,id,nodes[id]).nodes
                                else if (inside || n.roll == 0) nodes else
                                current.scene.nodes.transformRoll(id,nodes[id],current.scene.pages,current.scene.format.height)
                            vm.draft = current.copy(scene = current.scene.copy(nodes = updated))
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed }) } finally { transforming=false;guide=null;trash=0;angleLabel=null }
                }
            }) {
            val f=currentFrame()
            val unit=f.unit
            val start=f.first
            val count=f.last-start+1
            val canvas=drawContext.canvas.nativeCanvas
            canvas.save()
            canvas.translate(f.left+start*unit,f.top)
            val width=count*unit
            val height=unit*f.ratio
            // A soft edge, so that pages as gray as the workspace can still be told apart.
            for(i in 1..3) {
                val d=i.dp.toPx()
                drawRect(Color.Black.copy(alpha=.07f),Offset(-d,-d/2),Size(width+2*d,height+2*d))
            }
            canvas.clipRect(0f,0f,width,height)
            repeat(count) { offset ->
                canvas.save()
                canvas.translate(offset*unit,0f)
                drawVideoPage(canvas,unit,scene,start+offset,videoPosters[start+offset],preview)
                canvas.restore()
            }
            fun vertical(x: Float,color: Color,stroke: Float) = drawLine(color,Offset(x,0f),Offset(x,height),stroke)
            fun horizontal(y: Float,color: Color,stroke: Float) = drawLine(color,Offset(0f,y),Offset(width,y),stroke)
            for(cut in 1 until count) {
                vertical(cut*unit,Color.Black.copy(alpha=.45f),2.dp.toPx())
                vertical(cut*unit,Color.White.copy(alpha=.85f),1.dp.toPx())
            }
            for (i in 1 until grid) {
                val x=unit*i/grid
                val y=height*i/grid
                repeat(count) { vertical(x+it*unit,Color.Black.copy(alpha=.28f),2.dp.toPx()) }
                horizontal(y,Color.Black.copy(alpha=.28f),2.dp.toPx())
                repeat(count) { vertical(x+it*unit,Color.White.copy(alpha=.8f),1.dp.toPx()) }
                horizontal(y,Color.White.copy(alpha=.8f),1.dp.toPx())
            }
            if(scene.mode==ProjectMode.STORY && ui.storyGuides) {
                for(boundary in listOf(.14f,.80f)) {
                    horizontal(height*boundary,Color.Black.copy(alpha=.6f),3.dp.toPx())
                    horizontal(height*boundary,Mark,1.dp.toPx())
                }
            }
            guide?.vertical?.let { vertical((it-start)*unit,Color(0xffed247a),2.dp.toPx()) }
            guide?.horizontal?.let { horizontal(it*unit,Color(0xffed247a),2.dp.toPx()) }
            guide?.gaps?.forEach { gap ->
                fun pos(t:Float)=if(gap.vertical) Offset((gap.cross-start)*unit,t*unit) else Offset((t-start)*unit,gap.cross*unit)
                val mark=if(gap.vertical) Offset(4.dp.toPx(),0f) else Offset(0f,4.dp.toPx())
                val ink=Color(0xffed247a)
                drawLine(ink,pos(gap.start),pos(gap.end),2.dp.toPx())
                for(t in listOf(gap.start,gap.end)) drawLine(ink,pos(t)-mark,pos(t)+mark,2.dp.toPx())
            }
            scene.nodes.getOrNull(swapTarget)?.let { target ->
                canvas.save()
                canvas.rotate(target.tilt,(target.x-start+target.w/2)*unit,(target.y+target.h/2)*unit)
                drawRect(Mark.copy(alpha=.35f),Offset((target.x-start)*unit,target.y*unit),Size(target.w*unit,target.h*unit))
                canvas.restore()
            }
            for (i in ids) scene.nodes.getOrNull(i)?.takeIf { (start until start+count).any(it::visible) }?.let { n ->
                val c = drawContext.canvas.nativeCanvas
                c.save()
                c.clipRect(0f,0f,width,height)
                c.rotate(n.tilt,(n.x-start+n.w/2)*unit,(n.y+n.h/2)*unit)
                drawRect(if (n.locked) Color(0xffffb000) else Color(0xff00bfa5),Offset((n.x-start)*unit,n.y*unit),
                    Size(n.w*unit,n.h*unit),style = Stroke(2.dp.toPx()))
                c.restore()
                if (ids.size==1 && !crop && !multi) {
                    n.grip(start,unit,18.dp.toPx())?.let { pos ->
                        drawCircle(Color(0xff191a1d),16.dp.toPx(),pos)
                        drawCircle(Mark,14.dp.toPx(),pos)
                        val d=6.dp.toPx()
                        fun line(a:Float,b:Float,x:Float,y:Float) = drawLine(Color.Black,
                            pos+Offset(a*d,b*d),pos+Offset(x*d,y*d),2.dp.toPx())
                        line(-1f,1f,1f,-1f)
                        line(0f,-1f,1f,-1f); line(1f,-1f,1f,0f)
                        line(-1f,0f,-1f,1f); line(-1f,1f,0f,1f)
                    }
                }
            }
            canvas.restore()
        }
        stripDrag?.let { (photo,position) ->
            val p=position-canvasOrigin
            Image(album.images[photo.id].asImageBitmap(),null,Modifier.align(Alignment.TopStart)
                .offset { IntOffset(p.x.roundToInt()-44.dp.roundToPx(),p.y.roundToInt()-44.dp.roundToPx()) }
                .size(88.dp).border(2.dp,Mark),contentScale=androidx.compose.ui.layout.ContentScale.Crop)
        }
        angleLabel?.let { label ->
            Surface(Modifier.align(Alignment.TopCenter),shape=CircleShape,color=Mark) {
                Text(label,Modifier.padding(horizontal=16.dp,vertical=6.dp),color=Color.Black)
            }
        }
        if(trash>0) Surface(modifier=Modifier.align(Alignment.BottomCenter)
            .size(124.dp,48.dp),shape=CircleShape,color=if(trash==2) Color(0xffbb2340) else skin.panel) {
            Box(contentAlignment=Alignment.Center) { Text(if(trash==2) stringResource(R.string.release_to_delete) else stringResource(R.string.delete),color=if(trash==2) Color.White else skin.ink,fontSize=12.sp) }
        }
    }
}

private fun Node.grip(page:Int, width:Float, inset:Float): Offset? {
    if (hidden || locked || roll != 0 || min(w,h)*width < inset*3) return null
    val a = tilt*PI/180
    val dx = w*width/2-inset
    val dy = h*width/2-inset
    return Offset((x-page+w/2)*width+(dx*cos(a)-dy*sin(a)).toFloat(),
        (y+h/2)*width+(dx*sin(a)+dy*cos(a)).toFloat())
}
