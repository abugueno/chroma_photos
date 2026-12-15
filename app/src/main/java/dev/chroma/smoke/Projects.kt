package dev.chroma.smoke

import android.content.Context
import android.net.Uri
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

class Projects(private val context: Context) {
    private val prefs = context.getSharedPreferences("projects-v1", Context.MODE_PRIVATE)
    val last get() = prefs.getLong("last",0)
    fun ids() = prefs.all.keys.mapNotNull { it.toLongOrNull() }.sortedDescending()

    fun importAlbum(files: List<Uri>, vector: Boolean = false): Album {
        val dir = File(context.filesDir, "photos/${java.util.UUID.randomUUID()}")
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

    fun save(id: Long, album: Album, draft: Draft, page: Int) {
        val s = draft.scene
        val data = JSONObject().apply {
            put("version",1)
            put("free",s.free)
            put("backgrounds",JSONObject(s.backgrounds.mapKeys { it.key.toString() }))
            put("empty",album.images.isEmpty())
            put("collage",s.collage)
            put("strip",s.strip)
            put("files",JSONArray(album.uris.map { it.toString() }))
            put("format",s.format.name)
            put("page",page)
            put("pages",s.pages)
            put("background",s.background)
            put("style",draft.style)
            put("round",draft.round)
            put("seed",s.seed)
            put("layers",JSONArray(s.nodes.map {
                JSONArray(listOf(it.photo.id,it.x,it.y,it.w,it.h,it.zoom,it.turns,it.frame.name,it.panX,it.panY,it.tilt,it.roll,it.number,
                    it.look.name,it.strength,it.grain,it.vignette,it.leak,it.locked,it.manual?.x ?: -1f,it.manual?.y ?: -1f,
                    it.kind.name,it.text,it.ink,it.cut.name,it.opacity,it.hidden,it.group,it.font,JSONArray(it.contour.map { pt -> JSONArray(listOf(pt.x,pt.y)) })))
            }))
        }
        prefs.edit().putString(id.toString(),data.toString()).putLong("last",id).apply()
    }

    fun open(id: Long): Triple<Album,Draft,Int> {
        val data = JSONObject(requireNotNull(prefs.getString(id.toString(),null)))
        require(data.getInt("version")==1)
        val files = data.getJSONArray("files")
        val uris = List(files.length()) { Uri.parse(files.getString(it)) }
        val album = Album(when {
            data.optBoolean("empty") -> emptyList()
            uris.isEmpty() -> List(6,::sample)
            else -> uris.map { if(it.scheme=="sample") sample(it.schemeSpecificPart.toInt()) else context.decode(it,900) }
        },uris)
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
                }.takeIf(::validContour) }.orEmpty())
        }
        val scene = Scene(data.getInt("pages"),data.getInt("background"),nodes,data.getInt("seed"),
            Format.valueOf(data.getString("format")),data.optBoolean("collage"),data.optBoolean("strip"),data.optBoolean("free"),
            data.optJSONObject("backgrounds")?.let { colors ->
                colors.keys().asSequence().associate { it.toInt() to colors.getInt(it) }
            } ?: emptyMap())
        return Triple(album,Draft(scene,data.getInt("style"),data.getInt("round")),data.getInt("page"))
    }
}
