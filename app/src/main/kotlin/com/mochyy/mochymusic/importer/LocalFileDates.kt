// LocalFileDates.kt

package com.mochyy.mochymusic.importer

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

// when a file landed on the phone, so a local song's date added follows the phone's own order and not the moment mochy happened to import it
object LocalFileDates {
    /** the phone's date added for the file, else the file's last change, else null when neither can be read; dating many files hands every call the same [paths] */
    fun addedAt(context: Context, uri: Uri, paths: LocalFolders.MediaStorePaths = LocalFolders.MediaStorePaths(context)): LocalDateTime? =
        mediaStoreAdded(context, uri, paths) ?: documentModified(context, uri)

    // files from the phone-wide scan carry a media link, a picked or folder file only reaches media store through its document
    private fun mediaStoreAdded(context: Context, uri: Uri, paths: LocalFolders.MediaStorePaths): LocalDateTime? = runCatching {
        val media = if (uri.authority == MediaStore.AUTHORITY) uri else LocalFolders.mediaStoreUri(context, uri, paths) ?: return null
        context.contentResolver.query(media, arrayOf(MediaStore.MediaColumns.DATE_ADDED), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst() || cursor.isNull(0)) return null
            cursor.getLong(0).takeIf { it > 0L }?.let { seconds -> local(Instant.ofEpochSecond(seconds)) }
        }
    }.getOrNull()

    private fun documentModified(context: Context, uri: Uri): LocalDateTime? = runCatching {
        if (!DocumentsContract.isDocumentUri(context, uri)) return null
        context.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst() || cursor.isNull(0)) return null
            cursor.getLong(0).takeIf { it > 0L }?.let { millis -> local(Instant.ofEpochMilli(millis)) }
        }
    }.getOrNull()

    // the same clock LocalDateTime.now() reads, so a file's date sits right beside songs stamped at import
    private fun local(instant: Instant): LocalDateTime = LocalDateTime.ofInstant(instant, ZoneId.systemDefault())
}
