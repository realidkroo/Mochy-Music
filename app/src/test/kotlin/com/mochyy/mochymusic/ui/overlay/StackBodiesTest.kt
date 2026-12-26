package com.mochyy.mochymusic.ui.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// the stack on the mini player: how many balls stand, and everything that brings it down
class StackBodiesTest {

    private fun ground() = StackBodies(tallest = 7, seed = 1).apply {
        shelves[0].run {
            left = 24f
            top = Top
            right = 376f
            bottom = Top + 56f
            radius = 28f
            solid = true
        }
    }

    private fun StackBodies.run(seconds: Float) = repeat((seconds * 60).toInt()) { step(1f / 60f) }

    private fun StackBodies.height() = Top - balls.filter { it.bond != null }.minOf { it.y - it.r }

    private fun StackBodies.add() {
        val r = StackBodies.sizeFor(standing)
        val top = balls.filter { it.bond != null }.minOfOrNull { it.y - it.r } ?: Top
        val ball = scoop(200f, top - r - 12f, r)
        run(0.2f)
        release(ball, 0f, 0f)
        run(1f)
    }

    private fun snowman(balls: Int) = ground().apply { repeat(balls) { add() } }

    @Test
    fun sevenStandAndStayUnderAHundredDp() {
        val snow = snowman(7)
        assertEquals(7, snow.standing)
        snow.run(10f)
        assertEquals(7, snow.standing)
        assertTrue("it's ${snow.height()} dp tall", snow.height() < 100f)
    }

    @Test
    fun theEighthBringsItDown() {
        val snow = snowman(7)
        var fell = false
        snow.onFell = { fell = true }
        snow.add()
        snow.run(5f)
        assertTrue(fell)
        assertTrue(snow.standing < 3)
    }

    @Test
    fun aThrownBallKnocksItOver() {
        val snow = snowman(3)
        var fell = false
        snow.onFell = { fell = true }
        val ball = snow.scoop(60f, Top - snow.height() / 2f, 6.5f)
        snow.release(ball, 1_500f, -60f)
        snow.run(1.5f)
        assertTrue(fell)
        assertTrue(snow.standing < 3)
    }

    @Test
    fun openingThePlayerClearsThePill() {
        val snow = snowman(5)
        snow.burst(620f)
        snow.shelves[0].solid = false
        snow.run(4f)
        assertEquals(0, snow.standing)
        assertTrue(snow.balls.isEmpty())
    }

    @Test
    fun scoopedSnowIsGoneAndFallsBackIn() {
        val pile = Pile(width = 160f, deepest = 9f, seed = 3, corner = 14f).apply { settle(1f) }
        val full = pile.fullness
        assertTrue(pile.scoop(0.5f, 10f, 0.9f) > 0f)
        val scooped = pile.fullness
        assertTrue(scooped < full)
        repeat(300) { pile.land((it % 40) / 40f, 0.6f) }
        assertTrue(pile.fullness > scooped)
    }

    private companion object {
        const val Top = 600f
    }
}
