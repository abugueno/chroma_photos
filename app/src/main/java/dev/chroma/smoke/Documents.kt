package dev.chroma.smoke

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.*

// One JSON file per document. A failed write throws and leaves the previous version in place.
class Documents(private val dir: File) {
    private fun file(id: Long) = File(dir,"$id.json")

    fun ids(): List<Long> {
        if (!dir.exists()) return emptyList()
        return checkNotNull(dir.list()) { "No se puede leer $dir" }.filter { it.endsWith(".json") }
            .mapNotNull { it.removeSuffix(".json").toLongOrNull() }.sortedDescending()
    }
    operator fun contains(id: Long) = file(id).exists()
    fun read(id: Long) = file(id).readText()

    @Synchronized fun write(id: Long, text: String) {
        check(dir.isDirectory || dir.mkdirs())
        val temp = File(dir,"$id.tmp")
        try {
            FileOutputStream(temp).use {
                it.write(text.toByteArray())
                it.fd.sync()
            }
            Files.move(temp.toPath(),file(id).toPath(),ATOMIC_MOVE,REPLACE_EXISTING)
        } finally { temp.delete() }
    }

    @Synchronized fun delete(id: Long) { Files.deleteIfExists(file(id).toPath()) }
}

// Photos are stored as root/import/file. Keys in keep use the same two segments.
fun sweepPhotos(root: File, keep: Set<String>): Int {
    var removed = 0
    for (folder in root.listFiles().orEmpty()) {
        if (!folder.isDirectory) continue
        for (file in folder.listFiles().orEmpty())
            if ("${folder.name}/${file.name}" !in keep && file.delete()) removed++
        if (folder.list()?.isEmpty()==true) folder.delete()
    }
    return removed
}
