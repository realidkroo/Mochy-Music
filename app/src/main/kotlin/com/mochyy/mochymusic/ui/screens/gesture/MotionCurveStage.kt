// the little phone on the animation curves page, acting out whatever the picked curve moves in the app

package com.mochyy.mochymusic.ui.screens.gesture

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.mochyy.mochymusic.ui.component.damageBoundary
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.theme.LookShapes

private val SheetFill = Color(0xFF1C1C1E)
private val RaisedFill = Color(0xFF3A3A3D)
private val Fingertip = Color.White.copy(alpha = 0.55f)

/** [progress] is only read while drawing, so a frame costs one small canvas */
@Composable
internal fun MotionCurveStage(group: MotionGroup, progress: () -> Float) {
    Canvas(Modifier.fillMaxSize().damageBoundary()) {
        val p = progress()
        when (group) {
            MotionGroup.SHEETS -> sheetScene(p)
            MotionGroup.PLAYER -> playerScene(p)
            MotionGroup.PAGES -> pageScene(p)
            MotionGroup.BARS -> barScene(p)
            MotionGroup.TABS -> tabScene(p)
            MotionGroup.TAPS -> tapScene(p)
            MotionGroup.FADES -> fadeScene(p)
        }
    }
}

// a sheet comes up while the app sinks back behind it, and a bounce stretches it like the real ones
private fun DrawScope.sheetScene(p: Float) {
    scale(1f - 0.08f * p.coerceIn(0f, 1f)) { bonesPage() }
    drawRect(Color.Black, alpha = 0.5f * p.coerceIn(0f, 1f))
    val top = size.height - size.height * 0.58f * p
    val side = 14.dp.toPx()
    box(Rect(0f, top, size.width, size.height + side), SheetFill, 16.dp.toPx() * LookShapes.roundness)
    pill(size.width / 2f - 11.dp.toPx(), top + 7.dp.toPx(), 22.dp, 3.dp, Bone)
    pill(side, top + 22.dp.toPx(), 58.dp, 7.dp)
    repeat(3) { row ->
        val y = top + 42.dp.toPx() + row * 27.dp.toPx()
        box(Rect(side, y, size.width - side, y + 21.dp.toPx()), RaisedFill, 8.dp.toPx() * LookShapes.roundness)
    }
}

// the mini player grows into the whole screen, its cover flying up out of it
private fun DrawScope.playerScene(p: Float) {
    bonesPage()
    val gap = 9.dp.toPx()
    val pillHeight = 28.dp.toPx()
    val small = Rect(gap, size.height - gap - pillHeight, size.width - gap, size.height - gap)
    val sheet = lerp(small, Rect(Offset.Zero, size), p)
    val inside = 5.dp.toPx()
    val miniCover = Rect(small.left + inside, small.top + inside, small.left + pillHeight - inside, small.bottom - inside)
    val bigCover = Rect(0f, 0f, size.width, size.width * 1.02f)
    val cover = lerp(miniCover, bigCover, p)
    clipPath(rounded(sheet, lerp(LookShapes.pill(pillHeight), 15.dp.toPx(), p))) {
        drawRect(RaisedFill, sheet.topLeft, sheet.size)
        clipPath(rounded(cover, lerp(5.dp.toPx(), 0f, p))) { drawRect(PreviewArt, cover.topLeft, cover.size) }
        val away = (1f - p * 4f).coerceIn(0f, 1f)
        if (away > 0f) pill(small.left + pillHeight + 3.dp.toPx(), small.center.y - 2.dp.toPx(), 48.dp, 4.dp, Ink, away)
        val shown = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
        if (shown > 0f) nowPlaying(cover.bottom + 14.dp.toPx(), shown)
    }
}

// a cover opens into its page over the others
private fun DrawScope.pageScene(p: Float) {
    val gap = 10.dp.toPx()
    val side = (size.width - gap * 3f) / 2f
    val corner = 8.dp.toPx() * LookShapes.roundness
    scale(1f - 0.08f * p.coerceIn(0f, 1f)) {
        for (i in 1 until 6) {
            val at = Offset(gap + (i % 2) * (side + gap), gap + (i / 2) * (side + gap))
            box(Rect(at, Size(side, side)), Bone, corner)
        }
    }
    drawRect(Color.Black, alpha = 0.45f * p.coerceIn(0f, 1f))
    val page = lerp(Rect(Offset(gap, gap), Size(side, side)), Rect(Offset.Zero, size), p)
    clipPath(rounded(page, lerp(corner, 15.dp.toPx(), p))) {
        drawRect(SheetFill, page.topLeft, page.size)
        drawRect(PreviewArt, page.topLeft, Size(page.width, page.width * 0.98f))
        val shown = ((p - 0.4f) / 0.6f).coerceIn(0f, 1f)
        if (shown > 0f) {
            val y = page.top + page.width
            pill(page.left + 13.dp.toPx(), y + 12.dp.toPx(), 62.dp, 7.dp, Ink, shown)
            repeat(3) { pill(page.left + 13.dp.toPx(), y + 32.dp.toPx() + it * 15.dp.toPx(), if (it == 1) 72.dp else 92.dp, 5.dp, Bone, shown) }
        }
    }
}

