package dev.chroma.smoke

const val MAX_CLIP_MS = 30_000L
internal const val MAX_VIDEO_BYTES = 256L * 1024 * 1024

data class VideoClip(val source:String,val durationMs:Long,val aspect:Float,val hasAudio:Boolean,
    val startMs:Long=0,val endMs:Long=minOf(durationMs,MAX_CLIP_MS),val muted:Boolean=false,
    val layer:Int=0) {
    init {
        require(durationMs>0 && startMs in 0 until endMs && endMs<=durationMs && endMs-startMs<=MAX_CLIP_MS)
        require(aspect.isFinite() && aspect>0f && layer>=0)
    }
}
