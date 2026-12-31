package dev.chroma.smoke

import androidx.annotation.StringRes
import java.io.Serializable
import kotlin.math.*
import kotlin.random.Random

enum class Format(val label: String, val widthPx: Int, val heightPx: Int) {
    PORTRAIT("4:5", 1080, 1350),
    SQUARE("1:1", 1080, 1080),
    PHOTO("3:4", 1080, 1440),
    STORY("9:16", 1080, 1920),
    LANDSCAPE("4:3", 1440, 1080),
    WIDE("16:9", 1920, 1080);

    val height get() = heightPx.toFloat() / widthPx
}
data class Photo(val id: Int, val aspect: Float, val color: Int, val light: Double = .5, val contrast: Double = .2, val saturation: Double = .3, val foci: List<Focus> = emptyList()) : Serializable
data class Direction(val background: Int, val margin: Float, val gap: Float)
enum class Frame { NONE, PRINT, FILM, CRT, VHS }
enum class Look(@param:StringRes val label: Int) {
    ORIGINAL(R.string.look_original), WARM(R.string.look_warm), COOL(R.string.look_cool), CINEMA(R.string.look_cinema), FADED(R.string.look_faded), MONO(R.string.look_mono)
}
data class Finish(val exposure:Float=0f,val contrast:Float=0f,val warmth:Float=0f,
    val shadow:Float=0f,val border:Float=0f,val radius:Float=0f,val borderColor:Int=-1) : Serializable
data class Node(val photo: Photo, val x: Float, val y: Float, val w: Float, val h: Float, val zoom: Float = 1f, val turns: Int = 0, val frame: Frame = Frame.NONE, val panX: Float = 0f, val panY: Float = 0f,
    val tilt: Float = 0f, val roll: Int = 0, val number: Int = 0,
    val look: Look = Look.ORIGINAL, val strength: Float = 1f, val grain: Float = 0f,
    val vignette: Float = 0f, val leak: Float = 0f,
    val locked: Boolean = false, val manual: Focus? = null,
    val kind: Kind = Kind.PHOTO, val text: String = "", val ink: Int = 0xff19191b.toInt(),
    val cut: Cut = Cut.RECT, val opacity: Float = 1f, val hidden: Boolean = false,
    val group: Int = 0, val font: Int = 0, val contour: List<Vertex> = emptyList(),
    val finish:Finish=Finish(),val typeKey:String="",val clipMin:Float=-100f,val clipMax:Float=100f) : Serializable {
    // Proportion of the picture as displayed, after quarter turns.
    val imageAspect get() = if (turns%2 != 0) 1/photo.aspect else photo.aspect
    // Clip limits are measured from x, so they have to follow the width. ±100 means unclipped.
    fun resized(width: Float, height: Float = h): Node {
        val scale = width/w
        return copy(w=width,h=height,clipMin=if(clipMin>-100f) clipMin*scale else clipMin,
            clipMax=if(clipMax<100f) clipMax*scale else clipMax)
    }
    fun contains(px: Float, py: Float): Boolean {
        if(hidden || px<x+clipMin || px>x+clipMax) return false
        val a = tilt * PI / 180
        val dx = px-x-w/2
        val dy = py-y-h/2
        return abs(dx*cos(a)+dy*sin(a)) <= w/2+1e-6f && abs(dy*cos(a)-dx*sin(a)) <= h/2+1e-6f
    }
    // The margin is for shadows and frame edges, which are drawn a little outside the layer.
    fun visible(page: Int,margin: Float = 0f): Boolean {
        if(x+clipMin>=page+1 || x+clipMax<=page) return false
        // How much wider (or narrower, when negative) the tilted layer is on each side. Exactly 0 without tilt.
        val a = tilt * PI / 180
        val extra = (abs(cos(a))-1)*w/2 + abs(sin(a))*h/2
        return x-extra-margin < page+1 && x+w+extra+margin > page
    }
    fun move(dx: Float, dy: Float, pages: Int, format: Format) = copy(
        x = (x + dx).coerceIn(-w * .85f, pages - w * .15f),
        y = (y + dy).coerceIn(-h * .85f, format.height - h * .15f)
    )
}

