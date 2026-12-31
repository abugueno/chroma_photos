package dev.chroma.smoke

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlin.math.*

val analyzer = PhotoIntelligence<Bitmap> { id, image ->
    val bins = IntArray(512)
    var sum = 0.0
    var squares = 0.0
    var saturation = 0.0
    val samples = 48.0*48
    for (i in 0 until 48) for (j in 0 until 48) {
        val c = image.getPixel(i * image.width / 48, j * image.height / 48)
        val r = Color.red(c)
        val g = Color.green(c)
        val b = Color.blue(c)
        val light = (.2126*r + .7152*g + .0722*b)/255
        sum += light
        squares += light*light
        saturation += (maxOf(r,g,b)-minOf(r,g,b)).toDouble()/maxOf(1,r,g,b)
        bins[(Color.red(c) / 32) * 64 + (Color.green(c) / 32) * 8 + Color.blue(c) / 32]++
    }
    val k = bins.indices.maxBy { bins[it] }
    Photo(id, image.width.toFloat()/image.height, Color.rgb(k/64*32+16,k/8%8*32+16,k%8*32+16),
        sum/samples, sqrt(max(0.0,squares/samples-(sum/samples).pow(2))), saturation/samples)
}

fun Context.decode(uri: Uri, limit: Int, precise:Boolean=false): Bitmap {
    if (uri.scheme=="file" && uri.lastPathSegment?.endsWith(".svg")==true)
        return renderVector(java.io.File(requireNotNull(uri.path)),limit)
    fun stream() = requireNotNull(contentResolver.openInputStream(uri))
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    stream().use { BitmapFactory.decodeStream(it, null, options) }
    require(options.outWidth > 0 && options.outHeight > 0)
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    while (max(options.outWidth, options.outHeight) / options.inSampleSize > limit) options.inSampleSize *= 2
    if(precise && options.inSampleSize>1) {
        options.inSampleSize/=2
        options.inDensity=max(options.outWidth,options.outHeight)
        options.inTargetDensity=limit*options.inSampleSize
        options.inScaled=true
    }
    val original = requireNotNull(stream().use { BitmapFactory.decodeStream(it, null, options) })
    val exif = runCatching { stream().use { ExifInterface(it) } }.getOrNull() ?: return original
    val matrix = Matrix()
    when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f,1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f,-1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f,1f) }
        ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(-90f); matrix.postScale(-1f,1f) }
    }
    return Bitmap.createBitmap(original, 0, 0, original.width, original.height, matrix, true)
}

fun sample(id: Int): Bitmap {
    val colors = listOf(0xffe27045,0xff264b53,0xffedb45e,0xffb9c9c4,0xff973e30,0xff303646)
    val image = Bitmap.createBitmap(840,1050,Bitmap.Config.ARGB_8888)
    val c = Canvas(image)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    c.drawColor(colors[id].toInt())
    p.color = 0xffffe8b6.toInt()
    c.drawCircle(240f + id%3*170, 265f+id*35, 155f, p)
    for (j in 0..3) {
        p.color = colors[(id+j+1)%6].toInt()
        val path = Path()
        path.moveTo(0f,1050f)
        for (x in 0..840 step 4) path.lineTo(x.toFloat(), 520f+j*130+125*sin(x/210f+id+j))
        path.lineTo(840f,1050f)
        path.close()
        c.drawPath(path,p)
    }
    return image
}

/** Shown in the place of a photo whose file is missing or damaged. The export never uses it. */
fun unreadable(): Bitmap = Bitmap.createBitmap(600,750,Bitmap.Config.ARGB_8888).also { image ->
    val c = Canvas(image)
    c.drawColor(0xff77777b.toInt())
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xffc4c4c8.toInt(); strokeWidth = 12f; style = Paint.Style.STROKE }
    c.drawRect(6f,6f,594f,744f,p)
    c.drawLine(0f,0f,600f,750f,p)
    c.drawLine(600f,0f,0f,750f,p)
}

fun interface RenderEngine {
    fun draw(canvas: Canvas, width: Float, scene: Scene, page: Int, image: (Int) -> Bitmap)
}

