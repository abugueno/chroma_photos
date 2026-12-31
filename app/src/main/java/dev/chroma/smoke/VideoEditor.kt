package dev.chroma.smoke

import android.graphics.Bitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private fun milliseconds(value:Long):String =
    String.format(java.util.Locale.ROOT,"%.2f s",value/1000.0)

@Composable
internal fun ClipEditor(clip:VideoClip,layerStops:List<Int>,existing:Boolean,close:()->Unit,
    replace:()->Unit,remove:()->Unit,save:(VideoClip)->Unit) {
    var start by rememberSaveable(clip) { mutableLongStateOf(clip.startMs) }
    var end by rememberSaveable(clip) { mutableLongStateOf(clip.endMs) }
    var muted by rememberSaveable(clip) { mutableStateOf(clip.muted) }
    val layers=layerStops.lastIndex
    var layer by rememberSaveable(clip,layerStops) { mutableIntStateOf(layerStops.indexOfLast { it<=clip.layer }.coerceAtLeast(0)) }
    val duration=clip.durationMs
    AlertDialog(onDismissRequest=close,title={Text(stringResource(R.string.page_video))},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.clip_range,milliseconds(start),milliseconds(end)))
            Text(stringResource(R.string.clip_length,milliseconds(end-start)))
            if(duration>1) {
                Text(stringResource(R.string.start))
                Slider(start.toFloat(),{
                    val length=end-start
                    start=it.toLong().coerceIn(0,duration-1)
                    end=minOf(start+length,duration)
                },valueRange=0f..(duration-1).toFloat())
                Text(stringResource(R.string.end))
                val limit=minOf(duration,start+MAX_CLIP_MS)
                if(limit>start+1) Slider(end.toFloat(),{
                    end=it.toLong().coerceIn(start+1,limit)
                },valueRange=(start+1).toFloat()..limit.toFloat())
            }
            if(clip.hasAudio) Row(verticalAlignment=Alignment.CenterVertically) {
                Text(stringResource(R.string.mute),Modifier.weight(1f))
                Switch(muted,{muted=it})
            }
            if(layers>0) {
                Text(stringResource(R.string.layers_below,layer,layers))
                Slider(layer.toFloat(),{layer=kotlin.math.round(it).toInt()},
                    valueRange=0f..layers.toFloat(),steps=maxOf(0,layers-1))
            }
            if(existing) Row {
                TextButton(onClick=replace) { Text(stringResource(R.string.change_video)) }
                TextButton(onClick=remove) { Text(stringResource(R.string.remove_video)) }
            }
        }
    },confirmButton={ MainButton(onClick={save(clip.copy(startMs=start,endMs=end,muted=muted,layer=layerStops[layer]))}) {
        Text(stringResource(R.string.apply))
    } },dismissButton={ TextButton(onClick=close) { Text(stringResource(R.string.cancel)) } })
}

internal data class PosterKey(val source:String,val startMs:Long,val aspect:Float)
private fun VideoClip.posterKey()=PosterKey(source,startMs,aspect)

internal fun Scene.posterRequests(visible:IntRange):Map<Int,PosterKey> =
    videos.filterKeys { it in visible }.mapValues { (_,clip) -> clip.posterKey() }

internal data class VideoPoster(val bitmap:Bitmap?)

internal class VideoPosterCache(private val decode:(VideoClip)->Bitmap?) {
    private companion object { val decoding=Mutex() }
    private val cache=object:android.util.LruCache<PosterKey,VideoPoster>(8*1024*1024) {
        override fun sizeOf(key:PosterKey,value:VideoPoster)=value.bitmap?.allocationByteCount ?: 64
    }

    operator fun get(key:PosterKey):VideoPoster? = cache.get(key)

    suspend fun load(key:PosterKey,clip:VideoClip):VideoPoster = withContext(Dispatchers.IO) {
        // The platform decoder cannot be interrupted. Cache its result before returning
        // to the caller, which may have cancelled while the frame was being decoded.
        decoding.withLock {
            cache.get(key) ?: VideoPoster(decode(clip)).also { cache.put(key,it) }
        }
    }
}

@Composable
internal fun rememberVideoPosters(scene:Scene,visible:IntRange):Map<Int,Bitmap?> {
    val context=LocalContext.current
    val cache=remember(context) { VideoPosterCache(context::videoPoster) }
    val requests=scene.posterRequests(visible)
    val artwork by produceState(emptyMap<PosterKey,VideoPoster>(),requests,cache) {
        val clips=requests.entries.associate { (page,key) -> key to scene.videos.getValue(page) }
        val visiblePosters=clips.keys.mapNotNull { key -> (cache[key] ?: value[key])?.let { key to it } }.toMap().toMutableMap()
        value=visiblePosters.toMap()
        for((key,clip) in clips) {
            if(key in visiblePosters) continue
            val poster=cache.load(key,clip)
            visiblePosters[key]=poster
            value=visiblePosters.toMap()
        }
    }
    return requests.mapValues { (_,key) -> artwork[key]?.bitmap ?: cache[key]?.bitmap }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun ClipPreview(scene:Scene,album:Album,page:Int,modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val clip=scene.videos.getValue(page)
    val player=remember(context,scene,page) { context.videoPlayer() }
    var failure by remember(player) { mutableStateOf<Int?>(null) }
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(player,lifecycle) {
        val observer=androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP) player.pause()
        }
        lifecycle.addObserver(observer)
        player.addListener(object:Player.Listener {
            override fun onPlayerError(error:PlaybackException) { failure=R.string.video_unplayable }
        })
        onDispose { lifecycle.removeObserver(observer);player.release() }
    }
    LaunchedEffect(player,album) {
        try {
            val effects=withContext(Dispatchers.IO) {
                context.requireSdrVideo(android.net.Uri.parse(clip.source))
                videoEffects(scene,page,reusing { context.originalPhoto(album,it) })
            }
            player.setVideoEffects(effects)
            player.volume=if(clip.muted) 0f else 1f
            player.setMediaItem(clip.mediaItem())
            player.prepare()
        } catch(error:Exception) {
            if(error is kotlinx.coroutines.CancellationException) throw error
            failure=if(error is UnsupportedHdrVideo) R.string.hdr_unsupported else R.string.video_unplayable
        }
    }
    Box(modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        val error=failure
        if(error!=null) Text(stringResource(error))
        else AndroidView(factory={ PlayerView(it).apply { useController=true } },
            modifier=Modifier.fillMaxSize(),update={ it.player=player },onRelease={ it.player=null })
    }
}
