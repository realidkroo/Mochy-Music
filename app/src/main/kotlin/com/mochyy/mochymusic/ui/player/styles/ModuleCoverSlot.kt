// where a module player's own cover sits once the player is open, so the mini player's cover can fly into it instead of fading out

package com.mochyy.mochymusic.ui.player.styles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.ui.component.LocalPlayerBottomSheetState

internal object ModuleCoverSlot {
    // x, y, width and height in the open player's pixels, null until a module cover was laid out in an open player
    var rect: FloatArray? by mutableStateOf(null)
        private set
    var corner: Dp by mutableStateOf(0.dp)
        private set

    fun record(x: Float, y: Float, width: Float, height: Float, cornerDp: Dp) {
        val old = rect
        if (old != null && old[0] == x && old[1] == y && old[2] == width && old[3] == height && corner == cornerDp) return
        rect = floatArrayOf(x, y, width, height)
        corner = cornerDp
    }

    // drop stale coordinates whenever the user switches to a different module player skin
    fun clear() {
        rect = null
        corner = 0.dp
    }

    // the flying cover hands over to the module's own only at the very end, when the two are the same size in the same place
    fun handoff(progress: Float): Float = ((progress - 0.97f) / 0.03f).coerceIn(0f, 1f)
}

// the big cover of an open module player tells the slot where it is, and stays hidden while the mini player's cover is still flying in
@Composable
internal fun Modifier.moduleCoverSlot(corner: Dp, preview: Boolean): Modifier {
    // a morphing player flies its own cover, there's no other one to hand over from
    if (preview || LocalPlayerMorph.current != null) return this
    val sheet = LocalPlayerBottomSheetState.current ?: return this
    val minWidthPx = with(LocalDensity.current) { 120.dp.toPx() }
    return this
        .onGloballyPositioned { coords ->
            // it moves with the sheet on every frame of an open, so only the settled, open player is written down
            if (!sheet.isExpanded || coords.size.width < minWidthPx) return@onGloballyPositioned
            val bounds = coords.boundsInRoot()
            ModuleCoverSlot.record(bounds.left, bounds.top, bounds.width, bounds.height, corner)
        }
        .graphicsLayer {
            alpha = if (ModuleCoverSlot.rect != null) ModuleCoverSlot.handoff(sheet.progress) else 1f
        }
}
