// PageFollow.kt

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.fastFirstOrNull
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.lerp
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.utils.AppMotion
import com.mochyy.mochymusic.ui.utils.HighRefreshWhile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot

// a page carried far away stops shrinking at this share of its size
internal const val SmallestCarriedPage = 0.42f

// how far a finger goes before the page is most of the way to its smallest, as a share of the screen's short side
internal const val CarriedShrinkReach = 0.7f

// a throw's speed dies off over about this many seconds
internal const val ThrowFade = 0.12f

// letting go closes the page once it was carried, or thrown, this share of the short side
private const val CloseShare = 0.3f
private const val ThrowLookAhead = 0.18f
private const val FastestThrow = 4000f

// a flick back towards where it came from keeps the page, in px a second
private const val FlickBack = -400f

// once the page behind is there, the carried page glides to the finger instead of jumping to it
private const val CatchUpMillis = 160

/** how big a page is after a finger carried it [far] px, on a screen [short] px wide on its short side */
internal fun carriedScale(far: Float, short: Float): Float =
    if (short <= 0f) 1f else lerp(1f, SmallestCarriedPage, 1f - exp(-far / (short * CarriedShrinkReach)))

/** where the closing animation picks a page up from, and how fast it was moving */
internal class CloseStart(val rect: Rect, val speed: Offset)

// a cover page on a finger: it shrinks and stays under the fingertip, goes home when it's kept, or hands its place to the closing animation when it isn't, only ever touched on the main thread
@Stable
internal class PageFollow(
    private val scope: CoroutineScope,
    private val settled: () -> Boolean,
) {
    enum class Phase { Rest, Held, Returning, LetGo }

    var phase by mutableStateOf(Phase.Rest)
        private set
    private var handedOver by mutableStateOf(false)
    private var dx by mutableFloatStateOf(0f)
    private var dy by mutableFloatStateOf(0f)

    // 0 until the page behind is drawn, so there's never a hole around a page that already shrank
    private var given by mutableFloatStateOf(0f)

    private var anchor = Offset.Zero
    private var speed = Offset.Zero
    private var closeStart: CloseStart? = null
    private var moving: Job? = null
    private var catchingUp: Job? = null
    var coordinates: LayoutCoordinates? = null

    /** told where the page is each time it moves, in its own full size spot */
    var onMoved: ((Rect) -> Unit)? = null

    val isCarried: Boolean get() = phase != Phase.Rest && !handedOver

    private val size: Size
        get() = coordinates?.takeIf { it.isAttached }?.size?.let { Size(it.width.toFloat(), it.height.toFloat()) } ?: Size.Zero

    private val shortSide: Float get() = size.minDimension

    fun canBeTaken(): Boolean =
        phase == Phase.Rest && AppMotion.pageFollows && AppMotion.enabled && !LookTheme.flickerMotion && size != Size.Zero && settled()

    fun toLocal(window: Offset): Offset = coordinates?.takeIf { it.isAttached }?.windowToLocal(window) ?: window

    fun shownRect(): Rect {
        val page = size
        val x = dx * given
        val y = dy * given
        val scale = carriedScale(hypot(x, y), page.minDimension)
        return Rect(Offset(anchor.x * (1f - scale) + x, anchor.y * (1f - scale) + y), Size(page.width * scale, page.height * scale))
    }

    fun take(at: Offset) {
        stop()
        anchor = at
        dx = 0f
        dy = 0f
        given = 0f
        speed = Offset.Zero
        closeStart = null
        handedOver = false
        phase = Phase.Held
    }

    /** caught again on its way home, it carries on from where it is */
    fun regrab() {
        moving?.cancel()
        phase = Phase.Held
    }

    fun moveBy(delta: Offset) {
        dx += delta.x
        dy += delta.y
        onMoved?.invoke(shownRect())
    }

    fun shouldClose(speed: Offset): Boolean {
        val far = hypot(dx, dy)
        if (far < 1f) return false
        val along = (speed.x * dx + speed.y * dy) / far
        return along > FlickBack && far + along * ThrowLookAhead > shortSide * CloseShare
    }

    fun returnHome(speed: Offset, onHome: () -> Unit) {
        moving?.cancel()
        phase = Phase.Returning
        val fromX = dx
        val fromY = dy
        val far = hypot(fromX, fromY)
        val push = if (far < 1f) 0f else ((speed.x * fromX + speed.y * fromY) / (far * far)).coerceIn(-12f, 12f)
        moving = scope.launch {
            animate(1f, 0f, push, spring(dampingRatio = 1f, stiffness = 320f, visibilityThreshold = 0.001f)) { left, _ ->
                dx = fromX * left
                dy = fromY * left
                onMoved?.invoke(shownRect())
            }
            rest()
            onHome()
        }
    }

    fun letGo(speed: Offset) {
        moving?.cancel()
        val fast = speed.getDistance()
        val thrown = if (fast > FastestThrow) speed * (FastestThrow / fast) else speed
        this.speed = thrown
        phase = Phase.LetGo
        leaving = this
        val fromX = dx
        val fromY = dy
        // it glides on at the finger's speed for the frame or two before the close starts
        moving = scope.launch {
            var start = 0L
            var seconds = 0f
            while (!handedOver && seconds < 1f) {
                withFrameNanos { now ->
                    if (start == 0L) start = now
                    seconds = (now - start) / 1_000_000_000f
                    val left = exp(-seconds / ThrowFade)
                    dx = fromX + thrown.x * ThrowFade * (1f - left)
                    dy = fromY + thrown.y * ThrowFade * (1f - left)
                    this@PageFollow.speed = thrown * left
                }
                if (!handedOver) onMoved?.invoke(shownRect())
            }
        }
    }

    /** the closing animation's start, taken once from where the page is; null while it isn't this page that closes from [full] */
    fun startClosing(full: Rect, playing: Boolean): CloseStart? {
        if (phase != Phase.LetGo || abs(full.width - size.width) > 1f || abs(full.height - size.height) > 1f) return null
        closeStart?.let { return it }
        if (!playing) return null
        val start = CloseStart(shownRect().translate(full.topLeft), speed)
        closeStart = start
        handedOver = true
        return start
    }

    fun behindShown(shown: Boolean) {
        catchingUp?.cancel()
        if (!shown) return
        catchingUp = scope.launch {
            animate(given, 1f, animationSpec = tween(CatchUpMillis)) { value, _ ->
                given = value
                if (isCarried) onMoved?.invoke(shownRect())
            }
        }
    }

    // the page settled where it belongs, whatever a finger was doing to it is over
    fun landed() {
        if (phase == Phase.LetGo) rest()
    }

    fun gone() = rest()

    private fun rest() {
        stop()
        phase = Phase.Rest
        handedOver = false
        closeStart = null
        dx = 0f
        dy = 0f
        given = 0f
        if (leaving === this) leaving = null
    }

    private fun stop() {
        moving?.cancel()
        moving = null
        catchingUp?.cancel()
        catchingUp = null
    }

    companion object {
        /** the page a finger just let go of, for the closing animation to start from */
        var leaving: PageFollow? = null
            private set
    }
}

