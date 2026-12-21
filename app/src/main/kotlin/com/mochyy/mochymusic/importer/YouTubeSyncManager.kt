// YouTubeSyncManager.kt

package com.mochyy.mochymusic.importer

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.LastFullSyncKey
import com.mochyy.mochymusic.constants.YtExcludeImportsKey
import com.mochyy.mochymusic.constants.YtPullHistoryKey
import com.mochyy.mochymusic.constants.YtSyncHoldKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.PlaylistEntity
import com.mochyy.mochymusic.extensions.isInternetConnected
import com.mochyy.mochymusic.utils.SyncState
import com.mochyy.mochymusic.utils.SyncUtils
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class YtSyncState(
    val running: Boolean = false,
    val label: String = "",
    val message: String? = null,
    val canUndo: Boolean = false,
    val pendingCount: Int = 0,
    val lastSyncedAtSec: Long = 0L,
)

/** Manual YouTube Music integration actions; automatic library sync lives in [SyncUtils]. */
@Singleton
class YouTubeSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val syncUtils: SyncUtils,
) {
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> Timber.e(e, "YouTube sync task failed") }
    )
    private var job: Job? = null

    private val _state = MutableStateFlow(YtSyncState())
    val state: StateFlow<YtSyncState> = _state.asStateFlow()

    val liveSyncState: StateFlow<SyncState> = syncUtils.syncState

    init {
        refreshMeta()
    }

    fun refreshMeta() {
        scope.launch {
            val lastSynced = runCatching { context.dataStore.get(LastFullSyncKey, 0L) }.getOrDefault(0L)
            _state.value = _state.value.copy(
                canUndo = SyncUndo.canUndo(context),
                pendingCount = syncUtils.pendingOperationsCount(),
                lastSyncedAtSec = lastSynced,
            )
        }
    }

    fun syncNow() = launchTask(context.getString(R.string.msg_yt_syncing)) {
        requireOnlineAndSignedIn()
        context.dataStore.edit { it[YtSyncHoldKey] = false }
        syncUtils.performFullSyncSuspend(manual = true, includeHistory = false)
        if (context.dataStore.get(YtPullHistoryKey, true)) {
            setLabel(context.getString(R.string.msg_yt_syncing_history))
            val copied = syncUtils.pullYouTubeHistory(SyncUtils.HISTORY_PAGES_FULL, manual = true)
            if (copied == 0) {
                context.getString(R.string.msg_yt_synced_library_history)
            } else {
                context.resources.getQuantityString(R.plurals.msg_yt_synced_with_plays, copied, copied)
            }
        } else {
            context.getString(R.string.msg_yt_synced_likes_library_playlists)
        }
    }

    fun pullHistoryNow() = launchTask(context.getString(R.string.msg_yt_syncing_history)) {
        requireOnlineAndSignedIn()
        val copied = syncUtils.pullYouTubeHistory(SyncUtils.HISTORY_PAGES_FULL, manual = true)
        if (copied == 0) context.getString(R.string.msg_yt_history_up_to_date)
        else context.resources.getQuantityString(R.plurals.msg_yt_plays_copied, copied, copied)
    }

    fun undoLastSync(withYouTube: Boolean) = launchTask(context.getString(R.string.msg_yt_undoing_last_sync)) {
        if (!SyncUndo.canUndo(context)) return@launchTask context.getString(R.string.yt_sync_undo_nothing)
        if (withYouTube) requireOnlineAndSignedIn()
        val failed = SyncUndo.undo(context, database, withYouTube)
        when {
            failed > 0 -> context.resources.getQuantityString(R.plurals.yt_sync_undo_failed, failed, failed)
            withYouTube -> context.getString(R.string.yt_sync_undo_done_both)
            else -> context.getString(R.string.yt_sync_undo_done_phone)
        }
    }

    suspend fun lostLikesCount(): Int = LostLikes.count(context, database)

    fun bringBackLikes() = launchTask(context.getString(R.string.yt_sync_lost_likes_running)) {
        val back = LostLikes.bringBack(context, database)
        if (back == 0) context.getString(R.string.yt_sync_lost_likes_none_body)
        else context.resources.getQuantityString(R.plurals.yt_sync_lost_likes_done, back, back)
    }

    fun uploadLocalPlaylists() = launchTask(context.getString(R.string.msg_yt_uploading_playlists)) {
        requireOnlineAndSignedIn()
        val keepOffYouTube = context.dataStore.get(YtExcludeImportsKey, false)
        val locals = database.playlistsByNameAsc().first().filter {
            it.playlist.browseId == null && it.playlist.isEditable && !it.playlist.isLocal &&
                it.playlist.id != PlaylistEntity.LIKED_PLAYLIST_ID && it.playlist.id != PlaylistEntity.DOWNLOADED_PLAYLIST_ID &&
                !(keepOffYouTube && database.getImportedPlaylist(it.playlist.id)?.source?.let { s -> s != ImportSource.YOUTUBE_MUSIC.key } == true)
        }
        if (locals.isEmpty()) return@launchTask context.getString(R.string.msg_yt_all_playlists_synced)
        var created = 0
        val failed = mutableListOf<String>()
        locals.forEachIndexed { index, playlist ->
            setLabel(context.getString(R.string.msg_yt_uploading_playlist_progress, playlist.playlist.name, index + 1, locals.size))
            if (YouTubePlaylistMirror.mirror(context, database, playlist.playlist.id, playlist.playlist.name)) {
                PendingYouTubePlaylists.confirmCreate(context, playlist.playlist.id)
                created++
            } else {
                failed += playlist.playlist.name
            }
            delay(350)
        }
        buildString {
            append(context.resources.getQuantityString(R.plurals.msg_yt_uploaded_playlists, created, created))
            if (failed.isNotEmpty()) {
                append(' ')
                append(context.getString(R.string.msg_yt_upload_failed_suffix, failed.joinToString(", ")))
            }
        }
    }

    fun cleanupDuplicates() = launchTask(context.getString(R.string.msg_yt_cleaning_duplicates)) {
        syncUtils.cleanupDuplicatePlaylistsSuspend()
        context.getString(R.string.msg_yt_duplicates_checked)
    }

    fun clearSyncedContent() = launchTask(context.getString(R.string.msg_yt_clearing_synced)) {
        syncUtils.clearAllSyncedContentSuspend()
        context.getString(R.string.msg_yt_cleared_synced_content)
    }

    fun clearMessage() {
        if (!_state.value.running) {
            _state.value = _state.value.copy(message = null)
        }
    }

    private class SyncPreconditionException(message: String) : Exception(message)

    private suspend fun requireOnlineAndSignedIn() {
        if (!syncUtils.hasYouTubeAccount()) throw SyncPreconditionException(context.getString(R.string.msg_yt_sign_in_first))
        if (!context.isInternetConnected()) throw SyncPreconditionException(context.getString(R.string.msg_yt_offline_queued))
    }

    private fun setLabel(label: String) {
        _state.value = _state.value.copy(label = label)
    }

    private fun launchTask(label: String, block: suspend () -> String) {
        if (job?.isActive == true) return
        _state.value = _state.value.copy(running = true, label = label, message = null)
        job = scope.launch {
            var message: String? = null
            try {
                message = block()
            } catch (e: CancellationException) {
                message = context.getString(R.string.import_progress_status_stopped)
                throw e
            } catch (e: SyncPreconditionException) {
                message = e.message
            } catch (e: Exception) {
                Timber.e(e, "YouTube sync task failed")
                message = context.getString(R.string.msg_yt_something_wrong, e.message ?: e.javaClass.simpleName)
            } finally {
                val lastSynced = runCatching { context.dataStore.get(LastFullSyncKey, 0L) }.getOrDefault(0L)
                _state.value = YtSyncState(
                    running = false,
                    message = message,
                    canUndo = SyncUndo.canUndo(context),
                    pendingCount = syncUtils.pendingOperationsCount(),
                    lastSyncedAtSec = lastSynced,
                )
            }
        }
    }
}
