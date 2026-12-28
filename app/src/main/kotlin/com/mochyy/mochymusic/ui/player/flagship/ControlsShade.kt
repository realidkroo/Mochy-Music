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

// an s-curve from clear to full, so there's no line where it starts or ends
private val ShadeStops: Array<Pair<Float, Color>> = Array(13) { i ->
    val t = i / 12f
    t * (ShadeFull - ShadeTop) / (1f - ShadeTop) to Color.Black.copy(alpha = ShadeStrength * t * t * (3f - 2f * t))
} + arrayOf(1f to Color.Black.copy(alpha = ShadeStrength))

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
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(maxHeight * (1f - ShadeTop))
            .offset { IntOffset(0, (maxHeight.toPx() * ShadeTop + offsetProvider()).roundToInt()) }
            .drawWithCache {
                val shade = Brush.verticalGradient(*ShadeStops)
                onDrawBehind {
                    val shown = ((currentProgress() - 0.5f) / 0.45f).coerceIn(0f, 1f) * currentFade().coerceIn(0f, 1f)
                    drawRect(shade, alpha = shown)
                }
            },
    )
}