// the big title folds up beside the back button and the search field shrinks into its circle
private fun DrawScope.barScene(p: Float) {
    val side = 12.dp.toPx()
    val round = 20.dp.toPx()
    val shift = -46.dp.toPx() * p
    repeat(7) { row ->
        val y = 108.dp.toPx() + shift + row * 24.dp.toPx()
        box(Rect(side, y, side + 17.dp.toPx(), y + 17.dp.toPx()), Bone, 5.dp.toPx() * LookShapes.roundness)
        pill(side + 25.dp.toPx(), y + 3.dp.toPx(), if (row % 2 == 0) 64.dp else 50.dp, 4.dp)
        pill(side + 25.dp.toPx(), y + 10.dp.toPx(), 34.dp, 3.dp, BoneDim)
    }
    drawRect(FrameFill, Offset.Zero, Size(size.width, 100.dp.toPx() + shift))
    drawCircle(Bone, round / 2f, Offset(side + round / 2f, 14.dp.toPx() + round / 2f))
    val title = lerp(Offset(side, 44.dp.toPx()), Offset(side + 28.dp.toPx(), 20.dp.toPx()), p)
    val titleSize = lerp(Size(74.dp.toPx(), 12.dp.toPx()), Size(44.dp.toPx(), 7.dp.toPx()), p)
    box(Rect(title, titleSize), Ink, titleSize.height / 2f)
    val field = lerp(
        Rect(side, 68.dp.toPx(), size.width - side, 68.dp.toPx() + 22.dp.toPx()),
        Rect(size.width - side - round, 14.dp.toPx(), size.width - side, 14.dp.toPx() + round),
        p,
    )
    val folded = p.coerceIn(0f, 1f)
    box(field, RaisedFill, lerp(LookShapes.pill(field.height), field.height / 2f, folded))
    drawCircle(Ink, 3.dp.toPx(), Offset(lerp(field.left + 11.dp.toPx(), field.center.x, folded), field.center.y))
}

// the lit pill slides along the bottom bar and the page changes with it
private fun DrawScope.tabScene(p: Float) {
    val slide = size.width / 8f
    translate(left = -slide * p) { bonesPage(alpha = 1f - p.coerceIn(0f, 1f)) }
    translate(left = slide * (1f - p)) { rowsPage(alpha = p.coerceIn(0f, 1f)) }
    val gap = 9.dp.toPx()
    val height = 30.dp.toPx()
    val bar = Rect(gap, size.height - gap - height, size.width - gap, size.height - gap)
    box(bar, RaisedFill, LookShapes.pill(height))
    val inset = 3.dp.toPx()
    val slot = (bar.width - inset * 2f) / 4f
    val lit = Rect(Offset(bar.left + inset + slot * 2f * p, bar.top + inset), Size(slot, height - inset * 2f))
    box(lit, Color.White.copy(alpha = 0.18f), LookShapes.pill(lit.height))
    repeat(4) { tab ->
        val near = when (tab) {
            0 -> 1f - p.coerceIn(0f, 1f)
            2 -> p.coerceIn(0f, 1f)
            else -> 0f
        }
        drawCircle(Color.White, 4.dp.toPx(), Offset(bar.left + inset + slot * (tab + 0.5f), bar.center.y), alpha = lerp(0.4f, 1f, near))
    }
}

// a finger presses the play button in and lets it go
private fun DrawScope.tapScene(p: Float) {
    val cover = Rect(Offset(size.width * 0.19f, 20.dp.toPx()), Size(size.width * 0.62f, size.width * 0.62f))
    clipPath(rounded(cover, 10.dp.toPx() * LookShapes.roundness)) { drawRect(PreviewArt, cover.topLeft, cover.size) }
    val y = cover.bottom + 17.dp.toPx()
    pill(cover.left, y, 54.dp, 6.dp)
    pill(cover.left, y + 11.dp.toPx(), 36.dp, 4.dp, Bone)
    val button = Offset(size.width / 2f, y + 62.dp.toPx())
    listOf(-1f, 1f).forEach { drawCircle(Bone, 7.dp.toPx(), button + Offset(it * 42.dp.toPx(), 0f)) }
    scale(lerp(0.74f, 1f, p), button) {
        drawCircle(Color.White, 21.dp.toPx(), button)
        val mark = 7.dp.toPx()
        val play = Path().apply {
            moveTo(button.x - mark * 0.7f, button.y - mark)
            lineTo(button.x + mark, button.y)
            lineTo(button.x - mark * 0.7f, button.y + mark)
            close()
        }
        drawPath(play, Color.Black)
    }
    val touch = (1f - p).coerceIn(0f, 1f)
    if (touch > 0f) drawCircle(Fingertip, 9.dp.toPx(), button + Offset(9.dp.toPx(), 11.dp.toPx()), alpha = touch)
}

