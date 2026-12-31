// a finger sliding down a menu: the row under it lights up, the light runs along to the next one, and letting go picks it (docs/notes/popup-sheet.md)

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** one thing in the menu a finger can stop on */
internal class SlideRow {
    var place: LayoutCoordinates? = null
    var enabled = true
    var onClick: () -> Unit = {}
}

/** the light in a menu and what it's on */
@Stable
internal class MenuSlide(private val scope: CoroutineScope) {
    val rows = mutableListOf<SlideRow>()
    var panel: LayoutCoordinates? = null

    private val pill = Animatable(Rect.Zero, Rect.VectorConverter)
    private val shown = Animatable(0f)
    private var on: SlideRow? = null

    val box: Rect get() = pill.value
    val strength: Float get() = shown.value.coerceIn(0f, 1f)
    val lamp = FingerLamp(scope)

    /** moves the light to whatever is under [at]; true when that's another row than before */
    fun moveTo(at: Offset): Boolean {
        lamp.shine(at)
        val next = rowAt(at)
        if (next === on) return false
        val before = on
        on = next
        if (next == null) {
            scope.launch { shown.animateTo(0f, tween(FadeMs)) }
            return true
        }
        val target = boxOf(next) ?: return false
        scope.launch {
            // out of the dark it starts on the row, from one row to the next it runs
            if (before == null && shown.value < 0.05f) pill.snapTo(target) else pill.animateTo(target, Runs)
        }
        scope.launch { shown.animateTo(1f, LightUp) }
        return true
    }

    /** lets the light go out, and hands back the row it was on */
    fun letGo(): SlideRow? {
        val last = on
        on = null
        scope.launch {
            // a quick tap still lights the row all the way
            if (last != null && shown.value < 0.9f) shown.animateTo(1f, tween(FlashMs))
            shown.animateTo(0f, tween(FadeMs))
        }
        lamp.goOut()
        return last
    }

    /** the panel leans a hair towards the finger, more the further from its middle that is */
    fun lean(panel: Size): Offset = (lamp.at - Offset(panel.width / 2f, panel.height / 2f)) * (LeanShare * lamp.glow)

    private fun rowAt(at: Offset) = rows.lastOrNull { it.enabled && boxOf(it)?.contains(at) == true }

    private fun boxOf(row: SlideRow): Rect? {
        val inside = panel?.takeIf { it.isAttached } ?: return null
        val place = row.place?.takeIf { it.isAttached } ?: return null
        return inside.localBoundingBoxOf(place).takeIf { it.width > 0f && it.height > 0f }
    }
}

/** tells the menu's light where this row is and what a pick does */
@Composable
internal fun Modifier.slideStop(slide: MenuSlide?, enabled: Boolean, onClick: () -> Unit): Modifier {
    if (slide == null) return this
    val row = remember { SlideRow() }
    SideEffect {
        row.enabled = enabled
        row.onClick = onClick
    }
    DisposableEffect(slide) {
        slide.rows += row
        onDispose { slide.rows -= row }
    }
    return onPlaced { row.place = it }
}

/** follows the finger over the menu; the panel only gives once the finger has left it, and a list that [scrolls] keeps its scroll */
internal fun Modifier.menuSlide(slide: MenuSlide, touch: LiquidTouch?, enabled: () -> Boolean, scrolls: () -> Boolean, onTick: () -> Unit): Modifier = this
    .onPlaced { slide.panel = it }
    .then(if (touch != null) Modifier.leftoverPull(touch, enabled, SlidePull) else Modifier)
    .pointerInput(slide) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!enabled()) return@awaitEachGesture
            val startsOnRow = slide.moveTo(down.position)
            val slop = viewConfiguration.touchSlop
            var sliding = false
            var picks = false
            try {
                while (true) {
                    val early = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    val far = (early.position - down.position).getDistance()
                    if (!sliding && startsOnRow && early.pressed && far > slop) {
                        // resting on a row first says it's a slide, a quick move in a long menu is a scroll
                        sliding = !scrolls() || early.uptimeMillis - down.uptimeMillis > RestMs
                    }
                    if (sliding) {
                        early.consume()
                        if (!early.pressed) {
                            picks = true
                            break
                        }
                        if (slide.moveTo(early.position)) onTick()
                        touch?.pullTo(outside(early.position, size.toSize()), SlidePull.toPx())
                        continue
                    }
                    if (!early.pressed) break
                    val late = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id } ?: break
                    // a list or a slider in the menu took the finger
                    if (late.isConsumed && far > slop) break
                    if (!startsOnRow && far > slop * 1.3f) sliding = true
                }
            } finally {
                val row = slide.letGo()
                if (sliding) touch?.letGo()
                if (picks) row?.onClick?.invoke()
            }
        }
    }

// how far the finger is past the panel's edge, nothing while it's inside
private fun outside(at: Offset, panel: Size) = Offset(at.x - at.x.coerceIn(0f, panel.width), at.y - at.y.coerceIn(0f, panel.height))

/** the lamp over the whole panel, and the lit row, which catches some of the same light and so is brightest by the finger */
@Composable
internal fun MenuSlideLight(slide: MenuSlide, color: Color, corner: Float, modifier: Modifier) {
    Spacer(
        modifier.litBy(slide.lamp, ActiveSkin.press?.lamp?.takeIf { it > 0f } ?: MenuLamp).drawWithCache {
            val caught = wideLamp(color.alpha * RowCatches, LampRoom.toPx())
            onDrawBehind {
                val shown = slide.strength
                if (shown < 0.004f) return@onDrawBehind
                val box = slide.box
                val round = CornerRadius(minOf(corner, box.minDimension / 2f))
                drawRoundRect(color, box.topLeft, box.size, round, alpha = shown)
                val at = slide.lamp.at
                translate(at.x, at.y) { drawRoundRect(caught, box.topLeft - at, box.size, round, alpha = shown * slide.lamp.glow) }
            }
        },
    )
}

private val SlidePull = 44.dp
private const val MenuLamp = 0.16f
private const val RowCatches = 0.75f
private const val LeanShare = 0.011f
private const val RestMs = 240L
private const val FlashMs = 70
private const val FadeMs = 240
private val LightUp = spring<Float>(dampingRatio = 1f, stiffness = 1_600f)
private val Runs = spring<Rect>(dampingRatio = 0.86f, stiffness = 760f)
