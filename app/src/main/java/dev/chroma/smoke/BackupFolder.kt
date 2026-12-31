package dev.chroma.smoke

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns

/** Which project of a long backup or restore is being processed, counting from 1. */
internal data class BulkProgress(val restoring:Boolean,val current:Int,val total:Int)

internal fun Context.root(folder:Uri):Uri =
    DocumentsContract.buildDocumentUriUsingTree(folder,DocumentsContract.getTreeDocumentId(folder))

internal fun Context.newDocument(folder:Uri,mime:String,name:String):Uri =
    requireNotNull(DocumentsContract.createDocument(contentResolver,folder,mime,name))

/** The name of a chosen file, or the end of its address if the other app does not tell. */
internal fun Context.documentName(file:Uri):String = runCatching {
    contentResolver.query(file,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) it.getString(0) else null }
}.getOrNull() ?: file.lastPathSegment.orEmpty()