// one song's cover and title melt into the next
private fun DrawScope.fadeScene(p: Float) {
    val shown = p.coerceIn(0f, 1f)
    val cover = Size(size.width, size.width * 0.92f)
    drawRect(PreviewArt, size = cover)
    drawRect(PreviewTile, size = cover, alpha = shown)
    val x = 13.dp.toPx()
    val y = cover.height + 15.dp.toPx()
    pill(x, y, 70.dp, 7.dp, Ink, 1f - shown)
    pill(x, y, 48.dp, 7.dp, Ink, shown)
    repeat(3) { line ->
        val lit = if (line == 1) shown else if (line == 0) 1f - shown else 0f
        pill(x, y + 26.dp.toPx() + line * 17.dp.toPx(), if (line == 1) 98.dp else 82.dp, 7.dp, Color.White, lerp(0.16f, 0.92f, lit))
    }
}

private fun DrawScope.nowPlaying(top: Float, shown: Float) {
    val x = 13.dp.toPx()
    pill(x, top, 62.dp, 7.dp, Ink, shown)
    pill(x, top + 12.dp.toPx(), 40.dp, 4.dp, Bone, shown)
    drawRect(Bone, Offset(x, top + 28.dp.toPx()), Size(size.width - x * 2f, 2.dp.toPx()), alpha = shown)
    val y = top + 50.dp.toPx()
    drawCircle(Color.White, 10.dp.toPx(), Offset(size.width / 2f, y), alpha = shown)
    listOf(-1f, 1f).forEach { drawCircle(Color.White, 5.dp.toPx(), Offset(size.width / 2f + it * 32.dp.toPx(), y), alpha = 0.4f * shown) }
}

// a home page in bones: a title, two shelves of covers
private fun DrawScope.bonesPage(alpha: Float = 1f) {
    val side = 12.dp.toPx()
    val tile = 46.dp.toPx()
    pill(side, 16.dp.toPx(), 56.dp, 8.dp, Ink, alpha)
    repeat(2) { shelf ->
        val y = 38.dp.toPx() + shelf * 80.dp.toPx()
        repeat(3) { i ->
            val x = side + i * (tile + 7.dp.toPx())
            box(Rect(Offset(x, y), Size(tile, tile)), Bone, 7.dp.toPx() * LookShapes.roundness, alpha)
        }
        pill(side, y + tile + 7.dp.toPx(), 36.dp, 4.dp, Bone, alpha)
    }
}

// a library page in bones: a title over rows of songs
private fun DrawScope.rowsPage(alpha: Float) {
    val side = 12.dp.toPx()
    pill(side, 16.dp.toPx(), 44.dp, 8.dp, Ink, alpha)
    repeat(6) { row ->
        val y = 38.dp.toPx() + row * 25.dp.toPx()
        box(Rect(Offset(side, y), Size(18.dp.toPx(), 18.dp.toPx())), Bone, 5.dp.toPx() * LookShapes.roundness, alpha)
        pill(side + 26.dp.toPx(), y + 3.dp.toPx(), if (row % 2 == 0) 62.dp else 48.dp, 4.dp, Bone, alpha)
        pill(side + 26.dp.toPx(), y + 11.dp.toPx(), 32.dp, 3.dp, BoneDim, alpha)
    }
}

private fun DrawScope.pill(x: Float, y: Float, width: Dp, height: Dp, color: Color = Ink, alpha: Float = 1f) {
    drawRoundRect(color, Offset(x, y), Size(width.toPx(), height.toPx()), CornerRadius(height.toPx() / 2f), alpha = alpha)
}

private fun DrawScope.box(rect: Rect, color: Color, corner: Float, alpha: Float = 1f) {
    drawRoundRect(color, rect.topLeft, rect.size, CornerRadius(corner), alpha = alpha)
}

private fun rounded(rect: Rect, corner: Float): Path = Path().apply { addRoundRect(RoundRect(rect, CornerRadius(corner.coerceAtLeast(0f)))) }
