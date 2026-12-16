package dev.chroma.smoke

import android.graphics.*
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

private val matrices = mapOf(
    Look.WARM to floatArrayOf(1.03f,.05f,0f,0f,10f, .03f,.98f,0f,0f,4f, .01f,.06f,.82f,0f,8f),
    Look.COOL to floatArrayOf(.88f,.03f,0f,0f,2f, 0f,1f,.03f,0f,4f, 0f,.03f,1.02f,0f,12f),
    Look.CINEMA to floatArrayOf(1.25f,.04f,-.04f,0f,-30f, -.06f,1.1f,0f,0f,4f, -.13f,.01f,.99f,0f,22f),
    Look.FADED to floatArrayOf(.72f,.1f,.04f,0f,30f, .06f,.73f,.05f,0f,25f, .04f,.10f,.63f,0f,31f),
    Look.MONO to FloatArray(15) { floatArrayOf(.25f,.81f,.09f,0f,-18f)[it%5] }
)

fun Node.colorTreatment(): ColorMatrixColorFilter? {
    val target=matrices[look]
    val adjust=finish
    if((target==null || strength==0f) && adjust.exposure==0f && adjust.warmth==0f && adjust.contrast==0f) return null
    val values=ColorMatrix().array
    if(target!=null) for(i in target.indices) values[i]+=strength*(target[i]-values[i])
    val slope=1f+adjust.contrast*.9f
    val gain=2f.pow(adjust.exposure*1.5f)*slope
    for(row in 0..2) {
        for(i in 0..4) values[row*5+i]*=gain
        values[row*5+4]+=128f*(1-slope)+(1-row)*adjust.warmth*42f
    }
    return ColorMatrixColorFilter(values)
}

private val noise by lazy {
    val random = Random(1977)
    val pixels = IntArray(192*192) {
        val c = if (random.nextBoolean()) 255 else 0
        Color.argb(random.nextInt(68),c,c,c)
    }
    Bitmap.createBitmap(pixels,192,192,Bitmap.Config.ARGB_8888)
}

fun Canvas.television(box: RectF, edge: Float) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = LinearGradient(box.left,box.top,box.left,box.bottom,0xff595754.toInt(),0xff19191b.toInt(),Shader.TileMode.CLAMP)
    drawRoundRect(box,edge*.055f,edge*.055f,p)
    p.shader = null
    val rim = RectF(box).apply { inset(edge*.046f,edge*.081f) }
    p.color = 0xff0c0d0e.toInt()
    drawRoundRect(rim,edge*.095f,edge*.095f,p)
    val y = box.bottom-edge*.042f
    p.color = 0xff96938c.toInt()
    p.typeface = Typeface.MONOSPACE
    p.textSize = edge*.031f
    drawText("C H R O M A",box.left+edge*.075f,y+edge*.01f,p)
    repeat(12) {
        val x = box.right-edge*(.16f+.018f*it)
        drawRect(x,y-edge*.016f,x+edge*.009f,y+edge*.016f,p)
    }
    p.color = 0xffff633d.toInt()
    drawCircle(box.right-edge*.083f,y,edge*.011f,p)
}

// Coordinates are anchored to the image aperture, including across page boundaries.
fun Canvas.finishPhoto(n: Node, box: RectF) {
    val w = box.width()
    val h = box.height()
    val e = min(w,h)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    save()
    translate(box.left,box.top)
    if (n.grain > 0f) {
        val shader = BitmapShader(noise,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT)
        shader.setLocalMatrix(Matrix().apply { setScale(e/360f,e/360f) })
        p.shader = shader
        p.alpha = (255*n.grain).toInt()
        drawRect(0f,0f,w,h,p)
        p.alpha = 255
    }
    val crt = n.frame == Frame.CRT
    val vhs = n.frame == Frame.VHS
    if (n.vignette > 0f || crt) {
        val darkness = ((if (crt) .35f else 0f)+n.vignette*.75f).coerceAtMost(1f)
        p.shader = RadialGradient(0f,0f,1.42f,intArrayOf(0,0,Color.argb((255*darkness).toInt(),0,0,0)),
            floatArrayOf(0f,.39f,1f),Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(w/2,h/2); postTranslate(w/2,h/2) })
        }
        drawRect(0f,0f,w,h,p)
    }
    if (n.leak > 0f) {
        p.shader = RadialGradient(-e*.1f,h*.72f,e*.86f,
            intArrayOf(0xffffef9c.toInt(),0xaaff5522.toInt(),0x00fa1144),null,Shader.TileMode.CLAMP)
        p.alpha = (255*n.leak).toInt()
        drawRect(0f,0f,w,h,p)
        p.alpha = 255
    }
    p.shader = null
    if (crt || vhs) {
        p.color = if (crt) 0x32000000 else 0x1e000000
        val step = h/150f
        repeat(150) { drawRect(0f,it*step,w,(it+.4f)*step,p) }
        if (crt) {
            p.shader = LinearGradient(0f,0f,w*.33f,h*.56f,0x55ffffff,0x00ffffff,Shader.TileMode.CLAMP)
            drawRect(0f,0f,w,h,p)
        } else {
            val rng = Random(n.photo.id)
            p.color = 0x66ffffff
            repeat(95) {
                val x = rng.nextFloat()*w
                val y = h*(.842f+.028f*rng.nextFloat())
                drawRect(x,y,x+w*rng.nextFloat()*.16f,y+e*.002f,p)
            }
            p.color = Color.WHITE
            p.typeface = Typeface.create(Typeface.MONOSPACE,Typeface.BOLD)
            p.textSize = e*.052f
            p.setShadowLayer(e*.006f,e*.003f,e*.003f,Color.BLACK)
            drawText("PLAY",e*.06f,e*.11f,p)
            drawPath(Path().apply {
                moveTo(e*.21f,e*.069f); lineTo(e*.21f,e*.11f); lineTo(e*.245f,e*.09f); close()
            },p)
            p.textAlign = Paint.Align.RIGHT
            drawText("SP  00:00:"+(n.photo.id%60).toString().padStart(2,'0'),w-e*.05f,h-e*.055f,p)
        }
    }
    restore()
}
