// scroll-driven compact bottom-bar state shared across the root scaffold and custom module pages

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource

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

val LocalChromeScrollCollapse = staticCompositionLocalOf<ChromeScrollCollapseState?> { null }

// how much smaller the bar and mini player get as a scroll heads toward the fold
const val ChromeSqueezeAmount = 0.05f
