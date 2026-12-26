// LocalFolderPaths.kt

package com.mochyy.mochymusic.importer

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.mochyy.mochymusic.db.MusicDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

// the phone's own storage, whatever android calls it in the link
const val PhoneVolume = "primary"

private const val ExternalStorageDocuments = "com.android.externalstorage.documents"
private const val MediaDocuments = "com.android.providers.media.documents"
private const val DownloadDocuments = "com.android.providers.downloads.documents"

// how many ids go into one media store query, under the 999 bound parameters older sqlite allows
private const val IdsPerQuery = 500

/** where a local file sits, written as "volume:relative/path" so a folder and everything inside it share a prefix */
object LocalFolderPaths {
    fun volumeOf(folder: String): String = folder.substringBefore(':')

    fun relativeOf(folder: String): String = folder.substringAfter(':', "")

    fun isPhone(folder: String): Boolean = volumeOf(folder) == PhoneVolume

    // the folder's own name, the volume's when it's the top of a drive
    fun nameOf(folder: String): String = relativeOf(folder).substringAfterLast('/').ifEmpty { volumeOf(folder) }

    // the folder above, null at the top of a drive
    fun parentOf(folder: String): String? {
        val relative = relativeOf(folder)
        if (relative.isEmpty()) return null
        return "${volumeOf(folder)}:${relative.substringBeforeLast('/', "")}"
    }

    // true for the folder itself and every folder inside it
    fun contains(folder: String, other: String): Boolean {
        if (folder == other) return true
        if (volumeOf(folder) != volumeOf(other)) return false
        val relative = relativeOf(folder)
        return relative.isEmpty() || relativeOf(other).startsWith("$relative/")
    }

    /** true when a new file in [folder] belongs to a folder listed under scan here and not switched off; the top of a drive only stands for the files right in it, not for the whole drive */
    fun isScanned(folder: String?, scanned: Collection<String>, hidden: Set<String>): Boolean =
        folder != null &&
            hidden.none { contains(it, folder) } &&
            scanned.any { if (parentOf(it) == null) it == folder else contains(it, folder) }

    /** the folders of many local file links at once, a link whose folder can't be told is left out */
    suspend fun resolve(context: Context, links: Collection<String>): Map<String, String> = withContext(Dispatchers.IO) {
        val found = HashMap<String, String>(links.size)
        // media store ids by the collection they're read from, so each collection is asked once
        val pending = HashMap<Uri, MutableMap<Long, String>>()
        for (link in links) {
            val uri = runCatching { Uri.parse(link) }.getOrNull() ?: continue
            val direct = fromDocument(uri)
            if (direct != null) {
                found[link] = direct
                continue
            }
            val (collection, id) = mediaStoreEntry(uri) ?: continue
            pending.getOrPut(collection) { HashMap() }[id] = link
        }
        pending.forEach { (collection, links) -> found += readMediaStore(context, collection, links) }
        found
    }

    // a file picked through the files app or a picked folder, read straight from the link with no query
    private fun fromDocument(uri: Uri): String? {
        if (uri.authority != ExternalStorageDocuments && uri.authority != DownloadDocuments) return null
        val documentId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
        if (documentId.startsWith("raw:")) return fromFilePath(documentId.removePrefix("raw:"))
        if (uri.authority != ExternalStorageDocuments) return null
        val volume = documentId.substringBefore(':', "").ifEmpty { return null }
        val path = documentId.substringAfter(':', "")
        return folderOf(volume, path.substringBeforeLast('/', ""))
    }

