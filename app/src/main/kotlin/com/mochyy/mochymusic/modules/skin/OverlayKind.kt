// the simulations an overlay can start from; each one is only a set of numbers, so a module can change any of them

package com.mochyy.mochymusic.modules.skin

import androidx.compose.ui.graphics.Color

internal enum class OverlayKind(
    val wire: String,
    val motion: OverlayMotion,
    val shape: OverlayShape,
    /** how many pieces there are with amount at 1 */
    val count: Int,
    val colors: List<Color>,
    val splash: Boolean = false,
    val piles: Boolean = false,
) {
    /** a module's own pictures without a kind, drifting down */
    Plain(
        "plain", OverlayMotion(size = 18f, speed = 80f, sway = 20f, wind = 8f, spin = 40f, faintest = 0.6f),
        OverlayShape.Dot, 40, listOf(Color.White),
    ),
    Rain(
        "rain", OverlayMotion(size = 38f, speed = 820f, wind = 60f, aims = true, faintest = 0.26f, smallest = 0.45f),
        OverlayShape.Streak, 120, listOf(Color(0xFFBBD6F2)), splash = true,
    ),
    Snow(
        "snow", OverlayMotion(size = 10f, speed = 86f, sway = 15f, wind = 8f, spin = 30f, smallest = 0.26f),
        OverlayShape.Dot, 86, listOf(Color.White), piles = true,
    ),
    Leaves(
        "leaves", OverlayMotion(size = 26f, speed = 78f, sway = 42f, wind = 22f, spin = 70f, flutter = 0.35f, faintest = 0.75f),
        OverlayShape.Leaf, 30, listOf(Color(0xFFD9772B), Color(0xFFB5482A), Color(0xFFE0A93B), Color(0xFF8A5A2B)),
    ),
    Petals(
        "petals", OverlayMotion(size = 14f, speed = 58f, sway = 34f, wind = 16f, spin = 50f, flutter = 0.4f, faintest = 0.6f),
        OverlayShape.Petal, 36, listOf(Color(0xFFFFC1D6), Color(0xFFFFD9E5), Color(0xFFF79BBB)),
    ),
    Confetti(
        "confetti", OverlayMotion(size = 9f, speed = 150f, sway = 24f, spin = 200f, flutter = 1.4f, faintest = 0.7f),
        OverlayShape.Paper, 60, listOf(Color(0xFFFF5C7A), Color(0xFFFFC53D), Color(0xFF3DD68C), Color(0xFF4DA3FF), Color(0xFFB47CFF)),
    ),
    Bubbles(
        "bubbles", OverlayMotion(size = 30f, speed = 46f, way = OverlayWay.Up, sway = 20f, wind = 4f, faintest = 0.4f, smallest = 0.3f),
        OverlayShape.Bubble, 24, listOf(Color(0xFFD6ECFF)),
    ),
    Fireflies(
        "fireflies", OverlayMotion(size = 18f, speed = 24f, way = OverlayWay.Around, sway = 14f, twinkle = 0.9f, faintest = 0.75f),
        OverlayShape.Glow, 34, listOf(Color(0xFFFFE07A)),
    ),
    ;

    companion object {
        /** the kind a module names, plain for one this mochy doesn't know yet */
        fun of(raw: String?): OverlayKind = entries.firstOrNull { it.wire == raw?.trim()?.lowercase() } ?: Plain
    }
}
