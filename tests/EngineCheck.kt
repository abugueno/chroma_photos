package dev.chroma.smoke

fun main() {
    var total = 0
    val cases = (1..12).flatMap { n -> (1..6).map { n to it } } + listOf(6 to 8,15 to 8,30 to 10,50 to 12)
    for (format in Format.entries) for ((n,p) in cases) for (style in 0..2) for (seed in 0..5) {
        val photos = List(n) { Photo(it, .5f + it%5 * .35f, it*123456) }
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
        total++
    }
    println("OK: $total series")
}
