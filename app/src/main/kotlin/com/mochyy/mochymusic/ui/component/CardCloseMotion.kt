// CardCloseMotion.kt

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorizedFiniteAnimationSpec
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import kotlin.math.exp

private val CloseNanos: Long get() = PageCloseTween.durationMillis * 1_000_000L

// far enough apart for a steady speed, close enough to be the speed right now
private const val SpeedProbeNanos = 1_000_000L

// a page's way back into its card: the usual fixed ease, or when a finger just let go of the page, the same ease from where it was dropped with the throw still in it
internal object CardCloseSpec : FiniteAnimationSpec<Rect> {
    override fun <V : AnimationVector> vectorize(converter: TwoWayConverter<Rect, V>): VectorizedFiniteAnimationSpec<V> =
        CardCloseMotion(converter)
}

/** where a closing page is [nanos] in, on its way [from] the full screen [to] its card */
internal fun closingRect(nanos: Long, from: Rect, to: Rect, start: CloseStart?): Rect {
    val share = PageCloseTween.easing.transform((nanos.toFloat() / CloseNanos).coerceIn(0f, 1f))
    val rect = lerp(start?.rect ?: from, to, share)
    if (start == null) return rect
    val seconds = nanos / 1_000_000_000f
    return rect.translate(start.speed * (seconds * exp(-seconds / ThrowFade) * (1f - share).coerceAtLeast(0f)))
}

private class CardCloseMotion<V : AnimationVector>(
    private val converter: TwoWayConverter<Rect, V>,
) : VectorizedFiniteAnimationSpec<V> {
    override fun getDurationNanos(initialValue: V, targetValue: V, initialVelocity: V): Long = CloseNanos

    override fun getValueFromNanos(playTimeNanos: Long, initialValue: V, targetValue: V, initialVelocity: V): V {
        val from = converter.convertFromVector(initialValue)
        val start = PageFollow.leaving?.startClosing(from, playing = playTimeNanos > 0L)
        return converter.convertToVector(closingRect(playTimeNanos, from, converter.convertFromVector(targetValue), start))
    }

    override fun getVelocityFromNanos(playTimeNanos: Long, initialValue: V, targetValue: V, initialVelocity: V): V {
        val from = converter.convertFromVector(initialValue)
        val to = converter.convertFromVector(targetValue)
        // only looks: asking for a speed must never be what hands the page over
        val start = PageFollow.leaving?.startClosing(from, playing = false)
        val before = closingRect((playTimeNanos - SpeedProbeNanos).coerceAtLeast(0L), from, to, start)
        val after = closingRect(playTimeNanos + SpeedProbeNanos, from, to, start)
        val perSecond = 1_000_000_000f / (2 * SpeedProbeNanos)
        return converter.convertToVector(
            Rect(
                (after.left - before.left) * perSecond,
                (after.top - before.top) * perSecond,
                (after.right - before.right) * perSecond,
                (after.bottom - before.bottom) * perSecond,
            ),
        )
    }
}
