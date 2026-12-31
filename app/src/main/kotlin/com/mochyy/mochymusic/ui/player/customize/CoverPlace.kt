// CoverPlace.kt

package com.mochyy.mochymusic.ui.player.customize

import kotlin.math.max

// pulled all the way down the cover still keeps this much of its width on screen above the title
private const val KeptAtMost = 0.8f

// on a screen wider than its cover is tall there's little to win, so a fifth of the cover is as far as it goes
private const val DropAtLeast = 0.2f

/** the part turned over above the line is drawn this much taller, so it runs on like melted glass and never reads as a plain mirror */
internal const val TurnedStretch = 1.35f

/** how far the full cover's top can be pulled down in a cover [region] tall and [width] wide */
internal fun coverDropMax(width: Float, region: Float): Float = max(region - width * KeptAtMost, region * DropAtLeast)

/** the pull at which a square picture is just whole, or null when it never gets there */
internal fun coverDropWhole(width: Float, region: Float): Float? =
    (region - width).takeIf { it > 1f && it < coverDropMax(width, region) }

// where a cover's picture goes when its top is pulled down: it shrinks until its whole width shows and slides on from there, one instance is reused every frame
internal class CoverPlace {
    var left = 0f
        private set
    var top = 0f
        private set
    var width = 0f
        private set
    var height = 0f
        private set

    /** the line the picture starts at, above it it's turned over */
    var seam = 0f
        private set

    // baseW and baseH are the picture filling its box with nothing pulled, centred on it; the box is the part that shows
    fun set(baseW: Float, baseH: Float, boxLeft: Float, boxTop: Float, boxW: Float, boxH: Float, drop: Float) {
        // what the box already cut off the picture's top stays cut off, so the picture follows the finger exactly
        val cut = (baseH - boxH) / 2f
        val ratio = shrink(baseW, baseH, cut, boxW, drop)
        width = baseW * ratio
        height = baseH * ratio
        seam = boxTop + drop
        left = boxLeft + (boxW - width) / 2f
        top = seam - cut * ratio
    }

    companion object {
        // how much smaller the picture is at this pull, never narrower than its box
        fun shrink(baseW: Float, baseH: Float, cut: Float, boxW: Float, drop: Float): Float {
            if (drop <= 0f || baseW <= 0f || baseH - cut <= 0f) return 1f
            return max(boxW / baseW, 1f - drop / (baseH - cut)).coerceIn(0.01f, 1f)
        }
    }
}
