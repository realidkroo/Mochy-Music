package com.mochyy.mochymusic.ui.component

import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.LocalDownloadUtil
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.ui.menu.AddToPlaylistDialog
import com.mochyy.mochymusic.ui.menu.addToPlaylistKeepingSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val LocalSongSelection = staticCompositionLocalOf<SongSelection?> { null }

// Keep the gesture above the navigation host. The originating lazy row can be
// recycled, scrolled away or removed from composition while a finger is down.
internal class SongSelection(private val view: View, private val send: (MotionEvent) -> Boolean) {
    private val slop = ViewConfiguration.get(view.context).scaledTouchSlop
    private class Pick(val song: MediaMetadata, val queueUid: Int?) {
        val key: Any get() = queueUid ?: song.id
    }
    private val songs = LinkedHashMap<Any, Pick>()
    var count by mutableIntStateOf(0)
        private set
    val first get() = songs.values.first().song
    fun covers() = songs.values.asSequence().take(3).map { it.song.thumbnailUrl }.toList()
    fun snapshot() = songs.values.map { it.song }
    fun queueIds() = songs.values.mapNotNull { it.queueUid }
    fun contains(key: Any): Boolean = count > 0 && key in songs
    fun clear() {
        songs.clear()
        count = 0
        destination = null
    }

    private fun toggle(song: Pick) {
        if (songs.remove(song.key) == null) songs[song.key] = song
        count = songs.size
    }

    var destination by mutableStateOf<Playlist?>(null)
    var hovering by mutableStateOf<Playlist?>(null)
        private set
    var finger by mutableStateOf(Offset.Unspecified)
        private set
    class Target(val playlist: Playlist) {
        var node: LayoutCoordinates? = null
    }
    val targets = mutableSetOf<Target>()
    var busy by mutableStateOf(false)
    private var consumeTail = false
    private var source: (() -> Pick)? = null
    private var origin = Offset.Zero
    private var primary = -1
    private var secondary = -1
    private var secondaryDown = 0L
    private var downTime = 0L
    private var tracking = false

    private val lift = Runnable {
        val song = source?.invoke() ?: return@Runnable
        if (!tracking || primary != -1) return@Runnable
        cancelPress()
        sendTouch(downTime, android.os.SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, origin)
        primary = pressedId
        finger = origin
        if (!contains(song.key)) toggle(song)
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
    private var pressedId = 0

    // The row marks itself only on a real Compose hit. No search over song bounds
    // on scroll and no hit-through into lists underneath a sheet or player.
    fun hit(cover: Boolean, queueUid: Int?, read: () -> MediaMetadata) {
        if (!tracking || busy) return
        source = { Pick(read(), queueUid) }
        if (primary == -1 && (cover || count > 0)) {
            view.removeCallbacks(lift)
            view.postDelayed(lift, (ViewConfiguration.getLongPressTimeout() * 4L / 5L))
        }
    }

    private fun cancelPress() {
        tracking = false
        source = null
        view.removeCallbacks(lift)
    }

    private fun sendTouch(start: Long, time: Long, action: Int, point: Offset): Boolean {
        val event = MotionEvent.obtain(start, time, action, point.x, point.y, 0)
        event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
        return try { send(event) } finally { event.recycle() }
    }

    private fun press(action: Int, point: Offset, time: Long, id: Int, forward: () -> Boolean): Boolean {
        if (action == MotionEvent.ACTION_DOWN) {
            cancelPress()
            tracking = true
            pressedId = id
            downTime = time
            origin = point
        } else if (tracking && (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN ||
                (point - origin).getDistanceSquared() > slop * slop)) {
            cancelPress()
        }
        if (action == MotionEvent.ACTION_UP) {
            val song = source?.takeIf { count > 0 }?.invoke()
            cancelPress()
            if (song != null) {
                sendTouch(downTime, time, MotionEvent.ACTION_CANCEL, point)
                toggle(song)
                return true
            }
        }
        return forward()
    }

    fun dispatch(event: MotionEvent): Boolean {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) consumeTail = false
        if (consumeTail) return true
        if (primary == -1) return press(action, Offset(event.x, event.y), event.eventTime, event.getPointerId(0)) { send(event) }
        val i = event.findPointerIndex(primary)
        if (i < 0 || action == MotionEvent.ACTION_CANCEL) {
            reset()
            return true
        }
        finger = Offset(event.getX(i), event.getY(i))
        val changed = event.getPointerId(event.actionIndex)
        if (action == MotionEvent.ACTION_POINTER_DOWN && secondary == -1) {
            secondary = changed
            secondaryDown = event.eventTime
        }
        // While the first finger carries the covers, give the second one a normal
        // single-touch stream for scrolling, navigation, and picking more tracks.
        val j = event.findPointerIndex(secondary)
        if (j >= 0 && (action == MotionEvent.ACTION_MOVE || changed == secondary)) {
            val mapped = when (action) {
                MotionEvent.ACTION_POINTER_DOWN -> MotionEvent.ACTION_DOWN
                MotionEvent.ACTION_POINTER_UP -> MotionEvent.ACTION_UP
                else -> MotionEvent.ACTION_MOVE
            }
            val point = Offset(event.getX(j), event.getY(j))
            press(mapped, point, event.eventTime, secondary) {
                sendTouch(secondaryDown, event.eventTime, mapped, point)
            }
            if (mapped == MotionEvent.ACTION_UP) secondary = -1
        }
        hovering = targets.lastOrNull { target ->
            val node = target.node
            node != null && node.isAttached && node.boundsInWindow().contains(finger)
        }?.playlist
        if (changed == primary && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP)) {
            if (count > 0) destination = hovering
            consumeTail = action == MotionEvent.ACTION_POINTER_UP
            reset()
        }
        return true
    }

    fun reset() {
        cancelPress()
        if (secondary != -1) sendTouch(secondaryDown, android.os.SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, origin)
        primary = -1
        secondary = -1
        hovering = null
        finger = Offset.Unspecified
    }
}

