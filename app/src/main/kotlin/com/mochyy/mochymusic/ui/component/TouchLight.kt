// the light that gathers under a finger on glass and washes over the whole piece, brightest right where it's touched

package com.mochyy.mochymusic.ui.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp

/** goes over the glass and under the icon, clipped by whatever rounds the button; [strength] is the brightest it gets */
internal fun Modifier.touchLight(touch: LiquidTouch, strength: Float): Modifier = if (strength <= 0f) this else drawWithCache {
    val lamp = lampBrush(strength, maxOf(size.maxDimension * 0.95f, LampReach.toPx()))
    onDrawBehind {
        val lit = touch.press.coerceIn(0f, 1f)
        if (lit < 0.004f) return@onDrawBehind
        drawRect(Color.White, alpha = strength * WashShare * lit)
        val at = touch.at
        translate(at.x, at.y) { drawRect(lamp, topLeft = -at, size = size, alpha = lit) }
    }
}

/** a soft white lamp round the origin, moved into place with a translate so following a finger makes nothing new */
internal fun lampBrush(strength: Float, reach: Float): Brush = Brush.radialGradient(
    0f to Color.White.copy(alpha = strength),
    0.35f to Color.White.copy(alpha = strength * 0.62f),
    0.7f to Color.White.copy(alpha = strength * 0.18f),
    1f to Color.Transparent,
    center = Offset.Zero,
    radius = reach.coerceAtLeast(1f),
)

private val LampReach = 44.dp
private const val WashShare = 0.34f
