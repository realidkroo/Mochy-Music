// the corners mochy's own screens draw with: compose's own times the customize page's rounding, or square under a look's theme (docs/notes/modules.md, a whole-app theme)

package com.mochyy.mochymusic.ui.theme

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty
import androidx.compose.foundation.shape.CircleShape as ComposeCircle
import androidx.compose.foundation.shape.RoundedCornerShape as ComposeRounded

// screens import these instead of compose's, so one switch reaches every corner without touching each call; the other player styles keep compose's
object LookShapes {
    /** set by the theme that's on; read in composition, so flipping it redraws what's on screen with its new corners */
    var square by mutableStateOf(false)

    // the rounding slider as a multiplier, 1 while it sits at its default
    private var chosen by mutableFloatStateOf(1f)

    /** what every corner is multiplied by: 1 as it was drawn, 0 for square */
    val roundness: Float get() = if (square) 0f else chosen

    /** the rounding slider's own number, whole ones only so a drag doesn't redraw the app for every hair it moves */
    fun setRounding(radius: Float) {
        val r = radius.roundToInt().coerceIn(0, 45)
        chosen = if (r <= DefaultRounding) r / DefaultRounding else 1f + (r - DefaultRounding) / (45f - DefaultRounding) * (MaxRoundness - 1f)
    }

    /** the corner of a pill this tall, a full stadium until the slider goes below its default */
    fun pill(height: Float): Float = height / 2f * roundness.coerceAtMost(1f)

    fun pill(height: Dp): Dp = height / 2f * roundness.coerceAtMost(1f)
}

/** where the rounding slider starts: every corner just as it was drawn */
const val DefaultRounding = 25f

/** the slider all the way up; corners grow slower than covers do, or a card's text would run into them */
const val MaxRoundness = 1.5f

/** this corner after the rounding slider, for the ones drawn by hand next to a clipped shape */
fun Dp.rounded(): Dp = this * LookShapes.roundness

private fun percentRounded(percent: Int): Int = (percent * LookShapes.roundness).roundToInt().coerceIn(0, maxOf(percent, 50))

/** a corner that is only ever squared, never scaled: covers follow the slider with a size of their own, and a look keeps the corner it picked */
fun ExactCornerShape(size: Dp): ComposeRounded = if (LookShapes.square) Square else ComposeRounded(size)

fun ExactCornerShape(topStart: Dp, topEnd: Dp, bottomEnd: Dp, bottomStart: Dp): ComposeRounded =
    if (LookShapes.square) Square else ComposeRounded(topStart, topEnd, bottomEnd, bottomStart)

private val Square = ComposeRounded(0)

val CircleShape: ComposeRounded get() = if (LookShapes.square) Square else ComposeCircle

fun RoundedCornerShape(corner: CornerSize): ComposeRounded = if (LookShapes.square) Square else ComposeRounded(corner)

// a corner on a bouncy spring can dip below zero for a frame, and compose crashes on one that does
fun RoundedCornerShape(size: Dp): ComposeRounded = if (LookShapes.square) Square else ComposeRounded(size.rounded().coerceAtLeast(0.dp))

fun RoundedCornerShape(size: Float): ComposeRounded = if (LookShapes.square) Square else ComposeRounded(size * LookShapes.roundness)

fun RoundedCornerShape(percent: Int): ComposeRounded = if (LookShapes.square) Square else ComposeRounded(percentRounded(percent))

fun RoundedCornerShape(
    topStart: Dp = 0.dp,
    topEnd: Dp = 0.dp,
    bottomEnd: Dp = 0.dp,
    bottomStart: Dp = 0.dp,
): ComposeRounded = if (LookShapes.square) Square else ComposeRounded(topStart.rounded(), topEnd.rounded(), bottomEnd.rounded(), bottomStart.rounded())

fun RoundedCornerShape(
    topStart: Float = 0f,
    topEnd: Float = 0f,
    bottomEnd: Float = 0f,
    bottomStart: Float = 0f,
): ComposeRounded {
    if (LookShapes.square) return Square
    val by = LookShapes.roundness
    return ComposeRounded(topStart * by, topEnd * by, bottomEnd * by, bottomStart * by)
}

fun RoundedCornerShape(
    topStartPercent: Int = 0,
    topEndPercent: Int = 0,
    bottomEndPercent: Int = 0,
    bottomStartPercent: Int = 0,
): ComposeRounded = if (LookShapes.square) {
    Square
} else {
    ComposeRounded(percentRounded(topStartPercent), percentRounded(topEndPercent), percentRounded(bottomEndPercent), percentRounded(bottomStartPercent))
}

fun RoundedCornerShape(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
): ComposeRounded = if (LookShapes.square) Square else ComposeRounded(topStart, topEnd, bottomEnd, bottomStart)

/** a shape kept at the top of a file: built once, built again when the rounding slider moves, and squared by a theme that turns on long after the file first loaded */
fun squarable(build: () -> ComposeRounded): ReadOnlyProperty<Any?, ComposeRounded> = SquarableShape(build)

private class SquarableShape(private val build: () -> ComposeRounded) : ReadOnlyProperty<Any?, ComposeRounded> {
    private var builtAt = -1f
    private var built = Square

    override fun getValue(thisRef: Any?, property: KProperty<*>): ComposeRounded {
        if (LookShapes.square) return Square
        val now = LookShapes.roundness
        if (now != builtAt) {
            built = build()
            builtAt = now
        }
        return built
    }
}
