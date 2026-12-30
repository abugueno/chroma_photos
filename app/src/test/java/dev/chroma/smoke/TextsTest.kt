package dev.chroma.smoke

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element

/** Checks the visible texts. The rules are in harness/interfaz.md. */
class TextsTest {
    private val english=texts("values")
    private val spanish=texts("values-es")

    /** Text by key. Plurals use "key/quantity". */
    private fun texts(folder:String):Map<String,String> {
        val root=DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$folder/strings.xml")).documentElement
        fun Element.children()=(0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }
        return root.children().flatMap { e ->
            if(e.tagName=="plurals") e.children().map { "${e.getAttribute("name")}/${it.getAttribute("quantity")}" to it.textContent }
            else listOf(e.getAttribute("name") to e.textContent)
        }.toMap()
    }

    @Test fun bothLanguagesHaveTheSameTexts() {
        // Only Spanish has the "many" quantity.
        assertEquals(english.keys,spanish.keys.filterNot { it.endsWith("/many") }.toSet())
        val value=Regex("%\\d+\\$[a-z]")
        for((key,text) in spanish) {
            val other=english[key] ?: english.getValue(key.replace("/many","/other"))
            assertEquals(key,value.findAll(other).map { it.value }.toSortedSet(),value.findAll(text).map { it.value }.toSortedSet())
        }
        for(key in spanish.keys.filter { it.endsWith("/other") }) assertTrue(key,key.replace("/other","/many") in spanish)
    }

    @Test fun visibleTextsAreNotWrittenInTheCode() {
        val accent=Regex("\"[^\"]*[áéíóúñÁÉÍÓÚÑ¿¡][^\"]*\"")
        val label=Regex("""(?:\b(?:Text|Tool)\((?:text=)?|\bDockItem\([\w.]+,|contentDescription ?= ?)"[^"$]*\p{L}{3}""")
        val names=listOf("CHROMA","CHROMA ▾","chroma.studio","SVG")
        val found=File("src/main/java").walk().filter { it.extension=="kt" }.flatMap { file ->
            file.readLines().mapIndexedNotNull { i,line ->
                val code=line.substringBefore(" //")
                // Logs are for developers, and the texts inside templates are part of the design.
                val allowed=code.trimStart().startsWith("//") || "Log." in code || file.name=="Presets.kt" || names.any { "\"$it\"" in code }
                if(!allowed && (accent.containsMatchIn(code) || label.containsMatchIn(code))) "${file.name}:${i+1} ${line.trim()}" else null
            }
        }.toList()
        assertEquals("Move these texts to strings.xml",emptyList<String>(),found)
    }

    @Test fun labelsOnTheSameScreenAreDifferent() {
        val always=listOf("menu","undo","redo","projects","preview","export","previous","pages","next","add_page_short","guides","fit","layers")
        // Buttons that change their name, such as lock and unlock, count with both.
        val selected=always+listOf("done","more","less","transform","duplicate","delete","selection","group","ungroup",
            "lock","unlock","hide","show","copy","align","to_front","to_back")
        val screens=mapOf(
            "create" to always+listOf("add_photo","add_video_short","album","text","more","less","stickers","shape","background","texture","automatic_design","paste"),
            "photo" to selected+listOf("crop","effects","exchange","rotate","mask","focal_point"),
            "slot" to selected+listOf("change_photo","crop","exchange","mask","focal_point"),
            "empty slot" to selected+"place_photo",
            "text or shape" to selected+listOf("edit","color","shape"),
            "fonts" to listOf("fonts_basic","fonts_elegant","fonts_modern","fonts_poster","fonts_hand","fonts_retro","fonts_gothic","fonts_imported",
                "font_bold","font_serif","font_mono","font_italic","font_light","font_impact","font_condensed","font_handwritten",
                "font_magazine","font_casual","font_dynamic","font_typewriter"),
            "effects" to listOf("filters","adjust","borders","textures","frames","my_styles"),
            "menu" to listOf("appearance","appearance_auto","light","dark","library","from_reference","editor_gestures","automatic_design","new_canvas","new_automatic_project",
                "edit_in_free_studio","privacy_and_licenses"))
        for((language,all) in mapOf("en" to english,"es" to spanish)) for((screen,keys) in screens) {
            val repeated=keys.groupBy { all.getValue(it).lowercase() }.filterValues { it.size>1 }
            assertTrue("$language, $screen: $repeated",repeated.isEmpty())
        }
    }
}
