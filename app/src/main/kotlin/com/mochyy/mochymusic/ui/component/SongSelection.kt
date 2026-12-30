package com.mochyy.mochymusic.ui.component

import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.models.MediaMetadata

// Scroll immediately, drag after a short hold, let the normal long-click win at its deadline.
internal fun beginsCoverDrag(elapsed: Long, timeout: Long): Boolean =
    timeout > 0 && elapsed in (timeout / 2) until timeout

internal val LocalSongSelection = staticCompositionLocalOf<SongSelection?> { null }

// the gesture lives above the navigation host, since the row it started on can be recycled, scrolled away or removed while the finger is still down
internal class SongSelection(private val view: View, private val send: (MotionEvent) -> Boolean) {
    // what the overlay hears as the gesture goes, all in window pixels, so it can move the pile along
    interface Listener {
        fun lifted(song: MediaMetadata, key: Any, row: Rect, at: Offset)
        fun picked(song: MediaMetadata, key: Any, row: Rect, added: Boolean)
        fun hovered(target: Target?)
        fun released(target: Target?)
    }

    private val slop = ViewConfiguration.get(view.context).scaledTouchSlop
    private class Pick(val song: MediaMetadata, val queueUid: Int?) {
        val key: Any get() = queueUid ?: song.id
    }
    private val songs = LinkedHashMap<Any, Pick>()
    var count by mutableIntStateOf(0)
        private set
    fun tracks() = songs.values.map { it.song }
    //prabowo kontol 
    // the newest picks with their covers, for the sheet's little pile
    fun pile(size: Int): List<Pair<Any, String?>> = songs.values.toList().takeLast(size).map { it.key to it.song.thumbnailUrl }
    fun contains(key: Any): Boolean = count > 0 && key in songs
    fun clear() {
        songs.clear()
        count = 0
        settling = false
        snapshotKey = null
    }

    private fun toggle(song: Pick) {
        if (songs.remove(song.key) == null) songs[song.key] = song
        count = songs.size
    }

    var listener: Listener? = null
    // the overlay's layer the lifted row records itself into once, so a copy of it can be pushed around
    var snapshot: GraphicsLayer? = null
    // the row that records itself on its next draw; a plain field, so drawing never writes state
    var snapshotKey: Any? = null
    // the playlist reacting to the pile, the one under it or the one it just landed in, and how big it's drawn
    var reactingId by mutableStateOf<String?>(null)
    var targetScale by mutableFloatStateOf(1f)
    // from a drop on a playlist until its sheet closes, so nothing new is picked under the sheet
    var settling = false
    val screenWidth: Int get() = view.width
    var hovering by mutableStateOf<Playlist?>(null)
        private set
    private var hoverTarget: Target? = null
    var finger by mutableStateOf(Offset.Unspecified)
        private set
    // a playlist the pile can drop on; a whole page only counts once the pile is carried onto it, so lifting a song on its own page never drops it back in
    class Target(val playlist: Playlist, val wholePage: Boolean) {
        var node: LayoutCoordinates? = null
        var since = 0L
    }
    val targets = mutableSetOf<Target>()
    var busy by mutableStateOf(false)
    private var consumeTail = false
    private var source: (() -> Pick)? = null
    private var pressRow = Rect.Zero
    private var origin = Offset.Zero
    private var primary = -1
    private var secondary = -1
    private var secondaryDown = 0L
    private var downTime = 0L
    private var tracking = false
    private var dragTimeout = 0L
    private var liftedAt = 0L

    private val lift = Runnable {
        val song = source?.invoke() ?: return@Runnable
        if (!tracking || primary != -1) return@Runnable
        cancelPress()
        sendTouch(downTime, android.os.SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, origin)
        primary = pressedId
        finger = origin
        liftedAt = android.os.SystemClock.uptimeMillis()
        snapshotKey = song.key
        if (!contains(song.key)) toggle(song)
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        listener?.lifted(song.song, song.key, pressRow, origin)
    }
    private var pressedId = 0

    // a row marks itself only on a real compose hit, so nothing searches song bounds on scroll or hits lists under a sheet or the player
    fun hit(cover: Boolean, queueUid: Int?, local: Offset, size: IntSize, timeout: Long, read: () -> MediaMetadata) {
        if (!tracking || busy || settling) return
        source = { Pick(read(), queueUid) }
        pressRow = Rect(origin - local, size.toSize())
        if (primary == -1 && cover) {
            view.removeCallbacks(lift)
            // Queue rows still lift on hold. A stationary hold elsewhere belongs to the song menu.
            if (queueUid != null) view.postDelayed(lift, ViewConfiguration.getLongPressTimeout() * 4L / 5L)
            else dragTimeout = timeout
        }
    }

