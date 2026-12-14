// SwipeActions.kt

package com.mochyy.mochymusic.ui.component

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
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
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.ShowMediaInfo
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.module.catalog.SongItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** one side of a swipeable row: what it shows while you drag, and what it does once you let go past the line */
@Immutable
class SwipeAction(
    @DrawableRes val icon: Int,
    val color: Color,
    val label: String,
    val mediaItem: (() -> MediaItem)? = null,
    val onTrigger: () -> Unit,
)

/** queueing a song is green, saving it or taking it out of your playlist is purple (whichever side it's on) */
val SwipeQueueColor = Color(0xFF34C759)
val SwipeSaveColor = Color(0xFF9B72F2)
// each extra gesture option gets its own colour so you can tell what you armed before letting go
val SwipeDownloadColor = Color(0xFF0A84FF)
val SwipePlayNextColor = Color(0xFFFF9F0A)
val SwipePlaylistColor = Color(0xFFFF375F)
val SwipeDetailsColor = Color(0xFF5AC8FA)

/** for a swipe that takes music out of the library for good, like removing an import */
val SwipeRemoveColor = Color(0xFFFF453A)

private val SwipePillIdle = Color.White.copy(alpha = 0.12f)

// a hold has to be this long before it counts as a long press inside a swipeable row, so pressing down and then sliding never opens selection or the menu by accident
internal const val SwipeHoldMillis = 650L

// past the line the row only follows a third of the finger, so it feels like it's straining
private const val SwipeResistance = 0.35f

// library and playlist writes outlive the row: the pill that started them is gone a moment later
private val SwipeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

// the pill lives in the gap the swipe opens: this far in from the screen edge, this far from the row
internal val PillEdgeInset = 10.dp
internal val PillGap = 8.dp
internal val SlabInset = 10.dp
private val PillPadding = 13.dp
private val PillIconSize = 18.dp
private val PillLabelSpacing = 6.dp

private val SwipeLabelStyleCache = com.mochyy.mochymusic.ui.theme.globalTextStyle(
    TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, letterSpacing = (-0.02).em),
)
private val SwipeLabelStyle: TextStyle get() = SwipeLabelStyleCache.current()

// how the fired colour pours across the row, then how long it lingers before it fades
private val WashSpread = spring<Float>(dampingRatio = 0.9f, stiffness = 300f)
private const val WashHoldMillis = 180
private const val WashFadeMillis = 420

/** the colour a fired swipe pours into the row it came from: it spreads across the slab from that side, then fades */
@Stable
private class SwipeWash {
    var color by mutableStateOf(Color.Transparent)
    var fromStart by mutableStateOf(true)
    var spread by mutableFloatStateOf(0f)
    var alpha by mutableFloatStateOf(0f)
    private var job: Job? = null

    fun play(scope: CoroutineScope, color: Color, fromStart: Boolean) {
        job?.cancel()
        this.color = color
        this.fromStart = fromStart
        spread = 0f
        alpha = 1f
        job = scope.launch {
            launch { animate(0f, 1f, animationSpec = WashSpread) { value, _ -> spread = value } }
            animate(1f, 0f, animationSpec = tween(WashFadeMillis, delayMillis = WashHoldMillis)) { value, _ -> alpha = value }
        }
    }

    // a new drag starts clean, the old colour shouldn't still be fading under the finger
    fun stop() {
        job?.cancel()
        alpha = 0f
    }
}

/** draws a fired action's colour over the row's slab, grown [spread] of the way across from its side and faded to [alpha] */
internal fun DrawScope.drawSwipeWash(color: Color, fromStart: Boolean, spread: Float, alpha: Float) {
    if (alpha <= 0f) return
    val inset = SlabInset.toPx()
    val full = size.width - inset * 2f
    val width = full * spread.coerceIn(0f, 1f)
    if (width <= 0f) return
    drawRoundRect(
        color = color.copy(alpha = color.alpha * alpha),
        topLeft = Offset(if (fromStart) inset else inset + full - width, 0f),
        size = Size(width, size.height),
        cornerRadius = CornerRadius(size.height / 2f),
    )
}

// shared ViewConfiguration cache so every swipeable row reuses the same wrapper for a given base config
private val LongHoldConfigCache = java.util.WeakHashMap<ViewConfiguration, ViewConfiguration>()

