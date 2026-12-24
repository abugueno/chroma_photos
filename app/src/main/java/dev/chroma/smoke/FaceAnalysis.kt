package dev.chroma.smoke

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlin.math.*

// Album creation always happens on a worker thread. Never persist facial coordinates.
fun analyzeAlbum(images: List<Bitmap>): List<Photo> {
    if (images.isEmpty()) return emptyList()
    val detector = runCatching {
        FaceDetection.getClient(FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).build())
    }.getOrNull()
    try {
        return images.mapIndexed { id, image ->
            val faces = runCatching {
                val input = InputImage.fromBitmap(image,0)
                Tasks.await(requireNotNull(detector).process(input)).map { face ->
                    val b = face.boundingBox
                    Focus(b.exactCenterX()/image.width,b.exactCenterY()/image.height,
                        b.width()*.55f/image.width,b.height()*.55f/image.height,true)
                }
            }.getOrElse {
                android.util.Log.w("CHROMA","Detector no disponible, se usará el detalle local",it)
                emptyList()
            }
            analyzer.analyze(id,image).copy(foci=faces.ifEmpty { listOf(detailPoint(image)) })
        }
    } finally { detector?.close() }
}

private fun detailPoint(image: Bitmap): Focus {
    val values = IntArray(48*48) { i ->
        val c = image.getPixel(i%48*image.width/48,i/48*image.height/48)
        ((c shr 16 and 255)*3+(c shr 8 and 255)*6+(c and 255))/10
    }
    var best = 0f
    var focus = Focus(.5f,.5f)
    for (y in 5..42 step 3) for (x in 5..42 step 3) {
        var energy = 0
        for (r in y-4..y+4) for (c in x-4..x+4) {
            val i = r*48+c
            energy += abs(values[i]-values[i-1])+abs(values[i]-values[i-48])
        }
        val score = energy*(1f-.012f*(abs(x-24)+abs(y-24)))
        if (score > best) {
            best = score
            focus = Focus(x/48f,y/48f)
        }
    }
    return focus
}
