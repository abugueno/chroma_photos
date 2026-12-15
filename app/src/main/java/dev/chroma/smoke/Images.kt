package dev.chroma.smoke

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
    for (i in 0 until 48) for (j in 0 until 48) {
        val c = image.getPixel(i * image.width / 48, j * image.height / 48)
        bins[(Color.red(c) / 32) * 64 + (Color.green(c) / 32) * 8 + Color.blue(c) / 32]++
    }
    val k = bins.indices.maxBy { bins[it] }
    Photo(id, image.width.toFloat()/image.height, Color.rgb(k/64*32+16,k/8%8*32+16,k%8*32+16))
}

fun Context.decode(uri: Uri, limit: Int): Bitmap {
    fun stream() = requireNotNull(contentResolver.openInputStream(uri))
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    stream().use { BitmapFactory.decodeStream(it, null, options) }
    require(options.outWidth > 0 && options.outHeight > 0)
    options.inJustDecodeBounds = false
    options.inSampleSize = 1
    while (max(options.outWidth, options.outHeight) / options.inSampleSize > limit) options.inSampleSize *= 2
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

fun interface RenderEngine {
    fun draw(canvas: Canvas, width: Float, scene: Scene, page: Int, image: (Int) -> Bitmap)
}

val renderer = RenderEngine { canvas, width, scene, page, image ->
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    canvas.save()
    canvas.clipRect(0f,0f,width,width*scene.format.height)
    canvas.drawColor(scene.background)
    for (n in scene.nodes.filter { it.visible(page) }) {
        val bitmap = image(n.photo.id)
        val x = (n.x-page)*width
        val y = n.y*width
        val w = n.w*width
        val h = n.h*width
        val odd = n.turns % 2 != 0
        val scale = max((if (odd) h else w)/bitmap.width, (if (odd) w else h)/bitmap.height) * n.zoom
        val halfW = bitmap.width * scale / 2
        val halfH = bitmap.height * scale / 2
        canvas.save()
        canvas.clipRect(x,y,x+w,y+h)
        canvas.translate(x+w/2,y+h/2)
        canvas.rotate(n.turns * 90f)
        canvas.drawBitmap(bitmap,null,RectF(-halfW,-halfH,halfW,halfH),paint)
        canvas.restore()
    }
    canvas.restore()
}

fun Context.export(scene: Scene, folder: Uri?, image: (Int)->Bitmap) {
    val resolver = contentResolver
    val batch = System.currentTimeMillis()
    val result = Bitmap.createBitmap(scene.format.widthPx,scene.format.heightPx,Bitmap.Config.ARGB_8888)
    val created = mutableListOf<Uri>()
    try {
        for (page in 0 until scene.pages) {
            renderer.draw(Canvas(result),result.width.toFloat(),scene,page,image)
            val name = "CHROMA_${batch}_0${page+1}.jpg"
            val uri = if (Build.VERSION.SDK_INT >= 29) {
                resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME,name)
                    put(MediaStore.MediaColumns.MIME_TYPE,"image/jpeg")
                    put(MediaStore.MediaColumns.RELATIVE_PATH,"Pictures/CHROMA")
                    put(MediaStore.MediaColumns.IS_PENDING,1)
                })
            } else {
                val parent = DocumentsContract.buildDocumentUriUsingTree(folder,DocumentsContract.getTreeDocumentId(folder))
                DocumentsContract.createDocument(resolver,parent,"image/jpeg",name)
            }
            created.add(requireNotNull(uri))
            requireNotNull(resolver.openOutputStream(uri)).use {
                check(result.compress(Bitmap.CompressFormat.JPEG,95,it))
            }
        }
        if (Build.VERSION.SDK_INT >= 29) created.forEach {
            check(resolver.update(it,ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING,0) },null,null)==1)
        }
    } catch (e: Exception) {
        created.forEach { runCatching {
            if (folder == null) resolver.delete(it,null,null) else DocumentsContract.deleteDocument(resolver,it)
        } }
        throw e
    } finally { result.recycle() }
}