internal fun longHoldViewConfiguration(base: ViewConfiguration): ViewConfiguration =
    synchronized(LongHoldConfigCache) {
        if (base.longPressTimeoutMillis >= SwipeHoldMillis) return base
        LongHoldConfigCache.getOrPut(base) {
            object : ViewConfiguration by base {
                override val longPressTimeoutMillis: Long
                    get() = maxOf(base.longPressTimeoutMillis, SwipeHoldMillis)
            }
        }
    }

@Stable
private class SwipeRowState {
    var rowSize by mutableStateOf(IntSize.Zero)
    var offset by mutableFloatStateOf(0f)
    var travel: Float = 0f
    var armed by mutableIntStateOf(0)
    var fired by mutableIntStateOf(0)
    var settleJob: Job? = null
    // allocated lazily only when a swipe actually fires so mounting rows allocates zero wash states
    var wash by mutableStateOf<SwipeWash?>(null)
    var startAction: SwipeAction? = null
    var endAction: SwipeAction? = null
    var startNeed: Float = 0f
    var endNeed: Float = 0f

    fun playWash(scope: CoroutineScope, color: Color, fromStart: Boolean) {
        val w = wash ?: SwipeWash().also { wash = it }
        w.play(scope, color, fromStart)
    }

    fun stopWash() {
        wash?.stop()
    }
}