@Composable
internal fun Modifier.selectableSong(
    id: String?,
    wholeRow: Boolean = false,
    queueUid: Int? = null,
    song: () -> MediaMetadata,
): Modifier {
    if (id == null) return this
    val selection = LocalSongSelection.current ?: return this
    val latest by rememberUpdatedState(song)
    return this.pointerInput(id, selection, wholeRow, queueUid) {
        awaitEachGesture {
            val down = awaitFirstDown(false, PointerEventPass.Initial)
            if (down.position.x < size.width - 44.dp.toPx() || size.width < 160.dp.toPx()) {
                selection.hit(wholeRow || down.position.x <= 84.dp.toPx(), queueUid) { latest() }
            }
        }
    }.drawWithContent {
        drawContent()
        if (selection.contains(queueUid ?: id)) drawRect(Color.Gray.copy(alpha = 0.52f))
    }
}

@Composable
internal fun Modifier.songRow(id: String?, title: String, subtitle: String?, artwork: String?, whole: Boolean = false) =
    selectableSong(id, whole) {
        val artist = subtitle.orEmpty().substringBefore(" • ").trim()
        MediaMetadata(id.orEmpty(), title, if (artist.isEmpty()) emptyList() else listOf(MediaMetadata.Artist(null, artist)), -1, artwork)
    }

@Composable
internal fun Modifier.queuePick(item: com.mochyy.mochymusic.ui.player.models.QueueItemData) =
    selectableSong(item.mediaId, wholeRow = true, queueUid = item.uid) {
        item.metadata ?: MediaMetadata(item.mediaId, item.title, listOf(MediaMetadata.Artist(null, item.artist)),
            (item.duration / 1000L).toInt(), item.artworkUri?.toString())
    }

@Composable
internal fun Modifier.playlistDrop(playlist: Playlist?): Modifier {
    if (playlist == null || !playlist.playlist.isEditable) return this
    val selection = LocalSongSelection.current ?: return this
    val sheet = LocalPlayerBottomSheetState.current
    val obscured by remember(sheet) { derivedStateOf { (sheet?.progress ?: 0f) > 0.01f } }
    if (obscured) return this
    val target = remember(playlist) { SongSelection.Target(playlist) }
    DisposableEffect(selection, target) {
        selection.targets.add(target)
        onDispose { selection.targets.remove(target) }
    }
    return onGloballyPositioned { target.node = it }.drawWithContent {
        drawContent()
        if (selection.hovering?.id == playlist.id) drawRect(Color.White.copy(alpha = 0.28f))
    }
}

