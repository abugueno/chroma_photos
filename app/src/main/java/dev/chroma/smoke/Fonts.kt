package dev.chroma.smoke

import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily

// IDs are stored in the project. Append new families without reordering old ones.
enum class Lettering(val title:String, family:String, style:Int=Typeface.NORMAL) {
    BOLD("Negrita","sans-serif",Typeface.BOLD),
    BOOK("Serif","serif"),
    MONO("Mono","monospace"),
    ITALIC("Cursiva","serif",Typeface.ITALIC),
    LIGHT("Ligera","sans-serif-light"),
    BLACK("Impacto","sans-serif-black"),
    TALL("Condensada","sans-serif-condensed",Typeface.BOLD),
    PEN("Manuscrita","cursive"),
    DISPLAY("Revista","serif",Typeface.BOLD_ITALIC),
    INFORMAL("Casual","casual"),
    SLANT("Dinámica","sans-serif",Typeface.BOLD_ITALIC),
    TYPE("Máquina","monospace",Typeface.BOLD);
    val face=Typeface.create(family,style)
    val compose=FontFamily(face)
}
