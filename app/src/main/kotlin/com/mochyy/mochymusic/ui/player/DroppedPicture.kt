// the full cover's still picture with its top pulled down, above it the same picture turned over so the two meet without a line

package com.mochyy.mochymusic.ui.player

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import coil3.compose.rememberAsyncImagePainter
import com.mochyy.mochymusic.ui.player.customize.CoverPlace
import com.mochyy.mochymusic.ui.player.customize.TurnedStretch
import kotlin.math.max
import kotlin.math.roundToInt

// rows of the soft copy's mesh, over the whole picture
private const val SoftRows = 40

// the soft copy is all there this far up the empty part
private const val SoftFullAt = 0.6f

@Composable
internal fun DroppedPicture(
    model: Any?,
    // how far the picture's top is pulled down in a layer this wide, read while drawing
    drop: (Float) -> Float,
    modifier: Modifier = Modifier,
    // the part of this layer that shows; null is all of it
    box: ((Float) -> MorphArtShape)? = null,
    // a small blurred copy laid over the turned part, for where nothing can blur it live
    soft: Bitmap? = null,
) {
    val painter = rememberAsyncImagePainter(model)
    val place = remember { CoverPlace() }
    val mesh = remember { SoftTopMesh() }
    Spacer(
        modifier = modifier.drawBehind {
            val natural = painter.intrinsicSize
            if (!natural.isSpecified || natural.width <= 0f || natural.height <= 0f) return@drawBehind
            // filling the whole layer the way a cropped picture does
            val aspect = natural.width / natural.height
            val baseW = max(size.width, size.height * aspect)
            val baseH = baseW / aspect
            val pulled = drop(size.width)
            if (pulled <= 0.5f) {
                drawAt(painter, (size.width - baseW) / 2f, (size.height - baseH) / 2f, baseW, baseH)
                return@drawBehind
            }
            val shown = box?.invoke(size.width)
            val whole = shown == null || shown.right <= shown.left || shown.bottom <= shown.top
            val left = if (whole) 0f else shown!!.left
            val top = if (whole) 0f else shown!!.top
            val right = if (whole) size.width else shown!!.right
            val bottom = if (whole) size.height else shown!!.bottom
            place.set(baseW, baseH, left, top, right - left, bottom - top, pulled)
            // a pixel under the picture, or the soft edges of the two cuts let the background through between them
            clipRect(top = top, bottom = place.seam + 1f) {
                withTransform({ scale(1f, -TurnedStretch, Offset(0f, place.seam)) }) {
                    drawAt(painter, place.left, place.top, place.width, place.height)
                }
                if (soft != null) mesh.draw(this, soft, place, top)
            }
            clipRect(top = place.seam) { drawAt(painter, place.left, place.top, place.width, place.height) }
        },
    )
}

private fun DrawScope.drawAt(painter: Painter, left: Float, top: Float, width: Float, height: Float) {
    translate(left, top) { with(painter) { draw(Size(width, height)) } }
}

// the blurred copy turned over like the picture under it, clear at the line and solid further up; vertices are rewritten each frame, never made anew
private class SoftTopMesh {
    private val verts = FloatArray((SoftRows + 1) * 4)
    private val colors = IntArray((SoftRows + 1) * 2)
    private val paint = android.graphics.Paint().apply { isFilterBitmap = true }

    fun draw(scope: DrawScope, bitmap: Bitmap, place: CoverPlace, top: Float) {
        val room = (place.seam - top) * SoftFullAt
        if (room <= 0f) return
        for (row in 0..SoftRows) {
            val y = place.seam - (place.top + place.height * row / SoftRows - place.seam) * TurnedStretch
            val t = ((place.seam - y) / room).coerceIn(0f, 1f)
            val alpha = (t * t * (3f - 2f * t) * 255f).roundToInt()
            val colour = android.graphics.Color.argb(alpha, 255, 255, 255)
            for (side in 0..1) {
                val i = row * 2 + side
                verts[i * 2] = place.left + place.width * side
                verts[i * 2 + 1] = y
                colors[i] = colour
            }
        }
        scope.drawIntoCanvas { it.nativeCanvas.drawBitmapMesh(bitmap, 1, SoftRows, verts, 0, colors, 0, paint) }
    }
}
