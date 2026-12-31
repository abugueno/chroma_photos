package dev.chroma.smoke

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.File
import java.util.zip.*
import org.json.JSONArray
import org.json.JSONObject

/** A project read from a backup. The name is blank if it had none. */
data class Restored(val album:Album,val draft:Draft,val page:Int,val name:String,
    val post:Boolean=false,val exported:Boolean=false,val favorite:Boolean=false,
    /** Its photos, in private storage. */
    val folder:File?=null)

/** Restoring has the same limit. */
internal const val MAX_BACKUP_BYTES = 1024L * 1024 * 1024
/** Space once the older file is replaced, or null when unknown: a cloud app may answer with a pipe, which says 0. */
internal fun spaceFor(older:Long,blocks:Long,free:Long):Long? = if(older<0 || blocks<=0) null else free+older
internal class BackupTooBig(val bytes:Long):Exception("Respaldo de $bytes bytes")
internal class BackupNoSpace(cause:Throwable?=null):Exception(cause)

enum class GalleryAction { STAR, UNSTAR, DELETE, RECOVER, PURGE }

class Projects internal constructor(private val context: Context, private val now: () -> Long = System::currentTimeMillis) {
    companion object {
        const val RETENTION = 30L * 24 * 60 * 60 * 1000
        @Volatile private var shared: Projects? = null
        @Synchronized fun get(context: Context): Projects {
            val app = context.applicationContext
            return shared?.takeIf { it.context === app } ?: Projects(app).also { shared=it }
        }
    }
    private val prefs = context.getSharedPreferences("projects-v1", Context.MODE_PRIVATE)
    private val drafts = Documents(File(context.filesDir,"projects"))
    private val posts = Documents(File(context.filesDir,"posts"))
    private val photoRoot = File(context.filesDir,"photos")
    private var migrated = false
    private var issued = 0L
    val last get() = prefs.getLong("last",0)
    fun ids(): List<Long> { migrate(); return drafts.ids() }

    // Until 0.10 every project lived in one preferences file. Remove an entry only once all copies are on disk.
    @Synchronized private fun migrate() {
        if (migrated) return
        val legacy = prefs.all.filter { (key,value) -> value is String && key.removePrefix("post:").toLongOrNull()!=null }
        for ((key,value) in legacy) {
            val target = if (key.startsWith("post:")) posts else drafts
            val id = key.removePrefix("post:").toLong()
            if (id !in target) target.write(id,value as String)
        }
        if (legacy.isNotEmpty()) {
            val edit = prefs.edit()
            legacy.keys.forEach(edit::remove)
            check(edit.commit())
        }
        migrated = true
    }

    @Synchronized fun newId(): Long {
        var id = maxOf(System.currentTimeMillis(),issued+1)
        val reserved = drafts.removedIds().keys + posts.removedIds().keys
        while (id in drafts || id in posts || id in reserved) id++
        issued = id
        return id
    }

    // Drafts without a name are told apart by this number. Only the number is saved, so the label follows the language.
    @Synchronized fun newDraft(): Long {
        val id = newId()
        val last = library.all.filterKeys { it.startsWith("number:") }.values.maxOfOrNull { it as Int } ?: 0
        library.edit().putInt("number:$id",last+1).apply()
        return id
    }

