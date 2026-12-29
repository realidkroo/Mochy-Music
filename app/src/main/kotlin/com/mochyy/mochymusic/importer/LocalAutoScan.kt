// new songs saved into the user's music folders come in by themselves whenever mochy comes to the front

package com.mochyy.mochymusic.importer

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.HiddenLocalFoldersKey
import com.mochyy.mochymusic.constants.LastLocalAutoScanKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.playback.DownloadExporter
import com.mochyy.mochymusic.playback.ExportStep
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.viewmodels.LocalFolderTree
import com.mochyy.mochymusic.viewmodels.hiddenLocalFolders
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalAutoScan @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val localImport: LocalImportService,
    private val exporter: DownloadExporter,
) {
    private val scanning = Mutex()

    /** imports files that landed in the switched on music folders since the last look; older ones wait for re-scan, so a song taken out of the library doesn't come back by itself */
    suspend fun run() {
        if (!scanning.tryLock()) return
        try {
            withContext(Dispatchers.IO) { scan() }
        } finally {
            scanning.unlock()
        }
    }

    private suspend fun scan() {
        // songs being moved out of the downloads only get their new file's link at the end, until then they'd look new
        if (localImport.isRunning || exporter.step.value is ExportStep.Working) return
        val startedAt = System.currentTimeMillis()
        val prefs = context.dataStore.data.first()
        val since = prefs[LastLocalAutoScanKey]
        if (since != null) {
            val hidden = hiddenLocalFolders(prefs[HiddenLocalFoldersKey])
            val known = database.localUris().toSet()
            val files = newInPickedFolders(since, known, hidden)
            val songs = newOnPhone(since, known, files, hidden)
            val count = files.size + songs.size
            if (count > 0) {
                // left for the next look when another import got in first
                if (!localImport.importFound(files, songs)) return
                TopToaster.show(context.resources.getQuantityString(R.plurals.lib_local_auto_found, count, count), iconRes = R.drawable.library_music)
            }
        }
        context.dataStore.edit { it[LastLocalAutoScanKey] = startedAt }
    }

    // shortcut: a file media store doesn't list goes by its last change, so an old file copied in with its date kept waits for re-scan
    private suspend fun newInPickedFolders(since: Long, known: Set<String>, hidden: Set<String>): List<LocalFile> {
        val files = LocalFolders.onlyNew(context, LocalFolders.scanSaved(context).files, known)
        if (files.isEmpty()) return emptyList()
        val sinceDate = LocalDateTime.ofInstant(Instant.ofEpochSecond(since / 1000), ZoneId.systemDefault())
        val folders = LocalFolderPaths.resolve(context, files.map { it.uri.toString() })
        val paths = LocalFolders.MediaStorePaths(context)
        return files.filter { file ->
            val folder = folders[file.uri.toString()]
            (folder == null || hidden.none { LocalFolderPaths.contains(it, folder) }) &&
                LocalFileDates.addedAt(context, file.uri, paths)?.isBefore(sinceDate) == false
        }
    }

    // with storage access the folders are the ones listed under scan here, which come from the songs already in
    private suspend fun newOnPhone(since: Long, known: Set<String>, picked: List<LocalFile>, hidden: Set<String>): List<DeviceSong> {
        val found = DeviceMusicScanner.scan(context, known, addedSince = since / 1000)
        if (found.isEmpty()) return emptyList()
        // a song that came through a picked folder has another link there, its media store id tells it's the same file
        val paths = LocalFolders.MediaStorePaths(context)
        val knownIds = (known.map { it.toUri() } + picked.map { it.uri }).mapNotNullTo(HashSet()) { mediaIdOf(it, paths) }
        val scanned = LocalFolderTree(database.localSongsByRowIdAsc().first()).roots().map { it.path }
        val folders = LocalFolderPaths.resolve(context, found.map { it.uri.toString() })
        return found.filter { song ->
            LocalFolders.mediaId(song.uri) !in knownIds &&
                LocalFolderPaths.isScanned(folders[song.uri.toString()], scanned, hidden)
        }
    }

    private fun mediaIdOf(uri: Uri, paths: LocalFolders.MediaStorePaths): String? =
        LocalFolders.mediaId(uri) ?: LocalFolders.mediaStoreUri(context, uri, paths)?.let { LocalFolders.mediaId(it) }
}
