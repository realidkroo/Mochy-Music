// the graph on the animation curves page: a drawn curve is bent by its two handles, a spring shows its shape against the seconds

package com.mochyy.mochymusic.ui.screens.gesture

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.motion.MotionCurve
import com.mochyy.mochymusic.ui.motion.MotionReach

private val GraphInset = 20.dp
private val HandleRadius = 9.dp

// a finger this close to a handle picks it up, anything further scrolls the page
private val HandleReach = 44.dp

// steps along the line, enough that a bounce stays smooth
private const val GraphSteps = 96

// a spring is drawn against at least this many seconds, so a longer one visibly takes longer
private const val SpringWindow = 0.9f

private val GridColor = Color.White.copy(alpha = 0.09f)
private val ArmColor = Color.White.copy(alpha = 0.35f)

/** where values land on the graph: [low] to [high] from the bottom up, 0 to 1 of the time from the left */
private class GraphSpace(size: Size, density: Density, private val low: Float, private val high: Float) {
    private val inset = with(density) { GraphInset.toPx() }
    private val width = (size.width - inset * 2f).coerceAtLeast(1f)
    private val height = (size.height - inset * 2f).coerceAtLeast(1f)

    fun at(x: Float, y: Float) = Offset(inset + x * width, inset + (high - y) / (high - low) * height)
    fun xOf(px: Float) = (px - inset) / width
    fun yOf(px: Float) = high - (px - inset) / height * (high - low)
}

private fun MotionCurve.window(): Float = if (isSpring) maxOf(SpringWindow, settleSeconds * 1.05f) else seconds

/** [played] is only read while drawing; [onDone] comes when the finger lets a handle go */
@Composable
internal fun MotionCurveGraph(
    curve: MotionCurve,
    bounces: Boolean,
    played: () -> Float,
    onChange: (MotionCurve) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val currentCurve by rememberUpdatedState(curve)
    val currentOnChange by rememberUpdatedState(onChange)
    val currentOnDone by rememberUpdatedState(onDone)
    val low = if (bounces) MotionReach.start else 0f
    val high = if (bounces) MotionReach.endInclusive else 1f
    val label = stringResource(R.string.motion_graph)

    Box(
        modifier
            .semantics { contentDescription = label }
            .pointerInput(curve.isSpring, low, high) {
                if (currentCurve.isSpring) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val space = GraphSpace(Size(size.width.toFloat(), size.height.toFloat()), this, low, high)
                    val toFirst = (space.at(currentCurve.x1, currentCurve.y1) - down.position).getDistance()
                    val toSecond = (space.at(currentCurve.x2, currentCurve.y2) - down.position).getDistance()
                    if (minOf(toFirst, toSecond) > HandleReach.toPx()) return@awaitEachGesture
                    val first = toFirst <= toSecond
                    down.consume()
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    // the handle keeps its distance to the finger, so picking it up doesn't make it jump
                    val from = if (first) space.at(currentCurve.x1, currentCurve.y1) else space.at(currentCurve.x2, currentCurve.y2)
                    val grip = from - down.position
                    drag(down.id) { change ->
                        change.consume()
                        val spot = change.position + grip
                        val x = space.xOf(spot.x).coerceIn(0f, 1f)
                        val y = space.yOf(spot.y).coerceIn(low, high)
                        currentOnChange(if (first) currentCurve.copy(x1 = x, y1 = y) else currentCurve.copy(x2 = x, y2 = y))
                    }
                    currentOnDone()
                }
            },
    ) {
        Spacer(
            Modifier.fillMaxSize().drawWithCache {
                val space = GraphSpace(size, this, low, high)
                val line = curvePath(curve, space)
                val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()))
                val hair = 1.dp.toPx()
                onDrawBehind {
                    for (step in 0..4) drawLine(GridColor, space.at(step / 4f, low), space.at(step / 4f, high), hair)
                    listOf(0f, 1f).forEach { drawLine(ArmColor, space.at(0f, it), space.at(1f, it), hair, pathEffect = dashes) }
                    if (!curve.isSpring) {
                        listOf(space.at(0f, 0f) to space.at(curve.x1, curve.y1), space.at(1f, 1f) to space.at(curve.x2, curve.y2)).forEach { (end, handle) ->
                            drawLine(ArmColor, end, handle, 2.dp.toPx(), StrokeCap.Round)
                        }
                    }
                    drawPath(line, Color.White, style = stroke)
                    if (!curve.isSpring) {
                        listOf(space.at(curve.x1, curve.y1), space.at(curve.x2, curve.y2)).forEach { handle ->
                            drawCircle(Color.White, HandleRadius.toPx(), handle)
                            drawCircle(FrameFill, HandleRadius.toPx() - 3.dp.toPx(), handle)
                        }
                    }
                }
            },
        )
        // the travelling dot has a layer of its own, so the line isn't drawn again every frame
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                val time = played()
                val now = currentCurve
                val spot = GraphSpace(size, this, low, high).at(time / now.window(), now.valueAt(time))
                drawCircle(Color.White.copy(alpha = 0.22f), 10.dp.toPx(), spot)
                drawCircle(Color.White, 5.dp.toPx(), spot)
            },
        )
    }
}

private fun curvePath(curve: MotionCurve, space: GraphSpace): Path = Path().apply {
    val window = curve.window()
    val start = space.at(0f, 0f)
    moveTo(start.x, start.y)
    for (step in 1..GraphSteps) {
        val x = step / GraphSteps.toFloat()
        val spot = space.at(x, curve.valueAt(x * window))
        lineTo(spot.x, spot.y)
    }
}

/** just the line, for a small picture of a curve */
internal fun Modifier.curveLine(curve: MotionCurve, color: Color): Modifier = drawWithCache {
    val width = 2.5.dp.toPx()
    val line = Path().apply {
        val window = if (curve.isSpring) curve.settleSeconds else curve.seconds
        val top = size.height * 0.24f
        val foot = size.height - width
        moveTo(width, foot)
        for (step in 1..GraphSteps / 2) {
            val x = step / (GraphSteps / 2f)
            lineTo(width + x * (size.width - width * 2f), foot + (top - foot) * curve.valueAt(x * window))
        }
    }
    val stroke = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    onDrawBehind { drawPath(line, color, style = stroke) }
}