    private fun cancelPress() {
        tracking = false
        dragTimeout = 0L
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
        } else if (tracking && action == MotionEvent.ACTION_MOVE && primary == -1 &&
            (point - origin).getDistanceSquared() > slop * slop &&
            beginsCoverDrag(time - downTime, dragTimeout)) {
            lift.run()
            return true
        } else if (tracking && (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN ||
                (point - origin).getDistanceSquared() > slop * slop)) {
            cancelPress()
        }
        if (action == MotionEvent.ACTION_UP) {
            // a tap on another song while one finger carries the pile adds it, or takes it back out
            val song = source?.takeIf { count > 0 }?.invoke()
            val row = pressRow
            cancelPress()
            if (song != null) {
                sendTouch(downTime, time, MotionEvent.ACTION_CANCEL, point)
                toggle(song)
                listener?.picked(song.song, song.key, row, added = song.key in songs)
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
            release(null)
            return true
        }
        finger = Offset(event.getX(i), event.getY(i))
        val changed = event.getPointerId(event.actionIndex)
        if (action == MotionEvent.ACTION_POINTER_DOWN && secondary == -1) {
            secondary = changed
            secondaryDown = event.eventTime
        }
        // while the first finger carries the covers, the second gets a normal single-touch stream for scrolling, going places and picking more songs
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
        val over = targets.lastOrNull { target ->
            val node = target.node
            node != null && node.isAttached && (!target.wholePage || target.since > liftedAt) && node.boundsInWindow().contains(finger)
            //kontol prabowo
        }
        if (over?.playlist?.id != hovering?.id) {
            hovering = over?.playlist
            hoverTarget = over
            listener?.hovered(over)
        }
        if (changed == primary && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP)) {
            val target = hoverTarget
            consumeTail = action == MotionEvent.ACTION_POINTER_UP
            reset()
            release(target)
        }
        return true
    }
    // biji satu anjing

    // the overlay decides what a release means; without one there's nowhere to drop, so the picks just go
    private fun release(target: Target?) {
        val overlay = listener
        if (overlay == null) clear() else overlay.released(target)
    }

    fun reset() {
        cancelPress()
        if (secondary != -1) sendTouch(secondaryDown, android.os.SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, origin)
        primary = -1
        secondary = -1
        hovering = null
        hoverTarget = null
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
    val timeout = androidx.compose.ui.platform.LocalViewConfiguration.current.longPressTimeoutMillis
    val latest by rememberUpdatedState(song)
    val key: Any = queueUid ?: id
    return this.pointerInput(id, selection, wholeRow, queueUid, timeout) {
        awaitEachGesture {
            val down = awaitFirstDown(false, PointerEventPass.Initial)
            if (down.position.x < size.width - 44.dp.toPx() || size.width < 160.dp.toPx()) {
                selection.hit(wholeRow || down.position.x <= 84.dp.toPx(), queueUid, down.position, size, timeout) { latest() }
            }
        }
    }.drawWithContent {
        val layer = selection.snapshot
        if (layer != null && selection.snapshotKey == key) {
            // just lifted: the row records itself once into the overlay's layer, so the copy pushed around looks exactly like it
            selection.snapshotKey = null
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        } else {
            drawContent()
        }
        if (selection.contains(key)) drawRect(Color.Gray.copy(alpha = 0.52f))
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
internal fun Modifier.playlistDrop(playlist: Playlist?, wholePage: Boolean = false): Modifier {
    if (playlist == null || !playlist.playlist.isEditable) return this
    val selection = LocalSongSelection.current ?: return this
    val sheet = LocalPlayerBottomSheetState.current
    val obscured by remember(sheet) { derivedStateOf { (sheet?.progress ?: 0f) > 0.01f } }
    if (obscured) return this
    val target = remember(playlist, wholePage) { SongSelection.Target(playlist, wholePage) }
    DisposableEffect(selection, target) {
        target.since = android.os.SystemClock.uptimeMillis()
        selection.targets.add(target)
        onDispose { selection.targets.remove(target) }
    }
    return onGloballyPositioned { target.node = it }.drawWithContent {
        // only the playlist the pile is over, or just landed in, reads the per-frame scale; every other one just draws
        if (selection.reactingId == playlist.id) {
            // a whole page leans in far less than a row would, or the screen would lurch
            val scale = if (wholePage) 1f + (selection.targetScale - 1f) * 0.3f else selection.targetScale
            scale(scale) { this@drawWithContent.drawContent() }
        } else {
            drawContent()
        }
    }
}