/** Limits for restored layers, wider than what the editor makes. A thinner or farther layer is lost in float rounding. */
internal fun Node.inRange() = min(w,h)>=1e-5f && max(w,h)<=64f && abs(x)<=100f && abs(y)<=100f && abs(tilt)<=1e5f &&
    zoom in .1f..16f && abs(panX)<=1f && abs(panY)<=1f && abs(clipMin)<=1000f && abs(clipMax)<=1000f &&
    listOf(strength,grain,vignette,leak,opacity,finish.shadow,finish.border,finish.radius).all { it in 0f..1f } &&
    listOf(finish.exposure,finish.contrast,finish.warmth).all { it in -1f..1f } &&
    (manual==null || abs(manual.x)<=100f && abs(manual.y)<=100f)

enum class ProjectMode { CAROUSEL, STORY }

data class Scene(val pages: Int, val background: Int, val nodes: List<Node>, val seed: Int, val format: Format, val collage: Boolean = false, val strip: Boolean = false, val free: Boolean = false,
    val backgrounds: Map<Int,Int> = emptyMap(), val mode:ProjectMode=ProjectMode.CAROUSEL, val videos:Map<Int,VideoClip> = emptyMap()) {
    // Preserve horizontal seams, ordering and manual offsets. Rendering crops to fit.
    fun reframe(target: Format): Scene {
        if(mode==ProjectMode.STORY && target!=Format.STORY) return this
        val scale = target.height / format.height
        return copy(format = target, nodes = nodes.map { it.copy(y = it.y * scale, h = it.h * scale) })
    }
}

internal fun Scene.exportPages(pageIndex:Int?):IntProgression {
    if(pageIndex==null) return pages-1 downTo 0
    require(pageIndex in 0 until pages)
    return pageIndex..pageIndex
}

fun interface PhotoIntelligence<T> { fun analyze(id: Int, input: T): Photo }
fun interface ArtDirection { fun choose(photos: List<Photo>, style: Int): Direction }
fun interface LayoutIntelligence { fun generate(photos: List<Photo>, pages: Int, art: Direction, seed: Int, format: Format): Scene }
fun interface CreativeRanking { fun cost(scene: Scene): Double }

val director = ArtDirection { photos, style ->
    when (style) {
        0 -> Direction(0xfff6f1e7.toInt(), .055f, .022f)
        1 -> Direction(0xff18191b.toInt(), .025f, .009f)
        else -> Direction(photos.first().color, .10f, .035f)
    }
}

val layout = LayoutIntelligence { photos, pages, art, seed, format ->
    require(photos.isNotEmpty() && pages > 0)
    val random = Random(seed)
    val inputs = photos.shuffled(random)
    val groups = min(pages, inputs.size)
    val counts = IntArray(groups) { 1 }
    repeat(inputs.size - groups) {
        val i = counts.indices.minBy { counts[it] + random.nextFloat() * 2.4f }
        counts[i]++
    }
    val nodes = mutableListOf<Node>()
    fun split(start: Int, n: Int, x: Float, y: Float, w: Float, h: Float) {
        if (n == 1) {
            nodes += Node(inputs[start], x, y, w, h)
            return
        }
        val left = n / 2
        val ratio = (left.toFloat() / n + random.nextFloat() * .2f - .1f).coerceIn(.30f,.65f)
        val g = art.gap
        if (w > h * (.65f + random.nextFloat() * .65f)) {
            val a = (w - g) * ratio
            split(start, left, x, y, a, h)
            split(start + left, n - left, x + a + g, y, w - a - g, h)
        } else {
            val a = (h - g) * ratio
            split(start, left, x, y, w, a)
            split(start + left, n - left, x, y + a + g, w, h - a - g)
        }
    }
    var cursor = 0
    val m = art.margin
    // Reserve a shared spread. Keep the hero as one global node across the seam.
    val spread = if (pages >= 2 && photos.size >= pages) random.nextInt(pages - 1) else -1
    for (i in counts.indices) {
        if (spread >= 0 && i == spread + 1) continue
        if (i == spread) {
            val n = counts[i] + counts[i + 1]
            val gap = art.gap
            val seam = i + 1f
            val h = format.height - 2*m
            val right = .25f + random.nextFloat() * .16f
            val left = if (n == 2) 1f - m else .32f + random.nextFloat() * .25f
            val before = (n - 1) / 2
            if (before > 0) split(cursor, before, i + m, m, 1 - m - left - gap, h)
            split(cursor + before, 1, seam - left, m, left + right, h)
            split(cursor + before + 1, n - before - 1, seam + right + gap,
                m, 1 - m - right - gap, h)
            cursor += n
            continue
        }
        val start = i * pages / groups
        val end = (i + 1) * pages / groups
        split(cursor, counts[i], start + m, m, end - start - 2*m, format.height - 2*m)
        cursor += counts[i]
    }
    Scene(pages, art.background, nodes, seed, format)
}

