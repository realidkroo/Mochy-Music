// LibraryImportViewModel.kt

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.SongEntity
import com.mochyy.mochymusic.importer.DeviceMusicScanner
import com.mochyy.mochymusic.importer.DeviceSong
import com.mochyy.mochymusic.importer.FolderScan
import com.mochyy.mochymusic.importer.ImportHistory
import com.mochyy.mochymusic.importer.ImportSource
import com.mochyy.mochymusic.importer.LocalArtwork
import com.mochyy.mochymusic.importer.LocalFile
import com.mochyy.mochymusic.importer.LocalFolders
import com.mochyy.mochymusic.importer.LocalImportService
import com.mochyy.mochymusic.importer.LocalMissingFiles
import com.mochyy.mochymusic.importer.LocalSongRepair
import androidx.media3.exoplayer.offline.DownloadService
import com.mochyy.mochymusic.models.TransferBatch
import com.mochyy.mochymusic.models.TransferState
import com.mochyy.mochymusic.playback.DownloadUtil
import com.mochyy.mochymusic.playback.ExoDownloadService
import com.mochyy.mochymusic.ui.component.TopToaster
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** A storage scan for the Add music sheet. */
sealed interface DeviceScan {
    data object Idle : DeviceScan
    data object Scanning : DeviceScan
    data class Found(val songs: List<DeviceSong>) : DeviceScan
}

/** What a re-scan did: whether an import started, and whether it already told the user something worth more than "no new songs". */
data class Rescan(val started: Boolean, val alreadyTold: Boolean)

// a scan's longer notes (the folder cap, skipped formats) stay up long enough to read
private const val LongNoticeMs = 5_000L

