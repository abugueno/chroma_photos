package dev.chroma.smoke

import kotlin.math.*

data class Region(val l:Float,val t:Float,val w:Float,val h:Float)
data class Reference(val regions:List<Region>,val palette:List<Int>,val ratio:Float,val inset:Region?=null)

// Split on sustained edges, not on short high-contrast details inside a photograph.
fun analyzeReference(pixels:IntArray,w:Int,h:Int):Reference {
    require(w*h==pixels.size && w>0 && h>0)
    fun diff(a:Int,b:Int)=abs((a shr 16 and 255)-(b shr 16 and 255))+
        abs((a shr 8 and 255)-(b shr 8 and 255))+abs((a and 255)-(b and 255))
    val colors=pixels.asSequence().map { it or 0xff000000.toInt() and 0xffe0e0e0.toInt() or 0x101010 }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
    val palette=mutableListOf<Int>()
    for((c,_) in colors) {
        if(palette.all { diff(it,c)>105 }) palette+=c
        if(palette.size==5) break
    }
    val regions=mutableListOf<Region>()
    fun split(x:Int,y:Int,r:Int,b:Int,depth:Int) {
        var best=.58f
        var cut=0
        var vertical=false
        if(depth<3) for(v in listOf(true,false)) {
            val lo=if(v) x else y
            val hi=if(v) r else b
            val inset=max(4,(hi-lo)/6)
            val span=if(v) b-y else r-x
            for(i in lo+inset..hi-inset) {
                var votes=0f
                for(j in 0 until span) {
                    val k=if(v) (y+j)*w+i else i*w+x+j
                    val stride=if(v) 1 else w
                    val edge=diff(pixels[k-stride],pixels[k])
                    val noise=diff(pixels[k-2*stride],pixels[k-stride])+diff(pixels[k],pixels[k+stride])
                    if(edge>50 && edge>noise*.75f) votes+=min(1f,edge/95f)
                }
                val score=votes/span-.08f*abs((i-lo).toFloat()/(hi-lo)-.5f)
                if(score>best) { best=score;cut=i;vertical=v }
            }
        }
        when {
            cut==0 -> regions+=Region(x.toFloat()/w,y.toFloat()/h,(r-x).toFloat()/w,(b-y).toFloat()/h)
            vertical -> {split(x,y,cut,b,depth+1);split(cut,y,r,b,depth+1)}
            else -> {split(x,y,r,cut,depth+1);split(x,cut,r,b,depth+1)}
        }
    }
    split(0,0,w,h,0)
    // Only infer a floating frame if all four sides are present away from the perimeter.
    fun inset():Region? {
        if(w<24 || h<24 || regions.size>2) return null
        fun edge(x:Int,y:Int,stride:Int):Boolean {
            val k=y*w+x
            return diff(pixels[k],pixels[k-stride])>75
        }
        fun peaks(vertical:Boolean):List<Int> {
            val length=if(vertical) w else h
            val span=if(vertical) h else w
            return (max(2,length/20) until length-max(2,length/20)).map { i ->
                i to (1 until span).count { j -> if(vertical) edge(i,j,1) else edge(j,i,w) }
            }.filter { it.second>span*.16f }.sortedByDescending { it.second }.take(8).map { it.first }.sorted()
        }
        val xs=peaks(true)
        val ys=peaks(false)
        var best=.77f
        var result:Region?=null
        for(l in xs) for(r in xs) if(r-l>=w*.18f) for(t in ys) for(b in ys) if(b-t>=h*.18f) {
            val area=(r-l)*(b-t).toFloat()/(w*h)
            if(area !in .06f.. .60f) continue
            val score=minOf((t until b).count {edge(l,it,1)},(t until b).count {edge(r,it,1)}).toFloat()/(b-t)
            if(score<.72f) continue
            val other=minOf((l until r).count {edge(it,t,w)},(l until r).count {edge(it,b,w)}).toFloat()/(r-l)
            if(other<.72f) continue
            val rank=(score+other)*.5f+area*.05f
            if(rank>best) {
                best=rank
                result=Region(l.toFloat()/w,t.toFloat()/h,(r-l).toFloat()/w,(b-t).toFloat()/h)
            }
        }
        return result
    }
    return Reference(regions,palette,w.toFloat()/h,inset())
}

