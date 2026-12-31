// a held thumb as a clear drop of glass: what's under it squeezed smaller inside, dark where the glass folds over, a thin light round the edge

package com.mochyy.mochymusic.ui.component

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.abs

/** [seen] is the colour it lies on and [track] where that is, [amount] how much of the thumb has turned to glass; the white of the thumb itself is drawn by whoever holds it */
internal fun DrawScope.drawLens(box: Rect, track: Rect, seen: Color, amount: Float) {
    if (amount < 0.01f) return
    // it floats, so a soft dark falls round it
    for (ring in 3 downTo 1) {
        val soft = box.inflate(ring * 1.4.dp.toPx()).translate(0f, 1.5.dp.toPx())
        drawRoundRect(Color.Black, soft.topLeft, soft.size, CornerRadius(soft.height / 2f), alpha = 0.07f * amount)
    }
    val round = CornerRadius(box.height / 2f)
    drawRoundRect(LensBody, box.topLeft, box.size, round, alpha = amount)
    LensShape.rewind()
    LensShape.addRoundRect(RoundRect(box, round))
    val alpha = amount * seen.alpha.coerceAtLeast(0.55f)
    val colour = lerp(seen.copy(alpha = 1f), Color.White, 0.06f)
    clipPath(LensShape) { seenTrack(box, track, colour, alpha, amount) }
    rim(box, colour, amount)
}

// the track through the glass: flatter, rounded off where it ends inside, and spreading out to the edge where it goes on past it
private fun DrawScope.seenTrack(box: Rect, track: Rect, colour: Color, alpha: Float, amount: Float) {
    val fold = box.height * 0.225f
    val high = box.height - fold * 2f
    val goesLeft = ((box.left - track.left) / box.height * 6f).coerceIn(0f, 1f)
    val goesRight = ((track.right - box.right) / box.height * 6f).coerceIn(0f, 1f)
    val left = box.left + lerp(fold * 0.76f, -high / 2f, goesLeft)
    val right = box.right - lerp(fold * 0.76f, -high / 2f, goesRight)
    val reach = box.width * 0.155f + fold
    // one shape, so nothing of it is painted twice while the glass is still half there
    SeenShape.rewind()
    SeenShape.addRoundRect(RoundRect(left, box.top + fold, right, box.bottom - fold, CornerRadius(high / 2f)))
    if (goesLeft > 0f) SeenShape.addRect(Rect(box.left, box.top, box.left + reach * goesLeft, box.bottom))
    if (goesRight > 0f) SeenShape.addRect(Rect(box.right - reach * goesRight, box.top, box.right, box.bottom))
    // the glass throws a little shade on it from above
    drawPath(SeenShape, Brush.verticalGradient(0f to lerp(colour, Color.Black, 0.2f), 0.42f to colour, startY = box.top + fold, endY = box.bottom - fold), alpha = alpha)
    spread(box, box.left, reach * goesLeft, fold, amount * goesLeft)
    spread(box, box.right, -reach * goesRight, fold, amount * goesRight)
}

// one end where the track goes on: darker towards the edge, with the two folds of the glass starting round a little way in
private fun DrawScope.spread(box: Rect, edge: Float, reach: Float, fold: Float, amount: Float) {
    if (abs(reach) < 0.5f) return
    val from = minOf(edge, edge + reach)
    val room = abs(reach)
    val shade = Color.Black.copy(alpha = 0.22f)
    val across = if (reach > 0f) listOf(shade, Color.Transparent) else listOf(Color.Transparent, shade)
    drawRect(Brush.horizontalGradient(across, from, from + room), Offset(from, box.top), Size(room, box.height), alpha = amount)
    val inward = if (reach > 0f) 1f else -1f
    val start = edge + reach - inward * fold
    val at = if (reach > 0f) start else start - box.width
    clipRect(from - 1f, box.top, from + room + 1f, box.bottom) {
        drawRoundRect(LensBody, Offset(at, box.top), Size(box.width, fold), CornerRadius(fold / 2f), alpha = amount)
        drawRoundRect(LensBody, Offset(at, box.bottom - fold), Size(box.width, fold), CornerRadius(fold / 2f), alpha = amount)
    }
}

// a hairline of the track's own colour all round, white where the light catches the top and the foot
private fun DrawScope.rim(box: Rect, colour: Color, amount: Float) {
    val line = 1.dp.toPx()
    val edge = box.deflate(line / 2f)
    val round = CornerRadius(edge.height / 2f)
    val quiet = lerp(colour, Color.Black, 0.12f)
    drawRoundRect(quiet, edge.topLeft, edge.size, round, alpha = amount * 0.8f, style = Stroke(line))
    val light = Brush.horizontalGradient(
        0.12f to Color.Transparent, 0.38f to Color.White.copy(alpha = 0.7f), 0.62f to Color.White.copy(alpha = 0.7f), 0.88f to Color.Transparent,
        startX = box.left, endX = box.right,
    )
    drawRoundRect(light, edge.topLeft, edge.size, round, alpha = amount, style = Stroke(line))
}

/** where a lens sits over a track: it may hang over the ends by [over], never swim off */
internal fun DrawScope.lensBox(centerX: Float, width: Float, height: Float, over: Float): Rect {
    val reach = (width / 2f - over).coerceAtMost(size.width / 2f)
    val x = centerX.coerceIn(reach, size.width - reach)
    return Rect(Offset(x - width / 2f, (size.height - height) / 2f), Size(width, height))
}

// a shade lighter than the row it floats over
private val LensBody = Color(0xFF353538)

// only ever used while drawing, so one of each is enough for all of them
private val LensShape = Path()
private val SeenShape = Path()
