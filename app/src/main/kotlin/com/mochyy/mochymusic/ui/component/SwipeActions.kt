// SwipeActions.kt

package com.mochyy.mochymusic.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.mochyy.mochymusic.importer.LocalSongRemoval
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.LocalDownloadUtil
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.entities.SongEntity
import com.mochyy.mochymusic.extensions.metadata
import com.mochyy.mochymusic.importer.ImportSource
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.playback.ExoDownloadService
import com.mochyy.mochymusic.ui.utils.ShowMediaInfo
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.module.catalog.SongItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/** one button of a swipeable row and what it does; [removes] marks one that takes the song out of the list it is in */
@Immutable
class SwipeAction(
    @DrawableRes val icon: Int,
    val color: Color,
    val label: String,
    val mediaItem: (() -> MediaItem)? = null,
    val removes: Boolean = false,
    val onTrigger: () -> Unit,
)

// every action has a colour of its own, two of them sit side by side and the icon is all else there is to tell them apart
val SwipeQueueColor = Color(0xFFF09A4A)
val SwipePlayNextColor = Color(0xFF6E7BFA)
val SwipeDownloadColor = Color(0xFF3B8EF7)
val SwipeSaveColor = Color(0xFF34C759)
val SwipePlaylistColor = Color(0xFFFF375F)
val SwipeDetailsColor = Color(0xFF5AC8FA)

/** for taking a song out of something: a playlist, the queue, an import */
val SwipeRemoveColor = Color(0xFFFF453A)

// library and playlist writes outlive the row: the button that started them is gone a moment later
private val SwipeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** the queue swipe on a song: straight onto the end of the queue */
@Composable
fun queueSwipeAction(mediaItem: () -> MediaItem): SwipeAction {
    val playerConnection = LocalPlayerConnection.current
    return SwipeAction(
        icon = SongSwipeAction.Queue.icon,
        color = SongSwipeAction.Queue.color,
        label = stringResource(SongSwipeAction.Queue.pillLabel),
        mediaItem = mediaItem,
    ) {
        // PlayerConnection says "Added to Queue" itself
        playerConnection?.addToQueue(mediaItem())
    }
}

// download or remove download when swiping a song row
@Composable
fun downloadSwipeAction(mediaItem: (() -> MediaItem)?): SwipeAction {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val downloadUtil = LocalDownloadUtil.current
    val item = remember(mediaItem) { mediaItem?.invoke() }
    val mediaId = item?.mediaId
    val isDownloaded by remember(mediaId, downloadUtil) {
        derivedStateOf {
            val state = mediaId?.let { downloadUtil.downloadStates[it] }
            state == Download.STATE_COMPLETED || state == Download.STATE_DOWNLOADING
        }
    }
    return SwipeAction(
        icon = if (isDownloaded) R.drawable.offline else SongSwipeAction.Download.icon,
        color = SongSwipeAction.Download.color,
        label = stringResource(if (isDownloaded) R.string.remove_download else SongSwipeAction.Download.pillLabel),
        mediaItem = mediaItem,
    ) {
        val target = mediaItem?.invoke() ?: return@SwipeAction
        val title = target.mediaMetadata.title?.toString().orEmpty()
        val thumb = target.mediaMetadata.artworkUri?.toString()
        if (isDownloaded) {
            DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, target.mediaId, false)
            TopToaster.show(text = context.getString(R.string.remove_download), thumbnail = thumb, iconRes = R.drawable.offline)
        } else if (target.mediaId.startsWith("LOCAL_")) {
            // an imported file is already here, and downloading it only looked it up online by name
            TopToaster.show(text = context.getString(R.string.local_already_on_phone), thumbnail = thumb, iconRes = R.drawable.offline)
        } else {
            target.metadata?.let { meta -> database.query { insert(meta) } }
            val request = DownloadRequest.Builder(target.mediaId, target.mediaId.toUri())
                .setCustomCacheKey(target.mediaId)
                .setData(title.toByteArray())
                .build()
            DownloadService.sendAddDownload(context, ExoDownloadService::class.java, request, false)
            TopToaster.show(text = "${context.getString(R.string.downloading)} ${title.ifBlank { context.getString(R.string.pc_song_fallback) }}", thumbnail = thumb, iconRes = R.drawable.download)
        }
    }
}

// line the song up right after whatever is playing now
@Composable
fun playNextSwipeAction(mediaItem: (() -> MediaItem)?): SwipeAction {
    val playerConnection = LocalPlayerConnection.current
    val context = LocalContext.current
    return SwipeAction(
        icon = SongSwipeAction.PlayNext.icon,
        color = SongSwipeAction.PlayNext.color,
        label = stringResource(SongSwipeAction.PlayNext.pillLabel),
        mediaItem = mediaItem,
    ) {
        val target = mediaItem?.invoke() ?: return@SwipeAction
        playerConnection?.playNext(target)
        TopToaster.show(
            text = context.getString(R.string.pc_playing_next, target.mediaMetadata.title ?: context.getString(R.string.pc_song_fallback)),
            thumbnail = target.mediaMetadata.artworkUri?.toString(),
            iconRes = R.drawable.playlist_play,
        )
    }
}

