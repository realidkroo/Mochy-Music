package com.mochyy.mochymusic.ui.component

import android.os.Build
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.node.requireView
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** what the outer part of [loopPaint] knows about the place it paints in */
class LoopPaintScope internal constructor(val size: Size, val layoutDirection: LayoutDirection, density: Density) : Density by density

// drawWithCache for something that never stops moving, any draw compose hears about repaints the whole window but this one only its own rectangle; read whatever moves in the inner part (the outer one isn't watched) and paint nothing past the edges
fun Modifier.loopPaint(build: LoopPaintScope.() -> (DrawScope.() -> Unit)): Modifier = this then LoopPaintElement(build)

private class LoopPaintElement(
    private val build: LoopPaintScope.() -> (DrawScope.() -> Unit),
) : ModifierNodeElement<LoopPaintNode>() {
    override fun create() = LoopPaintNode(build)

    override fun update(node: LoopPaintNode) = node.use(build)

    override fun InspectorInfo.inspectableProperties() {
        name = "loopPaint"
    }

    override fun equals(other: Any?): Boolean = other is LoopPaintElement && other.build === build

    override fun hashCode(): Int = build.hashCode()
}

private class LoopPaintNode(
    private var build: LoopPaintScope.() -> (DrawScope.() -> Unit),
) : Modifier.Node(), DrawModifierNode, ObserverModifierNode {
    private val recorder = CanvasDrawScope()
    private var place: LoopPaintScope? = null
    private var density: Density? = null
    private var paint: DrawScope.() -> Unit = {}

    // a render node typed as any, naming the class here would crash android 8 and 9 as this one loads
    private var picture: Any? = null
    private var recorded = false

    fun use(next: LoopPaintScope.() -> (DrawScope.() -> Unit)) {
        build = next
        place = null
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        settleInto(size, layoutDirection, this)
        val canvas = drawContext.canvas.nativeCanvas
        val own = picture
        if (own == null || !canvas.isHardwareAccelerated) {
            paint()
        } else {
            // the renderer drops a picture that left the screen, so it may have to be recorded again
            if (!recorded || !glassNodeHasContent(own)) record(own)
            canvas.drawGlassNode(own)
        }
        drawContent()
    }

    private fun settleInto(size: Size, direction: LayoutDirection, from: Density) {
        val now = place
        if (now != null && now.size == size && now.layoutDirection == direction && now.density == from.density && now.fontScale == from.fontScale) return
        val fresh = Density(from.density, from.fontScale)
        val next = LoopPaintScope(size, direction, fresh)
        place = next
        density = fresh
        paint = Snapshot.withoutReadObservation { next.build() }
        recorded = false
        val width = kotlin.math.ceil(size.width).toInt()
        val height = kotlin.math.ceil(size.height).toInt()
        picture = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && width > 0 && height > 0) damageNode(width, height) else null
    }

    // whatever it reads here is followed by this node alone, so a change never reaches the layer around it
    private fun record(own: Any) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val spot = place ?: return
        val canvas = Canvas(glassNodeBeginRecording(own))
        try {
            observeReads { recorder.draw(density ?: spot, spot.layoutDirection, canvas, spot.size) { paint() } }
        } finally {
            glassNodeEndRecording(own)
        }
        recorded = true
    }

    override fun onObservedReadsChanged() {
        val own = picture ?: return
        if (!isAttached) return
        record(own)
        // asks for a frame without marking the view itself as changed, the way compose moves a layer
        val view = requireView()
        view.parent?.onDescendantInvalidated(view, view)
    }

    override fun onDetach() {
        recorded = false
    }
}
