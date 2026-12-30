package dev.chroma.smoke

import androidx.annotation.StringRes

enum class Preset(@param:StringRes val title:Int,val pages:Int,val slots:Int,val paper:Int) {
    ATLAS(R.string.preset_atlas,3,4,0xffefede4.toInt()),
    NOIR(R.string.preset_noir,2,3,0xff171917.toInt()),
    BLOOM(R.string.preset_bloom,3,5,0xffebe6d3.toInt()),
    TIDE(R.string.preset_tide,4,5,0xffe6ebed.toInt()),
    COAST(R.string.preset_coast,3,5,0xfffcf4e3.toInt()),
    NIGHT(R.string.preset_night,3,4,0xff14151b.toInt()),
    STUDIO(R.string.preset_studio,2,3,0xffd5ec6b.toInt()),
    POST(R.string.preset_postcards,4,7,0xffe6d9c6.toInt()),
    WINDOW(R.string.preset_windows,3,5,0xff633323.toInt()),
    PRESS(R.string.preset_press,2,4,0xfff2ede5.toInt());

    fun build(photos:List<Photo>,format:Format):Scene {
        require(photos.isNotEmpty())
        val layers=mutableListOf<Node>()
        val r=format.height
        var next=0
        val pool=photos.toMutableList()
        fun photo(x:Float,y:Float,w:Float,h:Float,frame:Frame=Frame.NONE,angle:Float=0f,cut:Cut=Cut.RECT) {
            if(pool.isEmpty()) pool.addAll(photos)
            val chosen=pool.minBy { kotlin.math.abs(kotlin.math.ln(it.aspect*h*r/w)) }
            pool.remove(chosen)
            next++
            layers+=Node(chosen,x,y*r,w,h*r,frame=frame,tilt=angle,cut=cut)
        }
        fun label(text:String,x:Float,y:Float,w:Float,h:Float,font:Int,ink:Int) {
            layers+=Node(graphic,x,y*r,w,h*r,kind=Kind.TEXT,text=text,font=font,ink=ink)
        }
        val dark=0xff17191b.toInt()
        fun rule(x:Float,y:Float,w:Float,ink:Int) {
            layers+=Node(graphic,x,y*r,w,.002f*r,kind=Kind.SHAPE,ink=ink)
        }
        val red=0xffa93e25.toInt()
        when(this) {
            ATLAS -> {
                photo(.065f,.29f,1.58f,.635f)
                photo(1.71f,.08f,.23f,.23f)
                photo(1.71f,.33f,.23f,.23f)
                photo(2f,0f,1f,1f)
                label("Atlas",.054f,.034f,.50f,.216f,1,dark)
                label("V O L .   0 1",.689f,.079f,.235f,.029f,2,red)
                label("Diario de viaje",.634f,.179f,.296f,.051f,3,dark)
                rule(.063f,.264f,.87f,dark)
                label("01   /   03",.067f,.948f,.18f,.019f,2,dark)
                label("Lejos",1.695f,.688f,.254f,.115f,8,red)
                label("DE CASA",1.733f,.818f,.18f,.027f,2,dark)
            }
            NOIR -> {
                photo(0f,0f,.88f,1f)
                photo(.75f,.39f,.50f,.47f)
                layers[layers.lastIndex]=layers.last().copy(finish=Finish(border=.25f,borderColor=0xff171917.toInt()))
                photo(1.33f,.083f,.602f,.64f)
                label("NOCTURNO",.951f,.083f,.31f,.059f,6,-1)
                label("N° 07",.957f,.18f,.19f,.04f,2,0xffc7cf96.toInt())
                label("después de la luz",1.357f,.788f,.55f,.101f,3,-1)
                rule(1.343f,.934f,.57f,0xffc7cf96.toInt())
            }
            BLOOM -> {
                val olive=0xff39452e.toInt()
                photo(.09f,.084f,.81f,.654f,cut=Cut.ARCH)
                photo(1f,0f,1.28f,1f)
                photo(.821f,.53f,.41f,.39f,Frame.PRINT,6f)
                photo(2.42f,.11f,.439f,.436f)
                photo(2.55f,.591f,.309f,.284f)
                label("Herbario",.085f,.765f,.674f,.136f,3,olive)
                label("ESTUDIO   BOTÁNICO",.128f,.923f,.48f,.022f,2,olive)
                label("II",2.32f,.657f,.18f,.121f,1,olive)
                rule(2.421f,.917f,.435f,olive)
            }
            TIDE -> {
                photo(0f,.178f,1.72f,.71f)
                photo(1.762f,.178f,.439f,.343f)
                photo(1.762f,.544f,.439f,.344f)
                photo(2.245f,.178f,.696f,.71f)
                photo(3f,0f,1f,1f)
                label("M A R E A",.055f,.031f,.65f,.11f,4,0xff23394c.toInt())
                label("01 — 04",.785f,.077f,.157f,.024f,2,dark)
                label("Entre dos orillas",2.321f,.911f,.568f,.061f,3,dark)
                rule(1.06f,.116f,1.877f,dark)
            }
            COAST -> {
                photo(0f,0f,1.56f,.76f)
                photo(1.61f,.07f,.34f,.4f)
                photo(1.63f,.51f,.48f,.43f,Frame.PRINT,5f)
                photo(2.16f,0f,.84f,1f)
                photo(.81f,.46f,.49f,.49f,Frame.PRINT,-6f)
                label("Costa norte",.06f,.79f,.64f,.14f,8,dark)
            }
            NIGHT -> {
                photo(0f,.18f,1.42f,.66f)
                photo(1.44f,.18f,.61f,.66f)
                photo(2.07f,.18f,.93f,.66f)
                photo(.82f,.47f,.49f,.44f,Frame.CRT)
                label("ÚLTIMA SESIÓN",.055f,.035f,.88f,.11f,6,-1)
                label("F I N",2.57f,.87f,.34f,.08f,2,-1)
            }
            STUDIO -> {
                photo(0f,0f,.74f,1f)
                photo(1.21f,.09f,.69f,.82f,cut=Cut.ARCH)
                photo(.53f,.36f,.59f,.57f,Frame.PRINT,-5f)
                label("01",.79f,.06f,.33f,.21f,5,dark)
            }
            POST -> {
                photo(0f,0f,1.3f,1f)
                photo(2.33f,0f,1.67f,1f)
                photo(.62f,.34f,.6f,.59f,Frame.PRINT,-7f)
                photo(1.42f,.1f,.77f,.43f,Frame.PRINT,4f)
                photo(1.62f,.58f,.39f,.35f,Frame.PRINT,-4f)
                photo(2.09f,.54f,.52f,.37f,Frame.PRINT,7f)
                photo(3.12f,.09f,.72f,.66f,Frame.PRINT,-6f)
                label("Postales",1.3f,.62f,.31f,.16f,7,dark)
            }
            WINDOW -> {
                photo(.06f,.14f,.73f,.78f,cut=Cut.ARCH)
                photo(.84f,.14f,.64f,.55f,cut=Cut.ARCH)
                photo(1.53f,.14f,.64f,.55f,cut=Cut.ARCH)
                photo(2.22f,.14f,.72f,.78f,cut=Cut.ARCH)
                photo(1.29f,.42f,.42f,.39f,cut=Cut.OVAL)
                label("VENTANAS",.91f,.835f,1.17f,.095f,4,-1)
            }
            PRESS -> {
                photo(.05f,.25f,.53f,.68f)
                photo(.61f,.25f,.79f,.68f)
                photo(1.43f,.06f,.51f,.42f)
                photo(1.43f,.51f,.51f,.42f)
                label("EDICIÓN",.045f,.035f,.95f,.175f,5,dark)
                label("02",1.07f,.045f,.31f,.16f,8,0xffc93722.toInt())
            }
        }
        check(next==slots)
        return Scene(pages,paper,layers,0,format,free=true).protectSubjects().first
    }
}
