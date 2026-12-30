package dev.chroma.smoke

import androidx.annotation.StringRes
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily

enum class FontGroup(@param:StringRes val title:Int) {
    BASIC(R.string.fonts_basic), ELEGANT(R.string.fonts_elegant), MODERN(R.string.fonts_modern), POSTER(R.string.fonts_poster),
    HAND(R.string.fonts_hand), RETRO(R.string.fonts_retro), GOTHIC(R.string.fonts_gothic)
}

// IDs are stored in the project. Append new families without reordering old ones.
// The first ones come with Android and vary between phones. The rest are in assets/fonts and keep their own name.
enum class Lettering(@param:StringRes val title:Int, private val family:String, private val style:Int=Typeface.NORMAL,
    val group:FontGroup=FontGroup.BASIC, val brand:String?=null) {
    BOLD(R.string.font_bold,"sans-serif",Typeface.BOLD),
    BOOK(R.string.font_serif,"serif"),
    MONO(R.string.font_mono,"monospace"),
    ITALIC(R.string.font_italic,"serif",Typeface.ITALIC),
    LIGHT(R.string.font_light,"sans-serif-light"),
    BLACK(R.string.font_impact,"sans-serif-black"),
    TALL(R.string.font_condensed,"sans-serif-condensed",Typeface.BOLD),
    PEN(R.string.font_handwritten,"cursive"),
    DISPLAY(R.string.font_magazine,"serif",Typeface.BOLD_ITALIC),
    INFORMAL(R.string.font_casual,"casual"),
    SLANT(R.string.font_dynamic,"sans-serif",Typeface.BOLD_ITALIC),
    TYPE(R.string.font_typewriter,"monospace",Typeface.BOLD),
    PLAYFAIR("Playfair Display",FontGroup.ELEGANT,"PlayfairDisplay",700),
    DM_SERIF("DM Serif Display",FontGroup.ELEGANT,"DMSerifDisplay"),
    CINZEL("Cinzel",FontGroup.ELEGANT,"Cinzel",600),
    ITALIANA("Italiana",FontGroup.ELEGANT,"Italiana"),
    POPPINS("Poppins",FontGroup.MODERN,"Poppins"),
    OUTFIT("Outfit",FontGroup.MODERN,"Outfit",600),
    SPACE_GROTESK("Space Grotesk",FontGroup.MODERN,"SpaceGrotesk",600),
    JOSEFIN("Josefin Sans",FontGroup.MODERN,"JosefinSans",600),
    BEBAS("Bebas Neue",FontGroup.POSTER,"BebasNeue"),
    ANTON("Anton",FontGroup.POSTER,"Anton"),
    ABRIL("Abril Fatface",FontGroup.POSTER,"AbrilFatface"),
    BUNGEE("Bungee",FontGroup.POSTER,"Bungee"),
    CAVEAT("Caveat",FontGroup.HAND,"Caveat",700),
    PACIFICO("Pacifico",FontGroup.HAND,"Pacifico"),
    DANCING("Dancing Script",FontGroup.HAND,"DancingScript",700),
    AMATIC("Amatic SC",FontGroup.HAND,"AmaticSC"),
    RIGHTEOUS("Righteous",FontGroup.RETRO,"Righteous"),
    MONOTON("Monoton",FontGroup.RETRO,"Monoton"),
    AUDIOWIDE("Audiowide",FontGroup.RETRO,"Audiowide"),
    ORBITRON("Orbitron",FontGroup.RETRO,"Orbitron",700),
    PRESS_START("Press Start 2P",FontGroup.RETRO,"PressStart2P"),
    VT323("VT323",FontGroup.RETRO,"VT323"),
    UNIFRAKTUR("UnifrakturMaguntia",FontGroup.GOTHIC,"UnifrakturMaguntia"),
    PIRATA("Pirata One",FontGroup.GOTHIC,"PirataOne"),
    GRENZE("Grenze Gotisch",FontGroup.GOTHIC,"GrenzeGotisch",600);

    // "weight" only applies to the variable fonts.
    constructor(brand:String,group:FontGroup,file:String,weight:Int=0):this(0,file,weight,group,brand)
    val face:Typeface by lazy {
        if(brand==null) Typeface.create(family,style)
        else Typeface.Builder(assets,"fonts/$family.ttf").apply { if(style>0) setFontVariationSettings("'wght' $style") }.build()
            ?: Typeface.DEFAULT_BOLD
    }
    val compose by lazy { FontFamily(face) }

    companion object { lateinit var assets:android.content.res.AssetManager }
}

// Earlier versions could import fonts. Projects and backups that use one still need it.
object ImportedFonts {
    const val maxBytes=8*1024*1024
    private val faces=java.util.concurrent.ConcurrentHashMap<String,Typeface>()
    private lateinit var dir:java.io.File
    val keys get()=faces.keys.toList().sorted()
    operator fun get(key:String)=faces[key]
    fun file(key:String):java.io.File {
        require(key.matches(Regex("[a-f0-9]{64}")))
        return java.io.File(dir,key)
    }
    fun init(context:android.content.Context) {
        Lettering.assets=context.assets
        dir=java.io.File(context.filesDir,"fonts")
        dir.mkdirs()
        dir.listFiles()?.forEach { f ->
            if(f.name.matches(Regex("[a-f0-9]{64}"))) runCatching { Typeface.Builder(f).build()?.let { faces[f.name]=it } }
        }
    }
    fun install(input:java.io.InputStream,expected:String?=null):String {
        val temp=java.io.File.createTempFile("type",".tmp",dir)
        try {
            val digest=java.security.MessageDigest.getInstance("SHA-256")
            temp.outputStream().use { out ->
                val buffer=ByteArray(16384)
                var total=0
                while(true) {
                    val n=input.read(buffer)
                    if(n<0) break
                    total+=n
                    require(total<=maxBytes)
                    digest.update(buffer,0,n)
                    out.write(buffer,0,n)
                }
            }
            val key=digest.digest().joinToString("") { "%02x".format(it) }
            require(expected==null || expected==key)
            val signature=java.io.DataInputStream(temp.inputStream()).use { it.readInt() }
            require(signature==0x00010000 || signature==0x4f54544f)
            val face=requireNotNull(Typeface.Builder(temp).build())
            val dest=file(key)
            if(!dest.exists()) check(temp.renameTo(dest))
            faces[key]=face
            return key
        } finally { temp.delete() }
    }
}
