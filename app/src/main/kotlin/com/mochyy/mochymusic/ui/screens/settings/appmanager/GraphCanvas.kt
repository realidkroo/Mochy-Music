// the app manager's canvas: a dot grid that pans and pinches, and the world of nodes and cables moving over it as one layer

package com.mochyy.mochymusic.ui.screens.settings.appmanager

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.modules.graph.GraphWire
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.modules.graph.Spot
import com.mochyy.mochymusic.modules.graph.StackRow
import com.mochyy.mochymusic.ui.component.damageBoundary
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.utils.HighRefreshWhile
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** everything the canvas hands back to the screen */
internal class GraphActions(
    val moveNode: (String, Spot) -> Unit,
    val removeNode: (Slot) -> Unit,
    val openProfile: () -> Unit,
    val setOffline: (Boolean) -> Unit,
    val addModules: () -> Unit,
    val openPack: (PackRowData) -> Unit,
    val openLoose: () -> Unit,
    val openSlot: (Slot) -> Unit,
    val reorder: (Slot, List<String>) -> Unit,
    val manage: (StackRow) -> Unit,
    val connect: (String, String, String) -> Unit,
    val disconnect: (GraphWire) -> Unit,
    /** a cable let go on empty canvas, or a long press there: the add sheet opens at that spot, filtered when a port started it */
    val addAt: (Spot, Slot?) -> Unit,
    /** a slot folded out into a node per source, or back */
    val setSplit: (Slot, Boolean) -> Unit,
    /** a tap on audio lab, an effect, the dac, an output or the player */
    val openSignal: (String) -> Unit,
    /** a quality picked on a split slot's quality node: slot, source, option */
    val pickQuality: (Slot, String, String) -> Unit,
)

private const val FirstCards = 6
private const val CardsPerFrame = 4

@Composable
internal fun GraphCanvas(
    state: GraphEditorState,
    ui: GraphUi,
    spots: Map<String, Spot>,
    deleteZoneBottomPx: Float,
    actions: GraphActions,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val graph = ui.graph
    val currentGraph by rememberUpdatedState(graph)
    val currentActions by rememberUpdatedState(actions)
    val currentOffline by rememberUpdatedState(ui.offline)
    val drags = remember(state, density, haptic) { CableDrags(state, density, haptic, { currentGraph }, { currentActions }) }
    val live = remember(ui.slots) { ui.slots.values.filter { it.live }.map { it.slot }.toSet() }
    val resting = remember(graph) { GraphScene.resting(graph) }

    // a few cards a frame, the ones a phone opens on first: all of them at once is one long frame in the middle of the page sliding in
    var mounted by remember { mutableIntStateOf(FirstCards) }
    LaunchedEffect(Unit) {
        while (mounted < currentGraph.nodes.size) {
            withFrameNanos {}
            mounted += CardsPerFrame
        }
        mounted = Int.MAX_VALUE
    }
    val lastSpots = remember { mutableMapOf<String, Spot>() }

    // nodes follow the layout only when layout actually changes, so dropping a dragged node never snaps back a frame
    SideEffect {
        spots.forEach { (id, spot) ->
            if (id == state.draggingNode) return@forEach
            val px = Offset(spot.x * density, spot.y * density)
            if (id !in state.nodeSpots || lastSpots[id] != spot) {
                lastSpots[id] = spot
                if (state.nodeSpots[id] != px) state.nodeSpots[id] = px
            }
        }
        state.nodeSpots.keys.filter { it !in spots }.forEach { gone ->
            state.nodeSpots.remove(gone)
            state.nodeSizes.remove(gone)
            lastSpots.remove(gone)
        }
    }
    HighRefreshWhile { state.gesturing || state.draggingNode != null || state.wireDrag != null }

    fun toSpot(world: Offset) = Spot(world.x / density, world.y / density)

    val worldWidth = ((spots.values.maxOfOrNull { it.x } ?: 0f) + 900f).dp
    val worldHeight = ((spots.values.maxOfOrNull { it.y } ?: 0f) + 1500f).dp

    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { state.viewport = it }
            .damageBoundary()
            .dotGrid(state)
            .pointerInput(Unit) {
                var lastTap = 0L
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // a node, its rows and its ports handle their own touches
                    if (down.isConsumed || state.hitNode(down.position) != null) return@awaitEachGesture
                    state.gesturing = true
                    try {
                        val slop = viewConfiguration.touchSlop
                        var outcome = 0 // 0 long press, 1 lifted, 2 moving
                        var movePos = down.position
                        var multiTouch = false
                        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) { outcome = 1; return@withTimeoutOrNull }
                                if (pressed.size > 1) { multiTouch = true; outcome = 2; return@withTimeoutOrNull }
                                movePos = pressed.first().position
                                if ((movePos - down.position).getDistance() > slop) { outcome = 2; return@withTimeoutOrNull }
                            }
                        }
                        when (outcome) {
                            0 -> {
                                state.heldNode = null
                                state.selectedWire = null
                                currentActions.addAt(toSpot(state.screenToWorld(down.position)), null)
                                // the rest of this press belongs to the sheet that just opened
                                while (awaitPointerEvent().changes.any { it.pressed }) Unit
                            }
                            1 -> {
                                val now = down.uptimeMillis
                                if (now - lastTap < 320) {
                                    // a second tap: back to 100 % here, or everything in view if it already is
                                    scope.launch {
                                        if (state.zoom < 0.95f) {
                                            val world = state.screenToWorld(down.position)
                                            state.animateTo(down.position - world, 1f)
                                        } else state.frameAll()
                                    }
                                    lastTap = 0L
                                } else {
                                    lastTap = now
                                    state.heldNode = null
                                    val picked = state.wireAt(state.screenToWorld(down.position), currentGraph.wires, density)
                                    state.selectedWire = picked
                                    state.focusedSlot = picked?.slot
                                }
                            }
                            else -> {
                                state.selectedWire = null
                                state.heldNode = null
                                if (!multiTouch) state.pan += (movePos - down.position)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    if (pressed.size > 1) {
                                        state.zoomAround(event.calculateCentroid(useCurrent = true), event.calculateZoom())
                                        state.pan += event.calculatePan()
                                    } else {
                                        state.pan += pressed.first().positionChange()
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    } finally {
                        state.gesturing = false
                    }
                }
            },
    ) {
        Box(
            Modifier
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .size(worldWidth, worldHeight)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = state.pan.x
                    translationY = state.pan.y
                    scaleX = state.zoom
                    scaleY = state.zoom
                },
        ) {
            Spacer(
                Modifier
                    .matchParentSize()
                    .graphWires(state, { currentGraph.wires.filterNot { it == drags.hidden } }, { live }, { resting }, { currentOffline }),
            )
            for (node in graph.nodes.take(mounted)) {
                key(node.id) { CanvasNode(node, ui, actions, drags, state, deleteZoneBottomPx) }
            }
            state.selectedWire?.takeIf { it in graph.wires }?.let { wire -> CutBadge(state, wire, density) { actions.disconnect(wire); state.selectedWire = null } }
        }
    }
}

