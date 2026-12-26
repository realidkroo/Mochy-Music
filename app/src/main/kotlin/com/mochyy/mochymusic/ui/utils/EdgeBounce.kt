// EdgeBounce.kt

package com.mochyy.mochymusic.ui.utils

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.util.fastAny
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

// how firmly a list springs home, about half a second with nothing past the edge on the way back
internal const val EdgeBounceStiffness = 170f

// a throw that hits the end carries at most this much speed into the bounce, in px a second
private const val FastestBounce = 5200f

// slower than this and a throw just stops at the end
private const val SlowestBounce = 120f

// hands every list and pager the bounce in place of android's stretch
internal object EdgeBounceFactory : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = EdgeBounce()
    override fun hashCode(): Int = 1
    override fun equals(other: Any?): Boolean = other === this
}

// how far a list is pulled down past its top right now, for a cover that grows into the gap
internal fun OverscrollEffect?.pulledDown(): Float = (this as? EdgeBounce)?.pulledDown ?: 0f

// past its end a list keeps following the finger on a rubber band and springs home, only its layer moves so nothing is laid out or stretched again
@Stable
internal class EdgeBounce : OverscrollEffect {
    private var shown by mutableFloatStateOf(0f)
    private var vertical by mutableStateOf(true)

    // true from the first pull until the list is home, a list at rest has no layer
    private var away by mutableStateOf(false)

    private var pulled = 0f
    private var touched = false
    private var size = IntSize.Zero
    private var homeward: Job? = null
    private val bounceNode = BounceNode()

    val pulledDown: Float get() = if (vertical) shown.coerceAtLeast(0f) else 0f

    override val isInProgress: Boolean get() = shown != 0f

    override val node: DelegatableNode get() = bounceNode

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        // a mouse wheel never lets go, so only a finger can pull past the end
        if (source != NestedScrollSource.UserInput || !touched) return performScroll(delta)
        if (delta.x != 0f || delta.y != 0f) vertical = delta.y != 0f
        catchBounce()
        val move = delta.along()
        // heading back, the gap closes first and only the rest scrolls the list
        val closing = if (pulled != 0f && sign(move) != sign(pulled)) {
            if (abs(move) <= abs(pulled)) move else -pulled
        } else {
            0f
        }
        if (closing != 0f) pull(closing)
        val rest = move - closing
        if (rest == 0f) return delta
        val scrolled = performScroll(rest.across()).along()
        val left = rest - scrolled
        if (abs(left) > 0.5f) {
            pull(left)
            return delta
        }
        return (closing + scrolled).across()
    }

    override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
        val speed = if (vertical) velocity.y else velocity.x
        if (pulled != 0f) {
            // let go past the end, a flick back towards the list still scrolls it on
            val flicksBack = sign(speed) == -sign(pulled)
            springHome(if (flicksBack) 0f else speed)
            performFling(if (flicksBack) velocity else Velocity.Zero)
            return
        }
        val used = performFling(velocity)
        val left = velocity - used
        val hit = if (abs(left.y) >= abs(left.x)) left.y else left.x
        if (abs(hit) < SlowestBounce) return
        vertical = abs(left.y) >= abs(left.x)
        springHome(hit)
    }

    private fun pull(by: Float) {
        pulled += by
        shown = rubberBand(pulled, reach)
        away = shown != 0f
    }

    // a finger landing on a list still springing home holds it where it is
    private fun catchBounce() {
        val job = homeward ?: return
        job.cancel()
        homeward = null
        pulled = rubberBandPull(shown, reach)
    }

    private fun springHome(speed: Float) {
        homeward?.cancel()
        homeward = null
        pulled = 0f
        if (!bounceNode.isAttached) {
            rest()
            return
        }
        homeward = bounceNode.coroutineScope.launch {
            away = true
            animate(
                initialValue = shown,
                targetValue = 0f,
                initialVelocity = speed.coerceIn(-FastestBounce, FastestBounce),
                animationSpec = spring(dampingRatio = 1f, stiffness = EdgeBounceStiffness, visibilityThreshold = 0.5f),
            ) { value, _ -> shown = value }
            homeward = null
            rest()
        }
    }

    private fun rest() {
        pulled = 0f
        shown = 0f
        away = false
    }

    private val reach: Float get() = (if (vertical) size.height else size.width).coerceAtLeast(1).toFloat()

    private fun Offset.along(): Float = if (vertical) y else x

    private fun Float.across(): Offset = if (vertical) Offset(0f, this) else Offset(this, 0f)

    private inner class BounceNode : DelegatingNode(), LayoutModifierNode {
        init {
            delegate(
                SuspendingPointerInputModifierNode {
                    awaitPointerEventScope {
                        while (true) {
                            touched = awaitPointerEvent(PointerEventPass.Initial).changes.fastAny { it.pressed }
                        }
                    }
                },
            )
        }

        override fun onDetach() {
            // scrolled off or closed mid bounce, it has to come back at rest
            homeward = null
            touched = false
            rest()
        }

        override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
            val list = measurable.measure(constraints)
            size = IntSize(list.width, list.height)
            return layout(list.width, list.height) {
                if (!away) {
                    list.place(0, 0)
                } else {
                    list.placeWithLayer(0, 0) {
                        if (vertical) translationY = shown else translationX = shown
                    }
                }
            }
        }
    }
}
