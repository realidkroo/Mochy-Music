// the look's own glass on anything that isn't a bar, and the give it has under a finger (docs/notes/module-glass.md)

package com.mochyy.mochymusic.ui.component

import com.mochyy.mochymusic.modules.skin.ActiveSkin
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.tween
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.modules.skin.ActiveGlass
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** a finger on something liquid: how far it's pressed in, and how far it's being pulled along */
@Stable
class LiquidTouch(private val scope: CoroutineScope) {
    private val pressed = Animatable(0f)
    private val pulled = Animatable(Offset.Zero, Offset.VectorConverter)
    private val trailed = Animatable(Offset.Zero, Offset.VectorConverter)

    /** 0 to 1, a touch past it as it springs */
    val press: Float get() = pressed.value

    /** in px, already held back the further it goes */
    val pull: Offset get() = pulled.value

    /** the same pull a moment later, for a second piece that's towed along; only moves once [tows] is set */
    val trail: Offset get() = trailed.value
    var tows = false

    /** where the finger is on it, so its light can gather there */
    var at by mutableStateOf(Offset.Zero)
        internal set

    /** how much it wobbles once it's let go, 1 not at all */
    var settle = 0.42f

    /** how much of the finger's way it goes before the band starts to hold it back */
    var give = BandGive

    // what a scroll that ran out has pulled so far, kept here so a recomposition mid-drag doesn't lose it
    internal var leftover = 0f

    fun hold() {
        scope.launch { pressed.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 520f)) }
    }

    /** follows the finger, giving less and less towards [most] */
    fun pullTo(finger: Offset, most: Float) {
        val held = heldBack(finger, most, give)
        scope.launch { pulled.snapTo(held) }
        if (tows) scope.launch { trailed.animateTo(held, TowSpring) }
    }

    fun letGo(velocity: Offset = Offset.Zero) {
        scope.launch {
            // a quick tap still gets all the way up, or it'd be over before anyone saw it
            if (pressed.value < 0.85f) pressed.animateTo(1f, tween(90))
            pressed.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 320f))
        }
        scope.launch { pulled.animateTo(Offset.Zero, spring(dampingRatio = if (tows) 0.68f else settle, stiffness = 260f), velocity) }
        if (tows) scope.launch { trailed.animateTo(Offset.Zero, TowSpring) }
    }
}

private const val BandGive = 0.55f
private val TowSpring = spring<Offset>(dampingRatio = 0.72f, stiffness = 340f)

@Composable
internal fun rememberLiquidTouch(): LiquidTouch {
    val scope = rememberCoroutineScope()
    return remember(scope) { LiquidTouch(scope) }
}

// the same curve as a rubber band: free at first, never past the end
private fun heldBack(finger: Offset, most: Float, give: Float): Offset {
    val far = finger.getDistance()
    if (far < 0.5f || most <= 0f) return Offset.Zero
    return finger * (most * (1f - 1f / (far / most * give + 1f)) / far)
}

/** swells under a finger and leans after it, without taking the tap or the scroll from what's inside */
internal fun Modifier.liquidPress(touch: LiquidTouch, enabled: () -> Boolean = { true }, most: Dp = 26.dp): Modifier = this
    .graphicsLayer { stretch(touch, swell = pressSwell(), follow = 0.45f) }
    .pointerInput(touch) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!enabled()) return@awaitEachGesture
            touch.at = down.position
            touch.hold()
            try {
                while (true) {
                    // after everyone else, so a scroll or a swipe that takes the finger lets the glass go
                    val change = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val moved = change.position - down.position
                    if (change.isConsumed && moved.getDistance() > viewConfiguration.touchSlop) break
                    touch.at = change.position
                    touch.pullTo(moved, most.toPx())
                }
            } finally {
                touch.letGo()
            }
        }
    }

// drags the whole panel about: a scroll that has run out pulls it too, and a drag far enough away calls [onFar] when it's let go
internal fun Modifier.liquidDrag(touch: LiquidTouch, enabled: () -> Boolean, most: Dp = 90.dp, far: Dp = 140.dp, onStart: () -> Unit = {}, onFar: () -> Unit): Modifier = this
    .leftoverPull(touch, enabled, most)
    .pointerInput(touch) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!enabled()) return@awaitEachGesture
            // a list or a slider inside takes the finger first, this only gets what nobody wanted
            var moved = Offset.Zero
            val start = awaitTouchSlopOrCancellation(down.id) { change, over ->
                change.consume()
                moved = over
            } ?: return@awaitEachGesture
            onStart()
            touch.hold()
            touch.pullTo(moved, most.toPx())
            val speed = VelocityTracker()
            val finished = drag(start.id) { change ->
                moved += change.positionChange()
                speed.addPosition(change.uptimeMillis, moved)
                touch.pullTo(moved, most.toPx())
                change.consume()
            }
            val away = speed.calculateVelocity()
            touch.letGo(Offset(away.x, away.y) * LetGoSpeed)
            if (finished && moved.getDistance() > far.toPx()) onFar()
        }
    }

