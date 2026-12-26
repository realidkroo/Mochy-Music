// where every piece of an overlay is and the bits that fly when one lands or a pile gets hit, plain numbers in dp so it can be tested off a phone

package com.mochyy.mochymusic.ui.overlay

import com.mochyy.mochymusic.modules.skin.OverlayMotion
import com.mochyy.mochymusic.modules.skin.OverlayWay
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** an edge things can land on, where it is right now and what's already lying there */
internal class LandingEdge(val left: Float, val top: Float, val pile: Pile)

internal class OverlaySky(val count: Int, private val motion: OverlayMotion, seed: Int = 7) {
    val x = FloatArray(count)
    val y = FloatArray(count)

    /** 0 is far away, small and slow, 1 is right in front of the screen */
    val near = FloatArray(count)
    val turn = FloatArray(count)

    /** a random number each piece keeps, for which picture or colour it has */
    val kind = IntArray(count)
    private val over = FloatArray(count)
    private val phase = FloatArray(count)
    private val own = FloatArray(count)
    private val lands = BooleanArray(count)

    private val random = Random(seed)
    private var width = 0f
    private var height = 0f
    private var clock = 0f

    // big pieces start and leave further outside, so none pops in at an edge
    private val margin = motion.size + 4f

    /** a piece came down on an edge at [at], 0 to 1 along it, [much] is what it adds to a pile */
    var onLand: (edge: LandingEdge, at: Float, much: Float) -> Unit = { _, _, _ -> }

    fun resize(w: Float, h: Float) {
        if (w == width && h == height) return
        val first = width == 0f
        width = w
        height = h
        if (!first) return
        for (i in 0 until count) {
            respawn(i)
            // some are already on their way, or the first ones would come in as one curtain
            val along = random.nextFloat()
            y[i] = when (motion.way) {
                OverlayWay.Down -> along * h * 1.1f - h * 0.6f
                OverlayWay.Up -> h * 1.6f - along * h * 1.1f
                OverlayWay.Around -> along * h
            }
        }
    }

    fun sizeOf(i: Int): Float = motion.size * depthSize(i)

    private fun depthSize(i: Int) = motion.smallest + near[i] * near[i] * (1f - motion.smallest)

    fun alphaOf(i: Int): Float {
        val steady = min(1f, motion.faintest + near[i] * 0.52f)
        val lit = if (motion.twinkle == 0f) 1f else 1f - motion.twinkle * (0.5f + 0.5f * sin(clock * (1.1f + own[i] * 1.6f) + phase[i] * 3f))
        // rising ones fade out before the top instead of sliding off it
        val leaving = if (motion.way == OverlayWay.Up) (y[i] / (height * 0.16f)).coerceIn(0f, 1f) else 1f
        return steady * lit * leaving
    }

    /** how much of its face shows while it turns over, minus is its back */
    fun faceOf(i: Int): Float {
        if (motion.flutter == 0f) return 1f
        val face = cos(over[i])
        // never quite edge on, a leaf that vanishes for a frame looks like a glitch
        return if (face < 0f) min(face, -0.24f) else max(face, 0.24f)
    }

    fun step(seconds: Float, edges: List<LandingEdge>) {
        clock += seconds
        // slow gusts, two waves that never quite line up
        val gust = motion.wind * (1f + 0.77f * sin(clock * 0.31f) + 0.42f * sin(clock * 0.83f + 1.3f))
        for (i in 0 until count) move(i, seconds, gust, edges)
        stepPowder(seconds)
    }

    private fun move(i: Int, seconds: Float, gust: Float, edges: List<LandingEdge>) {
        val depth = 0.35f + near[i] * 0.65f
        val before = y[i]
        val along = motion.speed * (0.28f + 0.72f * depth)
        var vx = gust * depth + sin(clock * (0.7f + own[i]) + phase[i]) * motion.sway * depth
        val vy = when (motion.way) {
            OverlayWay.Down -> along
            OverlayWay.Up -> -along
            OverlayWay.Around -> {
                // a heading that wanders by itself, so it never flies a circle twice
                val heading = phase[i] + clock * (own[i] - 0.5f) + 1.4f * sin(clock * 0.6f + phase[i] * 2f)
                vx += cos(heading) * along
                sin(heading) * along
            }
        }
        x[i] += vx * seconds
        y[i] += vy * seconds
        if (motion.aims) turn[i] = atan2(-vx, vy) * Degrees else turn[i] += (own[i] - 0.5f) * 2f * motion.spin * seconds
        over[i] += (0.6f + own[i] * 0.8f) * motion.flutter * FullTurn * seconds
        when (motion.way) {
            OverlayWay.Down -> if (lands[i] && landed(i, before, edges) || y[i] > height + margin) return respawn(i)
            OverlayWay.Up -> if (y[i] < -margin) return respawn(i)
            OverlayWay.Around -> y[i] = wrapped(y[i], height)
        }
        x[i] = wrapped(x[i], width)
    }

