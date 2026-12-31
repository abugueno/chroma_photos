package dev.chroma.smoke

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Every version has release notes in both languages. The rules are in docs/PUBLICAR.md. */
class ReleaseNotesTest {
    private val store=File("../fastlane/metadata/android")

    private val version=Regex("versionCode = (\\d+)").find(File("build.gradle.kts").readText())!!.groupValues[1]

    @Test fun thisVersionHasNotesInBothLanguages() {
        for(language in listOf("es-ES","en-US")) {
            val notes=File(store,"$language/changelogs/$version.txt")
            assertTrue("Missing or empty: $notes",notes.isFile && notes.readText().isNotBlank())
        }
    }

    // Old versions only have Spanish notes.
    @Test fun nextVersionsHaveNotesInBothLanguages() {
        fun next(language:String)=File(store,"$language/changelogs").list().orEmpty()
            .filter { (it.removeSuffix(".txt").toIntOrNull() ?: 0)>version.toInt() }.sorted()
        assertEquals(next("es-ES"),next("en-US"))
    }

    // Google Play does not accept more.
    @Test fun notesFitInTheStore() {
        val long=store.walk().filter { it.parentFile.name=="changelogs" && it.extension=="txt" }
            .map { it.path to it.readText().trim().length }.filter { it.second>500 }.toList()
        assertEquals("At most 500 characters",emptyList<Pair<String,Int>>(),long)
    }
}