/** what a list couldn't scroll any further pulls the panel round it instead */
internal fun Modifier.leftoverPull(touch: LiquidTouch, enabled: () -> Boolean, most: Dp): Modifier = nestedScroll(LeftoverPull(touch, enabled, most))

private data class LeftoverPull(val touch: LiquidTouch, val enabled: () -> Boolean, val most: Dp) : NestedScrollConnection {
    private var raw by touch::leftover

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        // on the way back the panel comes in first, then the list moves
        if (raw == 0f || available.y == 0f || (available.y > 0f) == (raw > 0f)) return Offset.Zero
        val back = if (abs(available.y) >= abs(raw)) -raw else available.y
        raw += back
        touch.pullTo(Offset(0f, raw), mostPx)
        return Offset(0f, back)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || available.y == 0f || !enabled()) return Offset.Zero
        if (raw == 0f) touch.hold()
        raw += available.y
        touch.pullTo(Offset(0f, raw), mostPx)
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (raw == 0f) return Velocity.Zero
        raw = 0f
        touch.letGo(Offset(0f, available.y) * LetGoSpeed)
        return available
    }

    private val mostPx get() = most.value * android.content.res.Resources.getSystem().displayMetrics.density
}

// a fast flick would throw the panel clean off the screen before the spring caught it
internal const val LetGoSpeed = 0.25f

/** longer along the pull and thinner across it, the way a drop goes, and bigger while pressed */
internal fun GraphicsLayerScope.stretch(touch: LiquidTouch, swell: Float, follow: Float) {
    val pull = touch.pull
    val press = touch.press
    if (size.width <= 0f || size.height <= 0f) return
    val across = abs(pull.x) / size.width
    val along = abs(pull.y) / size.height
    scaleX = (1f + swell * press + across * StretchAlong - along * StretchAcross).coerceIn(0.7f, 1.5f)
    scaleY = (1f + swell * press + along * StretchAlong - across * StretchAcross).coerceIn(0.7f, 1.5f)
    translationX = pull.x * follow
    translationY = pull.y * follow
}

/** how much bigger a button is under a finger, the look's own if it says */
internal fun pressSwell(): Float = ActiveSkin.press?.swell ?: PressSwell

private const val PressSwell = 0.09f
private const val StretchAlong = 0.55f
private const val StretchAcross = 0.3f

/** the look's glass where it can run and the look wants it on [surface]; null leaves that part to draw itself */
@Composable
internal fun rememberSurfaceGlass(surface: ChromeSurface): ActiveGlass? {
    // the bars have a slower copy for android 10 to 12, but one of those behind every button would be far too much
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    val glass = rememberChromeModuleGlass()?.takeIf { it.isNative && it.shader != null } ?: return null
    return glass.takeIf {
        when (surface) {
            ChromeSurface.Button -> it.onButtons
            ChromeSurface.Popup -> it.onPopups
            else -> true
        }
    }
}

// the glass over what the state captured; the parent decides the size, and nothing here clips, the shader rounds its own corners
@Composable
internal fun LiquidSurface(
    state: GlassState,
    glass: ActiveGlass,
    surface: ChromeSurface,
    modifier: Modifier = Modifier,
    corner: (() -> Float)? = null,
    touch: LiquidTouch? = null,
    blurDp: Float = glass.blurDp,
    obscured: (() -> Boolean)? = null,
    kind: (() -> Float)? = null,
    blurShare: (() -> Float)? = null,
    morph: (() -> Float)? = null,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    ModuleChromeGlass(
        state = state,
        glass = glass,
        pureBlack = false,
        accentWash = null,
        surface = surface,
        modifier = modifier,
        obscured = obscured,
        corner = corner,
        touch = touch,
        blurDp = blurDp,
        kind = kind,
        blurShare = blurShare,
        morph = morph,
    )
}
