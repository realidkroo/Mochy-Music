// draws the pieces of an overlay: a module's own pictures, or the shape its kind has when it brings none

package com.mochyy.mochymusic.ui.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import com.mochyy.mochymusic.modules.skin.OverlayShape

internal class OverlayPieces(private val stage: OverlayStage) {
    private val px = stage.density
    private val pictures = stage.art.pieces
    private val shape = stage.overlay.shape
    // a paint per colour, so nothing is made while it's drawing
    private val paints = stage.overlay.colors.map { paintFor(it.toArgb()) }
    private val picture = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val outline = if (shape == OverlayShape.Leaf) leaf() else petal()
    private val box = RectF()

    /** the nearest ones come last and pass in front of whatever is stacked up */
    fun draw(canvas: Canvas, front: Boolean) {
        val sky = stage.sky
        if (stage.alpha <= 0.01f) return
        for (i in 0 until sky.count) {
            if ((sky.near[i] > InFront) != front) continue
            val half = sky.sizeOf(i) / 2f * px
            if (sky.y[i] * px < -half) continue
            val shown = (sky.alphaOf(i) * stage.alpha * 255f).toInt()
            if (shown <= 2) continue
            canvas.save()
            canvas.translate(sky.x[i] * px, sky.y[i] * px)
            if (sky.turn[i] != 0f) canvas.rotate(sky.turn[i])
            val face = sky.faceOf(i)
            if (face != 1f) canvas.scale(face, 1f)
            val asShape = pictures.isEmpty() || shape == OverlayShape.Dot && sky.sizeOf(i) < SmallestPicture
            if (asShape) drawShape(canvas, half, paints[sky.kind[i] % paints.size], shown) else drawPicture(canvas, half, pictures[sky.kind[i] % pictures.size], shown)
            canvas.restore()
        }
    }

    // the longer side is the size, a petal or a ribbon isn't squeezed into a square
    private fun drawPicture(canvas: Canvas, half: Float, bitmap: Bitmap, shown: Int) {
        val tall = bitmap.height.toFloat() / bitmap.width
        val halfW = if (tall > 1f) half / tall else half
        val halfH = if (tall > 1f) half else half * tall
        picture.alpha = shown
        box.set(-halfW, -halfH, halfW, halfH)
        canvas.drawBitmap(bitmap, null, box, picture)
    }

    private fun drawShape(canvas: Canvas, half: Float, paint: Paint, shown: Int) {
        paint.alpha = shown
        when (shape) {
            OverlayShape.Dot -> canvas.drawCircle(0f, 0f, half * 0.8f, paint)
            OverlayShape.Streak -> {
                val thick = (half * 0.045f).coerceAtLeast(0.5f * px)
                box.set(-thick, -half, thick, half)
                canvas.drawRoundRect(box, thick, thick, paint)
            }
            OverlayShape.Paper -> {
                box.set(-half * 0.55f, -half, half * 0.55f, half)
                canvas.drawRect(box, paint)
            }
            OverlayShape.Leaf, OverlayShape.Petal, OverlayShape.Glow -> {
                canvas.scale(half, half)
                if (shape == OverlayShape.Glow) canvas.drawCircle(0f, 0f, 1f, paint) else canvas.drawPath(outline, paint)
            }
            OverlayShape.Bubble -> drawBubble(canvas, half, paint, shown)
        }
    }

    private fun drawBubble(canvas: Canvas, half: Float, paint: Paint, shown: Int) {
        paint.style = Paint.Style.FILL
        paint.alpha = shown / 7
        canvas.drawCircle(0f, 0f, half, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (half * 0.07f).coerceAtLeast(0.6f * px)
        paint.alpha = shown
        canvas.drawCircle(0f, 0f, half, paint)
        shine.alpha = shown
        canvas.drawCircle(-half * 0.42f, -half * 0.44f, half * 0.13f, shine)
    }

    private fun paintFor(argb: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = argb
        // bright in the middle and gone at the rim, on a circle of one that's scaled up as it's drawn
        if (shape == OverlayShape.Glow) {
            val rgb = argb and 0xFFFFFF
            shader = RadialGradient(0f, 0f, 1f, intArrayOf(argb, rgb or 0x59000000, rgb), floatArrayOf(0.18f, 0.4f, 1f), Shader.TileMode.CLAMP)
        }
    }

    // both one unit from the middle to the tip
    private fun leaf() = Path().apply {
        moveTo(0f, -1f)
        cubicTo(0.62f, -0.5f, 0.56f, 0.4f, 0f, 1f)
        cubicTo(-0.56f, 0.4f, -0.62f, -0.5f, 0f, -1f)
        close()
        // its stem
        addRect(-0.05f, 0.9f, 0.05f, 1.35f, Path.Direction.CW)
    }

    private fun petal() = Path().apply {
        moveTo(0f, 1f)
        cubicTo(-0.95f, 0.3f, -0.8f, -0.85f, -0.16f, -1f)
        lineTo(0f, -0.8f)
        lineTo(0.16f, -1f)
        cubicTo(0.8f, -0.85f, 0.95f, 0.3f, 0f, 1f)
        close()
    }

    private companion object {
        const val InFront = 0.72f
        // smaller than this a snowflake's arms are only noise
        const val SmallestPicture = 3f
    }
}