val renderer = RenderEngine { canvas, width, scene, page, image ->
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    canvas.save()
    canvas.clipRect(0f,0f,width,width*scene.format.height)
    canvas.drawColor(scene.backgrounds[page] ?: scene.background)
    for (n in scene.nodes.filter { !it.hidden && it.visible(page,if(it.frame != Frame.NONE || it.finish.shadow>0f) max(.08f,.02f*(it.w+it.h)+.05f*min(it.w,it.h)) else 0f) }) {
        val x = (n.x-page)*width
        val y = n.y*width
        val w = n.w*width
        val h = n.h*width
        val edge = min(w,h)
        canvas.save()
        if(n.clipMin> -100f || n.clipMax<100f) canvas.clipRect(x+n.clipMin*width,0f,x+n.clipMax*width,width*scene.format.height)
        canvas.rotate(n.tilt,x+w/2,y+h/2)
        if (n.opacity < 1f) canvas.saveLayerAlpha(x-edge*.06f,y-edge*.06f,x+w+edge*.06f,y+h+edge*.06f,(n.opacity*255).toInt())
        if (n.kind != Kind.PHOTO && n.kind != Kind.SLOT) {
            canvas.graphicLayer(n,RectF(x,y,x+w,y+h))
            if (n.opacity<1f) canvas.restore()
            canvas.restore()
            continue
        }
        val bitmap = if(n.kind==Kind.PHOTO) image(n.photo.id) else null
        val outer=RectF(x,y,x+w,y+h)
        val radius=edge*n.finish.radius*.5f
        val borderPath=when {
            n.contour.isNotEmpty() -> contourPath(n.contour,outer)
            n.cut!=Cut.RECT -> outline(n.cut,outer)
            else -> Path().apply { addRoundRect(outer,radius,radius,Path.Direction.CW) }
        }
        if(n.finish.shadow>0f) {
            val shade=Paint(Paint.ANTI_ALIAS_FLAG)
            repeat(10) { i ->
                shade.color=Color.argb((n.finish.shadow*(16-i)).toInt(),0,0,0)
                canvas.save()
                canvas.translate(edge*.012f,edge*(.012f+i*.004f))
                canvas.scale(1+i*.004f,1+i*.004f,outer.centerX(),outer.centerY())
                canvas.drawPath(borderPath,shade)
                canvas.restore()
            }
        }
        canvas.save()
        if(radius>0f && n.cut==Cut.RECT && n.contour.isEmpty()) canvas.clipPath(borderPath)
        if (n.frame != Frame.NONE) {
            // Successive translucent edges work on hardware and bitmap canvases.
            paint.color = 0x09000000
            for (step in 1..8) {
                val r = edge*step*.004f
                val side = if (n.roll > 0) 0f else r
                canvas.drawRect(x-side,y-r+edge*.014f,x+w+side,y+h+r+edge*.014f,paint)
            }
        }
        val window = aperture(n.frame,w,h)
        val border = window.left
        val vertical = window.top
        val iw = window.width
        val ih = window.height
        if (n.frame != Frame.NONE) {
            paint.color = if (n.frame == Frame.PRINT) 0xfffffcf4.toInt() else 0xff19181a.toInt()
            val radius = if (n.frame == Frame.PRINT) edge*.016f else 0f
            canvas.drawRoundRect(x,y,x+w,y+h,radius,radius,paint)
            val grain = kotlin.random.Random(n.photo.id)
            paint.color = if (n.frame == Frame.PRINT) 0x26806b51 else 0x20ffffff
            repeat(320) {
                canvas.drawCircle(x+grain.nextFloat()*w,y+grain.nextFloat()*h,edge*.0018f,paint)
            }
            if (n.frame == Frame.FILM) {
                paint.color = 0xffb7afa0.toInt()
                val holes = (w/(edge*.12f)).toInt().coerceIn(5,48)
                paint.textSize = edge*.068f
                paint.typeface = Typeface.MONOSPACE
                val number = if (n.number != 0) n.number else n.photo.id+1
                canvas.drawText(number.toString().padStart(2,'0'),x+edge*.035f,y+edge*.092f,paint)
                canvas.drawText("CH",x+w-edge*.13f,y+h-edge*.04f,paint)
                repeat(holes) { k ->
                    val cx = x+(k+.5f)*w/holes
                    for (cy in listOf(y+vertical/2,y+h-vertical/2)) {
                        if ((cy < y+h/2 && cx < x+edge*.17f) ||
                            (cy > y+h/2 && cx > x+w-edge*.17f)) continue
                        canvas.drawRoundRect(cx-edge*.028f,cy-edge*.037f,cx+edge*.028f,cy+edge*.037f,
                            edge*.009f,edge*.009f,paint)
                    }
                }
            }
        }
        if (n.frame == Frame.CRT) canvas.television(RectF(x,y,x+w,y+h),edge)
        if(bitmap==null) {
            paint.color=0xff85817d.toInt()
            canvas.drawRect(x+border,y+vertical,x+border+iw,y+vertical+ih,paint)
            paint.color=Color.WHITE
            paint.strokeWidth=edge*.018f
            val cx=x+border+iw/2
            val cy=y+vertical+ih/2
            val arm=edge*.08f
            canvas.drawLine(cx-arm,cy,cx+arm,cy,paint)
            canvas.drawLine(cx,cy-arm,cx,cy+arm,paint)
            canvas.restore()
            if(n.opacity<1f) canvas.restore()
            canvas.restore()
            continue
        }
        paint.color = Color.WHITE
        val odd = n.turns % 2 != 0
        val scale = max((if (odd) ih else iw)/bitmap.width, (if (odd) iw else ih)/bitmap.height) * n.zoom
        val halfW = bitmap.width * scale / 2
        val halfH = bitmap.height * scale / 2
        canvas.save()
        val aperture = RectF(x+border,y+vertical,x+border+iw,y+vertical+ih)
        if (n.frame == Frame.CRT) canvas.clipPath(Path().apply {
            addRoundRect(aperture,edge*.083f,edge*.083f,Path.Direction.CW)
        }) else canvas.clipRect(aperture)
        if (n.contour.isNotEmpty()) canvas.clipPath(contourPath(n.contour,aperture))
        else if (n.cut != Cut.RECT) canvas.clipPath(outline(n.cut,aperture))
        canvas.save()
        val dx = ((if (odd) halfH else halfW)-iw/2)*n.panX
        val dy = ((if (odd) halfW else halfH)-ih/2)*n.panY
        canvas.translate(x+border+iw/2+dx,y+vertical+ih/2+dy)
        canvas.rotate(n.turns * 90f)
        paint.colorFilter = n.colorTreatment()
        canvas.drawBitmap(bitmap,null,RectF(-halfW,-halfH,halfW,halfH),paint)
        paint.colorFilter = null
        canvas.restore()
        canvas.finishPhoto(n,aperture)
        canvas.restore()
        if(n.finish.border>0f) {
            canvas.clipPath(borderPath)
            canvas.drawPath(borderPath,Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style=Paint.Style.STROKE
                strokeWidth=edge*n.finish.border*.16f
                color=n.finish.borderColor
            })
        }
        canvas.restore()
        if (n.opacity<1f) canvas.restore()
        canvas.restore()
    }
    canvas.restore()
}

