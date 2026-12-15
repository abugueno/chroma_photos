package dev.chroma.smoke

import android.graphics.*
import kotlin.math.*

fun outline(cut: Cut,b: RectF) = Path().apply {
    val r=min(b.width(),b.height())*.12f
    when(cut) {
        Cut.RECT -> addRect(b,Path.Direction.CW)
        Cut.ROUND -> addRoundRect(b,r,r,Path.Direction.CW)
        Cut.OVAL -> addOval(b,Path.Direction.CW)
        Cut.ARCH -> {
            moveTo(b.left,b.bottom)
            lineTo(b.left,b.centerY())
            arcTo(b,180f,180f)
            lineTo(b.right,b.bottom)
            close()
        }
        else -> {
            val count=when(cut) { Cut.HEX -> 6; Cut.TRIANGLE -> 3; Cut.STAR -> 10; else -> 4 }
            for(i in 0 until count) {
                val a=2*PI*i/count-PI/2
                val radius=if(cut==Cut.STAR && i%2==1) .45f else 1f
                val x=b.centerX()+b.width()*.5f*radius*cos(a).toFloat()
                val y=b.centerY()+b.height()*.5f*radius*sin(a).toFloat()
                if(i==0) moveTo(x,y) else lineTo(x,y)
            }
            close()
        }
    }
}

fun Canvas.graphicLayer(n:Node,b:RectF) {
    val p=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=n.ink }
    when(n.kind) {
        Kind.SHAPE -> drawPath(outline(n.cut,b),p)
        Kind.TEXT -> {
            p.typeface=when(n.font) {
                1 -> Typeface.SERIF
                2 -> Typeface.MONOSPACE
                3 -> Typeface.create(Typeface.SERIF,Typeface.ITALIC)
                else -> Typeface.DEFAULT_BOLD
            }
            p.textAlign=Paint.Align.CENTER
            val lines=n.text.lines()
            p.textSize=100f
            val factor=min(b.width()/lines.maxOf { p.measureText(it) }.coerceAtLeast(1f),
                b.height()/(lines.size*p.fontSpacing))
            p.textSize=100f*factor
            val top=b.centerY()-(lines.size-1)*p.fontSpacing/2-(p.ascent()+p.descent())/2
            lines.forEachIndexed { i,line -> drawText(line,b.centerX(),top+i*p.fontSpacing,p) }
        }
        Kind.PAPER -> {
            clipRect(b)
            val rng=kotlin.random.Random(213)
            val e=min(b.width(),b.height())
            if(n.font==1) {
                p.strokeWidth=e*.002f
                for(i in 0..32) {
                    val y=b.top+b.height()*i/32
                    drawLine(b.left,y,b.right,y,p)
                }
            } else {
                val marks=FloatArray(2400) { i -> if(i%2==0) b.left+rng.nextFloat()*b.width() else b.top+rng.nextFloat()*b.height() }
                p.strokeWidth=e*.003f
                drawPoints(marks,p)
                if(n.font==2) repeat(16) {
                    val x=b.left+rng.nextFloat()*b.width()
                    val y=b.top+rng.nextFloat()*b.height()
                    drawLine(x,y,x+e*.006f,y+e*.19f,p)
                }
            }
        }
        else -> Unit
    }
}

fun contourPath(points: List<Vertex>, box: RectF) = Path().apply {
    points.forEachIndexed { i,p ->
        val x=box.left+p.x*box.width()
        val y=box.top+p.y*box.height()
        if(i==0) moveTo(x,y) else lineTo(x,y)
    }
    close()
}