fun Reference.compose(photos:List<Photo>,format:Format,pages:Int,variant:Int):Scene {
    val slots=regions.sortedByDescending { it.w*it.h }.toMutableList()
    val size=photos.size-if(inset==null) 0 else 1
    val target=if(variant==0) maxOf(slots.size,size) else maxOf(size,slots.size,if(inset==null) 3 else 1)
    while(slots.size<target) {
        val box=slots.maxBy { it.w*it.h }
        slots.remove(box)
        val fraction=if(variant==1) .62f else .5f
        if(box.w*ratio>box.h) {
            slots+=box.copy(w=box.w*fraction)
            slots+=box.copy(l=box.l+box.w*fraction,w=box.w*(1-fraction))
        } else {
            slots+=box.copy(h=box.h*fraction)
            slots+=box.copy(t=box.t+box.h*fraction,h=box.h*(1-fraction))
        }
    }
    // Repack extreme strips using their relative areas and reading order.
    // Narrow portrait references otherwise become very shallow bands across several pages.
    val outputRatio=pages/format.height
    val needsReflow=slots.any { it.w*outputRatio/it.h !in .27f..3.25f }
    if(needsReflow && slots.size>1) {
        fun pack(items:List<Region>,box:Region):List<Region> {
            if(items.size==1) return listOf(box)
            val vertical=box.w*outputRatio>=box.h
            val centers=items.map { if(vertical) it.l+it.w/2 else it.t+it.h/2 }
            val sorted=if(centers.max()-centers.min()<.12f) items.sortedBy { it.t+it.l*.1f }
                else items.sortedBy { if(vertical) it.l+it.w/2 else it.t+it.h/2 }
            val total=sorted.sumOf { (it.w*it.h).toDouble() }
            val n=(1 until items.size).minBy { end ->
                abs(sorted.take(end).sumOf { (it.w*it.h).toDouble() }/total-.5)
            }
            val f=(sorted.take(n).sumOf { (it.w*it.h).toDouble() }/total).toFloat().coerceIn(.30f,.70f)
            val a=if(vertical) box.copy(w=box.w*f) else box.copy(h=box.h*f)
            val b=if(vertical) box.copy(l=box.l+a.w,w=box.w-a.w) else box.copy(t=box.t+a.h,h=box.h-a.h)
            return pack(sorted.take(n),a)+pack(sorted.drop(n),b)
        }
        val packed=pack(slots,Region(0f,0f,1f,1f))
        slots.clear();slots.addAll(packed)
    }
    inset?.let { slots+=it }
    val pool=photos.toMutableList()
    val nodes=slots.sortedByDescending { if(it===inset) -1f else it.w*it.h }.mapIndexed { i,s ->
        if(pool.isEmpty()) pool.addAll(photos)
        val w=s.w*pages
        val h=s.h*format.height
        val photo=pool.minBy { abs(ln(it.aspect*h/w)) }
        pool.remove(photo)
        val x=(if(variant==1) 1-s.l-s.w else s.l)*pages
        val margin=min(w,h)*listOf(.006f,.062f,.032f)[variant]
        val over=if(variant==2 && i>0) min(w,h)*.07f else 0f
        Node(photo,x.coerceAtLeast(0f)+margin-over,s.t*format.height+margin-over,w-2*margin+2*over,h-2*margin+2*over,
            frame=if(variant==2 && i>0) Frame.PRINT else Frame.NONE,
            finish=if(variant==2) Finish(shadow=.64f) else Finish(),
            tilt=if(variant==2 && i>0) if(i%2==0) 4f else -4f else 0f)
    }
    return Scene(pages,palette[variant%palette.size],nodes,variant,format,free=true).protectSubjects().first
}
