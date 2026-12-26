// the shape of a pile as two rows of points, its top and the uneven edge it hangs over, so the app and the tests draw the very same pile

package com.mochyy.mochymusic.ui.overlay

internal class PileOutline(points: Int) {
    val x = FloatArray(points)
    val top = FloatArray(points)
    val bottom = FloatArray(points)
    var size = 0
        private set

    /** reads [pile] into the points, in dp from the edge's top left corner, up is negative */
    fun read(pile: Pile, hang: Float) {
        size = pile.heights.size
        for (i in 0 until size) {
            val at = i * pile.step
            val edge = pile.edgeAt(at)
            x[i] = at
            top[i] = edge - pile.heights[i]
            bottom[i] = edge + pile.hangAt(at, hang)
        }
    }

    val empty: Boolean get() = (0 until size).all { bottom[it] - top[it] < 0.4f }
}
