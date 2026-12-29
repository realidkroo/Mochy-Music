// where a cover's clip sits on its page: filling whatever shape the cover has right now, and pulled down like the still picture under it, with the clip itself turned over above it

package com.mochyy.mochymusic.ui.player

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.drawGlassNode
import com.mochyy.mochymusic.ui.component.glassNodeHasContent
import com.mochyy.mochymusic.ui.component.glassNodeHeight
import com.mochyy.mochymusic.ui.component.glassNodeWidth
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.ui.player.customize.CoverPlace
import com.mochyy.mochymusic.ui.player.customize.TurnedStretch
import kotlin.math.max
import kotlin.math.roundToInt

@Stable
internal class LiveCoverFrame(
    // writes the full cover's own box on the sheet
    private val fullSize: (FloatArray) -> Unit,
    // the part of the page that shows, for a page this wide
    private val box: (Float) -> MorphArtShape,
    // the clip's shape, width over height, 0 until its video says
    private val aspect: () -> Float = { 0f },
    // how far its top is pulled down, for a page this wide
    private val drop: (Float) -> Float = { 0f },
) {
    private val place = CoverPlace()
    private val full = FloatArray(4)
    private var baseWidth = 1f
    private var baseHeight = 1f

    // the clip at the size that fills the full cover, all of it, so a change of shape only ever scales it
    private fun measureBase() {
        fullSize(full)
        val own = aspect()
        baseWidth = (if (own <= 0f) full[2] else max(full[2], full[3] * own)).coerceAtLeast(1f)
        baseHeight = (if (own <= 0f) full[3] else baseWidth / own).coerceAtLeast(1f)
    }

    private fun settle(page: Size): CoverPlace {
        measureBase()
        val shown = box(page.width)
        val whole = shown.right <= shown.left || shown.bottom <= shown.top
        val left = if (whole) 0f else shown.left
        val top = if (whole) 0f else shown.top
        val width = if (whole) page.width else shown.right - shown.left
        val height = if (whole) page.height else shown.bottom - shown.top
        val grow = maxOf(1f, width / baseWidth, height / baseHeight)
        place.set(baseWidth * grow, baseHeight * grow, left, top, width, height, drop(page.width).coerceAtLeast(0f))
        return place
    }

    /** the clip's own box: laid out once, then only scaled and moved */
    fun frame(): Modifier = Modifier
        .layout { measurable, constraints ->
            measureBase()
            val width = baseWidth.roundToInt().coerceAtLeast(1)
            val height = baseHeight.roundToInt().coerceAtLeast(1)
            val placeable = measurable.measure(Constraints.fixed(width, height))
            val page = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
            val x = (constraints.maxWidth - width) / 2
            val y = (constraints.maxHeight - height) / 2
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeable.placeWithLayer(x, y) {
                    val at = settle(page)
                    scaleX = at.width / width
                    scaleY = at.height / height
                    translationX = at.left + at.width / 2f - (x + width / 2f)
                    translationY = at.top + at.height / 2f - (y + height / 2f)
                }
            }
        }

    /** cuts the page at the line the clip starts at and turns the clip over above it */
    fun turned(glass: GlassState): Modifier = Modifier
        .graphicsLayer()
        .drawWithContent {
            if (drop(size.width) <= 0.5f) {
                drawContent()
                return@drawWithContent
            }
            val at = settle(size)
            val seam = at.seam
            clipRect(top = seam) { this@drawWithContent.drawContent() }
            // drawn after it, the clip is only recorded while it draws itself
            val node = glass.renderNode ?: return@drawWithContent
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !glassNodeHasContent(node)) return@drawWithContent
            clipRect(bottom = seam + 1f) {
                withTransform({
                    scale(1f, -TurnedStretch, Offset(0f, seam))
                    translate(at.left, at.top)
                    scale(at.width / glassNodeWidth(node), at.height / glassNodeHeight(node), Offset.Zero)
                }) { drawIntoCanvas { it.nativeCanvas.drawGlassNode(node) } }
            }
        }

    /** whether there's a pull to turn the clip over for */
    fun isPulled(pull: CoverDrop?): Boolean = pull != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && pull.now() > 0.5f
}

// the page a clip is on, the clip is only recorded for its turned part while there is one
@Composable
internal fun PulledClip(frame: LiveCoverFrame?, pull: CoverDrop?, clip: @Composable (Modifier?) -> Unit) {
    if (frame == null) {
        clip(null)
        return
    }
    val glass = remember { GlassState() }
    val pulled by remember(frame, pull) { derivedStateOf { frame.isPulled(pull) } }
    Box(Modifier.fillMaxSize().then(if (pulled) frame.turned(glass) else Modifier)) {
        clip(if (pulled) frame.frame().glassRoot(glass) else frame.frame())
    }
}
