// pulling cables by their ports: out of an output toward whatever it fits, or out of an input to unplug it or find what feeds it

package com.mochyy.mochymusic.ui.screens.settings.appmanager

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import com.mochyy.mochymusic.modules.graph.AppGraph
import com.mochyy.mochymusic.modules.graph.GraphRules
import com.mochyy.mochymusic.modules.graph.GraphWire
import com.mochyy.mochymusic.modules.graph.SignalNodes
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.modules.graph.SplitNodes
import com.mochyy.mochymusic.modules.graph.Spot

@Stable
internal class CableDrags(
    private val state: GraphEditorState,
    private val density: Float,
    private val haptic: HapticFeedback,
    private val graph: () -> AppGraph,
    private val actions: () -> GraphActions,
) {
    /** the plugged cable that's under the finger right now, drawn as the drag instead of where it was */
    var hidden by mutableStateOf<GraphWire?>(null)
        private set

    /** touching an output shows its dock's labels, dragging it pulls a cable that snaps to the nodes it fits */
    fun output(from: String, socket: String): Modifier = Modifier.pointerInput(from, socket) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            val slot = GraphRules.slotFor(from, socket) ?: SplitNodes.slotOf(from)
            val fits = GraphRules.targetsOf(graph(), from, socket)
            state.holdingPortDock = socket != SignalNodes.Signal
            state.focusedSlot = slot
            state.heldNode = null
            try {
                val drag = pull(
                    down,
                    begin = { state.outSocket(from, socket)?.let { WireDrag(from, socket, it, null, fits) to it } },
                    snapAt = { finger -> nearest(fits, finger, state::inSocket) },
                ) ?: return@awaitEachGesture
                when {
                    drag.snap != null -> actions().connect(from, socket, drag.snap)
                    // only a slot can be missing from the canvas, every other cable has just its own nodes to go to
                    Slot.fromNodeId(GraphRules.targetOf(from, socket)) != null -> actions().addAt(toSpot(state.wireFinger), slot)
                }
            } finally {
                state.holdingPortDock = false
                state.wireDrag = null
            }
        }
    }

    /** dragging a plugged input pulls its cable out, dragging an empty one looks for an output that feeds it */
    fun input(node: String): Modifier = Modifier.pointerInput(node) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            val (socket, feeders) = GraphRules.feedersOf(graph(), node) ?: return@awaitEachGesture
            val plugged = graph().wires.firstOrNull { it.to == node && !GraphRules.isLocked(it) }
            state.focusedSlot = SplitNodes.slotOf(node)
            state.heldNode = null
            try {
                val drag = if (plugged != null) {
                    pull(
                        down,
                        begin = {
                            state.outSocket(plugged.from, plugged.socket)?.let { start ->
                                hidden = plugged
                                WireDrag(plugged.from, plugged.socket, start, node, setOf(node)) to (state.inSocket(node) ?: start)
                            }
                        },
                        snapAt = { finger -> node.takeIf { state.inSocket(it)?.let { port -> (port - finger).getDistance() < 46f * density } == true } },
                    )
                } else {
                    pull(
                        down,
                        begin = { state.inSocket(node)?.let { WireDrag(node, socket, it, null, feeders, fromInput = true) to it } },
                        snapAt = { finger -> nearest(feeders, finger) { state.outSocket(it, socket) } },
                    )
                } ?: return@awaitEachGesture
                when {
                    plugged == null -> drag.snap?.let { actions().connect(it, socket, node) }
                    drag.snap == null -> actions().disconnect(plugged)
                }
            } finally {
                hidden = null
                state.wireDrag = null
            }
        }
    }

    // follows the finger once it leaves the port; [begin] gives the cable and where its loose end starts, null comes back for a plain touch
    private suspend fun AwaitPointerEventScope.pull(
        down: PointerInputChange,
        begin: () -> Pair<WireDrag, Offset>?,
        snapAt: (Offset) -> String?,
    ): WireDrag? {
        val slop = (viewConfiguration.touchSlop / state.zoom).coerceIn(4f * density, 18f * density)
        var drag: WireDrag? = null
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
            if (change == null || !change.pressed) return drag
            val moved = change.position - down.position
            val held = drag
            if (held == null) {
                if (moved.getDistance() <= slop) continue
                val (cable, end) = begin() ?: return null
                state.wireFinger = end + moved
                drag = cable
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } else {
                state.wireFinger += change.positionChange()
            }
            change.consume()
            val before = drag ?: continue
            val snap = snapAt(state.wireFinger)
            if (snap != null && snap != before.snap) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val next = before.copy(snap = snap)
            drag = next
            if (state.wireDrag != next) state.wireDrag = next
        }
    }

    // the node under the finger, else the one whose port is closest to it
    private fun nearest(ids: Set<String>, finger: Offset, port: (String) -> Offset?): String? =
        ids.firstOrNull { state.nodeRect(it)?.inflate(18f * density)?.contains(finger) == true }
            ?: ids.mapNotNull { id -> port(id)?.let { id to (it - finger).getDistance() } }
                .filter { it.second < 64f * density }
                .minByOrNull { it.second }?.first

    private fun toSpot(world: Offset) = Spot(world.x / density, world.y / density)
}