// open the playlist picker sheet for the swiped song
@Composable
fun addToPlaylistSwipeAction(
    mediaItem: (() -> MediaItem)?,
    onOpenDialog: (MediaItem) -> Unit,
): SwipeAction = SwipeAction(
    icon = SongSwipeAction.AddToPlaylist.icon,
    color = SongSwipeAction.AddToPlaylist.color,
    label = stringResource(SongSwipeAction.AddToPlaylist.pillLabel),
    mediaItem = mediaItem,
) {
    val target = mediaItem?.invoke() ?: return@SwipeAction
    onOpenDialog(target)
}

// open the media details sheet for the swiped song
@Composable
fun detailsSwipeAction(mediaItem: (() -> MediaItem)?): SwipeAction {
    val database = LocalDatabase.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    return SwipeAction(
        icon = SongSwipeAction.Details.icon,
        color = SongSwipeAction.Details.color,
        label = stringResource(SongSwipeAction.Details.pillLabel),
        mediaItem = mediaItem,
    ) {
        val target = mediaItem?.invoke() ?: return@SwipeAction
        target.metadata?.let { meta -> database.query { insert(meta) } }
        bottomSheetPageState.show {
            ShowMediaInfo(target.mediaId)
        }
    }
}

/** the library swipe on a song that's already in the database: into the library, or back out of it */
@Composable
fun librarySwipeAction(song: SongEntity): SwipeAction {
    val context = LocalContext.current
    val database = LocalDatabase.current
    // a file from the phone leaves the local list only when its row goes, so it slides out the way the song menu's remove from list takes it
    if (LocalSongRemoval.isPhoneFile(song.id)) {
        return SwipeAction(
            icon = R.drawable.delete,
            color = SwipeRemoveColor,
            label = stringResource(R.string.lib_picker_remove_from_list),
            removes = true,
        ) {
            LocalSongRemoval.remove(context, listOf(song.id))
            TopToaster.show(
                text = context.getString(R.string.removed_from_library),
                thumbnail = song.thumbnailUrl,
                iconRes = R.drawable.delete,
            )
        }
    }
    val inLibrary = song.inLibrary != null
    return SwipeAction(
        icon = if (inLibrary) R.drawable.library_add_check else R.drawable.library_add,
        color = SwipeSaveColor,
        label = stringResource(if (inLibrary) R.string.remove_from_library else R.string.add_to_library),
    ) {
        // the same as the sogn menu's library item, the feedback token then the local flag which also tells youtube
        val token = if (inLibrary) song.libraryRemoveToken else song.libraryAddToken
        token?.let { SwipeScope.launch { CatalogBackend.feedback(listOf(it)) } }
        database.query { update(song.toggleLibrary()) }
        TopToaster.show(
            text = context.getString(if (inLibrary) R.string.removed_from_library else R.string.added_to_library),
            thumbnail = song.thumbnailUrl,
            iconRes = R.drawable.library_add_check,
        )
    }
}

// sliding right in imported from a service, the song stops being one of that source's imports and leaves the library in one go, red since it doesnt come back with another swipe the way adding does
@Composable
fun removeImportSwipeAction(song: SongEntity, source: ImportSource): SwipeAction {
    val context = LocalContext.current
    val database = LocalDatabase.current
    return SwipeAction(
        icon = R.drawable.delete,
        color = SwipeRemoveColor,
        label = stringResource(R.string.remove_from_import_and_library),
        removes = true,
    ) {
        // the library part is the same as the library swipe's: the feedback token, then the local flag
        if (song.inLibrary != null) song.libraryRemoveToken?.let { SwipeScope.launch { CatalogBackend.feedback(listOf(it)) } }
        database.transaction {
            deleteImportedSong(song.id, source.key)
            deleteImportSessionSong(song.id, source.key)
            if (song.inLibrary != null) update(song.toggleLibrary())
        }
        TopToaster.show(
            text = context.getString(R.string.removed_from_import_and_library, source.label),
            thumbnail = song.thumbnailUrl,
            iconRes = R.drawable.delete,
        )
    }
}

/** the same for a song straight from YouTube, which may not be in the database yet */
@Composable
fun librarySwipeAction(song: SongItem): SwipeAction {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val inLibrary by remember(song.id) {
        database.song(song.id).map { it?.song?.inLibrary != null }.distinctUntilChanged()
    }.collectAsState(initial = false)
    return SwipeAction(
        icon = if (inLibrary) R.drawable.library_add_check else R.drawable.library_add,
        color = SwipeSaveColor,
        label = stringResource(if (inLibrary) R.string.remove_from_library else R.string.add_to_library),
    ) {
        // mirrors the YouTube song menu
        val adding = !inLibrary
        SwipeScope.launch { CatalogBackend.toggleSongLibrary(song.id, adding) }
        if (adding) {
            database.transaction {
                insert(song.toMediaMetadata())
                inLibrary(song.id, LocalDateTime.now())
                addLibraryTokens(song.id, song.libraryAddToken, song.libraryRemoveToken)
            }
        } else {
            database.query { inLibrary(song.id, null) }
        }
        TopToaster.show(
            text = context.getString(if (adding) R.string.added_to_library else R.string.removed_from_library),
            thumbnail = song.thumbnail,
            iconRes = R.drawable.library_add_check,
        )
    }
}

/** the library swipe inside a playlist you made: take the song out of it */
@Composable
fun removeFromPlaylistSwipeAction(onRemove: () -> Unit): SwipeAction =
    SwipeAction(
        icon = R.drawable.remove,
        color = SwipeRemoveColor,
        label = stringResource(R.string.remove_from_playlist),
        removes = true,
        onTrigger = onRemove,
    )
