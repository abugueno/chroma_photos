package dev.chroma.smoke

import android.graphics.Paint
import android.net.Uri
import java.io.File
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FontsTest {
    private val context get()=RuntimeEnvironment.getApplication()
    @Before fun setUp() { ImportedFonts.init(context) }

    @Test fun savedFontsKeepTheirPosition() {
        // Projects store the position. Add new fonts at the end and never change this list.
        assertEquals("BOLD BOOK MONO ITALIC LIGHT BLACK TALL PEN DISPLAY INFORMAL SLANT TYPE PLAYFAIR DM_SERIF CINZEL ITALIANA "+
            "POPPINS OUTFIT SPACE_GROTESK JOSEFIN BEBAS ANTON ABRIL BUNGEE CAVEAT PACIFICO DANCING AMATIC RIGHTEOUS MONOTON "+
            "AUDIOWIDE ORBITRON PRESS_START VT323 UNIFRAKTUR PIRATA GRENZE",Lettering.entries.joinToString(" ") { it.name })
    }

    @Test fun everyBundledFontIsUsedAndHasSpanishLetters() {
        val bundled=Lettering.entries.filter { it.brand!=null }
        assertEquals(context.assets.list("fonts")!!.size,bundled.size)
        val notices=File("licencias.txt").readText()
        val widths=bundled.map { font ->
            // Android falls back to this one when a file does not load.
            assertNotSame(font.brand,android.graphics.Typeface.DEFAULT_BOLD,font.face)
            val paint=Paint().apply { typeface=font.face;textSize=100f }
            for(letter in listOf("á","é","í","ó","ú","ü","ñ","Ñ","¿","¡")) assertTrue("${font.brand} $letter",paint.hasGlyph(letter))
            assertTrue("${font.brand} has no licence notice","\n${font.brand}\nCopyright" in notices)
            // Two texts, because different fonts can agree on one.
            paint.measureText("Diario de viaje") to paint.measureText("MAÑANA 2026")
        }
        // The same widths would mean that a file did not load and Android used another font.
        assertEquals(bundled.size,widths.distinct().size)
    }

    @Test fun projectsWithAnImportedFontStillWork() {
        val key=context.assets.open("fonts/Pacifico.ttf").use { ImportedFonts.install(it) }
        val store=Projects(context)
        val scene=Scene(1,-1,listOf(Node(graphic,.1f,.1f,.5f,.2f,kind=Kind.TEXT,text="Hola",typeKey=key)),0,Format.SQUARE,free=true)
        store.save(70,Album(emptyList(),emptyList()),Draft(scene,0,0),0)
        assertEquals(scene,store.open(70).second.scene)
        val zip=Uri.fromFile(File(context.cacheDir,"font.zip"))
        store.backup(70,zip)
        // As on another phone, where the font was never imported.
        assertTrue(ImportedFonts.file(key).delete())
        val restored=store.restore(zip)
        assertTrue(ImportedFonts.file(key).isFile)
        assertNotNull(ImportedFonts[key])
        assertEquals(key,restored.second.scene.nodes.single().typeKey)
    }
}
