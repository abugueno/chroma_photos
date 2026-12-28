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

    // Encode the deadline in the filename so a single rename moves both content and expiry.
    private fun removed(id:Long, until:Long) = File(dir,"$id.$until.trash")

    fun removedIds(): Map<Long,Long> {
        if (!dir.exists()) return emptyMap()
        return checkNotNull(dir.list()).filter { it.endsWith(".trash") }.associate {
            val parts = it.split('.')
            check(parts.size==3)
            parts[0].toLong() to parts[1].toLong()
        }
    }

    fun readRemoved(id:Long, until:Long) = removed(id,until).readText()

    @Synchronized fun trash(id:Long, until:Long) {
        check(id !in removedIds())
        Files.move(file(id).toPath(),removed(id,until).toPath(),ATOMIC_MOVE)
    }

    @Synchronized fun recover(id:Long, until:Long) {
        check(id !in this)
        Files.move(removed(id,until).toPath(),file(id).toPath(),ATOMIC_MOVE)
    }

    @Synchronized fun purge(id:Long, until:Long) {
        Files.delete(removed(id,until).toPath())
    }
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
