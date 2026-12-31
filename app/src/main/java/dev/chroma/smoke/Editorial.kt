package dev.chroma.smoke

import androidx.annotation.StringRes
import kotlin.math.*

enum class Editorial(@param:StringRes val title: Int, @param:StringRes val description: Int) {
    GALLERY(R.string.style_gallery, R.string.style_gallery_note),
    CINEMA(R.string.style_cinema, R.string.style_cinema_note),
    COLOR(R.string.style_color, R.string.style_color_note),
    JOURNAL(R.string.style_journal, R.string.style_journal_note),
    ARCHIVE(R.string.style_archive, R.string.style_archive_note),
    PANORAMA(R.string.style_horizon, R.string.style_horizon_note),
    POSTER(R.string.style_poster, R.string.style_poster_note),
    SWISS(R.string.style_swiss, R.string.style_swiss_note),
    ZINE(R.string.style_zine, R.string.style_zine_note),
    FASHION(R.string.style_fashion, R.string.style_fashion_note);

    val code get() = ordinal + 3
    fun available(count:Int)=count>=when(this) {
        ARCHIVE -> 3
        JOURNAL -> 2
        else -> 1
    }
}

data class Brief(val style: Editorial, @param:StringRes val reason: Int, val palette: List<Int>)

private fun distance(a: Int,b: Int): Int =
    abs((a shr 16 and 255)-(b shr 16 and 255)) +
    abs((a shr 8 and 255)-(b shr 8 and 255)) + abs((a and 255)-(b and 255))

fun direct(photos: List<Photo>): Brief {
    val wide = photos.count { it.aspect > 1.15f }
    val dark = photos.map { it.light }.average() < .34
    val vivid = photos.map { it.saturation }.average() > .47
    val contrast = photos.map { it.contrast }.average()
    val (style,why) = when {
        photos.size>=3 && photos.count { p -> p.aspect<1f && p.foci.any { it.face } }*2>=photos.size ->
            Editorial.FASHION to R.string.why_portraits
        photos.size>=6 && photos.all { it.aspect in .92f..1.08f } ->
            Editorial.SWISS to R.string.why_square
        dark -> Editorial.CINEMA to R.string.why_dark
        wide*2 >= photos.size -> Editorial.CINEMA to R.string.why_wide
        vivid -> Editorial.COLOR to R.string.why_vivid
        photos.size >= 5 && contrast > .22 -> Editorial.ARCHIVE to R.string.why_contrast
        photos.size >= 2 && photos.any { it.aspect < .9f } && wide > 0 ->
            Editorial.JOURNAL to R.string.why_mixed
        else -> Editorial.GALLERY to R.string.why_space
    }
    val colors = photos.map { it.color }.distinct().toMutableList()
    val lead = colors.minBy { c -> photos.sumOf { distance(it.color,c) } }
    val palette = mutableListOf(lead)
    colors.remove(lead)
    while (palette.size < 4 && colors.isNotEmpty()) {
        val pick = colors.maxBy { c -> palette.minOf { distance(c,it) } }
        palette += pick
        colors.remove(pick)
    }
    return Brief(style,why,palette)
}

private fun Scene.cover()=nodes.filter { it.visible(0) }.maxByOrNull { min(it.w,1f)*it.h }

internal fun editorialCost(scene: Scene): Double {
    // A blank first page only wins when every option has one.
    val cover = scene.cover() ?: return Double.POSITIVE_INFINITY
    val reading = scene.nodes.sortedBy { it.x + it.w/2 + it.y*.15f }
    val colorJumps = reading.zipWithNext().sumOf { (a,b) -> distance(a.photo.color,b.photo.color) }
    val crop = scene.nodes.sumOf {
        val ratio = it.w/it.h/it.imageAspect
        (1.0-min(ratio,1/ratio)) * (1+sqrt((it.w*it.h).toDouble()))
    }
    return crop + colorJumps/1550.0 - cover.photo.contrast*1.6 -
        min(cover.w,1f)*cover.h*.18
}

