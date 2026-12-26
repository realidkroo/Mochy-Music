package com.mochyy.mochymusic.ui.utils

import kotlin.math.abs
import kotlin.math.sign

// how much of each move the band lets through right at the edge, the iphone's own number
private const val Give = 0.55f

// the iphone's rubber band: the further past the end, the less each move adds, never more than reach
internal fun rubberBand(over: Float, reach: Float): Float {
    if (over == 0f) return 0f
    val d = abs(over)
    return sign(over) * (1f - 1f / (d * Give / reach + 1f)) * reach
}

// how far a finger had to go for the band to show this much, so one caught mid bounce carries on from there
internal fun rubberBandPull(shown: Float, reach: Float): Float {
    if (shown == 0f || reach <= 0f) return 0f
    val d = abs(shown).coerceAtMost(reach * 0.95f)
    return sign(shown) * d * reach / (Give * (reach - d))
}
