package dev.chroma.smoke

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

internal class UnsupportedHdrVideo : IllegalArgumentException()

internal fun isHdrTrack(mime:String?,transfer:Int):Boolean =
    mime=="video/dolby-vision" || transfer==MediaFormat.COLOR_TRANSFER_HLG ||
        transfer==MediaFormat.COLOR_TRANSFER_ST2084

internal fun Context.requireSdrVideo(uri:Uri) {
    val extractor=MediaExtractor()
    try {
        extractor.setDataSource(this,uri,null)
        for(index in 0 until extractor.trackCount) {
            val track=extractor.getTrackFormat(index)
            val mime=track.getString(MediaFormat.KEY_MIME)
            if(mime?.startsWith("video/")!=true) continue
            val transfer=if(track.containsKey(MediaFormat.KEY_COLOR_TRANSFER))
                track.getInteger(MediaFormat.KEY_COLOR_TRANSFER) else 0
            if(isHdrTrack(mime,transfer)) throw UnsupportedHdrVideo()
        }
    } finally { extractor.release() }
}

internal fun Context.inspectVideo(uri:Uri):VideoClip {
    val reader=MediaMetadataRetriever()
    try {
        reader.setDataSource(this,uri)
        fun number(key:Int)=requireNotNull(reader.extractMetadata(key)?.toLongOrNull())
        val duration=number(MediaMetadataRetriever.METADATA_KEY_DURATION)
        val width=number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
        val height=number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
        require(width>0 && height>0)
        val rotated=(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0)%180!=0
        return VideoClip(uri.toString(),duration,if(rotated) height.toFloat()/width else width.toFloat()/height,
            reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)=="yes")
    } finally { reader.release() }
}

internal fun Context.copyVideo(root:File,uri:Uri):VideoClip {
    val dir=File(root,UUID.randomUUID().toString())
    check(dir.mkdirs())
    val file=File(dir,"clip")
    try {
        requireNotNull(contentResolver.openInputStream(uri)).use { input ->
            file.outputStream().use { out ->
                val buffer=ByteArray(65536)
                var total=0L
                while(true) {
                    val count=input.read(buffer)
                    if(count<0) break
                    total+=count
                    require(total<=MAX_VIDEO_BYTES && dir.usableSpace>=count) { "Video demasiado grande o sin espacio" }
                    out.write(buffer,0,count)
                }
                out.fd.sync()
            }
        }
        val copied=Uri.fromFile(file)
        requireSdrVideo(copied)
        return inspectVideo(copied)
    } catch(error:Exception) {
        dir.deleteRecursively()
        throw error
    }
}

internal fun Context.videoPoster(clip:VideoClip):Bitmap? = runCatching {
    val reader=MediaMetadataRetriever()
    try {
        reader.setDataSource(this,Uri.parse(clip.source))
        val height=(640/clip.aspect).toInt().coerceIn(1,640)
        val width=(height*clip.aspect).toInt().coerceIn(1,640)
        if(android.os.Build.VERSION.SDK_INT>=27) reader.getScaledFrameAtTime(clip.startMs*1000,
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,width,height)
        else reader.getFrameAtTime(clip.startMs*1000,MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { full ->
            val scaled=Bitmap.createScaledBitmap(full,width,height,true)
            if(scaled!==full) full.recycle()
            scaled
        }
    } finally { reader.release() }
}.getOrNull()

internal fun encodeVideos(videos:Map<Int,VideoClip>)=JSONArray(videos.toSortedMap().map { (page,c) ->
    JSONArray(listOf(page,c.source,c.durationMs,c.aspect,c.hasAudio,c.startMs,c.endMs,c.muted,c.layer))
})

internal fun decodeVideos(data:JSONObject):Map<Int,VideoClip> {
    val entries=data.optJSONArray("videos") ?: return emptyMap()
    val pages=data.getInt("pages")
    require(entries.length()<=pages)
    return buildMap {
        repeat(entries.length()) { i ->
            val a=entries.getJSONArray(i)
            val page=a.getInt(0)
            require(page in 0 until pages && page !in this)
            put(page,VideoClip(a.getString(1),a.getLong(2),a.getDouble(3).toFloat(),
                a.getBoolean(4),a.getLong(5),a.getLong(6),a.getBoolean(7),a.getInt(8)))
        }
    }
}
