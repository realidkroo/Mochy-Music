// the springs mochy's big moves share, each on the curve its kind of motion has on the customize page
package com.mochyy.mochymusic.ui.utils

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.ui.motion.MotionCurves
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.curved
import kotlin.math.roundToInt

internal object MochyMotion {
    /** sheets and overlays coming up; the tiny threshold keeps the last bit of the landing from hitching */
    val Sheet: FiniteAnimationSpec<Float> by curved(MotionGroup.SHEETS) { exactly(MotionGroup.SHEETS, 0.0005f) }

    /** a sheet leaving: never past the end, or it would peek back up from under the screen */
    val SheetAway: FiniteAnimationSpec<Float> by curved(MotionGroup.SHEETS) { exactly(MotionGroup.SHEETS, 0.0005f, steady = true) }

    // the sheet's spring again, for a sheet growing or shrinking to fit new content
    val SheetSize: FiniteAnimationSpec<IntSize> by curved(MotionGroup.SHEETS) { exactly(MotionGroup.SHEETS, null, steady = true) }

    // the player opening and closing, steady so a bounce can't carry it down to where it gets dismissed
    val PlayerSheetDp: FiniteAnimationSpec<Dp> by curved(MotionGroup.PLAYER) { exactly(MotionGroup.PLAYER, 0.05.dp, steady = true) }

    /** pages sliding in and out, goes together with NavFade */
    val NavSlide: FiniteAnimationSpec<IntOffset> by curved(MotionGroup.PAGES) { exactly(MotionGroup.PAGES, null) }

    /** the pages' crossfade, done a touch before the slide so nothing is see-through while it lands */
    val NavFade: FiniteAnimationSpec<Float> by curved(MotionGroup.PAGES) { exactly(MotionGroup.PAGES, null, steady = true, length = 0.9f) }

    /** headers folding, search bars and bars coming and going */
    val Header: FiniteAnimationSpec<Float> by curved(MotionGroup.BARS) { exactly(MotionGroup.BARS, 0.001f) }

    /** one thing turning into another: tab pills, page switches, the player's controls hiding */
    val Morph: FiniteAnimationSpec<Float> by curved(MotionGroup.TABS) { exactly(MotionGroup.TABS, 0.0005f) }

    /** presses, badges and other small touches */
    val Snappy: FiniteAnimationSpec<Float> by curved(MotionGroup.TAPS) { exactly(MotionGroup.TAPS, 0.001f) }
}

/** a group's curve just as it was set, [steady] keeps it from going past the end and [length] makes it a bit shorter or longer */
internal fun <T> exactly(group: MotionGroup, threshold: T?, steady: Boolean = false, length: Float = 1f): FiniteAnimationSpec<T> {
    val curve = MotionCurves[group]
    if (!curve.isSpring) {
        return tween((curve.seconds * length * 1000f).roundToInt(), easing = if (steady) curve.steadyEasing else curve.easing)
    }
    return spring(if (steady) 1f else curve.dampingRatio, curve.stiffness / (length * length), threshold)
}
