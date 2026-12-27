// a pile turned into something a canvas can fill

package com.mochyy.mochymusic.ui.overlay

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

internal class PilePath(private val density: Float, private val top: Int, private val under: Int, private val hang: Float) {
    private val outline = PileOutline(Pile.MostColumns)
    private val path = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33060D1F }
    private var shown = -1
    private var gradientDepth = 0f

    /** draws [pile] with its edge's top left corner at the canvas' origin, in px */
    fun draw(canvas: Canvas, pile: Pile, alpha: Float = 1f) {
        if (pile.version != shown) rebuild(pile)
        if (path.isEmpty) return
        // a thin shadow under it, or white snow on a white cover is nothing at all
        shade.alpha = (0x33 * alpha).toInt()
        canvas.save()
        canvas.translate(0f, 1.4f * density)
        canvas.drawPath(path, shade)
        canvas.restore()
        fill.alpha = (255 * alpha).toInt()
        canvas.drawPath(path, fill)
    }

    private fun rebuild(pile: Pile) {
        shown = pile.version
        path.rewind()
        outline.read(pile, hang)
        if (outline.empty) return
        val n = outline.size
        val x = outline.x
        val up = outline.top
        val down = outline.bottom
        path.moveTo(x[0] * density, up[0] * density)
        // through the middles with the points as handles, so the line rolls instead of zigzagging
        for (i in 1 until n) path.quadTo(x[i - 1] * density, up[i - 1] * density, (x[i - 1] + x[i]) / 2f * density, (up[i - 1] + up[i]) / 2f * density)
        path.lineTo(x[n - 1] * density, up[n - 1] * density)
        path.lineTo(x[n - 1] * density, down[n - 1] * density)
        for (i in n - 2 downTo 0) path.quadTo(x[i + 1] * density, down[i + 1] * density, (x[i + 1] + x[i]) / 2f * density, (down[i + 1] + down[i]) / 2f * density)
        path.lineTo(x[0] * density, down[0] * density)
        path.close()
        val depth = pile.deepest * density
        if (depth != gradientDepth) {
            gradientDepth = depth
            fill.shader = LinearGradient(0f, -depth * 0.55f, 0f, (hang + pile.corner * 0.35f) * density, top, under, Shader.TileMode.CLAMP)
        }
    }
}
