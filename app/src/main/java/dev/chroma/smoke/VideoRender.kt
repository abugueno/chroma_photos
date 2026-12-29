package dev.chroma.smoke

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultMuxer
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.isActive

private fun videoBounds(width:Float,height:Float,aspect:Float):RectF {
    val w=minOf(width,height*aspect)
    val h=w/aspect
    return RectF((width-w)/2,(height-h)/2,(width+w)/2,(height+h)/2)
}

private fun Scene.belowVideo(clip:VideoClip)=copy(nodes=nodes.take(clip.layer))
private fun Scene.aboveVideo(clip:VideoClip)=copy(nodes=nodes.drop(clip.layer),background=Color.TRANSPARENT,backgrounds=emptyMap())

internal fun drawVideoPage(canvas:Canvas,width:Float,scene:Scene,page:Int,poster:Bitmap?,image:(Int)->Bitmap) {
    val clip=scene.videos[page]
    if(clip==null) {
        renderer.draw(canvas,width,scene,page,image)
        return
    }
    renderer.draw(canvas,width,scene.belowVideo(clip),page,image)
    val rect=videoBounds(width,width*scene.format.height,clip.aspect)
    val paint=Paint(Paint.FILTER_BITMAP_FLAG).apply { color=Color.DKGRAY }
    if(poster==null) canvas.drawRect(rect,paint) else canvas.drawBitmap(poster,null,rect,paint)
    renderer.draw(canvas,width,scene.aboveVideo(clip),page,image)
}

@UnstableApi
private val softwareFirst=MediaCodecSelector { mime,secure,tunneling ->
    val decoders=MediaCodecSelector.DEFAULT.getDecoderInfos(mime,secure,tunneling)
    if(mime.startsWith("video/")) decoders.sortedByDescending { it.softwareOnly } else decoders
}

private val emulator get() = Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish")

@UnstableApi
internal fun videoEffects(scene:Scene,page:Int,image:(Int)->Bitmap):List<Effect> {
    val clip=scene.videos.getValue(page)
    val width=scene.format.widthPx
    val height=scene.format.heightPx
    val overlay=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(overlay)
    canvas.save()
    canvas.clipOutRect(videoBounds(width.toFloat(),height.toFloat(),clip.aspect))
    renderer.draw(canvas,width.toFloat(),scene.belowVideo(clip),page,image)
    canvas.restore()
    renderer.draw(canvas,width.toFloat(),scene.aboveVideo(clip),page,image)
    return listOf(Presentation.createForWidthAndHeight(width,height,Presentation.LAYOUT_SCALE_TO_FIT),
        OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(overlay))))
}

@UnstableApi
internal fun VideoClip.mediaItem(export:Boolean=false):MediaItem {
    val end=if(export && hasAudio && !muted) minOf(endMs,startMs+MAX_CLIP_MS-25) else endMs
    return MediaItem.Builder().setUri(Uri.parse(source)).setClippingConfiguration(
        MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(end).build()
    ).build()
}

@UnstableApi
internal fun Context.videoPlayer():ExoPlayer {
    val factory=DefaultRenderersFactory(this).setEnableDecoderFallback(true)
    if(emulator) factory.setMediaCodecSelector(softwareFirst)
    return ExoPlayer.Builder(this,factory).build()
}

@UnstableApi
internal suspend fun Context.renderVideo(scene:Scene,page:Int,output:File,image:(Int)->Bitmap) {
    val clip=scene.videos.getValue(page)
    val effects=withContext(Dispatchers.IO) { videoEffects(scene,page,image) }
    withContext(Dispatchers.Main.immediate) {
        var active:Transformer?=null
        try {
            suspendCancellableCoroutine<Unit> { continuation ->
                val builder=Transformer.Builder(this@renderVideo).setPortraitEncodingEnabled(true)
                    .setMuxerFactory(DefaultMuxer.Factory().setVideoDurationUs((clip.endMs-clip.startMs)*1000))
                    .setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
                if(emulator) {
                    val decoder=DefaultDecoderFactory.Builder(this@renderVideo).setMediaCodecSelector(softwareFirst).build()
                    builder.setAssetLoaderFactory(DefaultAssetLoaderFactory(this@renderVideo,decoder,Clock.DEFAULT,
                        DefaultMediaSourceFactory(this@renderVideo),DataSourceBitmapLoader(this@renderVideo)))
                }
                val transformer=builder.addListener(object:Transformer.Listener {
                    override fun onCompleted(composition:Composition,result:ExportResult) {
                        if(continuation.isActive) continuation.resume(Unit)
                    }
                    override fun onError(composition:Composition,result:ExportResult,error:ExportException) {
                        if(continuation.isActive) continuation.resumeWithException(error)
                    }
                }).build()
                active=transformer
                val item=EditedMediaItem.Builder(clip.mediaItem(export=true)).setRemoveAudio(clip.muted)
                    .setEffects(Effects(emptyList(),effects)).build()
                transformer.start(item,output.absolutePath)
            }
        } finally {
            if(!kotlinx.coroutines.currentCoroutineContext().isActive) active?.cancel()
        }
    }
    withContext(Dispatchers.IO) {
        require(inspectVideo(Uri.fromFile(output)).durationMs in 1..MAX_CLIP_MS) { "El MP4 generado supera 30 segundos" }
    }
}
