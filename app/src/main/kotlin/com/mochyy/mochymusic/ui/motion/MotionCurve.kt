// one animation curve: a spring by its length and bounce, or a curve drawn by hand with two handles

package com.mochyy.mochymusic.ui.motion

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/** the lengths and the bounce a curve can be given */
val MotionSeconds = 0.1f..1.2f
val MotionBounce = 0f..0.5f

/** how far below and above its ends a drawn curve can reach */
val MotionReach = -0.4f..1.5f

// what's left of the way when a spring counts as landed
private const val LandedAt = 0.001f

/** both kinds keep their own numbers, so switching between them and back loses nothing */
@Immutable
data class MotionCurve(
    val isSpring: Boolean,
    val seconds: Float,
    val bounce: Float = 0f,
    val x1: Float = 0.3f,
    val y1: Float = 0.7f,
    val x2: Float = 0.1f,
    val y2: Float = 1f,
) {
    val dampingRatio: Float get() = 1f - bounce

    private val omega: Float get() = (2.0 * PI / seconds).toFloat()

    /** the same spring in compose's terms, a length and a bounce the way ios counts them */
    val stiffness: Float get() = omega * omega

    /** how long it takes to look still, a spring goes on past its own length */
    val settleSeconds: Float
        get() = when {
            !isSpring -> seconds
            // a spring without a bounce crawls the last bit, so its tail is a little longer than its envelope says
            bounce < 0.02f -> 9.24f / omega
            else -> -ln(LandedAt) / (dampingRatio * omega)
        }

    /** where it is after [time] seconds, 0 at the start and 1 once it's there */
    fun valueAt(time: Float): Float = when {
        time <= 0f -> 0f
        !isSpring -> bezier.transform((time / seconds).coerceIn(0f, 1f))
        else -> springAt(time)
    }

    private fun springAt(time: Float): Float {
        val w = omega
        if (bounce < 0.02f) return 1f - (1f + w * time) * exp(-w * time)
        val z = dampingRatio
        val damped = w * sqrt(1f - z * z)
        return 1f - exp(-z * w * time) * (cos(damped * time) + z * w / damped * sin(damped * time))
    }

    private val bezier: Easing by lazy(LazyThreadSafetyMode.PUBLICATION) { CubicBezierEasing(x1, y1, x2, y2) }

    /** the curve as an easing for animations with a fixed length, a spring is squeezed to land exactly at the end */
    val easing: Easing by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (!isSpring) return@lazy bezier
        val settle = settleSeconds
        val missing = 1f - springAt(settle)
        Easing { fraction -> if (fraction >= 1f) 1f else springAt(fraction * settle) + missing * fraction }
    }

    /** [easing] that never leaves 0 to 1, for sizes and paddings that would go negative past the end */
    val steadyEasing: Easing by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val full = easing
        Easing { fraction -> full.transform(fraction).coerceIn(0f, 1f) }
    }

    fun encode(): String = listOf(seconds, bounce, x1, y1, x2, y2).joinToString(",", prefix = if (isSpring) "s," else "c,")

    companion object {
        /** null for anything that isn't a curve, so a broken backup falls back to the default */
        fun decode(text: String): MotionCurve? {
            val parts = text.split(',')
            if (parts.size != 7 || parts[0] !in listOf("s", "c")) return null
            val n = parts.drop(1).map { it.toFloatOrNull()?.takeIf(Float::isFinite) ?: return null }
            return MotionCurve(
                isSpring = parts[0] == "s",
                seconds = n[0].coerceIn(MotionSeconds),
                bounce = n[1].coerceIn(MotionBounce),
                x1 = n[2].coerceIn(0f, 1f),
                y1 = n[3].coerceIn(MotionReach),
                x2 = n[4].coerceIn(0f, 1f),
                y2 = n[5].coerceIn(MotionReach),
            )
        }
    }
}