// a row you can drag sideways like frame 117, it slides on a dark rounded slab and the action for that side grows out of the edge as a dot, then a circle, then a pill that keeps pace with your finger, past the line it fills with the action's colour with a tick you can feel and letting go does it, both sides only compose while showing, and rows that are a pill already turn the slab off
@Composable
fun SwipeActionsBox(
    modifier: Modifier = Modifier,
    start: (@Composable () -> SwipeAction)? = null,
    end: (@Composable () -> SwipeAction)? = null,
    enabled: Boolean = true,
    slab: Boolean = true,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val state = remember { SwipeRowState() }
    val currentStart by rememberUpdatedState(start)
    val currentEnd by rememberUpdatedState(end)
    val currentSlab by rememberUpdatedState(slab)

    val minThreshold = with(density) { 100.dp.toPx() }
    val maxThreshold = with(density) { 150.dp.toPx() }
    // the pill's width is the travel less this: its gap to the row and to the screen edge
    val pillRoom = with(density) { (PillEdgeInset + PillGap - SlabInset).toPx() }
    val deadSideLimit = with(density) { 22.dp.toPx() }
    val hysteresis = with(density) { 4.dp.toPx() }

    // worked out while dragging, never in composition: the row's size lands after its first layout and recomposed every new row a second time
    fun thresholdFor(direction: Float): Float =
        maxOf((state.rowSize.width * 0.3f).coerceIn(minThreshold, maxThreshold), (if (direction > 0f) state.startNeed else state.endNeed) + pillRoom)

    fun resisted(raw: Float): Float {
        val allowed = if (raw > 0f) currentStart != null else currentEnd != null
        val distance = abs(raw)
        val line = thresholdFor(raw)
        val shown = when {
            // a side with nothing on it only gives a little, so the row doesn't feel stuck
            !allowed -> minOf(distance * 0.2f, deadSideLimit)
            distance <= line -> distance
            else -> line + (distance - line) * SwipeResistance
        }
        return sign(raw) * shown
    }

    fun unresisted(shown: Float): Float {
        val distance = abs(shown)
        val line = thresholdFor(shown)
        return if (distance <= line) shown else sign(shown) * (line + (distance - line) / SwipeResistance)
    }

    // only while switched off, so the rows of a list don't each start an effect that does nothing
    if (!enabled) {
        LaunchedEffect(state) {
            state.offset = 0f
            state.travel = 0f
            state.armed = 0
        }
    }

    val dragState = rememberDraggableState { delta ->
        state.travel += delta
        state.offset = resisted(state.travel)
        val side = when {
            state.offset > 0f && currentStart != null && state.offset >= thresholdFor(1f) -> 1
            state.offset < 0f && currentEnd != null && -state.offset >= thresholdFor(-1f) -> -1
            // a few dp of hysteresis so hovering right on the line doesn't buzz, small enough that the pill never gets narrower than its label while the label is out
            state.armed != 0 && sign(state.offset) == state.armed.toFloat() && abs(state.offset) >= thresholdFor(state.offset) - hysteresis -> state.armed
            else -> 0
        }
        if (side != state.armed) {
            state.armed = side
            haptic.performHapticFeedback(
                if (side != 0) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.SegmentTick
            )
        }
    }

    val baseConfiguration = LocalViewConfiguration.current
    val needsProvider = baseConfiguration.longPressTimeoutMillis < SwipeHoldMillis
    val longHold = remember(baseConfiguration, needsProvider) {
        if (needsProvider) longHoldViewConfiguration(baseConfiguration) else baseConfiguration
    }

    val showStart by remember(state) { derivedStateOf { state.offset > 0.5f } }
    val showEnd by remember(state) { derivedStateOf { state.offset < -0.5f } }

    val boxContent: @Composable () -> Unit = {
        Box(
            modifier = modifier
                .onSizeChanged { state.rowSize = it }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    enabled = enabled,
                    onDragStarted = {
                        state.settleJob?.cancel()
                        state.stopWash()
                        state.fired = 0
                        state.travel = unresisted(state.offset)
                    },
                    onDragStopped = { velocity ->
                        val side = state.armed
                        val action = when (side) {
                            1 -> state.startAction
                            -1 -> state.endAction
                            else -> null
                        }
                        if (action != null) {
                            state.fired = side
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            // a row that's its own card would hide the colour under itself, so only slab rows get it
                            if (currentSlab) state.playWash(scope, action.color, fromStart = side == 1)
                            action.onTrigger()
                        }
                        state.armed = 0
                        state.settleJob = scope.launch {
                            animate(
                                initialValue = state.offset,
                                targetValue = 0f,
                                initialVelocity = velocity.coerceIn(-3000f, 3000f) * 0.35f,
                                animationSpec = spring(dampingRatio = 0.62f, stiffness = 380f),
                            ) { value, _ ->
                                state.offset = value
                                state.travel = value
                            }
                            state.fired = 0
                        }
                    },
                ),
        ) {
            if (showStart && start != null) {
                val action = start()
                SideEffect { state.startAction = action }
                SwipePill(
                    action = action,
                    atStart = true,
                    room = { (state.offset - pillRoom).coerceAtLeast(0f) },
                    rowHeight = state.rowSize.height,
                    armed = state.armed == 1,
                    fired = state.fired == 1,
                    onNeed = { state.startNeed = it },
                )
            }
            if (showEnd && end != null) {
                val action = end()
                SideEffect { state.endAction = action }
                SwipePill(
                    action = action,
                    atStart = false,
                    room = { (-state.offset - pillRoom).coerceAtLeast(0f) },
                    rowHeight = state.rowSize.height,
                    armed = state.armed == -1,
                    fired = state.fired == -1,
                    onNeed = { state.endNeed = it },
                )
            }

            Box(
                modifier = Modifier
                    .graphicsLayer { translationX = state.offset }
                    .drawBehind {
                        val off = state.offset
                        if (off != 0f && currentSlab) {
                            val strength = (abs(off) / 20.dp.toPx()).coerceIn(0f, 1f)
                            if (strength > 0f) {
                                val inset = SlabInset.toPx()
                                drawRoundRect(
                                    color = HighlightColor.copy(alpha = HighlightColor.alpha * strength),
                                    topLeft = Offset(inset, 0f),
                                    size = Size(size.width - inset * 2f, size.height),
                                    cornerRadius = CornerRadius(size.height / 2f),
                                )
                            }
                        }
                        state.wash?.let { w ->
                            drawSwipeWash(w.color, w.fromStart, w.spread, w.alpha)
                        }
                    },
            ) {
                content()
            }
        }
    }

    // skip wrapping every row in a new composition local map when an ancestor list already provides the longer hold
    if (needsProvider) {
        CompositionLocalProvider(LocalViewConfiguration provides longHold, content = boxContent)
    } else {
        boxContent()
    }
}

