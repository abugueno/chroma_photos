package dev.chroma.smoke

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

// Native graphics: the simulated ones accept any file as an image.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DamagedPhotoTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test fun oneUnreadablePhotoDoesNotBlockTheRest() {
        ImportedFonts.init(context)
        val store = Projects(context)
        val damage = mapOf<String,(File)->Unit>("missing" to { it.delete() },"empty" to { it.writeBytes(ByteArray(0)) },
            "garbage" to { it.writeBytes(ByteArray(500) { 7 }) })
        for ((name,harm) in damage) {
            val album = store.importAlbum(List(2) { i ->
                val file = File(context.cacheDir,"$i.png")
                file.outputStream().use { Bitmap.createBitmap(60,40,Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG,100,it) }
                Uri.fromFile(file)
            })
            val nodes = album.photos.mapIndexed { i,p -> Node(p,i*.4f,.1f,.3f,.3f) }+Node(graphic,.1f,.6f,.4f,.2f,kind=Kind.TEXT,text="Hola")
            store.save(10,album,Draft(Scene(1,7,nodes,0,Format.SQUARE,free=true),0,0),0)
            val zip = Uri.fromFile(File(context.cacheDir,"copy.zip"))
            assertEquals(name,0,store.backup(10,zip))
            harm(File(album.uris[1].path!!))

            val (opened,draft) = store.open(10)
            assertEquals(name,1,opened.lost)
            assertEquals(name,60,opened.images[0].width)
            assertEquals(name,3,draft.scene.nodes.size)
            assertEquals("$name: the project still points to its file",album.uris,opened.uris)
            store.thumbnail(ProjectEntry(10,false,1,false),0,64)
            assertThrows("$name: the gray box is never exported",Exception::class.java) { context.originalPhoto(opened,1) }

            assertEquals(name,1,store.backup(10,zip))
            val restored = store.restore(zip)
            assertEquals(name,1,restored.album.lost)
            assertEquals(name,60,restored.album.images[0].width)
            val left = File(album.uris[1].path!!).takeIf { it.exists() }?.readBytes() ?: ByteArray(0)
            assertArrayEquals("$name: the backup keeps whatever was left",left,File(restored.album.uris[1].path!!).readBytes())
            assertEquals(name,"Hola",restored.draft.scene.nodes[2].text)
        }
    }
}
