// what lies on one edge, snow or anything else that gathers: a row of column heights that grows where pieces land, slides when it gets too steep and gives way where it's scooped, all in dp

package com.mochyy.mochymusic.ui.overlay

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal class Pile(val width: Float, val deepest: Float, private val seed: Int, corner: Float = 0f) {
    /** how round the ends of the edge are: a cover's corner, half the height of a pill, half the width of a circle */
    val corner = corner.coerceIn(0f, width / 2f)
    val heights = FloatArray((width / ColumnWidth).toInt().coerceIn(MinColumns, MostColumns))
    val step: Float get() = width / (heights.size - 1)

    /** goes up whenever the shape changes, so whoever draws it knows when to build its outline again */
    var version = 0
        private set

    /** how much of what it can hold is there, 0 to 1 */
    val fullness: Float
        get() {
            var have = 0f
            var room = 0f
            for (i in heights.indices) {
                have += heights[i]
                room += limitAt(i)
            }
            return if (room <= 0f) 0f else (have / room).coerceIn(0f, 1f)
        }

    /** lays down what's been gathering since before this edge was on screen */
    fun settle(level: Float) {
        for (i in heights.indices) heights[i] = limitAt(i) * level.coerceIn(0f, 1f)
        version++
    }

    /** a piece or a bit of powder came down at [at], 0 to 1 along the edge */
    fun land(at: Float, amount: Float) {
        val middle = at.coerceIn(0f, 1f) * (heights.size - 1)
        val from = max(0, (middle - 2f).toInt())
        val to = min(heights.size - 1, (middle + 3f).toInt())
        for (i in from..to) {
            val away = (i - middle) / 1.3f
            heights[i] = min(limitAt(i), heights[i] + amount * exp(-away * away))
        }
        relax()
        version++
    }

    fun heightAt(at: Float): Float {
        val spot = at.coerceIn(0f, 1f) * (heights.size - 1)
        val i = spot.toInt().coerceAtMost(heights.size - 2)
        return heights[i] + (heights[i + 1] - heights[i]) * (spot - i)
    }

    /** takes some from around [at] and says how much came out, in square dp */
    fun scoop(at: Float, reach: Float, share: Float): Float {
        val middle = at.coerceIn(0f, 1f) * (heights.size - 1)
        var taken = 0f
        for (i in heights.indices) {
            val away = (i - middle) * step / reach
            if (abs(away) > 2f) continue
            val gone = heights[i] * share * exp(-away * away)
            heights[i] -= gone
            taken += gone * step
        }
        if (taken > 0f) {
            relax()
            version++
        }
        return taken
    }

    /** shaken off, a quick scroll or the player opening under it */
    fun shed(share: Float) {
        for (i in heights.indices) heights[i] *= 1f - share
        version++
    }

    // a pile won't stand steeper than this, so what's over it slides to the lower side
    private fun relax() {
        val drop = step * Steepest
        repeat(2) {
            for (i in 0 until heights.size - 1) {
                val over = abs(heights[i] - heights[i + 1]) - drop
                if (over <= 0f) continue
                val move = over * 0.25f
                if (heights[i] > heights[i + 1]) {
                    heights[i] -= move
                    heights[i + 1] += move
                } else {
                    heights[i] += move
                    heights[i + 1] -= move
                }
            }
        }
    }

    /** how far the rounded end drops the edge at [x], 0 along the flat part */
    fun edgeAt(x: Float): Float {
        val end = min(x, width - x).coerceAtLeast(0f)
        if (end >= corner) return 0f
        val across = corner - end
        return corner - sqrt((corner * corner - across * across).coerceAtLeast(0f))
    }

    /** how much of it stays at [x]: all of it on the flat, none where a rounded end gets too steep */
    fun holdAt(x: Float): Float {
        val end = min(x, width - x) - corner * SteepEnd
        val t = (end / Taper).coerceIn(0f, 1f)
        return sqrt(t * (2f - t))
    }

    /** how far it hangs over the edge at [x], uneven like real snow so it never reads as a stripe */
    fun hangAt(x: Float, most: Float): Float {
        val s = seed * 0.61f
        val wave = 0.55f + 0.27f * sin(x * 0.19f + s) + 0.18f * sin(x * 0.43f + s * 1.7f)
        val have = (heightAt(x / width) / (deepest * 0.5f)).coerceIn(0f, 1f)
        return most * wave * holdAt(x) * have
    }

    // a slow uneven swell, so no two edges carry the same line
    private fun limitAt(i: Int): Float {
        val x = i * step
        val s = seed * 0.37f
        val swell = 0.68f + 0.2f * sin(x * 0.053f + s) + 0.12f * sin(x * 0.131f + s * 2.3f)
        return deepest * holdAt(x) * swell
    }

    companion object {
        private const val ColumnWidth = 6f
        private const val MinColumns = 10
        const val MostColumns = 64
        private const val Steepest = 0.8f
        private const val Taper = 18f
        // past this much of a rounded end from its tip, it stays put
        private const val SteepEnd = 0.24f
    }
}
