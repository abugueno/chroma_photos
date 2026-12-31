package dev.chroma.smoke

import android.os.Build
import android.system.ErrnoException
import android.system.OsConstants
import kotlinx.coroutines.CancellationException

internal data class ExportProgress(val page:Int,val total:Int,val completed:Int,val video:Boolean) {
    val format get()=if(video) "MP4" else "JPG"
}

internal enum class ExportStage { CHECK, RENDER, SAVE }

internal class PageExportFailure(val progress:ExportProgress,val stage:ExportStage,cause:Throwable):
    Exception(cause) {
    val reason get():Int {
        val error=cause
        return when {
            error is UnsupportedHdrVideo -> R.string.hdr_unsupported
            error is OutOfMemoryError -> R.string.export_memory
            generateSequence(error) { it.cause }.take(12).any {
                (it is ErrnoException && it.errno==OsConstants.ENOSPC) ||
                    it.message?.let { message ->
                        message.contains("ENOSPC",ignoreCase=true) ||
                            message.contains("No space left on device",ignoreCase=true)
                    }==true
            } -> R.string.export_no_space
            stage==ExportStage.CHECK -> R.string.export_source
            // From Android 10 the app chooses the folder.
            stage==ExportStage.SAVE -> if(Build.VERSION.SDK_INT>=29) R.string.export_save else R.string.export_save_folder
            progress.video -> R.string.export_video_render
            else -> R.string.export_image_render
        }
    }
}

internal inline fun <T> ExportProgress.atStage(stage:ExportStage,action:()->T):T {
    try {
        return action()
    } catch(error:CancellationException) {
        throw error
    } catch(error:Exception) {
        throw PageExportFailure(this,stage,error)
    } catch(error:OutOfMemoryError) {
        throw PageExportFailure(this,stage,error)
    }
}

internal fun Scene.exportSteps(pageIndex:Int?):List<ExportProgress> {
    val order=exportPages(pageIndex).toList()
    return order.mapIndexed { count,page -> ExportProgress(page,order.size,count,page in videos) }
}
