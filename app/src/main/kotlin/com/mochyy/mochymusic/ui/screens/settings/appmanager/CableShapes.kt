// the way each cable runs: sideways between columns, straight down the sound's chain, and around the effects that are off

package com.mochyy.mochymusic.ui.screens.settings.appmanager

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import com.mochyy.mochymusic.modules.graph.GraphRules
import com.mochyy.mochymusic.modules.graph.GraphWire
import com.mochyy.mochymusic.modules.graph.SignalNodes
import kotlin.math.abs

// how far beside a chain card the cable that skips it runs, and where it turns off under the card before, in dp
private const val AroundReach = 124f
private const val AroundTurn = 16f
private const val AroundCorner = 10f

/** the cable's path into [out], which is reused every frame */
internal fun fillCable(out: Path, wire: GraphWire, from: Offset, to: Offset, density: Float): Path = when {
    wire.socket != SignalNodes.Signal -> fillWirePath(out, from, to, density)
    goesAround(wire, from, to, density) -> fillAround(out, from, to, density)
    else -> fillChainPath(out, from, to, density)
}

internal fun fillWirePath(out: Path, from: Offset, to: Offset, density: Float): Path {
    val dx = sidewaysReach(from, to, density)
    out.reset()
    out.moveTo(from.x, from.y)
    out.cubicTo(from.x + dx, from.y, to.x - dx, to.y, to.x, to.y)
    return out
}

/** down out of a chain port and down into the next, a straight line while the two cards sit under each other */
internal fun fillChainPath(out: Path, from: Offset, to: Offset, density: Float): Path {
    out.reset()
    out.moveTo(from.x, from.y)
    if (isStraightDown(from, to, density)) {
        out.lineTo(to.x, to.y)
    } else {
        val dy = downReach(from, to, density)
        out.cubicTo(from.x, from.y + dy, to.x, to.y - dy, to.x, to.y)
    }
    return out
}

private fun fillAround(out: Path, from: Offset, to: Offset, density: Float): Path {
    val side = from.x + AroundReach * density
    val top = from.y + AroundTurn * density
    val bottom = to.y - AroundTurn * density
    val r = AroundCorner * density
    out.reset()
    out.moveTo(from.x, from.y)
    out.lineTo(from.x, top - r)
    out.quadraticTo(from.x, top, from.x + r, top)
    out.lineTo(side - r, top)
    out.quadraticTo(side, top, side, top + r)
    out.lineTo(side, bottom - r)
    out.quadraticTo(side, bottom, side - r, bottom)
    out.lineTo(to.x + r, bottom)
    out.quadraticTo(to.x, bottom, to.x, bottom + r)
    out.lineTo(to.x, to.y)
    return out
}

/** the same path as a few points, for finding the cable under a finger and its middle */
internal fun cablePoints(wire: GraphWire, from: Offset, to: Offset, density: Float): List<Offset> = when {
    wire.socket != SignalNodes.Signal -> {
        val reach = Offset(sidewaysReach(from, to, density), 0f)
        curvePoints(from, from + reach, to - reach, to)
    }
    goesAround(wire, from, to, density) -> {
        val side = from.x + AroundReach * density
        val top = from.y + AroundTurn * density
        val bottom = to.y - AroundTurn * density
        listOf(from, Offset(from.x, top), Offset(side, top), Offset(side, bottom), Offset(to.x, bottom), to)
    }
    isStraightDown(from, to, density) -> listOf(from, to)
    else -> {
        val reach = Offset(0f, downReach(from, to, density))
        curvePoints(from, from + reach, to - reach, to)
    }
}

/** the point halfway along [points] */
internal fun middleOf(points: List<Offset>): Offset {
    var left = points.zipWithNext { a, b -> (b - a).getDistance() }.sum() / 2f
    points.zipWithNext { a, b ->
        val length = (b - a).getDistance()
        if (length > 0f && left <= length) return a + (b - a) * (left / length)
        left -= length
    }
    return points.last()
}

/** the cable a world point lands on, within a finger's reach; the ones that can't be cut can't be picked */
internal fun GraphEditorState.wireAt(world: Offset, wires: List<GraphWire>, density: Float): GraphWire? {
    val reach = 18f * density / zoom
    return wires.filterNot(GraphRules::isLocked)
        .mapNotNull { wire ->
            val from = outSocket(wire.from, wire.socket) ?: return@mapNotNull null
            val to = inSocket(wire.to) ?: return@mapNotNull null
            wire to distanceTo(world, cablePoints(wire, from, to, density))
        }
        .filter { it.second < reach }
        .minByOrNull { it.second }?.first
}

private fun distanceTo(point: Offset, line: List<Offset>): Float = line.zipWithNext { a, b ->
    val along = b - a
    val length = along.getDistanceSquared()
    val t = if (length == 0f) 0f else (((point.x - a.x) * along.x + (point.y - a.y) * along.y) / length).coerceIn(0f, 1f)
    (a + along * t - point).getDistance()
}.min()

private fun curvePoints(from: Offset, c1: Offset, c2: Offset, to: Offset): List<Offset> = (0..CurveSteps).map { i ->
    val t = i / CurveSteps.toFloat()
    val u = 1f - t
    from * (u * u * u) + c1 * (3 * u * u * t) + c2 * (3 * u * t * t) + to * (t * t * t)
}

private const val CurveSteps = 24

private fun sidewaysReach(from: Offset, to: Offset, density: Float) = maxOf(64f * density, abs(to.x - from.x) * 0.45f)

private fun downReach(from: Offset, to: Offset, density: Float) = maxOf(40f * density, abs(to.y - from.y) * 0.45f)

private fun isStraightDown(from: Offset, to: Offset, density: Float) = abs(to.x - from.x) < 28f * density && to.y > from.y

// only while the cards still stand under each other, a node someone dragged away gets a plain curve
private fun goesAround(wire: GraphWire, from: Offset, to: Offset, density: Float): Boolean =
    SignalNodes.passesBy(wire) && isStraightDown(from, to, density) && to.y - from.y > (AroundTurn + AroundCorner) * 2f * density
