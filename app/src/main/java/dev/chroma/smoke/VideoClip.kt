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

/** Remaps the cut between lower and upper layers when whole layers are removed. */
internal fun Scene.withRetainedLayers(layers:List<IndexedValue<Node>>):Scene = copy(
    nodes=layers.map { it.value },
    videos=videos.mapValues { (_,clip) -> clip.copy(layer=layers.count { it.index<clip.layer }) }
)

internal fun Scene.withoutLayers(removed:Set<Int>):Scene =
    withRetainedLayers(nodes.withIndex().filterNot { it.index in removed })

internal fun Scene.moveLayers(ids:Set<Int>,toFront:Boolean):Scene {
    val moving=nodes.filterIndexed { i,_ -> i in ids }
    val fixed=withoutLayers(ids)
    if(toFront) return fixed.copy(nodes=fixed.nodes+moving)
    return fixed.copy(nodes=moving+fixed.nodes,
        videos=fixed.videos.mapValues { (_,clip) -> clip.copy(layer=clip.layer+moving.size) })
}