val ranker = CreativeRanking { scene ->
    val crop = scene.nodes.sumOf { abs(ln((it.w / it.h / it.imageAspect).toDouble())) }
    val jumps = scene.nodes.zipWithNext().sumOf { (a,b) ->
        listOf(0,8,16).sumOf { abs((a.photo.color shr it and 255) - (b.photo.color shr it and 255)) }
    }
    crop + jumps / 1800.0
}

fun propose(photos: List<Photo>, pages: Int, style: Int, seed: Int, format: Format = Format.PORTRAIT, collage: Boolean = false, strip: Boolean = false): Scene {
    val art = director.choose(photos, style)
    return (0..11).map {
        val key = seed * 12 + it
        if (strip && photos.size >= 3) filmSpread(photos,pages,art,key,format)
        else if (collage && photos.size > 1) layered(photos,pages,art,key,format)
        else layout.generate(photos,pages,art,key,format)
    }.map { it.protectSubjects() }.minBy { (scene,loss) -> ranker.cost(scene)+loss }.first
}

// Backgrounds partition the full spread. Foreground prints occupy independent slots.
fun layered(photos: List<Photo>, pages: Int, art: Direction, seed: Int, format: Format): Scene {
    val rng = Random(seed)
    val order = photos.shuffled(rng)
    val height = format.height
    val bases = min(max(1,pages-1),max(1,photos.size/3))
    val layers = MutableList(bases) { i ->
        val start = i*pages/bases
        Node(order[i],start.toFloat(),0f,((i+1)*pages/bases-start).toFloat(),height)
    }
    val count = order.size - bases
    val active = min(pages,count)
    val offset = rng.nextInt(pages)
    val margin = art.margin * .45f
    for (i in 0 until active) {
        val page = (i+offset)%pages
        val start = i*count/active
        val n = (i+1)*count/active-start
        val mirror = rng.nextBoolean()
        val top = rng.nextBoolean()
        for (j in 0 until n) {
            val print = j == 0
            val cols = if (n <= 3) 2 else ceil(sqrt(n.toFloat())).toInt()
            val rows = (n+cols-1)/cols
            val w = if (n<=3) (if (print) .41f else .51f) else .91f/cols
            val h = height * if (n<=3) (if (print) .62f else .29f) else .82f/rows
            val x = if (n<=3) (if (print) margin else .47f) else .035f+j%cols*.94f/cols
            val y = height * if (n<=3) (if (print) .21f else if (j==1) .65f else .30f)
                else .09f+j/cols*.85f/rows
            layers += Node(order[bases+start+j], page + (if (mirror) 1-w-x else x),
                if (top) height-y-h else y,w,h,frame=if (print) Frame.PRINT else Frame.FILM,
                tilt = if (print) (rng.nextInt(3,8) * (if (mirror) 1f else -1f)) else 0f)
        }
    }
    return Scene(pages,art.background,layers,seed,format,true)
}

fun filmSpread(photos: List<Photo>, pages: Int, art: Direction, seed: Int, format: Format): Scene {
    val rng = Random(seed)
    val order = photos.shuffled(rng)
    val h = format.height
    val prints = if (photos.size >= 4) 1 else 0
    val bases = min(max(1,pages-1),max(1,(photos.size-prints)/3))
    val layers = MutableList(bases) { i ->
        val start = i*pages/bases
        Node(order[i],start.toFloat(),0f,((i+1)*pages/bases-start).toFloat(),h)
    }
    val count = photos.size-bases-prints
    val rows = (count+4*pages-1)/(4*pages)
    val top = rng.nextBoolean()
    if (prints == 1) {
        layers += Node(order[bases],.07f, h*(if (top) .46f else .065f),.39f,h*.46f,
            frame=Frame.PRINT,tilt=if (rng.nextBoolean()) 5f else -5f)
    }
    for (row in 0 until rows) {
        val start = row*count/rows
        val n = (row+1)*count/rows-start
        val width = min((pages-.08f)/n, .72f)
        val height = min(h*.36f/rows,width*.96f)
        val left = min(.52f,(pages-width*n)/2)
        val y = if (top) h*.055f+row*height else h*.945f-(rows-row)*height
        repeat(n) { j ->
            layers += Node(order[bases+prints+start+j],left+j*width,y,width,height,
                frame=Frame.FILM,roll=row+1,number=start+j+1)
        }
    }
    return Scene(pages,art.background,layers,seed,format,true,true)
}