fun editorial(photos: List<Photo>, pages: Int, format: Format, style: Editorial,
              round: Int, previous: Scene? = null): Scene {
    val lead = direct(photos).palette.first()
    val art = when(style) {
        Editorial.GALLERY -> Direction(0xfffaf7ef.toInt(),.095f,.035f)
        Editorial.CINEMA -> Direction(0xff101115.toInt(),.018f,.012f)
        Editorial.COLOR -> Direction(lead,.068f,.026f)
        else -> Direction(0xffeee4d5.toInt(),.05f,.015f)
    }
    val old = previous?.nodes?.associateBy { it.photo.id }.orEmpty()
    val previousCover=previous?.nodes?.filter { it.visible(0) && it.kind==Kind.PHOTO }?.maxByOrNull { min(it.w,1f)*it.h }
    val tries=when { photos.size==1 -> 1; photos.size>=16 -> 10; else -> 18 }
    val options = (0 until tries).asSequence().map { offset ->
        val seed = round*101+style.ordinal*10007+offset
        val base = when {
            style==Editorial.SWISS || style==Editorial.ZINE || style==Editorial.FASHION ->
                collectionSpread(photos,pages,format,seed,round,style,lead)
            style==Editorial.PANORAMA || style==Editorial.POSTER ->
                featureSpread(photos,pages,format,seed,round,style==Editorial.POSTER,lead)
            style == Editorial.ARCHIVE && photos.size >= 3 -> filmSpread(photos,pages,art,seed,format)
            style == Editorial.JOURNAL && photos.size >= 2 -> layered(photos,pages,art,seed,format)
            else -> layout.generate(photos,pages,art,seed,format)
        }
        val nodes = base.nodes.mapIndexed { i,n ->
            when (style) {
                Editorial.CINEMA -> {
                    val band=listOf(.72f,.9f,.62f)[round.mod(3)]
                    n.copy(y=n.y+n.h*(1-band)*(if(round%2==0) .5f else .18f),h=n.h*band)
                }
                Editorial.GALLERY -> if ((i+round)%2 == 0) n else n.copy(y=n.y+n.h*.10f,h=n.h*.8f)
                Editorial.COLOR -> if (i%2 == 0) n.copy(h=n.h*.89f) else n.copy(y=n.y+n.h*.06f,h=n.h*.94f)
                else -> n
            }
        }
        base.copy(nodes=nodes)
    }
    return options.map { it.keepTreatments(previous).protectSubjects() }.minBy { (scene,loss) ->
        val repeated = scene.nodes.count { n ->
            val a = old[n.photo.id]
            a != null && abs(a.x-n.x)+abs(a.y-n.y)+abs(a.w-n.w)+abs(a.h-n.h)<.08f
        }
        val sameLead=if(photos.size>1 && previousCover?.photo?.id==scene.cover()?.photo?.id) 3.5 else 0.0
        editorialCost(scene)+repeated*1.6+sameLead+loss
    }.first
}

private fun featureSpread(photos:List<Photo>,pages:Int,format:Format,seed:Int,round:Int,poster:Boolean,lead:Int):Scene {
    val order=photos.shuffled(kotlin.random.Random(seed))
    val height=format.height
    val accent=0xff000000.toInt() or (lead.inv() and 0xffffff)
    val alternate=round.mod(2)==1
    val nodes=mutableListOf<Node>()
    val rest=order.drop(1)
    val span=if(poster && pages>1 && rest.isNotEmpty()) minOf(pages.toFloat(),maxOf(1.2f,pages*.56f)) else pages.toFloat()
    val heroHeight=if(poster) height else height*listOf(.72f,.61f,.82f)[round.mod(3)]
    nodes+=Node(order.first(),if(alternate) pages-span else 0f,if(alternate) height-heroHeight else 0f,
        span,heroHeight)
    if(rest.isNotEmpty()) {
        val cols=minOf(rest.size,pages*if(poster) 2 else 4)
        val rows=(rest.size+cols-1)/cols
        val top=if(poster) .11f else if(alternate) .045f else .625f
        val area=if(poster) .78f else .33f
        rest.forEachIndexed { i,photo ->
            val row=i/cols
            val columns=minOf(cols,rest.size-row*cols)
            val cell=pages.toFloat()/columns
            val w=cell*(if(poster) .73f else .93f)
            val h=height*area/rows*(if(poster && i%2==0) .76f else .94f)
            val y=height*(top+area*(row+.5f)/rows)-h/2
            val even=(i%cols+.5f)*cell-w/2
            // On long series, a single photo beside a mirrored lead would leave the first page blank.
            val x=if(poster && alternate && rest.size==1 && even>=1f) .135f else even
            nodes+=Node(photo,x,y,w,h,cut=if(poster && i%2==0) Cut.ARCH else Cut.RECT,
                frame=if(!poster && round.mod(3)==1) Frame.PRINT else Frame.NONE)
        }
    }
    return Scene(pages,if(poster) lead else 0xff131417.toInt(),nodes,seed,format,collage=true,
        backgrounds=if(poster) (0 until pages).associateWith { if(it%2==0) lead else accent } else emptyMap())
}

