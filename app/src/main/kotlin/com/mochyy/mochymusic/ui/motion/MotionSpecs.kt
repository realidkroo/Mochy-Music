// springs and tweens that follow the customize page's curves, screens import these in place of compose's own so one curve reaches every animation (docs/notes/motion.md)

package com.mochyy.mochymusic.ui.motion

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TweenSpec
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty
import androidx.compose.animation.core.spring as composeSpring
import androidx.compose.animation.core.tween as composeTween

// small springs around the app keep half the bounce they were written with, so they land softly
private const val SoftBounce = 0.5f

// the soft landing gets most of the way there early, so plain tweens run a quarter longer to look as calm as they are quick
private const val SoftLength = 1.25f

/** a spring for a small move, on the taps curve */
fun <T> spring(
    dampingRatio: Float = Spring.DampingRatioNoBouncy,
    stiffness: Float = Spring.StiffnessMedium,
    visibilityThreshold: T? = null,
): FiniteAnimationSpec<T> = MotionGroup.TAPS.spring(1f - (1f - dampingRatio) * SoftBounce, stiffness, visibilityThreshold)

/** a fade or a small move with a fixed length, on the fades curve */
fun <T> tween(
    durationMillis: Int = 300,
    delayMillis: Int = 0,
    easing: Easing = FastOutSlowInEasing,
): TweenSpec<T> = MotionGroup.FADES.tween(durationMillis, delayMillis, easing)

/** a spring with numbers of its own: as written until the group's curve is changed, then longer, shorter or bouncier by as much as the curve was */
fun <T> MotionGroup.spring(
    dampingRatio: Float = Spring.DampingRatioNoBouncy,
    stiffness: Float = Spring.StiffnessMedium,
    visibilityThreshold: T? = null,
): FiniteAnimationSpec<T> {
    val curve = MotionCurves[this]
    val length = curve.seconds / default.seconds
    if (!curve.isSpring) {
        val seconds = (2.0 * PI / sqrt(stiffness)).toFloat() * length
        // one that never went past its end may drive a size, so the curve can't take it there either
        val easing = if (dampingRatio >= 1f) curve.steadyEasing else curve.easing
        return composeTween((seconds * 1000f).roundToInt(), easing = easing)
    }
    return composeSpring(1f - bounceLike(1f - dampingRatio, curve.bounce), stiffness / (length * length), visibilityThreshold)
}

// a spring written without a bounce stays without one, the others gain or lose as much as the group's curve did
private fun MotionGroup.bounceLike(own: Float, chosen: Float): Float = when {
    own <= 0f || chosen == default.bounce -> own
    chosen < default.bounce -> own * (chosen / default.bounce)
    else -> (own + chosen - default.bounce).coerceAtMost(maxOf(own, MotionBounce.endInclusive))
}

/** a tween with a length of its own: standard easings follow the curve, one picked for its spot stays until the curve is changed, a steady one always stays steady */
fun <T> MotionGroup.tween(
    durationMillis: Int = 300,
    delayMillis: Int = 0,
    easing: Easing = FastOutSlowInEasing,
): TweenSpec<T> {
    if (easing === LinearEasing) return composeTween(durationMillis, delayMillis, easing)
    val curve = MotionCurves[this]
    val standard = easing === FastOutSlowInEasing || easing === LinearOutSlowInEasing
    if (!standard && curve == default) return composeTween(durationMillis, delayMillis, easing)
    val length = curve.settleSeconds / default.settleSeconds * if (standard) SoftLength else 1f
    return composeTween((durationMillis * length).roundToInt(), delayMillis, curve.steadyEasing)
}

/** a spec kept at the top of a file: built once, and built again after its group's curve is changed */
fun <T> curved(group: MotionGroup, build: () -> T): ReadOnlyProperty<Any?, T> = CurvedSpec(group, build)

private class CurvedSpec<T>(private val group: MotionGroup, private val build: () -> T) : ReadOnlyProperty<Any?, T> {
    private class Made<T>(val curve: MotionCurve, val spec: T)

    @Volatile
    private var made: Made<T>? = null

    override fun getValue(thisRef: Any?, property: KProperty<*>): T {
        val curve = MotionCurves[group]
        made?.takeIf { it.curve == curve }?.let { return it.spec }
        return build().also { made = Made(curve, it) }
    }
}
