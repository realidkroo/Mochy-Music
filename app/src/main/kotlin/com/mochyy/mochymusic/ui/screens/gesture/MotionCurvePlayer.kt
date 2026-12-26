// the clock behind the animation curves page: plays a curve there, rests, plays it back, and starts over

package com.mochyy.mochymusic.ui.screens.gesture

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import com.mochyy.mochymusic.ui.motion.MotionCurve
import com.mochyy.mochymusic.ui.utils.AppMotion
import com.mochyy.mochymusic.ui.utils.HighRefreshWhile
import kotlinx.coroutines.flow.first

// how long it stands still at each end, in seconds
private const val RestSeconds = 0.6f

// a frame that took longer than this counts as this long, so a hitch slows the picture instead of skipping it
private const val LongestFrame = 0.034f

@Stable
internal class MotionCurvePlayer {
    /** how far the picture is, 0 before and 1 after, a bounce goes past either end; read it while drawing */
    var progress by mutableFloatStateOf(0f)
        private set

    /** seconds into the stretch that's playing, stops counting once the curve has settled */
    var played by mutableFloatStateOf(0f)
        private set

    private var clock = 0f
    private var coming = true

    /** from the start again, for a curve that was just changed */
    fun restart() {
        clock = 0f
        coming = true
    }

    fun advance(seconds: Float, curve: MotionCurve) {
        // with animations off the scale is 0, so it lands at once and just rests at each end
        val scale = AppMotion.durationScale.scaleFactor
        val length = curve.settleSeconds * scale
        clock += seconds
        if (clock > length + RestSeconds) {
            clock = 0f
            coming = !coming
        }
        val landed = clock >= length
        played = if (landed) curve.settleSeconds else clock / scale
        val value = if (landed) 1f else curve.valueAt(played)
        progress = if (coming) value else 1f - value
    }
}

/** a player for [curve] that only runs while [held] lets it */
@Composable
internal fun rememberMotionCurvePlayer(held: State<Boolean>, curve: MotionCurve): MotionCurvePlayer {
    val player = remember { MotionCurvePlayer() }
    val current by rememberUpdatedState(curve)
    LaunchedEffect(held) {
        var last = 0L
        while (true) {
            if (held.value) {
                snapshotFlow { held.value }.first { !it }
                last = 0L
            }
            withFrameNanos { now ->
                if (last != 0L) player.advance(((now - last) / 1e9f).coerceAtMost(LongestFrame), current)
                last = now
            }
        }
    }
    HighRefreshWhile { !held.value }
    return player
}
