package dev.chroma.smoke

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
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

private fun milliseconds(value:Long):String =
    String.format(java.util.Locale.ROOT,"%.2f s",value/1000.0)

@Composable
internal fun ClipEditor(clip:VideoClip,layerStops:List<Int>,existing:Boolean,close:()->Unit,
    replace:()->Unit,remove:()->Unit,save:(VideoClip)->Unit) {
    var start by remember(clip) { mutableLongStateOf(clip.startMs) }
    var end by remember(clip) { mutableLongStateOf(clip.endMs) }
    var muted by remember(clip) { mutableStateOf(clip.muted) }
    val layers=layerStops.lastIndex
    var layer by remember(clip,layerStops) { mutableIntStateOf(layerStops.indexOfLast { it<=clip.layer }.coerceAtLeast(0)) }
    val duration=clip.durationMs
    AlertDialog(onDismissRequest=close,title={Text("Video de la página")},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("Inicio ${milliseconds(start)} · Fin ${milliseconds(end)}")
            Text("Duración ${milliseconds(end-start)} de un máximo de 30 s")
            if(duration>1) {
                Text("Inicio")
                Slider(start.toFloat(),{
                    val length=end-start
                    start=it.toLong().coerceIn(0,duration-1)
                    end=minOf(start+length,duration)
                },valueRange=0f..(duration-1).toFloat())
                Text("Fin")
                val limit=minOf(duration,start+MAX_CLIP_MS)
                if(limit>start+1) Slider(end.toFloat(),{
                    end=it.toLong().coerceIn(start+1,limit)
                },valueRange=(start+1).toFloat()..limit.toFloat())
            }
            if(clip.hasAudio) Row(verticalAlignment=Alignment.CenterVertically) {
                Text("Silenciar",Modifier.weight(1f))
                Switch(muted,{muted=it})
            }
            if(layers>0) {
                Text("Capas debajo del video · $layer de $layers")
                Slider(layer.toFloat(),{layer=kotlin.math.round(it).toInt()},
                    valueRange=0f..layers.toFloat(),steps=maxOf(0,layers-1))
            }
            if(existing) Row {
                TextButton(onClick=replace) { Text("Cambiar video") }
                TextButton(onClick=remove) { Text("Quitar video") }
            }
        }
    },confirmButton={ Button(onClick={save(clip.copy(startMs=start,endMs=end,muted=muted,layer=layerStops[layer]))}) {
        Text("Aplicar")
    } },dismissButton={ TextButton(onClick=close) { Text("Cancelar") } })
}

@Composable
internal fun rememberVideoPosters(scene:Scene):Map<Int,Bitmap?> {
    val context=LocalContext.current
    val requests=scene.videos.mapValues { (_,clip) -> clip.source to clip.startMs }
    return key(requests) {
        val artwork by produceState(emptyMap<Int,Bitmap?>()) {
            if(requests.isNotEmpty()) value=withContext(Dispatchers.IO) {
                scene.videos.mapValues { (_,clip) -> context.videoPoster(clip) }
            }
        }
        artwork
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun ClipPreview(scene:Scene,album:Album,page:Int,modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val clip=scene.videos.getValue(page)
    val player=remember(context,scene,page) { context.videoPlayer() }
    var failure by remember(player) { mutableStateOf<String?>(null) }
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(player,lifecycle) {
        val observer=androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP) player.pause()
        }
        lifecycle.addObserver(observer)
        player.addListener(object:Player.Listener {
            override fun onPlayerError(error:PlaybackException) { failure="No se pudo reproducir este video." }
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
            failure=if(error is UnsupportedHdrVideo) "El video HDR aún no es compatible. Elige una copia SDR."
                else "No se pudo reproducir este video."
        }
    }
    Box(modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        val error=failure
        if(error!=null) Text(error)
        else AndroidView(factory={ PlayerView(it).apply { useController=true } },
            modifier=Modifier.fillMaxSize(),update={ it.player=player },onRelease={ it.player=null })
    }
}
