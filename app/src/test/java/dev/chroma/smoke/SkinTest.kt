package dev.chroma.smoke

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SkinTest {
    private fun contrast(a:Color,b:Color):Float {
        val (low,high)=listOf(a.luminance(),b.luminance()).sorted()
        return (high+.05f)/(low+.05f)
    }

    @Test
    fun textCanBeReadInBothModes() {
        for(skin in listOf(DarkSkin,LightSkin)) {
            val pairs=listOf(skin.bg,skin.panel,skin.soft).flatMap { listOf(skin.ink to it,skin.accent to it) }+
                listOf(skin.danger to skin.bg,skin.danger to skin.panel,skin.onMain to skin.main,skin.onPicked to skin.picked)
            for((text,back) in pairs) assertTrue("dark=${skin.dark} $text $back ${contrast(text,back)}",contrast(text,back)>=4.5f)
        }
    }

    @Test
    fun aDisabledButtonNeverLooksLikeTheMainOne() {
        for(skin in listOf(DarkSkin,LightSkin)) {
            assertEquals(skin.main,skin.tool(on=true,option=false,enabled=true).back)
            assertNotEquals(skin.main,skin.tool(on=true,option=false,enabled=false).back)
            assertEquals(skin.picked,skin.tool(on=true,option=true,enabled=false).back)
        }
    }

    @Test
    fun fullScreensShareOneDialog() {
        val direct=java.io.File("src/main/java").walk().filter { it.extension=="kt" && it.name!="Skin.kt" }
            .filter { "usePlatformDefaultWidth" in it.readText() }.map { it.name }.toList()
        assertEquals("Use FullScreen",emptyList<String>(),direct)
    }

    @Test
    fun theWorkspaceDoesNotTintPhotos() {
        for(skin in listOf(DarkSkin,LightSkin)) {
            assertEquals(skin.work.red,skin.work.green,0f)
            assertEquals(skin.work.red,skin.work.blue,0f)
        }
    }

    @Test
    fun theChosenAppearanceIsKept() {
        val context=RuntimeEnvironment.getApplication()
        Appearance.init(context)
        assertEquals(Appearance.AUTO,Appearance.current)
        Appearance.choose(context,Appearance.DARK)
        Appearance.init(context)
        assertEquals(Appearance.DARK,Appearance.current)
        // An unknown name, such as one from a later version, follows the phone.
        context.getSharedPreferences("look-v1",0).edit().putString("appearance","SEPIA").commit()
        Appearance.init(context)
        assertEquals(Appearance.AUTO,Appearance.current)
    }
}
