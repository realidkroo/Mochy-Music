// a round button a menu grows out of: it says where it is, lends its icon, and steps aside while the menu is out (docs/notes/popup-sheet.md)

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.modules.skin.PopupGrow

@Stable
internal class PopupButton(
    /** what's on the button without its glass, still live while the button itself is out of sight */
    val picture: GraphicsLayer,
) {
    internal var coords: LayoutCoordinates? = null

    /** the colour laid over its glass, so the circle the menu starts as is the same one */
    internal var fill: Brush? = null

    /** the finger on it, so the menu takes over at the size the button has swollen to */
    internal var touch: LiquidTouch? = null

    /** just an icon with nothing round it, so the menu's glass has to appear on its way out */
    internal var bare: Boolean = false

    // counted, because a second menu can grow out while the first is still folding back in
    private var menus by mutableIntStateOf(0)

    /** true while a menu stands where the button was, read in its layer so both swap in the same frame */
    val out: Boolean get() = menus > 0

    fun stepAside() {
        menus++
    }

    fun stepBack() {
        menus--
    }

    /** where it is on the whole screen right now, null once it's gone */
    fun box(): Rect? = coords?.takeIf { it.isAttached }?.let { it.findRootCoordinates().localBoundingBoxOf(it, clipBounds = false) }
}

/** null unless the look's menus grow out of what was tapped, nobody else has any use for it */
@Composable
internal fun rememberPopupButton(touch: LiquidTouch? = null, fill: Brush? = null, bare: Boolean = false): PopupButton? {
    if (ActiveSkin.sheet?.popup?.grow != PopupGrow.Source) return null
    val picture = rememberGraphicsLayer()
    val button = remember(picture) { PopupButton(picture) }
    SideEffect {
        button.touch = touch
        button.fill = fill
        button.bare = bare
    }
    return button
}

/** goes outside everything the button does to itself under a finger, so the menu starts from its size at rest */
internal fun Modifier.growsMenu(button: PopupButton?): Modifier = if (button == null) this else this
    .onPlaced { button.coords = it }
    .graphicsLayer { alpha = if (button.out) 0f else 1f }
    .pointerInput(button) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            PopupSource.press(button)
        }
    }

/** on what the button shows, over its glass */
internal fun Modifier.lendsIcon(button: PopupButton?): Modifier = if (button == null) this else drawWithContent {
    button.picture.record { this@drawWithContent.drawContent() }
    drawLayer(button.picture)
}
