package dev.chroma.smoke

import androidx.annotation.StringRes

internal const val WINTER_PAPER = 0xfff4eee4.toInt()
private const val INK = 0xff22252a.toInt()
private const val COBALT = 0xff214cad.toInt()

internal object WinterCollection {
    const val ID = "winter"
    private val editorialFormats=setOf(Format.PORTRAIT,Format.STORY)
    private fun slot(page:Int,x:Float,y:Float,w:Float,h:Float,index:Int,frame:Frame=Frame.NONE) =
        ResourceSlot(page,x,y,w,h,index,"photo.$index",frame)
    private fun template(id:String,@StringRes title:Int,pages:Int,vararg slots:ResourceSlot) =
        CreativeResource(id,1,title,ResourceCategory.TEMPLATE,editorialFormats,pages,slots.toList(),
            slots.size,"","CHROMA",collection=ID)
    private fun frame(id:String,@StringRes title:Int,vararg slots:ResourceSlot) =
        CreativeResource(id,1,title,ResourceCategory.FRAME,Format.entries.toSet(),1,slots.toList(),
            slots.size,"","CHROMA",collection=ID)

    val entries=listOf(
        template("winter.echo.v1",R.string.winter_echo,1,
            slot(0,.27f,.10f,.46f,.19f,0,Frame.CRT),
            slot(0,.12f,.31f,.76f,.36f,1,Frame.CRT),
            slot(0,.24f,.69f,.52f,.18f,2,Frame.CRT)),
        template("winter.lookout.v1",R.string.winter_lookout,2,
            slot(0,0f,0f,1f,1f,0),
            slot(0,.09f,.47f,.31f,.26f,1,Frame.PRINT),
            slot(1,.12f,.15f,.76f,.47f,2,Frame.PRINT),
            slot(1,.58f,.63f,.28f,.22f,3,Frame.PRINT)),
        template("winter.slope.v1",R.string.winter_slope,2,
            slot(0,.10f,.15f,.80f,.37f,0),
            slot(0,.18f,.54f,.38f,.34f,1,Frame.FILM),
            slot(1,.11f,.17f,.38f,.48f,2,Frame.FILM),
            slot(1,.51f,.35f,.38f,.51f,3,Frame.FILM)),
        template("winter.contact.v1",R.string.winter_contact,1,
            *(0..8).map { i -> slot(0,.10f+(i%3)*.272f,.19f+(i/3)*.221f,.255f,.203f,i,Frame.FILM) }.toTypedArray()),
        frame("winter.strip.v1",R.string.winter_strip,
            *(0..2).map { i -> slot(0,.08f+i*.28f,.39f,.28f,.22f,i,Frame.FILM) }.toTypedArray()),
        frame("winter.prints.v1",R.string.winter_prints,
            slot(0,.10f,.20f,.43f,.48f,0,Frame.PRINT),slot(0,.48f,.33f,.43f,.48f,1,Frame.PRINT))
    ) + WinterSticker.entries.map {
        CreativeResource(it.id,1,it.title,ResourceCategory.STICKER,Format.entries.toSet(),1,
            emptyList(),0,"","CHROMA",collection=ID)
    }

    fun decorations(id:String,ratio:Float):List<Node> {
        fun title(page:Int,text:String,y:Float)=Node(graphic,page+.12f,y*ratio,.40f,.045f*ratio,
            kind=Kind.TEXT,text=text,ink=INK)
        fun accent(sticker:WinterSticker,page:Int,x:Float,y:Float)=
            sticker.node(page+x,y*ratio,.14f,.065f*ratio)
        return when(id) {
            "winter.echo.v1" -> listOf(title(0,"FRECUENCIA 01",.89f),accent(WinterSticker.WAVE,0,.70f,.88f))
            "winter.lookout.v1" -> listOf(title(1,"APUNTES DE COSTA",.72f),
                accent(WinterSticker.STAMP,1,.20f,.80f))
            "winter.slope.v1" -> listOf(title(0,"ENTRE LADERAS",.075f),
                accent(WinterSticker.ROUTE,0,.68f,.70f),accent(WinterSticker.ARROW,1,.62f,.19f))
            "winter.contact.v1" -> listOf(title(0,"PRUEBA DE LUZ",.10f),title(0,"CONTACTOS 01–09",.88f),
                accent(WinterSticker.STAR,0,.73f,.86f))
            else -> emptyList()
        }
    }
}