/** Draws every page in small, hidden layers included, and throws if one cannot be drawn. */
internal fun Scene.tryDrawing(image:(Int)->Bitmap) {
    val side=32
    val shown=copy(nodes=nodes.map { it.copy(hidden=false) })
    val sample=Bitmap.createBitmap(side,ceil(side*format.height).toInt(),Bitmap.Config.ARGB_8888)
    try { repeat(pages) { drawVideoPage(Canvas(sample),side.toFloat(),shown,it,null,image) } }
    finally { sample.recycle() }
}

/** Ink that reads well over whatever is already drawn where the layer will go, not only over the page color. */
internal fun Scene.inkOver(layer:Node,page:Int,image:(Int)->Bitmap):Int {
    val side=64
    val sample=Bitmap.createBitmap(side,ceil(side*format.height).toInt(),Bitmap.Config.ARGB_8888)
    try {
        renderer.draw(Canvas(sample),side.toFloat(),forOutput(),page,image)
        val left=((layer.x-page)*side).toInt().coerceIn(0,side-1)
        val top=(layer.y*side).toInt().coerceIn(0,sample.height-1)
        val right=((layer.x+layer.w-page)*side).toInt().coerceIn(left+1,side)
        val bottom=((layer.y+layer.h)*side).toInt().coerceIn(top+1,sample.height)
        val pixels=IntArray((right-left)*(bottom-top))
        sample.getPixels(pixels,0,right-left,left,top,right-left,bottom-top)
        fun mean(shift:Int)=pixels.sumOf { it shr shift and 255 }/pixels.size
        return readableInk((255 shl 24) or (mean(16) shl 16) or (mean(8) shl 8) or mean(0))
    } finally { sample.recycle() }
}

/** Writes the bytes itself: when compress() writes them, Android hides the reason of a failure, such as a full phone. */
internal fun Bitmap.writeJpeg(output:java.io.OutputStream) {
    val bytes=java.io.ByteArrayOutputStream()
    check(compress(Bitmap.CompressFormat.JPEG,95,bytes))
    bytes.writeTo(output)
}

