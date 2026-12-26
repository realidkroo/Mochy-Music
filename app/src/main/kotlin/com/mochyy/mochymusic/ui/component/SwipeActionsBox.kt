// a row that swipes sideways: a little and its buttons stay out to be tapped, all the way and the outer one is done as soon as the finger lets go

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.curved
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.theme.LookShapes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

// a hold has to be this long before it counts as a long press inside a swipeable row, so pressing down and then sliding never opens selection or the menu by accident
internal const val SwipeHoldMillis = 650L

// the row's slab, and the buttons beside it, sit this far in from the screen's edges
internal val SlabInset = 10.dp

// a side with nothing on it only gives this much, and only follows a fifth of the finger
private val EmptySideGive = 22.dp
private const val EmptySideFollow = 0.2f

// once armed the finger has to come back this far, so hovering on the line doesn't buzz
private val ArmedSlack = 14.dp

// a flick counts as this much more of a drag, in seconds of its own speed
private const val FlickSeconds = 0.1f
private const val FastestFlick = 4000f

// after a full swipe the row only keeps this much of the finger's speed, its button has to be seen filling the gap
private const val SweptFollow = 0.35f

// a tapped button shows its pop before the row slides back over it
private const val TapShownMillis = 90L

// resting open lands with the faintest give, going home never goes past the end or the other side would peek out
private val RestOpenSpring by curved(MotionGroup.TAPS) { MotionGroup.TAPS.spring<Float>(dampingRatio = 0.8f, stiffness = 340f) }
private val GoHomeSpring by curved(MotionGroup.TAPS) { MotionGroup.TAPS.spring<Float>(dampingRatio = 1f, stiffness = 300f) }

// how a used action's colour pours across the row, then how long it lingers before it fades
private val WashSpread by curved(MotionGroup.TAPS) { spring<Float>(dampingRatio = 0.9f, stiffness = 300f) }
private const val WashHoldMillis = 180
private const val WashFadeMillis = 420

/** the colour a used action pours into the row it came from: it spreads across the slab from that side, then fades */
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

/** draws a used action's colour over the row's slab, grown [spread] of the way across from its side and faded to [alpha] */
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
        cornerRadius = CornerRadius(LookShapes.pill(size.height)),
    )
}