internal enum class WinterSticker(val key:String,@param:StringRes val title:Int) {
    ARROW("arrow",R.string.sticker_arrow), ROUTE("route",R.string.sticker_route), WAVE("wave",R.string.sticker_wave),
    STAR("star",R.string.cut_star), TAPE("tape",R.string.cut_tape), STAMP("stamp",R.string.sticker_stamp);

    val id get()="winter.sticker.$key.v1"
    fun node(x:Float,y:Float,w:Float,h:Float)=Node(graphic,x,y,w,h,
        kind=Kind.SHAPE,typeKey=id,ink=COBALT)
}

internal fun android.graphics.Canvas.drawWinterSticker(node:Node,box:android.graphics.RectF):Boolean {
    val sticker=WinterSticker.entries.firstOrNull { it.id==node.typeKey } ?: return false
    val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color=node.ink
        strokeWidth=.063f
        strokeCap=android.graphics.Paint.Cap.ROUND
        strokeJoin=android.graphics.Paint.Join.ROUND
        style=android.graphics.Paint.Style.STROKE
    }
    fun path(block:android.graphics.Path.()->Unit) = drawPath(android.graphics.Path().apply(block),paint)
    save()
    translate(box.left,box.top)
    scale(box.width(),box.height())
    when(sticker) {
        WinterSticker.ARROW -> path {
            moveTo(.10f,.72f); cubicTo(.26f,.37f,.54f,.31f,.87f,.36f)
            moveTo(.63f,.12f);lineTo(.89f,.36f);lineTo(.66f,.62f)
        }
        WinterSticker.ROUTE -> {
            path {
                moveTo(.13f,.74f);cubicTo(.26f,.71f,.22f,.19f,.44f,.24f)
                cubicTo(.64f,.30f,.58f,.78f,.87f,.35f)
            }
            drawCircle(.13f,.74f,.065f,paint)
            drawCircle(.87f,.35f,.065f,paint)
        }
        WinterSticker.WAVE -> path {
            moveTo(.08f,.65f);cubicTo(.24f,.77f,.35f,.29f,.55f,.26f)
            cubicTo(.72f,.24f,.74f,.48f,.63f,.48f)
            cubicTo(.67f,.66f,.82f,.66f,.92f,.61f)
            moveTo(.14f,.83f);quadTo(.37f,.70f,.58f,.83f);quadTo(.76f,.89f,.92f,.79f)
        }
        WinterSticker.STAR -> {
            paint.style=android.graphics.Paint.Style.FILL
            path {
                moveTo(.49f,.07f);lineTo(.60f,.39f);lineTo(.92f,.49f);lineTo(.60f,.60f)
                lineTo(.49f,.93f);lineTo(.38f,.60f);lineTo(.07f,.49f);lineTo(.38f,.39f);close()
            }
            drawCircle(.84f,.17f,.065f,paint)
        }
        WinterSticker.TAPE -> {
            paint.alpha=158
            paint.style=android.graphics.Paint.Style.FILL
            path {
                moveTo(.06f,.18f);lineTo(.94f,.10f);lineTo(.89f,.82f);lineTo(.06f,.92f)
                lineTo(.13f,.74f);lineTo(.07f,.59f);lineTo(.12f,.46f);close()
            }
        }
        WinterSticker.STAMP -> {
            drawRoundRect(.10f,.10f,.90f,.90f,.10f,.10f,paint)
            path {
                moveTo(.23f,.69f);lineTo(.43f,.34f);lineTo(.55f,.56f);lineTo(.68f,.44f);lineTo(.78f,.69f);close()
            }
            drawCircle(.69f,.29f,.050f,paint)
        }
    }
    restore()
    return true
}
