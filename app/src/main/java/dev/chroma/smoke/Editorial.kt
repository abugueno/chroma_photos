package dev.chroma.smoke

import kotlin.math.*

enum class Editorial(val title: String, val description: String) {
    GALLERY("Galería", "Márgenes amplios y ritmo pausado"),
    CINEMA("Cinemático", "Bandas panorámicas y fondo oscuro"),
    COLOR("Historia en color", "Retícula asimétrica y fondo de la serie"),
    JOURNAL("Diario de viaje", "Fotos de fondo e instantáneas superpuestas"),
    ARCHIVE("Archivo analógico", "Secuencia de negativos y copias impresas"),
    PANORAMA("Horizonte", "Una panorámica continua con una secuencia de detalles"),
    POSTER("Cartel", "Retratos en arco sobre bloques de color y fotos a sangre");

    val code get() = ordinal + 3
}

data class Brief(val style: Editorial, val reason: String, val palette: List<Int>)

private fun distance(a: Int,b: Int): Int =
    abs((a shr 16 and 255)-(b shr 16 and 255)) +
    abs((a shr 8 and 255)-(b shr 8 and 255)) + abs((a and 255)-(b and 255))

fun direct(photos: List<Photo>): Brief {
    val wide = photos.count { it.aspect > 1.15f }
    val dark = photos.map { it.light }.average() < .34
    val vivid = photos.map { it.saturation }.average() > .47
    val contrast = photos.map { it.contrast }.average()
    val (style,why) = when {
        dark -> Editorial.CINEMA to "Predominan los tonos oscuros"
        wide*2 >= photos.size -> Editorial.CINEMA to "Al menos la mitad de las fotos son horizontales"
        vivid -> Editorial.COLOR to "La serie tiene colores intensos"
        photos.size >= 5 && contrast > .22 -> Editorial.ARCHIVE to "Serie extensa con contraste marcado"
        photos.size >= 2 && photos.any { it.aspect < .9f } && wide > 0 ->
            Editorial.JOURNAL to "La serie combina fotos verticales y horizontales"
        else -> Editorial.GALLERY to "El espacio libre da protagonismo a las fotos"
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

private fun editorialCost(scene: Scene): Double {
    val reading = scene.nodes.sortedBy { it.x + it.w/2 + it.y*.15f }
    val cover = scene.nodes.filter { it.visible(0) }.maxBy { min(it.w,1f)*it.h }
    val colorJumps = reading.zipWithNext().sumOf { (a,b) -> distance(a.photo.color,b.photo.color) }
    val crop = scene.nodes.sumOf {
        val ratio = it.w/it.h/it.photo.aspect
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
    val options = (0 until 18).map { offset ->
        val seed = round*101+style.ordinal*10007+offset
        val base = when {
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
    val old = previous?.nodes?.associateBy { it.photo.id }.orEmpty()
    return options.map { it.keepTreatments(previous).protectSubjects() }.minBy { (scene,loss) ->
        val repeated = scene.nodes.count { n ->
            val a = old[n.photo.id]
            a != null && abs(a.x-n.x)+abs(a.y-n.y)+abs(a.w-n.w)+abs(a.h-n.h)<.08f
        }
        val previousCover=previous?.nodes?.filter { it.visible(0) && it.kind==Kind.PHOTO }?.maxByOrNull { min(it.w,1f)*it.h }
        val cover=scene.nodes.filter { it.visible(0) }.maxBy { min(it.w,1f)*it.h }
        val sameLead=if(photos.size>1 && previousCover?.photo?.id==cover.photo.id) 3.5 else 0.0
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
            val x=(i%cols+.5f)*cell-w/2
            nodes+=Node(photo,x,y,w,h,cut=if(poster && i%2==0) Cut.ARCH else Cut.RECT,
                frame=if(!poster && round.mod(3)==1) Frame.PRINT else Frame.NONE)
        }
    }
    return Scene(pages,if(poster) lead else 0xff131417.toInt(),nodes,seed,format,collage=true,
        backgrounds=if(poster) (0 until pages).associateWith { if(it%2==0) lead else accent } else emptyMap())
}
