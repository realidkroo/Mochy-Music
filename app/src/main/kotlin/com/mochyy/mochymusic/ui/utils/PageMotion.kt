package com.mochyy.mochymusic.ui.utils

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorizedFiniteAnimationSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.curved

// about four frames, what a weak phone needs to turn both pages into the pictures that slide
private const val HoldNanos = 34_000_000L

// while held it already sits this far along: too little to see, but a page at exactly 0 or 1 isn't turned into a picture yet
private const val LeadNanos = 6_000_000L

private val HeldSlide by curved(MotionGroup.PAGES) { HeldSpec(MochyMotion.NavSlide) }
private val HeldFade by curved(MotionGroup.PAGES) { HeldSpec(MochyMotion.NavFade) }

private fun slide(swiped: Boolean) = if (swiped) MochyMotion.NavSlide else HeldSlide
private fun fade(swiped: Boolean) = if (swiped) MochyMotion.NavFade else HeldFade

/** a page coming in, from the right when [forward]; [swiped] is a finger pulling it back, which can't be made to wait */
internal fun pageEnter(forward: Boolean, swiped: Boolean = false): EnterTransition =
    slideInHorizontally(slide(swiped)) { if (forward) it / 8 else -it / 8 } + fadeIn(fade(swiped))

/** the page under it leaving, to the left when [forward] */
internal fun pageExit(forward: Boolean, swiped: Boolean = false): ExitTransition =
    slideOutHorizontally(slide(swiped)) { if (forward) -it / 8 else it / 8 } + fadeOut(fade(swiped))

// a curve that waits for the pages to be drawn, started right away its first steps went missing in the one long frame that took and every page switch began with a jump
private class HeldSpec<T>(private val curve: FiniteAnimationSpec<T>) : FiniteAnimationSpec<T> {
    override fun <V : AnimationVector> vectorize(converter: TwoWayConverter<T, V>): VectorizedFiniteAnimationSpec<V> =
        HeldVectors(curve.vectorize(converter))
}

private class HeldVectors<V : AnimationVector>(
    private val curve: VectorizedFiniteAnimationSpec<V>,
) : VectorizedFiniteAnimationSpec<V> {
    override fun getValueFromNanos(playTimeNanos: Long, initialValue: V, targetValue: V, initialVelocity: V): V =
        curve.getValueFromNanos(along(playTimeNanos, initialVelocity), initialValue, targetValue, initialVelocity)

    override fun getVelocityFromNanos(playTimeNanos: Long, initialValue: V, targetValue: V, initialVelocity: V): V =
        curve.getVelocityFromNanos(along(playTimeNanos, initialVelocity), initialValue, targetValue, initialVelocity)

    override fun getDurationNanos(initialValue: V, targetValue: V, initialVelocity: V): Long {
        val length = curve.getDurationNanos(initialValue, targetValue, initialVelocity)
        return if (initialVelocity.isMoving()) length else length + HoldNanos - LeadNanos
    }

    private fun along(playTimeNanos: Long, initialVelocity: V): Long =
        if (initialVelocity.isMoving()) playTimeNanos else (playTimeNanos - HoldNanos).coerceAtLeast(0L) + LeadNanos
}

// one that's already moving was turned around halfway, its pages are ready and stopping it would show
private fun AnimationVector.isMoving(): Boolean = when (this) {
    is AnimationVector1D -> value != 0f
    is AnimationVector2D -> v1 != 0f || v2 != 0f
    else -> false
}