    fun importAlbum(files: List<Uri>, vector: Boolean = false): Album {
        val dir = File(photoRoot,java.util.UUID.randomUUID().toString())
        check(dir.mkdirs())
        try {
            val copies = files.mapIndexed { i, uri ->
                val file = File(dir,if(vector) "$i.svg" else i.toString())
                requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                    file.outputStream().use { out ->
                        if (!vector) input.copyTo(out) else {
                            val buffer=ByteArray(8192)
                            var total=0
                            while(true) {
                                val count=input.read(buffer)
                                if(count<0) break
                                total+=count
                                require(total<=MAX_SVG_BYTES)
                                out.write(buffer,0,count)
                            }
                        }
                        out.fd.sync()
                    }
                }
                Uri.fromFile(file)
            }
            return Album(copies.map { context.decode(it,900) },copies)
        } catch (e: Exception) {
            dir.deleteRecursively()
            throw e
        }
    }

    fun importVideo(uri:Uri):VideoClip = context.copyVideo(photoRoot,uri)

    private fun encode(album: Album, draft: Draft, page: Int):String {
        val s = draft.scene
        val data = JSONObject().apply {
            put("version",if(s.videos.isEmpty()) 1 else 2)
            if(s.videos.isNotEmpty()) put("videos",encodeVideos(s.videos))
            put("free",s.free)
            put("backgrounds",JSONObject(s.backgrounds.mapKeys { it.key.toString() }))
            put("empty",album.images.isEmpty())
            put("collage",s.collage)
            put("strip",s.strip)
            put("files",JSONArray(album.uris.map { it.toString() }))
            put("format",s.format.name)
            if(s.mode==ProjectMode.STORY) put("mode",s.mode.name)
            put("page",page)
            put("pages",s.pages)
            put("background",s.background)
            put("style",draft.style)
            put("round",draft.round)
            put("seed",s.seed)
            put("layers",JSONArray(s.nodes.map {
                JSONArray(listOf(it.photo.id,it.x,it.y,it.w,it.h,it.zoom,it.turns,it.frame.name,it.panX,it.panY,it.tilt,it.roll,it.number,
                    it.look.name,it.strength,it.grain,it.vignette,it.leak,it.locked,it.manual?.x ?: -1f,it.manual?.y ?: -1f,
                    it.kind.name,it.text,it.ink,it.cut.name,it.opacity,it.hidden,it.group,it.font,JSONArray(it.contour.map { pt -> JSONArray(listOf(pt.x,pt.y)) }),
                    JSONArray(listOf(it.finish.exposure,it.finish.contrast,it.finish.warmth,it.finish.shadow,it.finish.border,
                        it.finish.radius,it.finish.borderColor)),it.typeKey,it.clipMin,it.clipMax))
            }))
        }
        return data.toString()
    }

    fun save(id:Long,album:Album,draft:Draft,page:Int) {
        migrate()
        drafts.write(id,encode(album,draft,page))
        if (last!=id) markOpened(id)
    }

    // Snapshot the layer data. Imported originals are immutable and may be shared by projects.
    fun archive(album:Album,draft:Draft,exported:Boolean):Long {
        migrate()
        val id=newId()
        val data=JSONObject(encode(album,draft,0)).put("exported",exported)
        posts.write(id,data.toString())
        return id
    }

    /** Saves a restored project where it came from, without opening it. If that fails, its photos are removed. */
    fun add(restored:Restored,check:()->Unit={}) {
        try {
            migrate()
            check()
            val id=if(restored.post) archive(restored.album,restored.draft,restored.exported)
                else newDraft().also { drafts.write(it,encode(restored.album,restored.draft,restored.page)) }
            if(restored.name.isNotEmpty() || restored.favorite)
                describe(ProjectEntry(id,restored.post,restored.draft.scene.pages,restored.exported),restored.name,restored.favorite)
        } catch(e:Throwable) {
            restored.folder?.deleteRecursively()
            throw e
        }
    }

    private val library=context.getSharedPreferences("library-v1",Context.MODE_PRIVATE)
    fun describe(entry:ProjectEntry,title:String,favorite:Boolean) {
        library.edit().putString("name:${entry.key}",title.trim()).putBoolean("star:${entry.key}",favorite).apply()
    }
    @Synchronized fun manage(entries: List<ProjectEntry>, current: Long, action: GalleryAction): Int {
        require(entries.isNotEmpty())
        val items = entries.distinctBy { it.key }
        if (action==GalleryAction.RECOVER || action==GalleryAction.PURGE) {
            val time=now()
            val removed=trashEntries().associateBy { it.key }
            require(items.all { it.until>time && removed[it.key]?.until==it.until &&
                it.id !in documents(it.post) })
            for (item in items) {
                if(action==GalleryAction.RECOVER) documents(item.post).recover(item.id,item.until)
                else purge(item)
            }
            return items.size
        }
        require(items.all { it.until==0L })
        val post = items.first().post
        require(items.all { it.post == post && (action!=GalleryAction.DELETE || post || it.id != current) })
        migrate()
        val documents = if(post) posts else drafts
        require(items.all { it.id in documents })
        if(action == GalleryAction.DELETE) {
            items.forEach(::delete)
        } else {
            val edit = library.edit()
            items.forEach { edit.putBoolean("star:${it.key}", action == GalleryAction.STAR) }
            check(edit.commit())
        }
        return items.size
    }

    private fun documents(post:Boolean) = if(post) posts else drafts

    @Synchronized fun delete(entry:ProjectEntry) {
        migrate()
        require(entry.until==0L)
        documents(entry.post).trash(entry.id,now()+RETENTION)
        if(!entry.post && entry.id==last) markOpened(0L)
    }

    private fun purge(entry:ProjectEntry) {
        documents(entry.post).purge(entry.id,entry.until)
        library.edit().remove("name:${entry.key}").remove("star:${entry.key}").remove("number:${entry.key}").apply()
    }

    @Synchronized fun trashEntries(): List<ProjectEntry> {
        migrate()
        val time=now()
        return listOf(false,true).flatMap { post ->
            val store=documents(post)
            store.removedIds().mapNotNull { (id,until) ->
                if(until<=time) return@mapNotNull null
                val data=runCatching { JSONObject(store.readRemoved(id,until)) }.getOrNull()
                entry(id,post,data,until)
            }
        }.sortedByDescending { it.until }
    }

    // Include recoverable originals. An unreadable manifest aborts photo cleanup.
    @Synchronized fun sweep(live: Collection<Uri>): Int {
        migrate()
        val keep = live.mapNotNullTo(mutableSetOf(),::photoKey)
        fun retain(text:String) {
            val manifest=JSONObject(text)
            val files = manifest.getJSONArray("files")
            decodeVideos(manifest).values.forEach { photoKey(Uri.parse(it.source))?.let(keep::add) }
            for (i in 0 until files.length()) photoKey(Uri.parse(files.getString(i)))?.let(keep::add)
        }
        val time=now()
        // First, so that a damaged project does not keep the rest of the trash forever.
        for (post in listOf(false,true)) for ((id,until) in documents(post).removedIds())
            if(until<=time) purge(ProjectEntry(id,post,0,false,until=until))
        for (post in listOf(false,true)) {
            val store=documents(post)
            for ((id,until) in store.removedIds()) retain(store.readRemoved(id,until))
            for (id in store.ids()) retain(store.read(id))
        }
        return sweepPhotos(photoRoot,keep)
    }
    private fun photoKey(uri: Uri): String? = if (uri.scheme!="file") null else
        uri.pathSegments.takeLast(2).joinToString("/")
    fun savedNames(kind:String)=library.all.keys.filter { it.startsWith("$kind/") }.map { it.substringAfter('/') }.sorted()
    fun removeSaved(kind:String,name:String) { library.edit().remove("$kind/$name").apply() }
    fun favorite(name:String)=library.getBoolean("preset:$name",false)
    fun favorite(name:String,value:Boolean) { library.edit().putBoolean("preset:$name",value).apply() }
    fun saveLayout(name:String,album:Album,draft:Draft) {
        library.edit().putString("layout/$name",encode(album,draft.copy(scene=draft.scene.copy(videos=emptyMap())),0)).apply()
    }
    fun layout(name:String,photos:List<Photo>):Scene {
        val scene=parse(JSONObject(requireNotNull(library.getString("layout/$name",null))),true).second.scene
        val mapping=mutableMapOf<Int,Photo>()
        return scene.copy(free=true,nodes=scene.nodes.map { n ->
            if(n.kind!=Kind.PHOTO) n else n.copy(photo=mapping.getOrPut(n.photo.id) { photos[mapping.size%photos.size] },
                manual=null,panX=0f,panY=0f,zoom=1f,turns=0)
        }).protectSubjects().first
    }
    fun saveStyle(name:String,node:Node) {
        val n=node.copy(photo=graphic,kind=Kind.SHAPE,contour=emptyList(),roll=0)
        library.edit().putString("style/$name",encode(Album(emptyList(),emptyList(),emptyList()),Draft(Scene(1,0,listOf(n),0,Format.PORTRAIT),0,0),0)).apply()
    }
    fun applyStyle(name:String,node:Node):Node {
        val n=parse(JSONObject(requireNotNull(library.getString("style/$name",null))),true).second.scene.nodes.first()
        return node.copy(finish=n.finish,look=n.look,strength=n.strength,grain=n.grain,vignette=n.vignette,leak=n.leak,
            frame=if(node.roll==0) n.frame else node.frame)
    }

    // Newest first and read on demand. Blank drafts are skipped.
    fun designs(): Sequence<Long> = ids().asSequence().filter { id ->
        runCatching {
            val data=load(id)
            data.getJSONArray("layers").length()>0 || decodeVideos(data).isNotEmpty()
        }.getOrDefault(false)
    }

    fun count():Int { migrate(); return drafts.ids().size+posts.ids().size }

    fun entries(posts:Boolean):List<ProjectEntry> {
        migrate()
        val store=if(posts) this.posts else drafts
        return store.ids().map { id ->
            // Damaged ones are listed too, or nobody could remove them.
            entry(id,posts,runCatching { JSONObject(store.read(id)) }.getOrNull(),0)
        }
    }

    private fun entry(id:Long,post:Boolean,data:JSONObject?,until:Long):ProjectEntry {
        val key=if(post) "post:$id" else id.toString()
        return ProjectEntry(id,post,data?.optInt("pages",1) ?: 0,data?.optBoolean("exported")==true,
            library.getString("name:$key","").orEmpty(),library.getBoolean("star:$key",false),until,library.getInt("number:$key",0),data==null)
    }

    private fun load(id:Long,post:Boolean=false):JSONObject {
        migrate()
        return JSONObject((if(post) posts else drafts).read(id))
    }
    private fun read(entry:ProjectEntry)=if(entry.until==0L) load(entry.id,entry.post)
        else JSONObject(documents(entry.post).readRemoved(entry.id,entry.until))
    fun copyPost(entry:ProjectEntry)=parse(read(entry))

    fun thumbnail(entry:ProjectEntry,page:Int,width:Int):Bitmap {
        val (album,draft)=parse(read(entry),true)
        val scene=draft.scene
        val output=Bitmap.createBitmap(width,(width*scene.format.height).toInt(),Bitmap.Config.ARGB_8888)
        val images=mutableMapOf<Int,Bitmap>()
        drawVideoPage(Canvas(output),width.toFloat(),scene,page,scene.videos[page]?.let { context.videoPoster(it) }) { i ->
            images.getOrPut(i) {
                val uri=album.uris.getOrNull(i)
                when {
                    uri==null -> sample(i)
                    uri.scheme=="sample" -> sample(uri.schemeSpecificPart.toInt())
                    else -> picture(uri,width*2) ?: unreadable()
                }
            }
        }
        return output
    }

    private fun fontKeys(data:JSONObject):List<String> {
        val layers=data.getJSONArray("layers")
        return (0 until layers.length()).mapNotNull { index ->
            val layer=layers.getJSONArray(index)
            layer.optString(31,"").takeIf { it.isNotEmpty() && layer.optString(21)==Kind.TEXT.name }
        }.distinct().also { require(it.size<=64) }
    }

    /**
     * Returns how many photos could not be read. A damaged file is copied as it is, and a missing one stays empty.
     * [check] runs all the time and may throw to stop halfway.
     */
    fun backup(id: Long, destination: Uri, post: Boolean=false, check: ()->Unit={}): Int {
        val fresh=runCatching { context.contentResolver.openFileDescriptor(destination,"r")?.use { it.statSize } }.getOrNull()==0L
        try { return pack(id,destination,post,fresh,check) } catch(e:Throwable) {
            // The picker already created it. Without this, an empty or half-written file would stay there.
            if(fresh) runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver,destination) }
            throw e
        }
    }

    private fun pack(id: Long, destination: Uri, post: Boolean, fresh: Boolean, check: ()->Unit): Int {
        val key = if(post) "post:$id" else id.toString()
        val data = load(id,post).put("name",library.getString("name:$key","").orEmpty())
        // Older versions ignore these two and restore a post as a draft.
        if(post) data.put("post",true)
        if(library.getBoolean("star:$key",false)) data.put("favorite",true)
        val files = data.getJSONArray("files")
        val sources = List(files.length()) { Uri.parse(files.getString(it)) }
        val root = photoRoot.canonicalPath + "/"
        sources.forEachIndexed { i, uri ->
            if (uri.scheme != "sample") {
                require(uri.scheme=="file" && File(requireNotNull(uri.path)).canonicalPath.startsWith(root))
                files.put(i,"media/$i"+if(uri.path!!.endsWith(".svg")) ".svg" else "")
            }
        }
        val clips=decodeVideos(data)
        val videoFiles=clips.mapValues { (_,clip) ->
            val uri=Uri.parse(clip.source)
            val file=File(requireNotNull(uri.path)).canonicalFile
            require(uri.scheme=="file" && file.path.startsWith(root) && file.isFile && file.length() in 1..MAX_VIDEO_BYTES)
            file
        }
        if(clips.isNotEmpty()) data.put("videos",encodeVideos(clips.mapValues { (page,clip) -> clip.copy(source="video/$page") }))
        val manifest = data.toString().toByteArray()
        require(manifest.size<=4*1024*1024 && sources.size<=24)
        val total = sources.sumOf { if(it.scheme=="file") File(it.path!!).length() else 0L } + videoFiles.values.sumOf { it.length() }
        if(total>MAX_BACKUP_BYTES) throw BackupTooBig(total)
        val fonts = fontKeys(data)
        // Check every source before touching the destination.
        require(fonts.all { ImportedFonts.file(it).isFile })
        val lost = sources.count { it.scheme=="file" && picture(it,64)==null }
        writeBackup(destination,total,fresh,check) { out -> ZipOutputStream(Checked(out,check).buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("project.json"))
            zip.write(manifest)
            sources.forEachIndexed { i,uri ->
                if(uri.scheme=="file") {
                    zip.putNextEntry(ZipEntry(files.getString(i)))
                    val file=File(uri.path!!)
                    if(file.canRead() && (file.extension!="svg" || file.length()<=MAX_SVG_BYTES)) file.inputStream().use { it.copyTo(zip) }
                }
            }
            videoFiles.toSortedMap().forEach { (page,file) ->
                zip.putNextEntry(ZipEntry("video/$page"))
                file.inputStream().use { it.copyTo(zip) }
            }
            fonts.forEach { key ->
                zip.putNextEntry(ZipEntry("fonts/$key"))
                ImportedFonts.file(key).inputStream().use { it.copyTo(zip) }
            }
            zip.putNextEntry(ZipEntry("complete"))
        } }
        return lost
    }

    private class Checked(out:java.io.OutputStream,private val check:()->Unit):java.io.FilterOutputStream(out) {
        override fun write(b:ByteArray,off:Int,len:Int) { check();out.write(b,off,len) }
    }

    // A file that replaces another one is built apart first, so that a failure never spoils the older backup.
    // A new one is written directly.
    private fun writeBackup(destination:Uri,size:Long,fresh:Boolean,check:()->Unit,write:(java.io.OutputStream)->Unit) {
        val resolver=context.contentResolver
        fun open()=requireNotNull(resolver.openOutputStream(destination,"wt"))
        try {
            if(fresh) open().use(write) else {
                if(context.cacheDir.usableSpace<size+(16L shl 20)) throw BackupNoSpace()
                // Its name is removed at once. Nobody can delete or empty it meanwhile, and nothing is left if the app closes.
                val temp=File.createTempFile("chroma-backup-",".zip",context.cacheDir)
                java.io.RandomAccessFile(temp,"rw").use { file ->
                    check(temp.delete())
                    write(object:java.io.FilterOutputStream(java.io.FileOutputStream(file.fd)) {
                        override fun write(b:ByteArray,off:Int,len:Int)=out.write(b,off,len)
                        override fun close()=flush()
                    })
                    // Both copies are together for a moment. Opening the older one to write empties it, so look first.
                    val free=runCatching { resolver.openFileDescriptor(destination,"r")?.use {
                        val disk=android.system.Os.fstatvfs(it.fileDescriptor)
                        spaceFor(it.statSize,disk.f_blocks,disk.f_bavail*disk.f_frsize)
                    } }.getOrNull()
                    if(free!=null && free<file.length()) throw BackupNoSpace()
                    file.seek(0)
                    open().use { out -> java.io.FileInputStream(file.fd).copyTo(Checked(out,check)) }
                }
            }
        } catch(e:Exception) { throw if(e.isFullPhone()) BackupNoSpace(e) else e }
    }

    /** Files left behind if Android closed the app during an export. */
    fun clearTemporary() {
        context.cacheDir.listFiles { file -> file.name.startsWith("chroma-export-") }
            ?.forEach { it.delete() }
    }

    // Only extract numbered assets into a fresh private directory. Never use an archive path on disk.
    fun restore(source: Uri, check: ()->Unit={}): Restored {
        val dir = File(photoRoot,java.util.UUID.randomUUID().toString())
        check(dir.mkdirs())
        try {
            val data = ZipInputStream(requireNotNull(context.contentResolver.openInputStream(source)).buffered()).use { zip ->
                fun extract(out: java.io.OutputStream, limit:Long):Long {
                    val buffer = ByteArray(32768)
                    var total=0L
                    while(true) {
                        check()
                        val count=zip.read(buffer)
                        if(count<0) return total
                        total+=count
                        require(total<=limit)
                        out.write(buffer,0,count)
                    }
                }
                require(zip.nextEntry?.name=="project.json")
                val bytes=java.io.ByteArrayOutputStream()
                extract(bytes,4194304L)
                val json=try { JSONObject(bytes.toString("UTF-8")) }
                    catch(e:StackOverflowError) { throw IllegalArgumentException("Respaldo demasiado complejo",e) }
                val files=json.getJSONArray("files")
                require(json.getInt("version") in 1..2 && files.length()<=24 && json.getInt("pages") in 1..12)
                require(json.getInt("page") in 0 until json.getInt("pages"))
                require(json.getJSONArray("layers").length()<=2048)
                var remaining=MAX_BACKUP_BYTES
                for(i in 0 until files.length()) {
                    val name=files.getString(i)
                    if(name.matches(Regex("sample:[0-5]"))) continue
                    require(name=="media/$i" || name=="media/$i.svg")
                    require(zip.nextEntry?.name==name)
                    val svg=name.endsWith(".svg")
                    val file=File(dir,if(svg) "$i.svg" else "$i")
                    remaining-=file.outputStream().use { out -> extract(out,if(svg) minOf(remaining,MAX_SVG_BYTES.toLong()) else remaining).also { out.fd.sync() } }
                    files.put(i,Uri.fromFile(file).toString())
                }
                val videos=decodeVideos(json).toSortedMap().mapValues { (page,clip) ->
                    require(clip.source=="video/$page" && zip.nextEntry?.name==clip.source)
                    val file=File(dir,"clip-$page")
                    remaining-=file.outputStream().use { out -> extract(out,minOf(remaining,MAX_VIDEO_BYTES)).also { out.fd.sync() } }
                    val actual=context.inspectVideo(Uri.fromFile(file))
                    require(clip.endMs<=actual.durationMs)
                    actual.copy(startMs=clip.startMs,endMs=clip.endMs,muted=clip.muted,layer=clip.layer)
                }
                if(videos.isNotEmpty()) json.put("videos",encodeVideos(videos))
                fontKeys(json).forEach { key ->
                    require(zip.nextEntry?.name=="fonts/$key")
                    val font=File(dir,"font.tmp")
                    remaining-=font.outputStream().use { extract(it,minOf(remaining,ImportedFonts.maxBytes.toLong())) }
                    try { font.inputStream().use { ImportedFonts.install(it,key) } } finally { font.delete() }
                }
                require(zip.nextEntry?.name=="complete" && zip.read()==-1 && zip.nextEntry==null)
                json
            }
            val loaded=parse(data)
            for(node in loaded.second.scene.nodes) {
                require(node.kind!=Kind.PHOTO || node.photo.id in loaded.first.images.indices)
                require(node.kind!=Kind.TEXT || node.font in Lettering.entries.indices)
                require(node.inRange())
            }
            loaded.second.scene.tryDrawing(loaded.first.images::get)
            return Restored(loaded.first,loaded.second,loaded.third,data.optString("name").trim().take(60),
                data.optBoolean("post"),data.optBoolean("exported"),data.optBoolean("favorite"),dir)
        } catch(e:Throwable) {
            dir.deleteRecursively()
            throw e
        }
    }

    fun markOpened(id:Long) { prefs.edit().putLong("last",id).apply() }

    fun open(id: Long) = parse(load(id))

    // Null when the file is missing or damaged. Running out of memory is not that, so it is not caught.
    private fun picture(uri:Uri,limit:Int):Bitmap? = try { context.decode(uri,limit) }
        catch(e:Exception) { android.util.Log.w("CHROMA","Foto ilegible",e); null }

    private fun parse(data:JSONObject,metadataOnly:Boolean=false): Triple<Album,Draft,Int> {
        require(data.getInt("version") in 1..2)
        val files = data.getJSONArray("files")
        val uris = List(files.length()) { Uri.parse(files.getString(it)) }
        var lost = 0
        val album = if(metadataOnly) Album(emptyList(),uris,List(if(uris.isEmpty()) 6 else uris.size) {
            Photo(it,1f,0)
        }) else Album(when {
            data.optBoolean("empty") -> emptyList()
            uris.isEmpty() -> List(6,::sample)
            else -> uris.map { if(it.scheme=="sample") sample(it.schemeSpecificPart.toInt()) else picture(it,900) ?: unreadable().also { lost++ } }
        },uris).copy(lost=lost)
        val layers = data.getJSONArray("layers")
        val nodes = List(layers.length()) { index ->
            val a = layers.getJSONArray(index)
            Node(if (a.getInt(0)<0) graphic else album.photos[a.getInt(0)],a.getDouble(1).toFloat(),a.getDouble(2).toFloat(),
                a.getDouble(3).toFloat(),a.getDouble(4).toFloat(),a.getDouble(5).toFloat(),a.getInt(6),
                Frame.valueOf(a.optString(7,"NONE")),a.optDouble(8,0.0).toFloat(),a.optDouble(9,0.0).toFloat(),
                a.optDouble(10,0.0).toFloat(),a.optInt(11),a.optInt(12),
                Look.valueOf(a.optString(13,"ORIGINAL")),a.optDouble(14,1.0).toFloat(),
                a.optDouble(15,0.0).toFloat(),a.optDouble(16,0.0).toFloat(),a.optDouble(17,0.0).toFloat(),
                a.optBoolean(18),if (a.optDouble(19,-1.0)>=0) Focus(a.getDouble(19).toFloat(),a.getDouble(20).toFloat()) else null,
                Kind.valueOf(a.optString(21,"PHOTO")),a.optString(22,""),a.optInt(23,0xff19191b.toInt()),
                Cut.valueOf(a.optString(24,"RECT")),a.optDouble(25,1.0).toFloat(),a.optBoolean(26),a.optInt(27),a.optInt(28),
                a.optJSONArray(29)?.let { path -> List(path.length()) { j ->
                    val pt=path.getJSONArray(j)
                    Vertex(pt.getDouble(0).toFloat(),pt.getDouble(1).toFloat())
                }.takeIf(::validContour) }.orEmpty(),
                a.optJSONArray(30)?.let { f ->
                    fun amount(i:Int,min:Float=0f)=f.optDouble(i,0.0).toFloat().coerceIn(min,1f)
                    Finish(amount(0,-1f),amount(1,-1f),amount(2,-1f),amount(3),amount(4),amount(5),f.optInt(6,-1))
                } ?: Finish(),a.optString(31,""),a.optDouble(32,-100.0).toFloat(),a.optDouble(33,100.0).toFloat())
        }
        val scene = Scene(data.getInt("pages"),data.getInt("background"),nodes,data.getInt("seed"),
            Format.valueOf(data.getString("format")),data.optBoolean("collage"),data.optBoolean("strip"),data.optBoolean("free"),
            data.optJSONObject("backgrounds")?.let { colors ->
                colors.keys().asSequence().associate { it.toInt() to colors.getInt(it) }
            } ?: emptyMap(),
            if(data.optString("mode")==ProjectMode.STORY.name && data.getString("format")==Format.STORY.name)
                ProjectMode.STORY else ProjectMode.CAROUSEL,decodeVideos(data))
        return Triple(album,Draft(scene,data.getInt("style"),data.getInt("round")),data.getInt("page"))
    }
}