// the picked cable's cut pill, sitting halfway along it
@Composable
private fun CutBadge(state: GraphEditorState, wire: GraphWire, density: Float, onCut: () -> Unit) {
    Box(
        Modifier
            .offset {
                val from = state.outSocket(wire.from, wire.socket) ?: Offset.Zero
                val to = state.inSocket(wire.to) ?: Offset.Zero
                val mid = middleOf(cablePoints(wire, from, to, density))
                IntOffset((mid.x - 15f * density).roundToInt(), (mid.y - 15f * density).roundToInt())
            }
            .size(30.dp)
            .clip(CircleShape)
            .background(GraphColors.Delete)
            .clickable(onClick = onCut)
            .drawWithCache {
                val c = GraphColors.DeleteInk
                val s = 6.5.dp.toPx()
                onDrawBehind {
                    drawLine(c, center - Offset(s, s), center + Offset(s, s), 2.dp.toPx(), StrokeCap.Round)
                    drawLine(c, center - Offset(s, -s), center + Offset(s, -s), 2.dp.toPx(), StrokeCap.Round)
                }
            },
    )
}

// the dots: one small tile repeated by a shader, moved and scaled with the camera in draw so panning never recomposes
private fun Modifier.dotGrid(state: GraphEditorState): Modifier = drawWithCache {
    val step = 24.dp.toPx().roundToInt().coerceAtLeast(8)
    val bitmap = android.graphics.Bitmap.createBitmap(step, step, android.graphics.Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(bitmap).drawCircle(
        step / 2f, step / 2f, 1.2.dp.toPx(),
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = GraphColors.Dot.toArgb() },
    )
    val shader = android.graphics.BitmapShader(bitmap, android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT)
    val brush = ShaderBrush(shader)
    val matrix = android.graphics.Matrix()
    onDrawBehind {
        drawRect(GraphColors.Canvas)
        matrix.setScale(state.zoom, state.zoom)
        matrix.postTranslate(state.pan.x, state.pan.y)
        shader.setLocalMatrix(matrix)
        drawRect(brush)
    }
}
