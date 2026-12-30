package dev.chroma.smoke

import androidx.annotation.StringRes
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily

// IDs are stored in the project. Append new families without reordering old ones.
enum class Lettering(@param:StringRes val title:Int, family:String, style:Int=Typeface.NORMAL) {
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
    TYPE(R.string.font_typewriter,"monospace",Typeface.BOLD);
    val face=Typeface.create(family,style)
    val compose=FontFamily(face)
}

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