    // the media store row behind a link, from the phone-wide scan or a file picked out of the media or downloads lists
    private fun mediaStoreEntry(uri: Uri): Pair<Uri, Long>? {
        if (uri.authority == MediaStore.AUTHORITY) {
            val id = uri.lastPathSegment?.toLongOrNull() ?: return null
            val volume = uri.pathSegments.firstOrNull() ?: return null
            return collectionFor(volume, files = uri.pathSegments.getOrNull(1) != "audio") to id
        }
        val documentId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
        return when {
            uri.authority == MediaDocuments && documentId.startsWith("audio:") ->
                documentId.removePrefix("audio:").toLongOrNull()?.let { collectionFor(MediaStore.VOLUME_EXTERNAL, files = false) to it }
            // the downloads list gives files on android 10+ a media store id after "msf:"
            uri.authority == DownloadDocuments && documentId.startsWith("msf:") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                documentId.removePrefix("msf:").toLongOrNull()?.let { collectionFor(MediaStore.VOLUME_EXTERNAL, files = true) to it }
            else -> null
        }
    }

    private fun collectionFor(volume: String, files: Boolean): Uri = when {
        files && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> MediaStore.Files.getContentUri(volume)
        files -> MediaStore.Files.getContentUri("external")
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> MediaStore.Audio.Media.getContentUri(volume)
        else -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    }

    // relative path and volume on android 10+, the file's full path before that
    @Suppress("DEPRECATION")
    private fun readMediaStore(context: Context, collection: Uri, links: Map<Long, String>): Map<String, String> {
        val found = HashMap<String, String>()
        val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val projection = if (modern) {
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.VOLUME_NAME)
        } else {
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATA)
        }
        links.keys.chunked(IdsPerQuery).forEach { ids ->
            val selection = "${MediaStore.MediaColumns._ID} IN (${ids.joinToString(",")})"
            try {
                context.contentResolver.query(collection, projection, selection, null, null)?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val link = links[cursor.getLong(0)] ?: continue
                        val folder = if (modern) {
                            val volume = cursor.getString(2) ?: continue
                            folderOf(volumeFromMediaStore(volume), cursor.getString(1).orEmpty().trimEnd('/'))
                        } else {
                            cursor.getString(1)?.let { fromFilePath(it) }
                        }
                        if (folder != null) found[link] = folder
                    }
                }
            } catch (e: Exception) {
                // an unmounted card or a provider that refuses the query only leaves those files without a folder
                Timber.w(e, "Reading folders from $collection failed")
            }
        }
        return found
    }

    // "/storage/emulated/0/Music/a.mp3" or "/storage/1234-ABCD/Music/a.mp3"
    private fun fromFilePath(path: String): String? {
        val parts = path.trimStart('/').split('/')
        if (parts.size < 3 || parts[0] != "storage") return null
        return when (parts[1]) {
            "emulated" -> if (parts.size < 4) null else folderOf(PhoneVolume, parts.drop(3).dropLast(1).joinToString("/"))
            "self" -> null
            else -> folderOf(parts[1], parts.drop(2).dropLast(1).joinToString("/"))
        }
    }

    // media store says "external_primary" for the phone and the card's id in lower case
    private fun volumeFromMediaStore(volume: String): String =
        if (volume == MediaStore.VOLUME_EXTERNAL_PRIMARY || volume == MediaStore.VOLUME_EXTERNAL) PhoneVolume else volume.uppercase()

    private fun folderOf(volume: String, relative: String): String =
        "${if (volume.equals(PhoneVolume, ignoreCase = true)) PhoneVolume else volume.uppercase()}:${relative.trim('/')}"
}

/** works out the folder of local files that don't have one yet, once each; a file whose folder can't be told is marked so it isn't asked again */
suspend fun fillLocalFolders(context: Context, database: MusicDatabase) {
    val songs = database.localSongsWithoutFolder()
    if (songs.isEmpty()) return
    val folders = LocalFolderPaths.resolve(context, songs.mapNotNull { it.localUri })
    withContext(Dispatchers.IO) {
        database.transaction {
            songs.forEach { song -> setLocalFolder(song.id, song.localUri?.let { folders[it] }.orEmpty()) }
        }
    }
}

/** the folder of one file, for a song coming in now; null when it can't be told */
suspend fun localFolderOf(context: Context, link: String): String? = LocalFolderPaths.resolve(context, listOf(link))[link]