@Composable
internal fun SongSelectionOverlay(selection: SongSelection) {
    val count = selection.count
    if (count == 0) return
    val context = LocalContext.current
    val db = LocalDatabase.current
    val connection = LocalPlayerConnection.current
    val downloads = LocalDownloadUtil.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    val busy = selection.busy
    val dragging by remember { derivedStateOf { selection.finger != Offset.Unspecified } }
    val covers = remember(count) { selection.covers() }
    val cover = covers.first()
    val label = pluralStringResource(R.plurals.n_selected, count, count)
    // Database metadata wins over a row's short subtitle. Keep selection order
    // even when SQLite returns a different order and stay under bind limits.
    suspend fun resolve(items: List<MediaMetadata>): List<MediaMetadata> = withContext(Dispatchers.IO) {
        val saved = items.chunked(500).flatMap { batch -> db.getSongsByIds(batch.map { it.id }) }.associateBy { it.id }
        items.map { saved[it.id]?.toMediaMetadata() ?: it }
    }
    suspend fun store(items: List<MediaMetadata>): List<String> = withContext(Dispatchers.IO) {
        db.withTransaction { items.forEach { insert(it) } }
        items.map { it.id }
    }
    fun runAction(block: suspend (List<MediaMetadata>) -> Unit) {
        val items = selection.snapshot()
        menu = false
        selection.busy = true
        scope.launch {
            try {
                block(resolve(items))
                selection.clear()
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                timber.log.Timber.w(error, "Selection action failed")
                TopToaster.error(context.getString(R.string.song_selection_failed))
            } finally {
                selection.busy = false
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (dragging) {
            Box(Modifier.graphicsLayer {
                val point = selection.finger
                if (point != Offset.Unspecified) {
                    translationX = (point.x - 48.dp.toPx()).coerceAtLeast(0f)
                    translationY = (point.y - 126.dp.toPx()).coerceAtLeast(0f)
                }
            }.size(104.dp)) {
                for (layer in covers.indices.reversed()) {
                    AsyncImage(covers[layer], null, Modifier.offset((layer * 5).dp, (layer * 5).dp).size(86.dp)
                        .clip(RoundedCornerShape(10.dp)).background(Color.Gray), contentScale = ContentScale.Crop)
                }
                Text(count.toString(), color = Color.White, modifier = Modifier.align(Alignment.TopEnd)
                    .background(if (selection.hovering == null) Color.DarkGray else Color(0xff256c49), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 4.dp))
            }
        } else {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 6.dp),
                color = Color(0xff303033), contentColor = Color.White, shape = RoundedCornerShape(28.dp), shadowElevation = 8.dp,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(10.dp))
                    AsyncImage(cover, null, Modifier.size(32.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
                    Box {
                        Text("$label  ▾", modifier = Modifier.clickable(enabled = !busy) { menu = true }.padding(14.dp))
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.add_to_playlist)) }, onClick = { menu = false; picker = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.play_next)) }, enabled = connection != null,
                                onClick = { runAction { tracks -> connection?.playNext(tracks.map { it.toMediaItem() }) } })
                            DropdownMenuItem(text = { Text(stringResource(R.string.add_to_queue)) }, enabled = connection != null,
                                onClick = { runAction { tracks -> connection?.addToQueue(tracks.map { it.toMediaItem() }) } })
                            if (menu && connection != null && selection.queueIds().size == count) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.remove_from_queue)) }, onClick = {
                                    menu = false
                                    connection.removeQueueItems(selection.queueIds())
                                    selection.clear()
                                })
                            }
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_download)) }, onClick = {
                                runAction { tracks ->
                                    val ids = store(tracks)
                                    val records = withContext(Dispatchers.IO) {
                                        ids.distinct().chunked(500).flatMap { db.getSongsByIds(it) }
                                    }
                                    com.mochyy.mochymusic.ui.screens.playlist.toggleSongsDownload(downloads, records, androidx.media3.exoplayer.offline.Download.STATE_STOPPED)
                                }
                            })
                        }
                    }
                    TextButton(onClick = selection::clear, enabled = !busy) { Text(stringResource(android.R.string.cancel), color = Color.White) }
                }
            }
        }
    }
    if (picker) AddToPlaylistDialog(
        isVisible = true, topSongId = selection.first.id, topSongArtworkUrl = cover,
        onGetSong = { emptyList() },
        onChooseDestination = { selection.destination = it },
        onDismiss = { picker = false },
    )
    val target = selection.destination ?: return
    AlertDialog(
        onDismissRequest = { selection.destination = null },
        title = { Text(stringResource(R.string.add_to_playlist)) },
        text = { Text(stringResource(R.string.song_selection_confirm, count, target.playlist.name)) },
        dismissButton = { TextButton(onClick = { selection.destination = null }) { Text(stringResource(android.R.string.cancel)) } },
        confirmButton = {
            TextButton(onClick = {
                selection.destination = null
                runAction { tracks ->
                    withContext(Dispatchers.IO) {
                        val current = db.playlist(target.id).first()
                        check(current != null && current.playlist.isEditable)
                        addToPlaylistKeepingSync(context, db, current, store(tracks))
                    }
                }
            }) { Text(stringResource(android.R.string.ok)) }
        },
    )
}