// A strip moves and scales together, but each aperture has its own crop.
fun List<Node>.transformRoll(id: Int, target: Node, pages: Int, height: Float): List<Node> {
    val anchor = this[id]
    require(anchor.roll > 0)
    val group = filter { it.roll == anchor.roll }
    val scale = target.w/anchor.w
    val left = group.minOf { it.x }
    val right = group.maxOf { it.x+it.w }
    val minX = (anchor.x-left)*scale
    val maxX = pages-(right-anchor.x)*scale
    if (minX > maxX || target.h > height) return this
    val x = target.x.coerceIn(minX,maxX)
    val y = target.y.coerceIn(0f,height-target.h)
    return map { if (it.roll != anchor.roll) it else
        it.resized(target.w,target.h).copy(x=x+(it.x-anchor.x)*scale,y=y) }
}

// Treatments and orientation belong to the photo. The new layout supplies frames and geometry.
fun Scene.keepTreatments(previous: Scene?): Scene {
    if (previous == null) return this
    val byId = previous.nodes.associateBy { it.photo.id }
    return copy(nodes = nodes.map { next ->
        val old = byId[next.photo.id] ?: return@map next
        next.copy(look = old.look, strength = old.strength, grain = old.grain,
            vignette = old.vignette, leak = old.leak, manual = old.manual,turns = old.turns,finish=old.finish)
    })
}

enum class Kind(@param:StringRes val title: Int) { PHOTO(R.string.photo), TEXT(R.string.text), SHAPE(R.string.shape), PAPER(R.string.texture), SLOT(R.string.photo_slot) }
enum class Cut(@param:StringRes val title: Int) {
    RECT(R.string.cut_rectangle), ROUND(R.string.cut_round), OVAL(R.string.cut_oval), ARCH(R.string.cut_arch),
    TRIANGLE(R.string.cut_triangle), DIAMOND(R.string.cut_diamond), HEX(R.string.cut_hexagon), STAR(R.string.cut_star), TORN(R.string.cut_torn), TAPE(R.string.cut_tape), BURST(R.string.cut_burst), HEART(R.string.cut_heart), SPARK(R.string.cut_spark)
}
val graphic = Photo(-1,1f,0)

// Pick the ink with the higher contrast ratio against the background.
fun readableInk(background: Int): Int {
    fun linear(shift: Int): Double {
        val c = (background shr shift and 255)/255.0
        return if (c <= .04045) c/12.92 else ((c+.055)/1.055).pow(2.4)
    }
    val luminance = .2126*linear(16)+.7152*linear(8)+.0722*linear(0)
    return if (luminance < .2) -1 else 0xff18191b.toInt()
}

fun Scene.transformSelection(ids: Set<Int>, anchor: Int, target: Node): Scene {
    if (ids.any { nodes[it].locked }) return this
    val origin = nodes[anchor]
    val sx=target.w/origin.w
    val sy=target.h/origin.h
    val angle=if(origin.isPhotoSlot) target.tilt-origin.tilt else 0f
    val radians=angle*PI/180
    val c=cos(radians).toFloat()
    val s=sin(radians).toFloat()
    val changed = nodes.mapIndexed { i,n ->
        if (i !in ids) n else {
            val dx=(n.x+n.w/2-origin.x-origin.w/2)*sx
            val dy=(n.y+n.h/2-origin.y-origin.h/2)*sy
            n.resized(n.w*sx,n.h*sy).copy(
                x=target.x+target.w/2+dx*c-dy*s-n.w*sx/2,
                y=target.y+target.h/2+dx*s+dy*c-n.h*sy/2,tilt=n.tilt+angle)
        }
    }
    if (ids.any { val n=changed[it]; n.x>=pages || n.x+n.w<=0 || n.y>=format.height || n.y+n.h<=0 }) return this
    return copy(nodes=changed)
}

enum class Arrange(@param:StringRes val title:Int,val horizontal:Boolean) {
    LEFT(R.string.align_left,true), CENTER_X(R.string.align_center_x,true), RIGHT(R.string.align_right,true),
    TOP(R.string.align_top,false), CENTER_Y(R.string.align_center_y,false), BOTTOM(R.string.align_bottom,false),
    SPREAD_X(R.string.spread_x,true), SPREAD_Y(R.string.spread_y,false);

    val spreads get()=this==SPREAD_X || this==SPREAD_Y
}

