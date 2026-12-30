// scroll-driven compact bottom-bar state shared across the root scaffold and custom module pages

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring as softSpring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** coordinates scroll-reactive collapsing of a module nav bar without hardcoding any specific theme */
@Stable
class ChromeScrollCollapseState {
    var enabled: Boolean by mutableStateOf(false)
    var mergesMini: Boolean by mutableStateOf(false)
    var thresholdPx: Float = 150f

    var collapsed: Boolean by mutableStateOf(false)
        private set

    // 0 open to 1 folded, one spring the bar and the mini player above it both read, so they fold on the same frames
    val fold = Animatable(0f)

    // the mini player's own way into the bar and the standalone tab's, a little behind and a little ahead of the bar itself
    val miniFold = Animatable(0f)
    val endFold = Animatable(0f)

    /** where the folding capsule is against the mini player's own pill, so the real one can travel with it until the capsule has taken over */
    var capsule: ((CapsuleShift) -> Unit)? by mutableStateOf(null)

    /** true while any of the three is still on its way */
    val folding: Boolean get() = fold.isRunning || miniFold.isRunning || endFold.isRunning

    /** all of it folded away and still */
    val landed: Boolean get() = !folding && fold.value > 0.99f

    suspend fun foldTo(folded: Boolean, stiffness: Float, damping: Float, follow: Float) = coroutineScope {
        val end = if (folded) 1f else 0f
        // the mini player leads on the way out, or it would still be sitting between the tabs as they come back
        val behind = if (folded) 1f - 0.42f * follow else 1f + 0.25f * follow
        launch { fold.animateTo(end, softSpring(damping, stiffness, Rest)) }
        launch { miniFold.animateTo(end, softSpring(damping, stiffness * behind, Rest)) }
        launch { endFold.animateTo(end, softSpring(damping, stiffness * 1.15f, Rest)) }
    }

    // how far a scroll has gone toward folding, 0 to 1; the bar and mini player shrink a touch with it first, read only while drawing
    var squeeze: Float by mutableFloatStateOf(0f)
        private set

    /** where the page is and how it's moving, for a bar whose animations follow it */
    val page = BarScrollState()

    /** how far down the bar has carried the mini player with it, in px; null while it stays put */
    var carryMini: (() -> Float)? by mutableStateOf(null)

    private var accumulatedDown = 0f
    private var accumulatedUp = 0f

    fun expand() {
        accumulatedDown = 0f
        accumulatedUp = 0f
        squeeze = 0f
        if (collapsed) collapsed = false
    }

    fun collapse() {
        if (!enabled) return
        accumulatedDown = 0f
        accumulatedUp = 0f
        if (!collapsed) collapsed = true
    }

    /** feeds a vertical scroll delta (negative = scrolling down through content, positive = scrolling up) */
    fun onVerticalDelta(dy: Float) {
        if (!enabled) {
            if (collapsed) collapsed = false
            return
        }
        val threshold = thresholdPx.coerceAtLeast(36f)
        if (dy < -0.5f) {
            accumulatedUp = 0f
            accumulatedDown += -dy
            if (!collapsed) squeeze = (accumulatedDown / threshold).coerceIn(0f, 1f)
            if (!collapsed && accumulatedDown >= threshold) {
                collapsed = true
                accumulatedDown = 0f
            }
        } else if (dy > 0.5f) {
            accumulatedDown = 0f
            if (!collapsed) squeeze = (squeeze - dy / threshold).coerceIn(0f, 1f)
            accumulatedUp += dy
            if (collapsed && accumulatedUp >= threshold * 0.55f) {
                collapsed = false
                accumulatedUp = 0f
            }
        }
    }

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput && available.y != 0f) {
                onVerticalDelta(available.y)
            }
            return Offset.Zero
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            page.onScrolled(consumed.y, available.y)
            // when the user reaches the top overscroll boundary, expand back cleanly
            if (source == NestedScrollSource.UserInput && available.y > 12f && collapsed) {
                expand()
            }
            return Offset.Zero
        }
    }
}

/** one frame of the capsule against the mini player's pill: moved this far, this much of its size */
class CapsuleShift {
    var x = 0f
    var y = 0f
    var scaleX = 1f
    var scaleY = 1f
}

/** how much of the folding capsule's own words show over the mini player's, 0 to 1 */
internal fun capsuleShown(miniFold: Float): Float = (miniFold / 0.3f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

// a spring that stops any earlier snaps the last couple of dp of a bar this wide
private const val Rest = 0.0006f

val LocalChromeScrollCollapse = staticCompositionLocalOf<ChromeScrollCollapseState?> { null }

// how much smaller the bar and mini player get as a scroll heads toward the fold
const val ChromeSqueezeAmount = 0.05f