    private fun wrapped(at: Float, far: Float): Float = when {
        at < -margin -> at + far + 2f * margin
        at > far + margin -> at - far - 2f * margin
        else -> at
    }

    private fun landed(i: Int, before: Float, edges: List<LandingEdge>): Boolean {
        for (edge in edges) {
            val along = x[i] - edge.left
            if (along < 0f || along > edge.pile.width) continue
            val at = along / edge.pile.width
            val top = edge.top + edge.pile.edgeAt(along) - edge.pile.heightAt(at)
            if (before <= top && y[i] >= top) {
                // a pile grows by how much comes down, not by how big the pictures are
                onLand(edge, at, 2.6f + near[i] * near[i] * 7.4f)
                return true
            }
        }
        return false
    }

    private fun respawn(i: Int) {
        x[i] = random.nextFloat() * (width + 2f * margin) - margin
        y[i] = if (motion.way == OverlayWay.Up) height + margin + random.nextFloat() * 60f else -margin - random.nextFloat() * 60f
        // more far ones than near ones, so it reads as deep instead of busy
        val r = random.nextFloat()
        near[i] = r * sqrt(r)
        // the rest pass in front of everything, or it would never rain on the lower half of the screen
        lands[i] = near[i] > LandsFrom && random.nextFloat() < LandingShare
        // without any spin they stay the way they were drawn
        turn[i] = if (motion.spin == 0f) 0f else random.nextFloat() * 360f
        over[i] = random.nextFloat() * FullTurn
        phase[i] = random.nextFloat() * FullTurn
        own[i] = random.nextFloat()
        kind[i] = random.nextInt(1_000)
    }

    // ---- powder and drops ---------------------------------------------------------------------------

    val powderX = FloatArray(MostPowder)
    val powderY = FloatArray(MostPowder)
    val powderSize = FloatArray(MostPowder)

    /** 1 as it flies off, 0 once it's gone */
    val powderLife = FloatArray(MostPowder)
    private val powderVx = FloatArray(MostPowder)
    private val powderVy = FloatArray(MostPowder)
    private var next = 0

    val powderFlying: Boolean get() = powderLife.any { it > 0f }

    /** dust off a pile that got hit */
    fun puff(atX: Float, atY: Float, vx: Float, vy: Float, amount: Int) = repeat(amount) {
        val i = nextPowder()
        powderX[i] = atX + (random.nextFloat() - 0.5f) * 10f
        powderY[i] = atY + (random.nextFloat() - 0.5f) * 8f
        powderVx[i] = vx + (random.nextFloat() - 0.5f) * 190f
        powderVy[i] = vy - random.nextFloat() * 120f
        powderSize[i] = 1.2f + random.nextFloat() * 2.6f
        powderLife[i] = 0.75f + random.nextFloat() * 0.25f
    }

    /** a drop that hits something and bounces up as a few tiny ones */
    fun splash(atX: Float, atY: Float) = repeat(2 + random.nextInt(2)) {
        val i = nextPowder()
        powderX[i] = atX
        powderY[i] = atY - 1f
        powderVx[i] = (random.nextFloat() - 0.5f) * 130f
        powderVy[i] = -50f - random.nextFloat() * 90f
        powderSize[i] = 0.7f + random.nextFloat() * 0.8f
        powderLife[i] = 0.35f + random.nextFloat() * 0.2f
    }

    private fun nextPowder(): Int = next.also { next = (next + 1) % MostPowder }

    private fun stepPowder(seconds: Float) {
        val drag = max(0f, 1f - 2.4f * seconds)
        for (i in 0 until MostPowder) {
            if (powderLife[i] <= 0f) continue
            powderVx[i] *= drag
            powderVy[i] = min(powderVy[i] + 620f * seconds, 420f)
            powderX[i] += powderVx[i] * seconds
            powderY[i] += powderVy[i] * seconds
            powderLife[i] = max(0f, powderLife[i] - 1.35f * seconds)
        }
    }

    companion object {
        const val MostPowder = 140
        private const val LandsFrom = 0.12f
        private const val LandingShare = 0.5f
        private const val FullTurn = 2f * PI.toFloat()
        private const val Degrees = 180f / PI.toFloat()
    }
}