fun Scene.arrange(ids:Set<Int>, mode:Arrange,page:Int):Scene {
    val items=nodes.indices.filter { it in ids }
    if(items.isEmpty() || items.any { nodes[it].locked }) return this
    val horizontal=mode.horizontal
    val ordered=items.sortedBy { if(horizontal) nodes[it].x else nodes[it].y }
    val length=if(horizontal) 1f else format.height
    val total=items.sumOf { (if(horizontal) nodes[it].w else nodes[it].h).toDouble() }.toFloat()
    var cursor=if(horizontal) page.toFloat() else 0f
    val result=nodes.toMutableList()
    ordered.forEachIndexed { k,i ->
        val n=nodes[i]
        val size=if(horizontal) n.w else n.h
        val pos=when(mode) {
            Arrange.LEFT,Arrange.TOP -> 0f
            Arrange.CENTER_X,Arrange.CENTER_Y -> (length-size)/2
            Arrange.RIGHT,Arrange.BOTTOM -> length-size
            Arrange.SPREAD_X,Arrange.SPREAD_Y -> if(total<=length) cursor-(if(horizontal) page else 0)
                    else (length-size)*k/(items.size-1).coerceAtLeast(1)
        }
        cursor+=size+(length-total)/(items.size-1).coerceAtLeast(1)
        result[i]=if(horizontal) n.copy(x=page+pos) else n.copy(y=pos)
    }
    return copy(nodes=result)
}

// Freehand coordinates are normalized to the inner aperture, never device pixels.
data class Vertex(val x: Float,val y: Float) : Serializable
fun validContour(points: List<Vertex>): Boolean {
    if (points.size !in 3..1024 || points.any { it.x !in 0f..1f || it.y !in 0f..1f }) return false
    val area = points.indices.sumOf { i ->
        val a=points[i]
        val b=points[(i+1)%points.size]
        (a.x*b.y-a.y*b.x).toDouble()
    }
    return kotlin.math.abs(area) > .001
}

// Keep consecutive runs intact. Only split a spanning layer where the adjacency changes.
fun Scene.sequence(order:List<Int>):Scene {
    require(order.size in 1..12 && order.all { it in 0 until pages })
    if(order==(0 until pages).toList()) return this
    val runs=mutableListOf<IntRange>()
    var first=0
    for(i in 1..order.size) if(i==order.size || order[i]!=order[i-1]+1) {
        runs+=first until i
        first=i
    }
    val maxGroup=nodes.maxOfOrNull { it.group } ?: 0
    val maxRoll=nodes.maxOfOrNull { it.roll } ?: 0
    val pieces=nodes.map { n ->
        val extra=abs(sin(n.tilt*PI/180)).toFloat()*n.h/2
        // A layer left outside the canvas stays beside it, whole, so that it can be dragged back.
        if((0 until pages).none(n::visible)) {
            val half=(abs(cos(n.tilt*PI/180))*n.w/2+abs(sin(n.tilt*PI/180))*n.h/2).toFloat()
            val middle=n.x+n.w/2
            if(min(middle+half,n.x+n.clipMax)<=1e-4f) return@map listOf(n)
            if(max(middle-half,n.x+n.clipMin)>=pages-1e-4f) return@map listOf(n.copy(x=n.x+order.size-pages))
            // A split photo turned until nothing shows: turning it back brings it back.
            return@map listOf(n)
        }
        runs.mapIndexedNotNull { k,run ->
            val start=order[run.first]
            val end=order[run.last]+1
            if((start until end).none(n::visible)) return@mapIndexedNotNull null
            val l=if(n.x-extra<start && run.first>0) max(n.clipMin,start-n.x) else n.clipMin
            val r=if(n.x+n.w+extra>end && run.last<order.lastIndex) min(n.clipMax,end-n.x) else n.clipMax
            n.copy(x=n.x+(run.first-start),clipMin=l,clipMax=r,
                group=if(n.group==0) 0 else n.group+k*maxGroup,
                roll=if(n.roll==0) 0 else n.roll+k*maxRoll)
        }
    }
    return copy(free=true,pages=order.size,nodes=pieces.flatten(),
        videos=order.indices.mapNotNull { p ->
            videos[order[p]]?.let { p to it.copy(layer=pieces.take(it.layer).sumOf { group -> group.size }) }
        }.toMap(),backgrounds=order.indices.mapNotNull { p ->
        backgrounds[order[p]]?.let { p to it }
    }.toMap())
}