// backs the library's import side, the progress of downloads and local imports, the storage scan behind add music and the manage sheets' undo and delete actions, results are told with a toast at the top since the sheet that asked has usually closed
@HiltViewModel
class LibraryImportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val localImport: LocalImportService,
    private val history: ImportHistory,
    private val downloadUtil: DownloadUtil,
) : ViewModel() {

    val downloads: StateFlow<TransferBatch> = downloadUtil.batch

    val localImports: StateFlow<TransferBatch> = localImport.batch

    private val _scan = MutableStateFlow<DeviceScan>(DeviceScan.Idle)
    val scan: StateFlow<DeviceScan> = _scan.asStateFlow()

    /** Looks for songs on the phone that aren't in the library yet. */
    fun scanDevice() {
        if (_scan.value == DeviceScan.Scanning) return
        _scan.value = DeviceScan.Scanning
        viewModelScope.launch {
            val known = withContext(Dispatchers.IO) { knownLocalUris(withMediaStore = true) }
            _scan.value = DeviceScan.Found(DeviceMusicScanner.scan(context, known))
        }
    }

    // every file already in the library, with the media store flag songs that came in through a picked folder also count by their media store uri so the phone wide scan doesn't offer them a second time
    private fun knownLocalUris(withMediaStore: Boolean): Set<String> {
        val uris = database.localUris()
        if (!withMediaStore) return uris.toSet()
        val paths = LocalFolders.MediaStorePaths(context)
        return uris.toHashSet().apply {
            uris.filter { it.startsWith("content://") && !it.startsWith("content://media/") }.forEach { uri ->
                LocalFolders.mediaStoreUri(context, Uri.parse(uri), paths)?.let { mapped ->
                    add(mapped.toString())
                    // the scan asks in the generic external form as well, so a folder song counts whichever volume form it was stored under
                    LocalFolders.externalMediaUri(mapped)?.let { add(it.toString()) }
                }
            }
        }
    }

    // a music folder the user just picked, kept for later re-scans and its songs that aren't in the library yet are imported now, false when there was nothing to start
    suspend fun addFolder(tree: Uri): Boolean {
        val scanned = withContext(Dispatchers.IO) {
            runCatching { LocalFolders.add(context, tree) }.getOrNull() ?: return@withContext null
            LocalFolders.scan(context, tree)
        }
        if (scanned == null) {
            TopToaster.show(context.getString(R.string.msg_folder_access_lost), iconRes = R.drawable.library_music)
            return false
        }
        // picking a folder again also brings the lyrics and covers beside its songs to the ones already in
        reportRepaired(LocalSongRepair.repair(context, database, scanned.files))
        val files = withContext(Dispatchers.IO) { LocalFolders.onlyNew(context, scanned.files, knownLocalUris(withMediaStore = false)) }
        val started = startFolderImport(files, emptyMessage = context.getString(R.string.msg_folder_already_imported))
        reportScan(scanned, missing = emptyList())
        return started
    }

    private var repairJob: Job? = null

    // re-scan imports new files and offers to drop songs whose file is gone, then brings back missing covers and gives songs the lyrics and covers beside them; the repairs read every song without a cover, minutes in a big library, so they never hold up the new songs
    suspend fun refreshLocal(): Rescan {
        TopToaster.show(context.getString(R.string.lib_picker_looking), iconRes = R.drawable.library_music)
        val scanned = withContext(Dispatchers.IO) { LocalFolders.scanSaved(context) }
        val (files, missing) = withContext(Dispatchers.IO) {
            val songs = database.localSongsByRowIdAsc().first().map { it.song }
            LocalFolders.onlyNew(context, scanned.files, knownLocalUris(withMediaStore = false)) to LocalMissingFiles.find(songs, scanned)
        }
        val started = files.isNotEmpty() && startFolderImport(files, emptyMessage = null)
        repairInBackground(scanned)
        return Rescan(started = started, alreadyTold = reportScan(scanned, missing))
    }

    private fun repairInBackground(scanned: FolderScan) {
        if (repairJob?.isActive == true) return
        repairJob = viewModelScope.launch {
            val fixedCovers = LocalArtwork.repair(context, database, includeMissing = true)
            if (fixedCovers > 0) {
                TopToaster.show(
                    context.resources.getQuantityString(R.plurals.msg_covers_restored, fixedCovers, fixedCovers),
                    iconRes = R.drawable.library_music,
                )
            }
            reportRepaired(LocalSongRepair.repair(context, database, scanned.files))
        }
    }

    private fun reportRepaired(count: Int) {
        if (count == 0) return
        TopToaster.show(context.resources.getQuantityString(R.plurals.lib_local_repaired, count, count), iconRes = R.drawable.library_music)
    }

    // the one thing from a scan worth saying, most useful first, since a newer toast covers the last; true when something was said
    private fun reportScan(scan: FolderScan, missing: List<SongEntity>): Boolean {
        val resources = context.resources
        when {
            missing.isNotEmpty() -> TopToaster.show(
                text = resources.getQuantityString(R.plurals.local_missing_files, missing.size, missing.size),
                iconRes = R.drawable.library_music,
                actionLabel = context.getString(R.string.local_missing_remove),
                onAction = { removeLocalSongs(missing.map { it.id }) },
            )
            scan.truncated -> TopToaster.show(
                text = context.getString(R.string.local_import_folder_cap, LocalFolders.MAX_FILES),
                iconRes = R.drawable.library_music,
                durationMs = LongNoticeMs,
            )
            scan.unplayable > 0 -> TopToaster.show(
                text = resources.getQuantityString(R.plurals.local_import_skipped_formats, scan.unplayable, scan.unplayable),
                iconRes = R.drawable.library_music,
                durationMs = LongNoticeMs,
            )
            else -> return false
        }
        return true
    }

    /** True if Mochy has music folders the user picked. */
    fun hasFolders(): Boolean = LocalFolders.read(context).isNotEmpty()

    private fun startFolderImport(files: List<LocalFile>, emptyMessage: String?): Boolean {
        if (files.isEmpty()) {
            emptyMessage?.let { TopToaster.show(it, iconRes = R.drawable.library_music) }
            return false
        }
        if (!localImport.importFolderFiles(files)) {
            TopToaster.show(context.getString(R.string.lib_import_still_running), iconRes = R.drawable.library_music)
            return false
        }
        return true
    }

    fun importPicked(uris: List<Uri>): Boolean = localImport.importPicked(uris)

    fun importDeviceSongs(songs: List<DeviceSong>): Boolean = localImport.importDeviceSongs(songs)

    fun clearLocalImport() = localImport.clearFinished()

    /** Stops every download that hasn't finished. The ones already done stay in the library. */
    fun cancelAllDownloads() {
        downloadUtil.cancelPendingRetries()
        val running = downloads.value.items.filter { it.state == TransferState.Waiting || it.state == TransferState.Running }
        running.forEach { item ->
            DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, item.key, false)
        }
        TopToaster.show(
            context.resources.getQuantityString(R.plurals.msg_downloads_cancelled, running.size, running.size),
            iconRes = R.drawable.library_music,
        )
    }

    // ---- Manage imports ----

    fun deleteAllImports() = report {
        val count = history.deleteAllImports()
        context.resources.getQuantityString(R.plurals.msg_removed_imported, count, count)
    }

    fun undoLatestImport() = report {
        history.undoLatestImport()?.let { count ->
            context.resources.getQuantityString(R.plurals.msg_undid_last_import, count, count)
        } ?: context.getString(R.string.msg_no_import_to_undo)
    }

    fun deleteImportsFrom(source: ImportSource) = report {
        val count = history.deleteImportsFrom(source)
        context.resources.getQuantityString(R.plurals.msg_removed_imported_from, count, count, source.label)
    }

    // ---- Manage local ----

    fun undoLatestLocalImport() = report {
        history.undoLatestLocalImport()?.let { count ->
            context.resources.getQuantityString(R.plurals.msg_undid_last_local_import, count, count)
        } ?: context.getString(R.string.msg_no_local_import_to_undo)
    }

    fun removeLocalSongs(songIds: Collection<String>) = report {
        history.removeLocalSongs(songIds)
        context.resources.getQuantityString(R.plurals.msg_removed_local_songs, songIds.size, songIds.size)
    }

    // fills the playlist create playlist just made with a finished batch, the create sheet saves the playlist on a background thread and doesn't wait so this waits for it to exist
    fun fillPlaylist(playlistId: String, songIds: List<String>) {
        if (songIds.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val playlist = withTimeoutOrNull(5_000) { database.playlist(playlistId).filterNotNull().first() } ?: return@launch
            database.withTransaction { addSongToPlaylist(playlist, songIds) }
        }
    }

    private fun report(action: suspend () -> String) {
        viewModelScope.launch {
            val message = action()
            TopToaster.show(message, iconRes = R.drawable.library_music)
        }
    }
}
