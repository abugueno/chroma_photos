package dev.chroma.smoke

import kotlin.math.*

data class Focus(val x: Float,val y: Float,val rx: Float=.045f,val ry: Float=.045f,val face: Boolean=false)

fun Node.snapped(pages: Int,height: Float,tolerance: Float): Node {
    val a = tilt*PI/180
    val halfW = ((abs(cos(a))*w+abs(sin(a))*h)/2).toFloat()
    val halfH = ((abs(sin(a))*w+abs(cos(a))*h)/2).toFloat()
    fun nearest(left: Float,right: Float,targets: List<Float>): Float {
        var best = Float.POSITIVE_INFINITY
        for (edge in targets) for (d in listOf(edge-left,edge-right)) if (abs(d)<abs(best)) best=d
        return if (abs(best)<=tolerance) best else 0f
    }
    val extraX = halfW-w/2
    val extraY = halfH-h/2
    return copy(x=x+nearest(x-extraX,x+w+extraX,(0..pages).map { it.toFloat() }),
        y=y+nearest(y-extraY,y+h+extraY,listOf(0f,height)))
}

// Evaluate the same aperture and cover scale as the renderer for generated (unrotated) images.
data class Window(val left: Float,val top: Float,val width: Float,val height: Float)
fun aperture(frame: Frame,w: Float,h: Float): Window {
    val e = min(w,h)
    val x = e*when(frame) {
        Frame.CRT -> .065f
        Frame.VHS -> .027f
        Frame.PRINT -> .064f
        Frame.FILM -> .029f
        else -> 0f
    }
    val y = when(frame) { Frame.CRT -> e*.105f; Frame.FILM -> e*.135f; else -> x }
    return Window(x,y,w-2*x,h-2*y-if(frame==Frame.PRINT) e*.12f else 0f)
}

fun Scene.protectSubjects(): Pair<Scene,Double> {
    var loss = 0.0
    val adjusted = nodes.mapIndexed { index,n ->
        if (n.locked) return@mapIndexed n
        val points = n.manual?.let { listOf(it) } ?: n.photo.foci
        if (points.isEmpty()) return@mapIndexed n
        val box = aperture(n.frame,n.w,n.h)
        val ih = max(box.height,box.width/n.photo.aspect)
        val iw = ih*n.photo.aspect
        val ex = (iw-box.width)/2
        val ey = (ih-box.height)/2
        val angle = n.tilt*PI/180
        val ca = cos(angle).toFloat()
        val sa = sin(angle).toFloat()
        var best = Double.POSITIVE_INFINITY
        var chosen = n
        for (step in -8..8) {
            val pan = step/8f
            var cost = abs(pan)*.015
            for (f in points) {
                val u = f.x*iw-ex+ex*pan
                val v = f.y*ih-ey+ey*pan
                val weight = if (n.manual != null) 2.0 else if (f.face) 1.0 else .10
                val centerX = n.x+n.w/2+ca*(box.left+u-n.w/2)-sa*(box.top+v-n.h/2)
                val seam = round(centerX)
                val radius = abs(ca)*f.rx*iw+abs(sa)*f.ry*ih
                if (seam>0 && seam<pages && abs(centerX-seam)<radius+.02f) cost+=weight*4
                var missed = 0
                for (i in -1..1) for (j in -1..1) {
                    val px = u+i*f.rx*iw
                    val py = v+j*f.ry*ih
                    val dx = box.left+px-n.w/2
                    val dy = box.top+py-n.h/2
                    val x = n.x+n.w/2+ca*dx-sa*dy
                    val y = n.y+n.h/2+sa*dx+ca*dy
                    if (px !in 0f..box.width || py !in 0f..box.height ||
                        x !in 0f..pages.toFloat() || y !in 0f..format.height ||
                        (index+1 until nodes.size).any { nodes[it].contains(x,y) }) missed++
                    if (round(x)>0 && round(x)<pages && abs(x-round(x))<.035f) cost+=weight*.48
                }
                cost += weight*(missed*1.6 + abs(u/box.width-.5f)+abs(v/box.height-.5f))
            }
            if (cost < best) {
                best = cost
                chosen = n.copy(panX=if(ex>.00001f) pan else 0f,panY=if(ey>.00001f) pan else 0f)
            }
        }
        loss += best
        chosen
    }
    return copy(nodes=adjusted) to loss
}

fun magneticAngle(angle:Float):Float {
    val step=round(angle/45f)*45f
    return if(abs(angle-step)<=3f) step else angle
}

data class Gap(val start:Float,val end:Float,val cross:Float,val vertical:Boolean)
data class SnapResult(val node: Node, val vertical: Float? = null, val horizontal: Float? = null,
                      val gaps:List<Gap> = emptyList())

private fun Node.extents(): Pair<Float,Float> {
    val angle = tilt*PI/180
    val c = abs(cos(angle)).toFloat()
    val s = abs(sin(angle)).toFloat()
    return (w*c+h*s)/2 to (h*c+w*s)/2
}

