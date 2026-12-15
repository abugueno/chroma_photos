package dev.chroma.smoke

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
data class Photo(val id: Int, val aspect: Float, val color: Int)
data class Direction(val background: Int, val margin: Float, val gap: Float)
enum class Frame { NONE, PRINT, FILM }
data class Node(val photo: Photo, val x: Float, val y: Float, val w: Float, val h: Float, val zoom: Float = 1f, val turns: Int = 0, val frame: Frame = Frame.NONE, val panX: Float = 0f, val panY: Float = 0f) {
    fun visible(page: Int) = x < page + 1 && x + w > page
    fun move(dx: Float, dy: Float, pages: Int, format: Format) = copy(
        x = (x + dx).coerceIn(-w * .85f, pages - w * .15f),
        y = (y + dy).coerceIn(-h * .85f, format.height - h * .15f)
    )
}
data class Scene(val pages: Int, val background: Int, val nodes: List<Node>, val seed: Int, val format: Format, val collage: Boolean = false) {
    // Preserve horizontal seams, ordering and manual offsets. Rendering crops to fit.
    fun reframe(target: Format): Scene {
        val scale = target.height / format.height
        return copy(format = target, nodes = nodes.map { it.copy(y = it.y * scale, h = it.h * scale) })
    }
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
    val crop = scene.nodes.sumOf { abs(ln((it.w / it.h / it.photo.aspect).toDouble())) }
    val jumps = scene.nodes.zipWithNext().sumOf { (a,b) ->
        listOf(0,8,16).sumOf { abs((a.photo.color shr it and 255) - (b.photo.color shr it and 255)) }
    }
    crop + jumps / 1800.0
}

fun propose(photos: List<Photo>, pages: Int, style: Int, seed: Int, format: Format = Format.PORTRAIT, collage: Boolean = false): Scene {
    val art = director.choose(photos, style)
    return (0..11).map {
        val key = seed * 12 + it
        if (collage && photos.size > 1) layered(photos,pages,art,key,format)
        else layout.generate(photos,pages,art,key,format)
    }.minBy(ranker::cost)
}

// Backgrounds partition the full spread. Foreground prints occupy independent slots.
private fun layered(photos: List<Photo>, pages: Int, art: Direction, seed: Int, format: Format): Scene {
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
                if (top) height-y-h else y,w,h,frame=if (print) Frame.PRINT else Frame.FILM)
        }
    }
    return Scene(pages,art.background,layers,seed,format,true)
}
