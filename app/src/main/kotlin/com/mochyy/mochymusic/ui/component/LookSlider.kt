// the slider a look draws: how thick it is at rest and under a finger, with a thumb or none at all

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.mochyy.mochymusic.modules.skin.SkinSlider
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.theme.LookControls
import com.mochyy.mochymusic.ui.theme.drawLookThumb
import com.mochyy.mochymusic.ui.utils.animateFloatOnChange

/** the room the slider needs, thumb and all */
internal val SkinSlider.reach: Dp get() = maxOf(trackHeld, track, if (thumbWidth > 0.dp) thumbHeight * swell else 0.dp, 28.dp)

/** the whole slider in one drawing, [fraction] read there so a drag never recomposes it */
@Composable
internal fun LookSliderBar(look: SkinSlider, fraction: () -> Float, held: Boolean, enabled: Boolean, modifier: Modifier = Modifier) {
    val holding: State<Float> = animateFloatOnChange(if (held) 1f else 0f, MotionGroup.TABS.tween(180))
    val on = LookControls.color(look.on)
    val off = LookControls.color(look.off)
    val thumb = LookControls.color(look.thumb)
    val shown = if (enabled) 1f else 0.4f
    Spacer(
        modifier
            .fillMaxWidth()
            .height(look.reach)
            .drawBehind { drawLookSlider(look, fraction().coerceIn(0f, 1f), holding.value, on.faded(shown), off.faded(shown), thumb.faded(shown)) },
    )
}

private fun Color.faded(by: Float) = if (by >= 1f) this else copy(alpha = alpha * by)

private fun DrawScope.drawLookSlider(look: SkinSlider, fraction: Float, held: Float, on: Color, off: Color, thumb: Color) {
    val height = lerp(look.track.toPx(), look.trackHeld.toPx(), held)
    val top = (size.height - height) / 2f
    val radius = CornerRadius((look.corner?.toPx() ?: (height / 2f)).coerceAtMost(height / 2f))
    val thumbWidth = look.thumbWidth.toPx()
    // the thumb stays inside the ends, so the filled part runs to its middle
    val end = if (thumbWidth > 0f) lerp(thumbWidth / 2f, size.width - thumbWidth / 2f, fraction) else size.width * fraction
    drawRoundRect(off, Offset(0f, top), Size(size.width, height), radius)
    // cut from a full-length bar, so a nearly empty one keeps the track's round start instead of a squashed pill
    clipRect(right = end) { drawRoundRect(on, Offset(0f, top), Size(size.width, height), radius) }
    if (thumbWidth <= 0f) return
    val grown = 1f + (look.swell - 1f) * held
    drawLookThumb(
        center = Offset(end, size.height / 2f),
        width = thumbWidth * grown,
        height = look.thumbHeight.toPx() * grown,
        corner = look.thumbCorner?.let { it * grown },
        color = thumb,
        shadow = look.shadow,
        clear = look.clear * held,
    )
}
