package com.mochyy.mochymusic.ui.player.flagship

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

// shares of the screen: the shade comes in under the title and is full between the seek bar and the buttons
private const val ShadeTop = 0.52f
private const val ShadeFull = 0.7f

// the melted colour above is calm already, so this only has to deepen it
private const val ShadeStrength = 0.3f

// over the growing frost, which leaves the picture its own brightness, it's in by the title already
private const val LiveShadeTop = 0.45f
private const val LiveShadeFull = 0.6f
private const val LiveShadeStrength = 0.34f

// an s-curve from clear to full, so there's no line where it starts or ends
private fun shadeStops(top: Float, full: Float, strength: Float): Array<Pair<Float, Color>> = Array(13) { i ->
    val t = i / 12f
    t * (full - top) / (1f - top) to Color.Black.copy(alpha = strength * t * t * (3f - 2f * t))
} + arrayOf(1f to Color.Black.copy(alpha = strength))

private val ShadeStops = shadeStops(ShadeTop, ShadeFull, ShadeStrength)
private val LiveShadeStops = shadeStops(LiveShadeTop, LiveShadeFull, LiveShadeStrength)

// the new flagship's dark shade under its controls, over the melted cover; one gradient, no blur of its own
@Composable
fun ControlsShade(
    progressProvider: () -> Float,
    maxHeight: Dp,
    // gone while a page is up
    fadeProvider: () -> Float = { 1f },
    // how far the controls (and with them the cover's bottom) were moved, px down; read while placing only
    offsetProvider: () -> Float = { 0f },
) {
    val drawn by remember { derivedStateOf { progressProvider() > 0.5f && fadeProvider() > 0f } }
    if (!drawn) return
    val currentProgress by rememberUpdatedState(progressProvider)
    val currentFade by rememberUpdatedState(fadeProvider)
    val live = rememberLiveFrost()
    val top = if (live) LiveShadeTop else ShadeTop
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(maxHeight * (1f - top))
            .offset { IntOffset(0, (maxHeight.toPx() * top + offsetProvider()).roundToInt()) }
            .drawWithCache {
                val shade = Brush.verticalGradient(*(if (live) LiveShadeStops else ShadeStops))
                onDrawBehind {
                    val shown = ((currentProgress() - 0.5f) / 0.45f).coerceIn(0f, 1f) * currentFade().coerceIn(0f, 1f)
                    drawRect(shade, alpha = shown)
                }
            },
    )
}
