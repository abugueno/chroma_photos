package dev.chroma.smoke

import kotlin.math.*

// World coordinates are multiples of one page width, independent of screen density.
data class CarouselCamera(val x:Float,val y:Float,val scale:Float) {
    fun frame(w:Float,h:Float,pages:Int,ratio:Float):CarouselFrame {
        val fit=min(w/pages,h/ratio)
        val unit=(w*scale).coerceIn(fit,max(w,h/ratio)*4)
        fun bound(center:Float,length:Float,view:Float):Float {
            val half=min(length/2,view/(2*unit))
            return center.coerceIn(half,length-half)
        }
        val cx=bound(x,pages.toFloat(),w)
        val cy=bound(y,ratio,h)
        return CarouselFrame(w,h,unit,w/2-cx*unit,h/2-cy*unit,pages,ratio)
    }
}
data class CarouselFrame(val w:Float,val h:Float,val unit:Float,val left:Float,val top:Float,val pages:Int,val ratio:Float) {
    fun worldX(px:Float)=(px-left)/unit
    fun worldY(py:Float)=(py-top)/unit
    fun page(px:Float)=floor(worldX(px)).toInt().coerceIn(0,pages-1)
    val first get()=page(0f)
    val last get()=page(w-.01f)
    fun transform(px:Float,py:Float,dx:Float,dy:Float,zoom:Float):CarouselCamera {
        val size=(unit*zoom).coerceIn(min(w/pages,h/ratio),max(w,h/ratio)*4)
        val requested=CarouselCamera(worldX(px)-(px+dx-w/2)/size,worldY(py)-(py+dy-h/2)/size,size/w)
        val bounded=requested.frame(w,h,pages,ratio)
        return CarouselCamera(bounded.worldX(w/2),bounded.worldY(h/2),size/w)
    }
}