// null where a page can't be carried: outside the main nav host, and on pages that don't open from a cover
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun rememberPageFollow(shared: SharedTransitionScope, visibility: AnimatedVisibilityScope): PageFollow? {
    val bridge = LocalNavBackBridge.current ?: return null
    val scope = rememberCoroutineScope()
    val transition = visibility.transition
    val page = remember(bridge, transition, shared) {
        PageFollow(scope) {
            transition.currentState == EnterExitState.Visible &&
                transition.targetState == EnterExitState.Visible &&
                !shared.isTransitionActive
        }
    }
    DisposableEffect(bridge, page) {
        bridge.add(page)
        onDispose {
            bridge.forget(page)
            page.gone()
        }
    }
    LaunchedEffect(page, transition) {
        snapshotFlow { transition.targetState != EnterExitState.Visible }.collect { page.behindShown(it) }
    }
    LaunchedEffect(page, transition) {
        snapshotFlow { transition.targetState == EnterExitState.Visible && transition.currentState == EnterExitState.Visible }
            .collect { if (it) page.landed() }
    }
    HighRefreshWhile { page.phase != PageFollow.Phase.Rest }
    return page
}

// the touch sits outside the layer it moves, so the finger's own coordinates never shift under it
internal fun Modifier.followsFinger(
    page: PageFollow,
    bridge: NavBackBridge,
    direction: LayoutDirection,
    leaving: () -> Boolean,
    radius: Density.(Rect) -> Float,
): Modifier = this
    .onPlaced { page.coordinates = it }
    .pointerInput(page, bridge, direction) {
        val forward = if (direction == LayoutDirection.Rtl) -1f else 1f
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val tracker = VelocityTracker()
            tracker.addPointerInputChange(down)
            // rows that swipe and shelves that scroll sideways see the finger first and keep it
            val taken = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                val gone = change.position - down.position
                val sideways = gone.x * forward > abs(gone.y) * 1.3f
                if (sideways && (page.canBeTaken() || page.phase == PageFollow.Phase.Returning)) change.consume()
            } ?: return@awaitEachGesture
            if (!bridge.pickUp(page, taken.position)) return@awaitEachGesture
            tracker.addPointerInputChange(taken)
            var decided = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.fastFirstOrNull { it.id == down.id } ?: break
                    if (change.changedToUpIgnoreConsumed()) {
                        // a touch the phone took away arrives as an up that's already used
                        if (!change.isConsumed) {
                            decided = true
                            val speed = tracker.calculateVelocity()
                            bridge.release(page, Offset(speed.x, speed.y))
                        }
                        change.consume()
                        break
                    }
                    tracker.addPointerInputChange(change)
                    page.moveBy(change.positionChange())
                    event.changes.fastForEach { it.consume() }
                }
            } finally {
                if (!decided) bridge.putBack(page)
            }
        }
    }
    .graphicsLayer {
        if (page.isCarried) {
            val rect = page.shownRect()
            val scale = if (size.width > 0f) rect.width / size.width else 1f
            transformOrigin = TransformOrigin(0f, 0f)
            translationX = rect.left
            translationY = rect.top
            scaleX = scale
            scaleY = scale
            if (scale < 0.9995f) {
                clip = true
                shape = RoundedCornerShape(CornerSize(radius(rect) / scale))
            }
            // the page is drawn once and then only that picture moves
            compositingStrategy = CompositingStrategy.Offscreen
        } else if (leaving()) {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    }