/** the action's pill, only ever in the gap the swipe opened: a dot, a circle, then the whole gap, and past the line it takes the action's colour and springs up to the row's full height */
@Composable
internal fun BoxScope.SwipePill(
    action: SwipeAction,
    atStart: Boolean,
    room: () -> Float,
    rowHeight: Int,
    armed: Boolean,
    fired: Boolean,
    onNeed: (Float) -> Unit,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val pillHeight = with(density) { (rowHeight.toDp() * 0.6f).coerceIn(32.dp, 38.dp).toPx() }
    val labelStyle = SwipeLabelStyle
    val labelWidth = remember(action.label, measurer, labelStyle) {
        measurer.measure(action.label, labelStyle).size.width.toFloat()
    }
    val need = with(density) { (PillPadding * 2 + PillIconSize + PillLabelSpacing).toPx() } + labelWidth
    SideEffect { onNeed(need) }

    // chases the open gap from a coroutine, read in layout and draw, so a drag never recomposes the pill
    val currentRoom by rememberUpdatedState(room)
    val width = remember { Animatable(0f) }
    LaunchedEffect(width) {
        snapshotFlow { currentRoom() }.collect { target ->
            // a fresh animateTo per frame keeps the running one's speed, the same way animateFloatAsState does
            launch { width.animateTo(target, spring(dampingRatio = 0.72f, stiffness = 1100f)) }
        }
    }
    // 0 a pill, 1 as tall as the row: it pops up past the line and stays up while the row springs home
    val expand by animateFloatAsState(
        targetValue = if (armed || fired) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
        label = "swipePillExpand",
    )
    val fill by animateColorAsState(
        targetValue = if (armed || fired) action.color else SwipePillIdle,
        animationSpec = spring(stiffness = 700f),
        label = "swipePillFill",
    )
    val bump = remember { Animatable(1f) }
    LaunchedEffect(armed, fired) {
        if (armed || fired) {
            bump.animateTo(if (fired) 1.3f else 1.2f, tween(85))
            bump.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 560f))
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            // sized by the row, never the other way round, so a pill as tall as the row can't hold the row open
            .matchParentSize()
            .padding(horizontal = PillEdgeInset)
            .layout { measurable, constraints ->
                // the spring may lag or overshoot but the pill is never wider than the gap that's open right now so it can't overlap the row
                val w = minOf(width.value, room()).coerceAtLeast(0f)
                // never taller than it is wide, so a closing gap shrinks it back to a circle and a dot
                val small = minOf(w, pillHeight)
                val h = minOf(small + (constraints.maxHeight - small) * expand.coerceIn(0f, 1f), w)
                val placeable = measurable.measure(Constraints.fixed(w.roundToInt(), h.roundToInt()))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val x = if (atStart) 0 else constraints.maxWidth - placeable.width
                    placeable.place(x, (constraints.maxHeight - placeable.height) / 2)
                }
            }
            .graphicsLayer {
                // the whole shape swells a touch with the icon's bump, so arming and firing land with a thud
                val pop = 1f + (bump.value - 1f) * 0.12f
                scaleX = pop
                scaleY = pop
            }
            .clip(RoundedCornerShape(50))
            .background(fill),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.wrapContentWidth(unbounded = true),
        ) {
            Icon(
                painter = painterResource(action.icon),
                contentDescription = action.label,
                tint = Color.White,
                modifier = Modifier
                    .size(PillIconSize)
                    .graphicsLayer {
                        // grows with the pill: tiny in the dot, full size once it's a circle
                        val grown = (minOf(width.value, room()) / pillHeight).coerceIn(0f, 1f)
                        val scale = (0.35f + 0.65f * grown) * bump.value
                        scaleX = scale
                        scaleY = scale
                        alpha = grown
                    },
            )
            AnimatedVisibility(
                visible = armed,
                enter = expandHorizontally(spring(dampingRatio = 0.8f, stiffness = 700f), expandFrom = Alignment.Start) +
                    fadeIn(tween(160)),
                exit = shrinkHorizontally(tween(140), shrinkTowards = Alignment.Start) + fadeOut(tween(100)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(PillLabelSpacing))
                    Text(
                        text = action.label,
                        style = SwipeLabelStyle,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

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
        color = SwipeSaveColor,
        label = stringResource(R.string.remove_from_playlist),
        onTrigger = onRemove,
    )