/** Saves the pages and returns their files in page order. */
@androidx.media3.common.util.UnstableApi
internal suspend fun Context.export(design: Scene, folder: Uri?, pageIndex:Int?=null,
    image:(Int)->Bitmap,onProgress:suspend (ExportProgress)->Unit={}):List<Uri> {
    val scene=design.forOutput()
    val pages=scene.exportSteps(pageIndex)
    pages.forEach { step -> scene.videos[step.page]?.let { clip ->
        step.atStage(ExportStage.CHECK) { requireSdrVideo(Uri.parse(clip.source)) }
    } }
    val resolver=contentResolver
    val batch=System.currentTimeMillis()
    var result:Bitmap?=null
    val created=mutableListOf<Pair<ExportProgress,Uri>>()
    try {
        val stamp=java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss",java.util.Locale.US)
        for(step in pages) {
            currentCoroutineContext().ensureActive()
            onProgress(step)
            val page=step.page
            val taken=batch-page*1000L
            val mime=if(step.video) "video/mp4" else "image/jpeg"
            val extension=step.format.lowercase()
            val name="CHROMA_${batch}_${(page+1).toString().padStart(2,'0')}.$extension"
            val temp=step.atStage(ExportStage.SAVE) {
                java.io.File.createTempFile("chroma-export-",".$extension",cacheDir)
            }
            try {
                step.atStage(ExportStage.RENDER) {
                    if(step.video) {
                        check(temp.delete())
                        renderVideo(scene,page,temp,image)
                    } else {
                        val bitmap=result ?: Bitmap.createBitmap(scene.format.widthPx,scene.format.heightPx,
                            Bitmap.Config.ARGB_8888).also { result=it }
                        renderer.draw(Canvas(bitmap),bitmap.width.toFloat(),scene,page,image)
                        temp.outputStream().use { bitmap.writeJpeg(it) }
                        val time=stamp.format(java.util.Date(taken))
                        ExifInterface(temp.absolutePath).apply {
                            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL,time)
                            setAttribute(ExifInterface.TAG_DATETIME,time)
                            saveAttributes()
                        }
                    }
                }
                step.atStage(ExportStage.SAVE) {
                    val uri=if(Build.VERSION.SDK_INT>=29) {
                        val collection=if(step.video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                        resolver.insert(collection,ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME,name)
                            put(MediaStore.MediaColumns.DATE_TAKEN,taken)
                            put(MediaStore.MediaColumns.MIME_TYPE,mime)
                            put(MediaStore.MediaColumns.RELATIVE_PATH,if(step.video) "Movies/CHROMA" else "Pictures/CHROMA")
                            put(MediaStore.MediaColumns.IS_PENDING,1)
                        })
                    } else {
                        val parent=DocumentsContract.buildDocumentUriUsingTree(folder,DocumentsContract.getTreeDocumentId(folder))
                        DocumentsContract.createDocument(resolver,parent,mime,name)
                    }
                    val output=requireNotNull(uri)
                    created.add(step to output)
                    requireNotNull(resolver.openOutputStream(output)).use { out ->
                        temp.inputStream().use { it.copyTo(out) }
                    }
                }
            } finally { temp.delete() }
        }
        currentCoroutineContext().ensureActive()
        if(Build.VERSION.SDK_INT>=29) created.forEach { (step,uri) ->
            currentCoroutineContext().ensureActive()
            step.atStage(ExportStage.SAVE) {
                check(resolver.update(uri,ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING,0) },null,null)==1)
            }
        }
        // Pages are written from last to first.
        return created.asReversed().map { it.second }
    } catch(error:Throwable) {
        created.forEach { (_,uri) ->
            runCatching { if(folder==null) resolver.delete(uri,null,null) else DocumentsContract.deleteDocument(resolver,uri) }
        }
        throw error
    } finally { result?.recycle() }
}

private const val ORIGINAL_LIMIT = 3000

internal fun Context.originalPhoto(album: Album, id: Int): Bitmap {
    if (album.uris.isEmpty() || album.uris[id].scheme == "sample") return album.images[id]
    return try { decode(album.uris[id],ORIGINAL_LIMIT,true) }
    catch (_: OutOfMemoryError) { decode(album.uris[id],ORIGINAL_LIMIT) }
}

// Reuse decoded photos between layers and pages. Evicted bitmaps may still be drawing, so never recycle them.
fun reusing(budget: Int = 96 shl 20, load: (Int)->Bitmap): (Int)->Bitmap {
    val cache = object : android.util.LruCache<Int,Bitmap>(budget) {
        override fun sizeOf(key: Int, value: Bitmap) = value.allocationByteCount
    }
    return { id -> cache.get(id) ?: load(id).also { cache.put(id,it) } }
}
