package dev.chroma.smoke

import android.graphics.Bitmap
import android.graphics.Canvas
import com.caverock.androidsvg.SVG
import java.io.File
import kotlin.math.roundToInt

const val MAX_SVG_BYTES = 2 * 1024 * 1024

// A loop of gradients or very deep groups exhaust the stack, while reading or drawing. Callers only expect exceptions.
fun renderVector(file: File, limit: Int): Bitmap =
    try { drawVector(file,limit) } catch (e: StackOverflowError) { throw IllegalArgumentException("SVG demasiado complejo",e) }

private fun drawVector(file: File, limit: Int): Bitmap {
    require(file.length() in 1..MAX_SVG_BYTES.toLong())
    val xml = file.readText(Charsets.UTF_8)
    // Only standalone, static artwork. Do not resolve external documents or embedded media.
    require(!Regex("""(?i)<!\s*(doctype|entity)|<\s*([\w.-]+:)?(script|image|foreignObject|use|pattern)\b|@import""").containsMatchIn(xml))
    require(xml.count { it == '<' } < 12000)
    val svg = SVG.getFromString(xml)
    val view = svg.documentViewBox
    val aspect = svg.documentAspectRatio.takeIf { it > 0f }
        ?: view?.let { it.width()/it.height() } ?: 1f
    require(aspect.isFinite() && aspect in .02f..50f)
    if (view == null && svg.documentWidth > 0 && svg.documentHeight > 0)
        svg.setDocumentViewBox(0f,0f,svg.documentWidth,svg.documentHeight)
    val w = (limit * minOf(1f,aspect)).roundToInt()
    val h = (limit / maxOf(1f,aspect)).roundToInt()
    svg.setDocumentWidth("100%")
    svg.setDocumentHeight("100%")
    return Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).also { svg.renderToCanvas(Canvas(it)) }
}
