package dev.chroma.smoke

enum class Preset(val title:String,val pages:Int,val slots:Int,val paper:Int) {
    COAST("Costa norte",3,5,0xfffcf4e3.toInt()),
    NIGHT("Última sesión",3,4,0xff14151b.toInt()),
    STUDIO("Estudio 01",2,3,0xffd5ec6b.toInt()),
    POST("Postales",4,7,0xffe6d9c6.toInt()),
    WINDOW("Ventanas",3,5,0xff633323.toInt()),
    PRESS("Edición doble",2,4,0xfff2ede5.toInt());

    fun build(photos:List<Photo>,format:Format):Scene {
        require(photos.isNotEmpty())
        val layers=mutableListOf<Node>()
        val r=format.height
        var next=0
        fun photo(x:Float,y:Float,w:Float,h:Float,frame:Frame=Frame.NONE,angle:Float=0f,cut:Cut=Cut.RECT) {
            layers+=Node(photos[next++%photos.size],x,y*r,w,h*r,frame=frame,tilt=angle,cut=cut)
        }
        fun label(text:String,x:Float,y:Float,w:Float,h:Float,font:Int,ink:Int) {
            layers+=Node(graphic,x,y*r,w,h*r,kind=Kind.TEXT,text=text,font=font,ink=ink)
        }
        val dark=0xff17191b.toInt()
        when(this) {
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
