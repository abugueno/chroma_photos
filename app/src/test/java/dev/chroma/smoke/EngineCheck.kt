package dev.chroma.smoke

import org.junit.Test

class EngineCheck { @Test fun geometry() = verifyGeometry() }

private fun verifyGeometry() {
    val neutral = List(6) { Photo(it,.8f,0xffeeeeee.toInt()) }
    check(direct(neutral).style == Editorial.GALLERY)
    check(direct(neutral.map { it.copy(light=.1) }).style == Editorial.CINEMA)
    check(direct(neutral.map { it.copy(saturation=.8) }).style == Editorial.COLOR)
    check(direct(neutral.map { it.copy(contrast=.4) }).style == Editorial.ARCHIVE)
    check(direct(neutral.drop(1)+neutral.first().copy(aspect=2f)).style == Editorial.JOURNAL)
    for (format in Format.entries) {
        for (preset in Preset.entries) for (n in listOf(1,5,24)) {
            val resources=List(n) { Photo(it,1f,0) }
            val design=preset.build(resources,format)
            check(design.free && design.pages==preset.pages)
            val pictures=design.nodes.filter { it.kind==Kind.PHOTO }
            check(pictures.size==preset.slots && pictures.all { it.photo.id in resources.indices })
            check((0 until design.pages).all { p -> pictures.any { it.visible(p) } })
        }
        for (pages in 1..12) {
            fun CarouselCamera.view()=frame(1000f,1500f,pages,format.height)
            val f=CarouselCamera(pages/2f,format.height/2,1.5f).view()
            val zoom=f.transform(410f,730f,20f,10f,2f).view()
            check(kotlin.math.abs(f.worldX(410f)-zoom.worldX(430f))<.001f)
            check(kotlin.math.abs(f.worldY(730f)-zoom.worldY(740f))<.001f)
            val fit=zoom.transform(500f,750f,0f,0f,.001f).view()
            check(fit.first==0 && fit.last==pages-1)
            check(f.transform(500f,750f,1e6f,0f,1f).view().first==0)
            check(f.transform(500f,750f,-1e6f,0f,1f).view().last==pages-1)
        }
    }
    val blocks8=IntArray(120*80) { i -> when {
        i%120<48 -> 0xff802020.toInt()
        i/120<40 -> 0xff204080.toInt()
        else -> 0xfffcf4dd.toInt()
    } }
    val inset=analyzeReference(IntArray(10000) { if(it%100 in 20..54 && it/100 in 30..74) -1 else 0xff191919.toInt() },100,100)
    check(inset.inset!=null)
    check(inset.compose(neutral.take(2),Format.SQUARE,1,0).nodes.last().w<.4f)
    val ref=analyzeReference(blocks8,120,80)
    check(ref.regions.size==3 && ref.palette.size==3)
    check(analyzeReference(IntArray(600),20,30).regions.size==1)
    for(n in listOf(1,3,7,24)) for(v in 0..2) {
        val album=List(n) { Photo(it,1f,0) }
        val design=ref.compose(album,Format.PORTRAIT,3,v)
        check(design.nodes.map { it.photo.id }.toSet()==album.indices.toSet())
        check(design.nodes.all { it.w>0 && it.h>0 })
        check((0..2).all { p -> design.nodes.any { it.visible(p) } })
    }
    val spread8=Scene(3,0,listOf(Node(neutral[0],.5f,.1f,1.9f,.6f),Node(neutral[1],1.2f,.1f,.4f,.3f)),0,Format.PORTRAIT,backgrounds=mapOf(1 to 17))
    for(order in listOf(listOf(1,0,2),listOf(0,1,1,2),listOf(0,2),listOf(2,1,0))) {
        val changed=spread8.sequence(order)
        check(changed.pages==order.size)
        order.forEachIndexed { target,source ->
            check(changed.backgrounds[target]==spread8.backgrounds[source])
            for(j in 1..99) {
                val x=j/100f
                check(spread8.nodes.filter { it.contains(source+x,.2f) }.map { it.photo.id }==
                    changed.nodes.filter { it.contains(target+x,.2f) }.map { it.photo.id }) { "order=$order target=$target x=$x" }
            }
        }
    }
    var editorialCount = 0
    val face = Photo(0,2f,0,foci=listOf(Focus(.86f,.5f,.05f,.12f,true)))
    val hero = Node(face,0f,0f,1f,1f)
    val single = Scene(1,0,listOf(hero),0,Format.SQUARE)
    val protected = single.protectSubjects()
    check(protected.first.nodes.first().panX < -.5f)
    val blocked = Node(neutral[1],.5f,0f,.5f,1f)
    val centered = hero.copy(photo=face.copy(foci=listOf(Focus(.5f,.5f,.04f,.04f,true))))
    val adjusted = single.copy(nodes=listOf(centered,blocked)).protectSubjects()
    check(adjusted.first.nodes.first().panX < 0f)
    val guide = Node(face,.608f,.012f,.4f,.3f)
    check(magneticAngle(43f)==45f && magneticAngle(-92f)==-90f && magneticAngle(4f)==4f)
    val blocks=listOf(.08f,.357f,.64f).map { guide.copy(x=it,y=.23f,w=.12f,h=.21f) }
    val spaced=single.copy(nodes=blocks).align(1,blocks[1],0,0,.01f)
    check(spaced.gaps.size==2 && kotlin.math.abs(spaced.node.x-.36f)<.00001f)
    check(direct(neutral.map { it.copy(foci=listOf(Focus(.5f,.5f,face=true))) }).style==Editorial.FASHION)
    val full=List(24) { Photo(it,if(it%2==0) .72f else 1.65f,0xff557788.toInt(),foci=listOf(Focus(.3f,.6f))) }
    for(style in listOf(Editorial.SWISS,Editorial.FASHION,Editorial.ZINE)) {
        for(pages in listOf(1,3,12)) for(round in 0..2) {
            val spread=editorial(full,pages,Format.PORTRAIT,style,round)
            check(spread.nodes.map { it.photo.id }.sorted()==full.indices.toList())
            check(spread.nodes.all { it.w>0 && it.h>0 && it.x>=0 && it.y>=0 && it.x+it.w<=pages+.0001f && it.y+it.h<=1.2501f })
            check((0 until pages).all { i -> spread.nodes.any { it.visible(i) } })
        }
    }
    val pinned = guide.copy(locked=true,x=.62f,y=.17f)
    val freeA = guide.copy(photo=neutral[1],x=.2f,y=.6f,frame=Frame.PRINT,manual=Focus(.2f,.7f))
    val freeB = guide.copy(photo=neutral[2],x=.75f,y=.7f,frame=Frame.FILM)
    val group = Scene(2,0,listOf(pinned,freeA,freeB),1,Format.SQUARE)
    val aligned = group.align(1,freeA.copy(x=.215f,y=.175f),0,0,.01f)
    check(aligned.vertical != null && aligned.horizontal != null)
    check(kotlin.math.abs(aligned.node.x+.4f-.62f)<.00001f)
    val thirds = single.align(0,guide.copy(x=.337f,y=.66f),0,3,.01f)
    check(kotlin.math.abs(thirds.node.x-1f/3)<1e-5 && kotlin.math.abs(thirds.node.y-2f/3)<1e-5)
    check(single.align(0,guide.copy(x=.248f),0,4,.01f).vertical==.25f)
    check(group.swap(0,1)==group && group.varyUnlocked(2).nodes.first()==pinned)
    // Upright, this layer takes up .25 to .75 of the first page.
    val upright = guide.copy(x=.05f,y=.2f,w=.9f,h=.5f,tilt=90f)
    check(upright.visible(0) && !upright.visible(1) && !upright.copy(x=.25f).visible(1) && upright.copy(x=.35f).visible(1))
    check(!upright.copy(x=1.2f).visible(0) && upright.copy(x=.75f).visible(0))
    check(guide.copy(x=.6f,w=.3f,h=1f,tilt=90f).visible(1) && !guide.copy(x=1f,w=1f,tilt=0f).visible(0))
    val outside = Scene(2,0,listOf(guide,upright.copy(x=-.765f)),1,Format.SQUARE)
    for(order in listOf(listOf(1,0),listOf(1),listOf(0,0,1))) check(outside.sequence(order).nodes.count { it==outside.nodes[1] }==1)
    // Also on the right, and for a photo already split by an earlier change of pages.
    val beside = outside.copy(nodes=listOf(upright.copy(x=2f),guide.copy(x=-.7f,w=2f,clipMax=.5f)))
    val kept = beside.sequence(listOf(1,0,1)).nodes
    check(kept==listOf(upright.copy(x=3f),beside.nodes[1]) && kept.none { n -> (0..2).any(n::visible) })
    val split = Scene(3,0,listOf(guide.copy(x=.5f,w=2f,h=.5f)),1,Format.SQUARE).sequence(listOf(0,2,1))
    val hiddenByTurning = split.copy(nodes=split.nodes.map { it.copy(tilt=90f) })
    val piece = hiddenByTurning.nodes.first { n -> (0..2).none(n::visible) }
    check(piece in hiddenByTurning.sequence(listOf(2,1,0)).nodes)
    val withText = group.copy(nodes=group.nodes+guide.copy(kind=Kind.TEXT,text="a"))
    check(withText.swap(1,3)==withText && withText.swap(3,1)==withText)
    val swapped = group.swap(1,2)
    check(swapped.nodes[2].photo==freeA.photo && swapped.nodes[2].manual==freeA.manual)
    check(swapped.nodes[2].frame==freeB.frame && swapped.nodes[1].x==freeA.x)
    check(hero.focusAt(Focus(.9f,.5f)).panX == -1f)
    check(hero.copy(turns=1).focusAt(Focus(.9f,.5f)).panY == -1f)
    val title = Node(graphic,.2f,.15f,.6f,.2f,kind=Kind.TEXT,text="Lisboa")
    val star = Node(graphic,1.3f,.25f,.2f,.2f,kind=Kind.SHAPE,cut=Cut.STAR)
    val paper = Node(graphic,2f,0f,1f,1f,kind=Kind.PAPER,opacity=.4f)
    val canvas = Scene(3,-1,listOf(title,star,paper),0,Format.SQUARE,free=true,backgrounds=mapOf(2 to 44))
    val shorter=canvas.sequence(listOf(0,2))
    check(shorter.pages==2 && shorter.nodes.map { it.kind to it.x }==listOf(Kind.TEXT to .2f,Kind.PAPER to 1f) && shorter.backgrounds[1]==44)
    check(!star.copy(hidden=true).contains(1.4f,.35f))
    check(canvas.reframe(Format.STORY).nodes.first().text=="Lisboa")
    val pair=canvas.transformSelection(setOf(0,1),0,title.copy(x=.3f))
    check(kotlin.math.abs(pair.nodes[1].x-1.4f)<1e-5 && pair.nodes[2]==paper)
    check(canvas.arrange(setOf(0,1),Arrange.TOP,0).nodes.take(2).all { it.y==0f })
    val layoutX=canvas.arrange(setOf(0,1,2),Arrange.SPREAD_X,0)
    check(layoutX.nodes.first().x==0f && layoutX.nodes.all { it.x+it.w<=1.00001f })
    val contour=listOf(Vertex(.1f,.1f),Vertex(.9f,.2f),Vertex(.5f,.95f))
    check(validContour(contour))
    check(!validContour(contour.take(2)))
    check(!validContour(List(4) { Vertex(.5f,.5f) }))
    check(!validContour(contour+Vertex(-.2f,.2f)))
    check(!validContour(contour+Vertex(Float.NaN,.2f)))
    val masked=single.copy(nodes=listOf(hero.copy(contour=contour)))
    check(masked.reframe(Format.WIDE).nodes.single().contour==contour)
    // A photo split by reordering pages keeps showing the same part when it is resized.
    val halves=Scene(3,0,listOf(Node(neutral[0],.5f,0f,2f,1f)),0,Format.SQUARE).sequence(listOf(1,0,2))
    val part=halves.nodes.first { it.clipMax<100f }
    val doubled=halves.copy(nodes=listOf(part)).transformSelection(setOf(0),0,part.copy(w=part.w*2,h=part.h*2)).nodes.single()
    check(kotlin.math.abs(doubled.clipMax/doubled.w-part.clipMax/part.w)<1e-5 && doubled.clipMin==-100f)
    check(part.resized(part.w).clipMax==part.clipMax)
    // Orientation belongs to the photo, and its subject turns with it.
    val turned=hero.copy(turns=1)
    check(single.keepTreatments(single.copy(nodes=listOf(turned))).nodes.single().turns==1)
    check(turned.imageAspect==.5f && Focus(.9f,.5f).turned(1)==Focus(.5f,.9f))
    check(single.copy(nodes=listOf(turned)).protectSubjects().first.nodes.single().panY < -.5f)
    check(readableInk(0xffffbe45.toInt())!=-1 && readableInk(-1)!=-1 && readableInk(0xff151619.toInt())==-1)
    var total = 0
    val cases = (1..12).flatMap { n -> (1..6).map { n to it } } + listOf(6 to 8,15 to 8,30 to 10,50 to 12)
    for (format in Format.entries) for ((n,p) in cases) for (style in 0..2) for (seed in 0..5) {
        val photos = List(n) { Photo(it, .5f + it%5 * .35f, it*123456) }
        if (style == 0 && seed == 0 && n <= 12) for (direction in Editorial.entries) {
            if (n < 3 && direction == Editorial.ARCHIVE || n < 2 && direction == Editorial.JOURNAL) continue
            val design = editorial(photos,p,format,direction,seed)
            check(design == editorial(photos,p,format,direction,seed))
            check(design.nodes.map { it.photo.id }.sorted() == photos.indices.toList())
            check(design.nodes.all { it.w>0 && it.h>0 && it.x>=0 && it.y>=0 && it.x+it.w<=p && it.y+it.h<=format.height })
            check((0 until p).all { page -> design.nodes.any { it.visible(page) } })
            if (p>1) check((1 until p).any { cut -> design.nodes.any { it.visible(cut-1) && it.visible(cut) } })
            editorialCount++
        }
        val scene = propose(photos,p,style,seed,format)
        check(scene == propose(photos,p,style,seed,format))
        check(scene.nodes.map { it.photo.id }.sorted() == photos.indices.toList())
        check(scene.nodes.all { it.w>0 && it.h>0 && it.x>=0 && it.y>=0 && it.x+it.w<=p && it.y+it.h<=format.height })
        check((0 until p).all { page -> scene.nodes.any { it.visible(page) } })
        if (n == 1) check((0 until p).all { scene.nodes.single().visible(it) })
        if (p > 1) check((1 until p).any { seam ->
            scene.nodes.any { it.x <= seam - .24f && it.x + it.w >= seam + .24f }
        }) { "No shared photo: $n photos / $p pages / $style / $seed" }
        for ((i, a) in scene.nodes.withIndex()) for (b in scene.nodes.drop(i+1)) {
            check(a.x+a.w <= b.x || b.x+b.w <= a.x || a.y+a.h <= b.y || b.y+b.h <= a.y)
        }
        check(scene.format == format)
        val restored = scene.reframe(Format.STORY).reframe(format)
        for ((a,b) in scene.nodes.zip(restored.nodes)) {
            check(a.x == b.x && a.w == b.w && a.photo == b.photo)
            check(kotlin.math.abs(a.h-b.h) < 1e-5 && kotlin.math.abs(a.y-b.y) < 1e-5)
        }
        if (n > 1) {
            val collage = propose(photos,p,style,seed,format,true)
            check(collage.nodes.map { it.photo.id }.sorted() == photos.indices.toList())
            check(collage.nodes.all { it.x>=0 && it.y>=0 && it.x+it.w<=p && it.y+it.h<=format.height })
            check(collage.nodes.any { it.frame == Frame.PRINT })
            check(collage.nodes.filter { it.frame != Frame.NONE }.all { layer ->
                collage.nodes.any { it.frame == Frame.NONE && layer.x >= it.x && layer.x+layer.w <= it.x+it.w }
            })
            if (p>1) check(collage.nodes.any { it.w>=2f })
        }
        if (n >= 3) {
            val strip = propose(photos,p,style,seed,format,true,true)
            check(strip.nodes.map { it.photo.id }.sorted() == photos.indices.toList())
            val id = strip.nodes.indexOfFirst { it.roll == 1 }
            val first = strip.nodes[id]
            val moved = strip.nodes.transformRoll(id,first.copy(x=first.x+.1f,y=first.y-.2f),p,format.height)
            val frames = moved.filter { it.roll == 1 }
            check(frames.size >= 2 && frames.all { it.contains(it.x+it.w/2,it.y+it.h/2) })
            check(frames.zipWithNext().all { (a,b) -> kotlin.math.abs(a.x+a.w-b.x)<.0001f && a.y==b.y })
        }
        val treated = scene.copy(nodes = scene.nodes.reversed().map {
            it.copy(look = Look.CINEMA,grain = it.photo.id / 50f,leak = .45f)
        })
        val result = scene.keepTreatments(treated)
        check(result.nodes.zip(scene.nodes).all { (a,b) ->
            a == b.copy(look = Look.CINEMA,grain = b.photo.id / 50f,leak = .45f)
        })
        total++
    }
    println("OK: $total series, $editorialCount editoriales")
}
