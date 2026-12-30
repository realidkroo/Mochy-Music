package com.mochyy.mochymusic.ui.overlay

import com.mochyy.mochymusic.modules.skin.OverlayMotion
import com.mochyy.mochymusic.modules.skin.OverlayWay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// where an overlay's pieces go: down onto things, up past them, or around the screen
class OverlaySkyTest {

    private val card = LandingEdge(100f, 400f, Pile(width = 200f, deepest = 9f, seed = 2, corner = 12f))

    private fun sky(motion: OverlayMotion) = OverlaySky(60, motion).apply { resize(400f, 800f) }

    private fun OverlaySky.run(seconds: Float, each: () -> Unit = {}) = repeat((seconds * 60).toInt()) {
        step(1f / 60f, listOf(card))
        each()
    }

    @Test
    fun evenFastRainHitsTheCard() {
        val rain = sky(OverlayMotion(size = 26f, speed = 820f, wind = 60f, aims = true))
        var hits = 0
        rain.onLand = { edge, at, _ ->
            assertEquals(card, edge)
            assertTrue(at in 0f..1f)
            hits++
        }
        rain.run(5f)
        assertTrue("only $hits drops hit it", hits > 8)
    }

    @Test
    fun rainLeansWithTheWind() {
        val rain = sky(OverlayMotion(size = 26f, speed = 820f, wind = 200f, aims = true))
        rain.run(1f)
        // clockwise from straight down is to the left, so to the right is minus; one that just started over is still straight
        assertTrue(rain.turn.all { it <= 0f && it > -60f })
        assertTrue(rain.turn.count { it < -3f } > 40)
    }

    @Test
    fun whatRisesNeverLandsAndComesBack() {
        val bubbles = sky(OverlayMotion(size = 30f, speed = 46f, way = OverlayWay.Up))
        bubbles.onLand = { _, _, _ -> throw AssertionError("a bubble landed") }
        bubbles.run(60f) { assertTrue(bubbles.y.all { it > -60f && it < 1_300f }) }
        assertTrue(bubbles.y.any { it in 0f..800f })
    }

    @Test
    fun whatFliesAroundStaysOnTheScreen() {
        val flies = sky(OverlayMotion(size = 12f, speed = 24f, way = OverlayWay.Around, sway = 14f, twinkle = 1f))
        flies.run(60f) {
            assertTrue(flies.x.all { it in -20f..420f } && flies.y.all { it in -20f..820f })
        }
        assertTrue((0 until flies.count).all { flies.alphaOf(it) in 0f..1f })
    }
}
