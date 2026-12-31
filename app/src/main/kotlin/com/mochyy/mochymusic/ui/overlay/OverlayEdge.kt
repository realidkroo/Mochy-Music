// the top of a cover, a card or a bar, where an overlay lands: rain splashes off it, snow stays and scrolls along with it

package com.mochyy.mochymusic.ui.overlay

import android.graphics.Rect
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// goes outside a clip, since a pile stands above the edge; narrow things stay clean and without an overlay that lands this adds nothing at all
internal fun Modifier.overlayEdge(
    /** the very shape it's clipped to, so a pile follows its corners, squared and rounded ones too */
    shape: Shape,
    /** how far under the top of the layout the edge really is, for a pill drawn smaller than its touch area */
    inset: Dp = 0.dp,
    deepest: Dp = 9.dp,
    inPlayer: Boolean = false,
    /** read while drawing, 0 hides it */
    shown: (() -> Float)? = null,
    /** the tabs' own bar, a dropped ball can come to rest on it wherever a look puts it */
    isTabBar: Boolean = false,
): Modifier {
    val stage = Overlay.stage?.takeIf { it.overlay.lands } ?: return this
    val corner = (shape as? CornerBasedShape)?.topStart ?: ZeroCornerSize
    return this then OverlayEdgeElement(stage, corner, inset, deepest, inPlayer, shown, isTabBar)
}

private data class OverlayEdgeElement(
    val stage: OverlayStage,
    val corner: CornerSize,
    val inset: Dp,
    val deepest: Dp,
    val inPlayer: Boolean,
    val shown: (() -> Float)?,
    val isTabBar: Boolean,
) : ModifierNodeElement<OverlayEdgeNode>() {
    override fun create() = OverlayEdgeNode(stage, corner, inset, deepest, inPlayer, shown, isTabBar)

    override fun update(node: OverlayEdgeNode) = node.change(stage, corner, inset, deepest, inPlayer, shown, isTabBar)
}

internal class OverlayEdgeNode(
    private var stage: OverlayStage,
    private var corner: CornerSize,
    private var inset: Dp,
    private var deepest: Dp,
    var inPlayer: Boolean,
    private var shown: (() -> Float)?,
    var isTabBar: Boolean,
) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode {
    private val seed = ++lastSeed
    private var coordinates: LayoutCoordinates? = null
    private var path: PilePath? = null

    var pile: Pile? = null
        private set

    /** where its edge starts in the window, in px, as [locate] last found it */
    var left = 0f
        private set
    var top = 0f
        private set
    var right = 0f
        private set
    var bottom = 0f
        private set

    override fun onAttach() = stage.add(this)

    override fun onDetach() {
        stage.remove(this)
        coordinates = null
    }

    fun change(stage: OverlayStage, corner: CornerSize, inset: Dp, deepest: Dp, inPlayer: Boolean, shown: (() -> Float)?, isTabBar: Boolean) {
        if (stage !== this.stage) {
            if (isAttached) {
                this.stage.remove(this)
                stage.add(this)
            }
            path = null
        }
        if (corner != this.corner || deepest != this.deepest || stage !== this.stage) pile = null
        this.stage = stage
        this.corner = corner
        this.inset = inset
        this.deepest = deepest
        this.inPlayer = inPlayer
        this.shown = shown
        this.isTabBar = isTabBar
        coordinates?.let(::fit)
        if (isAttached) invalidateDraw()
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        fit(coordinates)
    }

    private fun fit(coordinates: LayoutCoordinates) {
        val density = requireDensity()
        val width = coordinates.size.width / density.density
        if (width < OverlayStage.MinEdge) {
            pile = null
            return
        }
        // growing out of a tap or a rotation changes the width by a hair every frame, so only a real change starts over
        if (pile?.let { kotlin.math.abs(it.width - width) < 2f } == true) return
        val round = corner.toPx(Size(coordinates.size.width.toFloat(), coordinates.size.height.toFloat() - 2f * inset.value * density.density), density) / density.density
        val even = 0.72f + 0.28f * ((seed * 37) % 100) / 100f
        pile = Pile(width, deepest.value, seed, round).apply { if (stage.gathers) settle(stage.level * even) }
        path = null
    }

    /** works out where it is, true when it's on [screen] and shown */
    fun locate(screen: Rect): Boolean {
        if (pile == null) return false
        val at = coordinates?.takeIf { it.isAttached } ?: return false
        if (shown?.invoke() == 0f) return false
        val origin = at.localToWindow(Offset.Zero)
        left = origin.x
        top = origin.y + inset.value * stage.density
        right = left + at.size.width
        bottom = origin.y + at.size.height - inset.value * stage.density
        return right > screen.left && left < screen.right && top > screen.top && top < screen.bottom
    }

    fun redraw() {
        if (isAttached) invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val pile = pile ?: return
        val alpha = shown?.invoke() ?: 1f
        if (alpha <= 0.01f) return
        val colors = stage.overlay.pile ?: return
        val shape = path ?: PilePath(density, colors.top.toArgb(), colors.under.toArgb(), HangDp).also { path = it }
        translate(top = inset.toPx()) { drawIntoCanvas { shape.draw(it.nativeCanvas, pile, alpha) } }
    }

    private companion object {
        const val HangDp = 4f
        var lastSeed = 0
    }
}