// Fit a variable number of images into a continuous strip. The lead always crosses a seam.
private fun collectionSpread(photos:List<Photo>,pages:Int,format:Format,seed:Int,round:Int,
                             style:Editorial,lead:Int):Scene {
    val rng=kotlin.random.Random(seed)
    val order=photos.shuffled(rng)
    val h=format.height
    val p=pages.toFloat()
    val variant=round.mod(3)
    val mirror=round.mod(2)==1
    val nodes=mutableListOf<Node>()
    fun place(photo:Photo,x:Float,y:Float,w:Float,height:Float,frame:Frame=Frame.NONE,angle:Float=0f) {
        val left=(if(mirror) p-x-w else x).coerceIn(0f,p-.001f)
        val top=y*h
        nodes+=Node(photo,left,top,min(w,p-left),min(height*h,h-top),frame=frame,tilt=angle)
    }
    val count=photos.size-1
    val paper=when(style) {
        Editorial.SWISS -> 0xfff6f4eb.toInt()
        Editorial.FASHION -> if(mirror) 0xff19191b.toInt() else 0xffe6dfd8.toInt()
        else -> 0xff212322.toInt()
    }
    if(style==Editorial.ZINE) {
        place(order.first(),0f,.16f,p,.68f)
        val cols=min(count,pages*3)
        for(i in 0 until count) {
            val rows=(count+cols-1)/cols
            val row=i/cols
            val cell=p/min(cols,count-row*cols)
            val w=min(.72f,cell*1.04f)
            val height=if(rows==1) .48f else .85f/rows
            val y=if(rows==1) if((i+variant)%2==0) .04f else .48f else (row+.5f)/rows-height/2
            val center=(i%cols+.5f)*cell
            place(order[i+1],(center-w/2).coerceIn(0f,p-w),y,w,height,
                if(i%3==variant) Frame.NONE else Frame.PRINT,rng.nextInt(4,10)*(if(i%2==0) 1f else -1f))
        }
    } else {
        val swiss=style==Editorial.SWISS
        val split=when {
            count==0 -> p
            pages==1 -> listOf(.54f,.66f,.42f)[variant]
            else -> maxOf(1.09f,p*listOf(.46f,.58f,.37f)[variant])
        }
        val pad=if(swiss) .035f else .008f
        val heroTop=if(swiss) listOf(.07f,.24f,.13f)[variant] else 0f
        place(order.first(),pad,heroTop,split-2*pad,1f-heroTop-if(swiss) .06f else 0f)
        val cols=if(swiss) min(count,max(1,ceil((p-split)*2).toInt())) else min(count,maxOf(1,pages-1,(count+3)/4))
        var cursor=1
        for(col in 0 until cols) {
            val rows=(count+1-cursor+cols-col-1)/(cols-col)
            val cell=(p-split)/cols
            val gutter=min(pad,cell*.08f)
            val inset=if(swiss) .04f else if((col+variant)%2==0) .14f else .02f
            val rowH=(1f-2*inset)/rows
            for(row in 0 until rows) {
                val extra=if(swiss && (row+col+variant)%3==0) rowH*.21f else 0f
                place(order[cursor++],split+col*cell+gutter,inset+row*rowH+extra,cell-2*gutter,rowH*.95f-extra)
            }
        }
    }
    val colors=if(style==Editorial.SWISS) mapOf((if(mirror) 0 else pages-1) to lead) else emptyMap()
    return Scene(pages,paper,nodes,seed,format,collage=style==Editorial.ZINE,backgrounds=colors)
}
