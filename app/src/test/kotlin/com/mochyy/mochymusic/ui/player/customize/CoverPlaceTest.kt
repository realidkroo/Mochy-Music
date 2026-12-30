package com.mochyy.mochymusic.ui.player.customize

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverPlaceTest {
    private val screen = 393f
    private val tallness = 537f

    private fun square(drop: Float) = CoverPlace().apply { set(tallness, tallness, 0f, 0f, screen, tallness, drop) }

    @Test
    fun `nothing pulled fills the box as before`() {
        val place = square(0f)
        assertEquals(tallness, place.width, 0.01f)
        assertEquals(0f, place.top, 0.01f)
        assertEquals((screen - tallness) / 2f, place.left, 0.01f)
    }

    @Test
    fun `a square picture shrinks until it is whole and slides on from there`() {
        val half = square(72f)
        assertEquals(72f, half.top, 0.01f)
        assertEquals(tallness, half.top + half.height, 0.01f)
        val whole = square(coverDropWhole(screen, tallness)!!)
        assertEquals(screen, whole.width, 0.01f)
        assertEquals(0f, whole.left, 0.01f)
        val further = square(200f)
        assertEquals(screen, further.width, 0.01f)
        assertEquals(200f, further.top, 0.01f)
        assertTrue(further.top + further.height > tallness)
    }

    @Test
    fun `a tall clip follows the finger and always reaches the bottom`() {
        // 9 to 16, wider than the box needs nothing and cut at its top already
        val tall = screen * 16f / 9f
        val cut = (tall - tallness) / 2f
        for (drop in listOf(0f, 20f, 90f, 200f)) {
            val place = CoverPlace().apply { set(screen, tall, 0f, 0f, screen, tallness, drop) }
            assertEquals(screen, place.width, 0.01f)
            assertEquals(drop - cut, place.top, 0.01f)
            assertTrue(place.top + place.height >= tallness - 0.01f)
        }
    }

    @Test
    fun `the picture turned over always covers what the pull left empty`() {
        for ((w, h) in listOf(393f to 537f, 800f to 756f, 690f to 521f)) {
            val side = maxOf(w, h)
            val drop = coverDropMax(w, h)
            val place = CoverPlace().apply { set(side, side, 0f, 0f, w, h, drop) }
            assertTrue(place.top + place.height - place.seam >= drop)
            assertTrue(place.width >= w - 0.01f)
        }
    }

    @Test
    fun `a wide screen has no whole picture to stop at`() {
        assertNull(coverDropWhole(800f, 756f))
        assertEquals(144f, coverDropWhole(393f, 537f)!!, 0.01f)
    }
}
