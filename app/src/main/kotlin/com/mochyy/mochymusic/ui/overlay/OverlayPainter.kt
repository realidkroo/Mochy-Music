// draws one frame of an overlay: its pieces, the balls with whatever the stack wears, the pile on the mini player and the powder

package com.mochyy.mochymusic.ui.overlay

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.toArgb
import com.mochyy.mochymusic.modules.skin.StackPart
import com.mochyy.mochymusic.modules.skin.StackSpot
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

internal class OverlayPainter(private val stage: OverlayStage) {
    private val px = stage.density
    private val art = stage.art
    private val pieces = OverlayPieces(stage)
    private val pill = stage.overlay.pile?.let { PilePath(px, it.top.toArgb(), it.under.toArgb(), PillHang) }
    private val picture = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = stage.overlay.dust.toArgb() }
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2E060D1F }
    private val box = RectF()

    fun draw(canvas: Canvas) {
        pieces.draw(canvas, front = false)
        balls(canvas)
        val pile = stage.pillPile
        val shelf = stage.bodies.shelves[0]
        val pileAlpha = stage.pillAlpha * stage.bodiesAlpha
        if (pile != null && shelf.solid && pileAlpha > 0f) {
            canvas.save()
            canvas.translate(shelf.left * px, shelf.top * px)
            pill?.draw(canvas, pile, pileAlpha)
            canvas.restore()
        }
        powder(canvas)
        pieces.draw(canvas, front = true)
    }

    private fun powder(canvas: Canvas) {
        val sky = stage.sky
        val shown = stage.bodiesAlpha
        if (shown <= 0f) return
        for (i in sky.powderLife.indices) {
            val life = sky.powderLife[i]
            if (life <= 0f) continue
            dot.alpha = (min(1f, life * 1.6f) * 235f * shown).toInt()
            canvas.drawCircle(sky.powderX[i] * px, sky.powderY[i] * px, sky.powderSize[i] * (0.5f + 0.5f * life) * px, dot)
        }
    }

    private fun balls(canvas: Canvas) {
        val solid = (stage.bodiesAlpha * 255f).toInt()
        if (solid <= 0) return
        for (ball in stage.bodies.balls) {
            val place = if (ball.place >= 0) ball.place else ball.lastPlace
            val tall = if (ball.place >= 0) ball.tall else ball.lastTall
            canvas.save()
            canvas.translate(ball.x * px, ball.y * px)
            canvas.rotate((ball.angle - ball.upright) * Degrees)
            wear(canvas, ball, place, tall, behind = true)
            val r = ball.r * px
            shade.alpha = 0x2E * solid / 255
            canvas.drawCircle(0f, 1.2f * px, r, shade)
            if (art.ball != null) {
                picture.alpha = solid
                box.set(-r * BallArt, -r * BallArt, r * BallArt, r * BallArt)
                canvas.drawBitmap(art.ball, null, box, picture)
            } else {
                dot.alpha = solid
                canvas.drawCircle(0f, 0f, r, dot)
            }
            wear(canvas, ball, place, tall, behind = false)
            canvas.restore()
        }
    }

    private fun wear(canvas: Canvas, ball: StackBall, place: Int, tall: Int, behind: Boolean) {
        if (place < 0) return
        art.parts.forEachIndexed { index, (part, bitmap) ->
            if (part.behind != behind || tall < part.from || place != placeOf(part, tall)) return@forEachIndexed
            // popped on only while it stands, one rolling away already has everything it had
            val pop = if (ball.place >= 0) popped(stage.partAges[index]) else 1f
            if (pop <= 0f) return@forEachIndexed
            val r = ball.r * px
            val halfW = part.width * r / 2f * pop
            val halfH = halfW * bitmap.height / bitmap.width
            val x = part.x * r
            val y = part.y * r - (1f - pop) * r * 0.8f
            picture.alpha = (stage.bodiesAlpha * 255f).toInt()
            box.set(x - halfW, y - halfH, x + halfW, y + halfH)
            canvas.drawBitmap(bitmap, null, box, picture)
        }
    }

    private fun placeOf(part: StackPart, tall: Int): Int = when (part.on) {
        StackSpot.Top -> tall - 1
        StackSpot.Second -> max(0, tall - 2)
        StackSpot.Bottom -> 0
    }

    // a hop past full size and back
    private fun popped(age: Float): Float {
        val t = ((age - 0.06f) / 0.34f).coerceIn(0f, 1f) - 1f
        return 1f + 2.70158f * t * t * t + 1.70158f * t * t
    }

    private companion object {
        const val PillHang = 3.4f
        // the ball's picture has a little air around it
        const val BallArt = 1.06f
        const val Degrees = 180f / PI.toFloat()
    }
}