/** the slab a swiped row slides on, at [strength] of its full colour */
internal fun DrawScope.drawSwipeSlab(strength: Float) {
    if (strength <= 0f) return
    val inset = SlabInset.toPx()
    drawRoundRect(
        color = HighlightColor.copy(alpha = HighlightColor.alpha * strength),
        topLeft = Offset(inset, 0f),
        size = Size(size.width - inset * 2f, size.height),
        cornerRadius = CornerRadius(LookShapes.pill(size.height)),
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

/** one row's swipe; a side is 1 for the buttons at the left edge, -1 for the ones at the right and 0 for neither */
@Stable
internal class SwipeRowState(private val scope: CoroutineScope) {
    var rowSize by mutableStateOf(IntSize.Zero)

    /** how far the row has moved, to the right is positive */
    var offset by mutableFloatStateOf(0f)

    /** the side whose buttons stay out after the finger left */
    var open by mutableIntStateOf(0)

    /** the side whose outer button has taken over, letting go does it */
    var armed by mutableIntStateOf(0)

    /** the side a full swipe was just done on, until the row is home */
    var swept by mutableIntStateOf(0)

    /** the button that was just tapped, -1 for none */
    var tapped by mutableIntStateOf(-1)

    /** a finger is moving it right now */
    var held by mutableStateOf(false)

    // allocated lazily only when an action is used, so mounting rows allocates zero wash states
    private var wash by mutableStateOf<SwipeWash?>(null)
    var startActions: List<SwipeAction> = emptyList()
    var endActions: List<SwipeAction> = emptyList()

    /** where the row was in the window when it was left open */
    var place: Rect = Rect.Zero
    private var travel = 0f
    private var settling: Job? = null

    // where that job is taking the row
    private var heading = 0f

    fun actions(side: Int): List<SwipeAction> = if (side > 0) startActions else endActions

    fun picksUp() {
        settling?.cancel()
        wash?.stop()
        held = true
        swept = 0
        tapped = -1
        travel = offset
    }

    /** the finger moved by [delta], [allowed] says which sides have buttons */
    fun drag(delta: Float, allowed: (Int) -> Boolean, give: Float) {
        travel += delta
        offset = if (allowed(sign(travel).toInt())) travel else sign(travel) * minOf(abs(travel) * EmptySideFollow, give)
    }

    /** slides out to the buttons without leaving them open to a tap, for a demo */
    fun peek(side: Int, at: Float) = settle(side * at, 0f, RestOpenSpring)

    /** a demo's finger: pulls the row out to [end], and the outer button takes over once it's past [line] */
    suspend fun pull(side: Int, end: Float, line: Float, spec: AnimationSpec<Float>) {
        settling?.cancel()
        animate(offset, side * end, animationSpec = spec) { value, _ ->
            offset = value
            if (value * side >= line) armed = side
        }
    }

    /** puts a demo that was cut off back at its start, a row already on its way home is left to it */
    fun rewind() {
        armed = 0
        if (settling?.isActive != true || heading != 0f) close()
    }

    fun rest(side: Int, at: Float, velocity: Float) {
        // a row that was closed remembers its place anew, the list may have scrolled since the last time
        if (open == 0) place = Rect.Zero
        open = side
        settle(side * at, velocity, RestOpenSpring)
    }

    fun close(velocity: Float = 0f, after: Long = 0L) {
        if (offset == 0f && open == 0) return
        open = 0
        settle(0f, velocity, GoHomeSpring, after)
    }

    /** the end of a full swipe on [side]: the outer button's colour pours over the row as it goes home */
    fun sweep(side: Int, velocity: Float = 0f, pours: Boolean = true) {
        armed = 0
        swept = side
        if (pours) actions(side).firstOrNull()?.let { playWash(it.color, fromStart = side > 0) }
        close(velocity * SweptFollow)
    }

    private fun settle(target: Float, velocity: Float, spec: AnimationSpec<Float>, after: Long = 0L) {
        settling?.cancel()
        heading = target
        settling = scope.launch {
            if (after > 0L) delay(after)
            val from = sign(offset)
            animate(offset, target, velocity.coerceIn(-FastestFlick, FastestFlick), spec) { value, _ ->
                // a hard flick home can still carry it over, it stops at the edge instead of showing the other side
                offset = if (target == 0f && value * from < 0f) 0f else value
            }
            offset = target
            if (target != 0f) return@launch
            swept = 0
            tapped = -1
        }
    }

    fun reset() {
        settling?.cancel()
        offset = 0f
        open = 0
        armed = 0
        swept = 0
        tapped = -1
        held = false
    }

    fun playWash(color: Color, fromStart: Boolean) {
        val pouring = wash ?: SwipeWash().also { wash = it }
        pouring.play(scope, color, fromStart)
    }

    fun DrawScope.drawWash() {
        wash?.let { drawSwipeWash(it.color, it.fromStart, it.spread, it.alpha) }
    }
}

/** [start] is what a swipe right uncovers and [end] what a swipe left does, each from the screen's edge inwards; rows that are a card of their own turn the [slab] off */
@Composable
fun SwipeActionsBox(
    modifier: Modifier = Modifier,
    start: (@Composable () -> List<SwipeAction>)? = null,
    end: (@Composable () -> List<SwipeAction>)? = null,
    enabled: Boolean = true,
    slab: Boolean = true,
    content: @Composable () -> Unit,
) = SwipeRow(rememberSwipeRowState(), start, end, modifier, enabled, slab, content)

@Composable
internal fun rememberSwipeRowState(): SwipeRowState {
    val scope = rememberCoroutineScope()
    return remember { SwipeRowState(scope) }
}

/** the row itself, with a [state] a demo can move by itself */
@Composable
internal fun SwipeRow(
    state: SwipeRowState,
    start: (@Composable () -> List<SwipeAction>)?,
    end: (@Composable () -> List<SwipeAction>)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    slab: Boolean = true,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val currentStart by rememberUpdatedState(start)
    val currentEnd by rememberUpdatedState(end)
    val currentSlab by rememberUpdatedState(slab)
    val give = with(density) { EmptySideGive.toPx() }
    val slack = with(density) { ArmedSlack.toPx() }

    // worked out while dragging, never in composition: the row's size lands after its first layout and recomposed every new row a second time
    fun sizes(side: Int) = SwipeSizes(density, state.rowSize, state.actions(side).size.coerceAtLeast(1))
    fun allowed(side: Int) = if (side > 0) currentStart != null else currentEnd != null

    fun use(side: Int, index: Int) {
        val action = state.actions(side).getOrNull(index) ?: return
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        action.onTrigger()
    }

    // only while switched off, so the rows of a list don't each start an effect that does nothing
    if (!enabled) LaunchedEffect(state) { state.reset() }

    val dragState = rememberDraggableState { delta ->
        state.drag(delta, ::allowed, give)
        val side = sign(state.offset).toInt()
        val past = abs(state.offset) - if (side != 0 && allowed(side)) sizes(side).fullAt else Float.MAX_VALUE
        val armed = if (past >= 0f || (state.armed == side && past >= -slack)) side else 0
        if (armed != state.armed) {
            state.armed = armed
            haptic.performHapticFeedback(if (armed != 0) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.SegmentTick)
        }
    }

    // let go: past the line it's done, over halfway to the buttons they stay out, anything less goes home
    fun release(velocity: Float) {
        state.held = false
        val armed = state.armed
        if (armed != 0) {
            // a row that's its own card would hide the colour under itself, so only slab rows get it
            state.sweep(armed, velocity, pours = currentSlab)
            return use(armed, 0)
        }
        val side = sign(state.offset).toInt()
        val openAt = sizes(side).openAt
        val landing = (state.offset + velocity * FlickSeconds) * side
        if (side != 0 && allowed(side) && landing > openAt / 2f) state.rest(side, openAt, velocity) else state.close(velocity)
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
                    onDragStarted = { state.picksUp() },
                    onDragStopped = { velocity -> release(velocity) },
                ),
        ) {
            val onTap: (Int, Int) -> Unit = { side, index ->
                state.tapped = index
                if (currentSlab) state.actions(side).getOrNull(index)?.let { state.playWash(it.color, fromStart = side > 0) }
                use(side, index)
                state.close(after = TapShownMillis)
            }
            if (showStart && start != null) SwipeSide(state, start(), side = 1, slab = slab, onTap = onTap)
            if (showEnd && end != null) SwipeSide(state, end(), side = -1, slab = slab, onTap = onTap)
            if (state.open != 0) WatchOpenRow(state)

            Box(
                modifier = Modifier
                    .graphicsLayer { translationX = state.offset }
                    .drawBehind {
                        if (currentSlab) drawSwipeSlab((abs(state.offset) / 20.dp.toPx()).coerceIn(0f, 1f))
                        with(state) { drawWash() }
                    },
            ) {
                content()
                // while the buttons are out a tap on the song only puts them away
                if (state.open != 0) {
                    Spacer(Modifier.matchParentSize().pointerInput(state) { detectTapGestures { state.close() } })
                }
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

// one side's buttons, only composed while the row is moved away from them
@Composable
private fun BoxScope.SwipeSide(state: SwipeRowState, actions: List<SwipeAction>, side: Int, slab: Boolean, onTap: (Int, Int) -> Unit) {
    SideEffect { if (side > 0) state.startActions = actions else state.endActions = actions }
    val density = LocalDensity.current
    val sizes = remember(density, state.rowSize, actions.size) { SwipeSizes(density, state.rowSize, actions.size) }
    SwipeButtons(
        actions = actions,
        atStart = side > 0,
        sizes = sizes,
        room = { (abs(state.offset) - sizes.gap).coerceAtLeast(0f) },
        taken = state.armed == side || state.swept == side,
        done = state.swept == side,
        tapped = state.tapped,
        slab = slab,
        onTap = { index: Int -> onTap(side, index) }.takeIf { state.open == side },
    )
}
