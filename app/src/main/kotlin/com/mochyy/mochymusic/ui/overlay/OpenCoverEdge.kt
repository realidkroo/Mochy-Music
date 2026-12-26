// where an overlay lands on the open player's squared cover

package com.mochyy.mochymusic.ui.overlay

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt

/** [place] fills in where the cover ends up (left, top, width, height in px), [zoom] is how much it shrinks while paused */
@Composable
internal fun OpenCoverEdge(corner: Dp, place: (FloatArray) -> Unit, zoom: () -> Float, shown: () -> Float) {
    if (Overlay.stage == null) return
    val rect = remember { FloatArray(4) }
    val currentShown by rememberUpdatedState(shown)
    val showing = remember { { currentShown() } }
    Spacer(
        Modifier
            .layout { measurable, constraints ->
                place(rect)
                val placeable = measurable.measure(Constraints.fixed(rect[2].roundToInt().coerceAtLeast(1), rect[3].roundToInt().coerceAtLeast(1)))
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(rect[0].roundToInt(), rect[1].roundToInt()) }
            }
            .graphicsLayer {
                scaleX = zoom()
                scaleY = zoom()
            }
            .overlayEdge(RoundedCornerShape(corner), inPlayer = true, shown = showing),
    )
}