fun Scene.align(index: Int, raw: Node, page: Int, divisions: Int, tolerance: Float): SnapResult {
    val (a,b) = raw.extents()
    val midX=raw.x+raw.w/2
    val midY=raw.y+raw.h/2
    var left=Float.NEGATIVE_INFINITY
    var right=Float.POSITIVE_INFINITY
    var top=Float.NEGATIVE_INFINITY
    var bottom=Float.POSITIVE_INFINITY
    val xs = (0..pages).map { it.toFloat() }.toMutableList()
    val ys = mutableListOf(0f,format.height)
    for (i in 1 until divisions) {
        xs += page+i.toFloat()/divisions
        ys += format.height*i/divisions
    }
    xs += page+.5f
    ys += format.height/2
    for ((i,n) in nodes.withIndex()) {
        if (i==index || n.hidden || !n.visible(page) || (raw.roll>0 && raw.roll==n.roll)) continue
        val (nx,ny) = n.extents()
        val cx=n.x+n.w/2
        val cy=n.y+n.h/2
        xs.addAll(listOf(cx-nx,cx,cx+nx))
        ys.addAll(listOf(cy-ny,cy,cy+ny))
        if(abs(cy-midY)<ny) {
            if(cx+nx<midX-a) left=max(left,cx+nx)
            if(cx-nx>midX+a) right=min(right,cx-nx)
        }
        if(abs(cx-midX)<nx) {
            if(cy+ny<midY-b) top=max(top,cy+ny)
            if(cy-ny>midY+b) bottom=min(bottom,cy-ny)
        }
    }
    fun match(center: Float, radius: Float, targets: List<Float>): Pair<Float,Float?> {
        var offset = 0f
        var line: Float? = null
        for (target in targets) for (value in listOf(center-radius,center+radius,center)) {
            val delta = target-value
            if (abs(delta)<=tolerance && (line==null || abs(delta)<abs(offset))) {
                offset=delta
                line=target
            }
        }
        return offset to line
    }
    val (dx,v)=match(midX,a,xs)
    val (dy,h)=match(midY,b,ys)
    val equalX=(left+right)/2
    val equalY=(top+bottom)/2
    val useX=abs(equalX-midX)<=tolerance && (v==null || abs(equalX-midX)<=abs(dx))
    val useY=abs(equalY-midY)<=tolerance && (h==null || abs(equalY-midY)<=abs(dy))
    val x=if(useX) equalX else midX+dx
    val y=if(useY) equalY else midY+dy
    val gaps=buildList {
        if(useX) {add(Gap(left,x-a,y,false));add(Gap(x+a,right,y,false))}
        if(useY) {add(Gap(top,y-b,x,true));add(Gap(y+b,bottom,x,true))}
    }
    return SnapResult(raw.copy(x=x-raw.w/2,y=y-raw.h/2),if(useX) null else v,if(useY) null else h,gaps)
}

fun Node.withImage(source: Node) = copy(photo=source.photo,finish=finish.copy(exposure=source.finish.exposure,contrast=source.finish.contrast,warmth=source.finish.warmth),look=source.look,strength=source.strength,
    grain=source.grain,vignette=source.vignette,leak=source.leak,manual=source.manual,
    turns=source.turns,zoom=source.zoom,panX=source.panX,panY=source.panY)

fun Node.focusAt(point: Focus): Node {
    val box = aperture(frame,w,h)
    val odd = turns%2!=0
    val ratio = if (odd) 1/photo.aspect else photo.aspect
    val height = max(box.height,box.width/ratio)*zoom
    val width = height*ratio
    val (u,v) = when(turns%4) {
        1 -> 1-point.y to point.x
        2 -> 1-point.x to 1-point.y
        3 -> point.y to 1-point.x
        else -> point.x to point.y
    }
    fun pan(value: Float,total: Float,window: Float) =
        if (total-window<.00001f) 0f else ((1-2*value)*total/(total-window)).coerceIn(-1f,1f)
    return copy(manual=point,panX=pan(u,width,box.width),panY=pan(v,height,box.height))
}

fun Scene.swap(a: Int,b: Int): Scene {
    if (a==b || nodes[a].locked || nodes[b].locked) return this
    val changed = nodes.toMutableList()
    for ((i,j) in listOf(a to b,b to a)) {
        val n = nodes[i].withImage(nodes[j])
        changed[i] = n.manual?.let { n.focusAt(it) } ?: n
    }
    return copy(nodes=changed)
}

fun Scene.varyUnlocked(round: Int): Scene {
    val free = nodes.indices.filter { !nodes[it].locked }
    if (free.size<2) return this
    val source = free.map { nodes[it] }
    return (1 until free.size).map { step ->
        val changed = nodes.toMutableList()
        free.forEachIndexed { k,i ->
            changed[i]=nodes[i].withImage(source[(k+step)%free.size]).copy(zoom=1f,turns=0,panX=0f,panY=0f)
        }
        copy(nodes=changed,seed=round).protectSubjects()
    }.minBy { (s,cost) -> ranker.cost(s)+cost }.first
}
