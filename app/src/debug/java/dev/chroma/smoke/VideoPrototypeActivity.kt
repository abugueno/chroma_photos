package dev.chroma.smoke

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Clock
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.ui.PlayerView
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.min

/** Debug-only probe. The input and result stay in this activity's private cache. */
@UnstableApi
class VideoPrototypeActivity : Activity() {
    private var player:ExoPlayer?=null
    private var transformer:Transformer?=null
    private lateinit var screen:PlayerView
    private lateinit var status:TextView
    private val source by lazy { File(cacheDir,"video-prototype-input.mp4") }
    private val output by lazy { File(cacheDir,"video-prototype-output.mp4") }
    private val maxMs=30_000L
    private val softwareDecoder by lazy { intent.getBooleanExtra("softwareDecoder",false) }
    private val decoderSelector=MediaCodecSelector { mime,secure,tunneling ->
        val decoders=MediaCodecSelector.DEFAULT.getDecoderInfos(mime,secure,tunneling)
        if(mime.startsWith("video/")) decoders.sortedByDescending { it.softwareOnly } else decoders
    }

    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        status=TextView(this).apply {
            gravity=Gravity.CENTER
            setTextColor(Color.WHITE)
            text="Leyendo clip"
        }
        screen=PlayerView(this).apply { useController=false }
        setContentView(LinearLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            orientation=LinearLayout.VERTICAL
            addView(status,LinearLayout.LayoutParams(-1,56))
            addView(screen,LinearLayout.LayoutParams(-1,0,1f))
        })
        val trimFrom=intent.getLongExtra("trimFromMs",0)
        val trimEnd=intent.getLongExtra("trimEndMs",-1)
        thread(name="video-prototype-metadata") {
            val probe=runCatching { readSource(trimFrom,trimEnd) }
            runOnUiThread {
                if(!isDestroyed && !isFinishing) probe.fold(::play) { fail(it) }
            }
        }
    }

    private data class Input(val media:MediaItem,val aspect:Float,val duration:Long,
        val startMs:Long,val hasAudio:Boolean)

    private fun readSource(start:Long,requestedEnd:Long):Input {
        require(source.isFile) { "Falta el clip de prueba" }
        val metadata=MediaMetadataRetriever()
        try {
            metadata.setDataSource(source.absolutePath)
            fun value(key:Int)=metadata.extractMetadata(key)?.toLongOrNull()
            val duration=requireNotNull(value(MediaMetadataRetriever.METADATA_KEY_DURATION))
            val width=requireNotNull(value(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH))
            val height=requireNotNull(value(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT))
            val rotation=value(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) ?: 0
            val end=if(requestedEnd<0) duration else requestedEnd
            require(start>=0 && end>start && end<=duration && end-start<=maxMs) {
                "El intervalo debe durar entre 1 ms y 30 s y quedar dentro del clip"
            }
            require(width>0 && height>0)
            val item=MediaItem.Builder().setUri(Uri.fromFile(source))
            if(start!=0L || end<duration) item.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder().setStartPositionMs(start).setEndPositionMs(end).build())
            val aspect=if(rotation%180L==0L) width.toFloat()/height else height.toFloat()/width
            Log.i(TAG,"input durationMs=$duration rotation=$rotation coded=${width}x$height interval=$start..$end")
            return Input(item.build(),aspect,end-start,start,
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)=="yes")
        } finally { metadata.release() }
    }

    private fun effects(aspect:Float):List<Effect> {
        val width=1080
        val height=1920
        val videoWidth=min(width.toFloat(),height*aspect)
        val videoHeight=videoWidth/aspect
        val left=(width-videoWidth)/2
        val top=(height-videoHeight)/2
        val overlay=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(overlay)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.rgb(211,43,59) }
        // The lower layer is visible everywhere except where the opaque video covers it.
        canvas.save()
        canvas.clipOutRect(left,top,left+videoWidth,top+videoHeight)
        canvas.drawRect(0f,height*.1f,width*.8f,height*.9f,paint)
        canvas.restore()
        // The upper layer overlaps both the lower layer and the fitted video.
        paint.color=Color.rgb(33,81,235)
        canvas.drawRect(width*.57f,height*.22f,width*.85f,height*.62f,paint)
        return listOf(Presentation.createForWidthAndHeight(width,height,Presentation.LAYOUT_SCALE_TO_FIT),
            OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(overlay))))
    }

    private fun play(input:Input) {
        status.text="Reproduciendo ${input.duration} ms"
        val renderers=DefaultRenderersFactory(this)
        if(softwareDecoder) renderers.setMediaCodecSelector(decoderSelector)
        val exo=ExoPlayer.Builder(this,renderers).build()
        player=exo
        screen.player=exo
        exo.setVideoEffects(effects(input.aspect))
        exo.setMediaItem(input.media)
        val started=SystemClock.elapsedRealtime()
        exo.addListener(object:Player.Listener {
            override fun onRenderedFirstFrame() {
                Log.i(TAG,"firstFrame elapsedMs=${SystemClock.elapsedRealtime()-started}")
            }
            override fun onPlaybackStateChanged(state:Int) {
                if(state==Player.STATE_ENDED) {
                    Log.i(TAG,"playbackEnded positionMs=${exo.currentPosition} elapsedMs=${SystemClock.elapsedRealtime()-started}")
                    screen.post { if(player===exo && !isDestroyed) {
                        releasePlayer()
                        export(input)
                    } }
                }
            }
            override fun onPlayerError(error:PlaybackException) { fail(error) }
        })
        exo.prepare()
        exo.play()
    }

    private fun export(input:Input) {
        output.delete()
        status.text="Exportando MP4"
        val started=SystemClock.elapsedRealtime()
        val builder=Transformer.Builder(this).setPortraitEncodingEnabled(true)
        if(softwareDecoder) {
            val decoder=DefaultDecoderFactory.Builder(this).setMediaCodecSelector(decoderSelector).build()
            builder.setAssetLoaderFactory(DefaultAssetLoaderFactory(this,decoder,Clock.DEFAULT,
                DefaultMediaSourceFactory(this),DataSourceBitmapLoader(this)))
        }
        val instance=builder.setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object:Transformer.Listener {
                override fun onCompleted(composition:Composition,result:ExportResult) {
                    transformer=null
                    val metadata=MediaMetadataRetriever()
                    try {
                        metadata.setDataSource(output.absolutePath)
                        val duration=metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull()
                        check(duration!=null && duration in 1..maxMs) { "El MP4 supera el límite o no se puede leer" }
                        status.text="MP4 listo"
                        Log.i(TAG,"exportDone elapsedMs=${SystemClock.elapsedRealtime()-started} durationMs=$duration bytes=${output.length()}")
                    } catch(error:Exception) {
                        output.delete()
                        fail(error)
                    } finally { metadata.release() }
                }
                override fun onError(composition:Composition,result:ExportResult,error:ExportException) {
                    transformer=null
                    output.delete()
                    fail(error)
                }
            }).build()
        transformer=instance
        // The last AAC access unit can extend past its timestamp by about 21 ms at 48 kHz.
        // Leave that room at the cap and check the container independently after muxing.
        val audioTailRoom=25L
        val media=if(input.hasAudio && input.duration>maxMs-audioTailRoom)
            input.media.buildUpon().setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(input.startMs).setEndPositionMs(input.startMs+maxMs-audioTailRoom).build()).build()
            else input.media
        val item=EditedMediaItem.Builder(media).setEffects(Effects(emptyList(),effects(input.aspect))).build()
        instance.start(item,output.absolutePath)
    }

    private fun fail(error:Throwable) {
        status.text=error.message ?: "Falló el prototipo"
        Log.e(TAG,"probeFailed",error)
    }

    private fun releasePlayer() {
        screen.player=null
        player?.release()
        player=null
    }

    override fun onStop() {
        player?.pause()
        super.onStop()
    }

    override fun onStart() {
        super.onStart()
        player?.play()
    }

    override fun onDestroy() {
        releasePlayer()
        transformer?.let { it.cancel();output.delete() }
        super.onDestroy()
    }

    private companion object { const val TAG="ChromaVideoProbe" }
}
