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
        if (n.photo.foci.isEmpty()) return@mapIndexed n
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
            for (f in n.photo.foci) {
                val u = f.x*iw-ex+ex*pan
                val v = f.y*ih-ey+ey*pan
                val weight = if (f.face) 1.0 else .10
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
