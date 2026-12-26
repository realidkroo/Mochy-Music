// one node on the canvas: where it sits, what a tap on it opens, and which card it wears

package com.mochyy.mochymusic.ui.screens.settings.appmanager

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.mochyy.mochymusic.modules.graph.AppGraph
import com.mochyy.mochymusic.modules.graph.GraphNode
import com.mochyy.mochymusic.modules.graph.NodeKind
import com.mochyy.mochymusic.modules.graph.SignalNodes
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.modules.graph.SlotView
import com.mochyy.mochymusic.modules.graph.SplitNodes
import com.mochyy.mochymusic.modules.graph.Spot
import kotlin.math.roundToInt

/** everything the cards show, handed down as one */
internal class GraphUi(
    val graph: AppGraph,
    val slots: Map<Slot, SlotView>,
    val offline: Boolean,
    val packs: List<PackRowData>,
    val looseCount: Int,
    val userName: String,
    val userAvatar: Any?,
    val signal: SignalUi,
) {
    /** every node with a cable coming in, which is what lights a port as plugged */
    val plugged: Set<String> = graph.wires.mapTo(HashSet()) { it.to }
}

@Composable
internal fun CanvasNode(node: GraphNode, ui: GraphUi, actions: GraphActions, drags: CableDrags, state: GraphEditorState, deleteZoneBottomPx: Float) {
    val density = LocalDensity.current.density
    val slot = node.slot
    val lifted by remember(node.id, state) { derivedStateOf { state.draggingNode == node.id || state.heldNode == node.id } }
    Box(
        Modifier
            .zIndex(if (lifted) 10f else 0f)
            .offset { state.nodeSpots[node.id]?.let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } ?: IntOffset.Zero },
    ) {
        GraphNode(
            id = node.id,
            state = state,
            deleteZoneBottomPx = deleteZoneBottomPx,
            onTap = tapOf(node, ui, actions),
            onMoved = { world ->
                val snapped = snapToGrid(Spot(world.x / density, world.y / density))
                state.nodeSpots[node.id] = Offset(snapped.x * density, snapped.y * density)
                actions.moveNode(node.id, snapped)
            },
            onDelete = slot?.let { s -> { actions.removeNode(s) } },
        ) { header, holder -> NodeFace(node, ui, actions, drags, state, header, holder) }
    }
}

private fun tapOf(node: GraphNode, ui: GraphUi, actions: GraphActions): (() -> Unit)? = when (node.kind) {
    NodeKind.User -> actions.openProfile
    NodeKind.Slot -> node.slot?.let { slot -> { actions.openSlot(slot) } }
    NodeKind.Source -> SplitNodes.parse(node.id)?.let { (slot, id) ->
        {
            val row = ui.slots[slot]?.rows?.firstOrNull { it.id == id }
            if (row?.moduleId != null) actions.manage(row) else actions.openSlot(slot)
        }
    }
    NodeKind.Mode, NodeKind.Packs, NodeKind.Quality -> null
    else -> { { actions.openSignal(node.id) } }
}

@Composable
private fun NodeFace(node: GraphNode, ui: GraphUi, actions: GraphActions, drags: CableDrags, state: GraphEditorState, header: Modifier, holder: NodeCoords) {
    val signal = ui.signal
    when (node.kind) {
        NodeKind.User -> UserNodeFace(ui.userName, ui.userAvatar, header, holder, state)
        NodeKind.Mode -> ModeNodeFace(ui.offline, actions.setOffline, header, holder, state)
        NodeKind.Packs -> PacksNodeFace(
            ui.packs, ui.looseCount, ui.offline, ui.plugged, actions.addModules, actions.openPack, actions.openLoose,
            socketDrag = { socket -> drags.output(node.id, socket) },
            header = header, holder = holder, state = state,
        )
        NodeKind.Slot -> node.slot?.let { SlotFace(it, ui, actions, drags, state, header, holder) }
        NodeKind.Source, NodeKind.Quality -> SplitFace(node, ui, actions, drags, state, header, holder)
        NodeKind.AudioLab -> AudioLabNodeFace(signal, ui.graph, fed = node.id in ui.plugged, header, holder, state, drags)
        NodeKind.Effect -> SignalNodes.effectOf(node.id)?.let { EffectNodeFace(it, signal, ui.graph, header, holder, state, drags) }
        NodeKind.Dac -> DacNodeFace(signal, ui.plugged, header, holder, state, drags)
        NodeKind.DacOption -> SignalNodes.optionOf(node.id)?.let { DacOptionNodeFace(it, signal, header, holder, state, drags) }
        NodeKind.Output -> signal.output(node.id)?.let { OutputNodeFace(it, header, holder, state, drags) }
        NodeKind.Player -> PlayerNodeFace(header, holder, state)
    }
}

@Composable
private fun SlotFace(slot: Slot, ui: GraphUi, actions: GraphActions, drags: CableDrags, state: GraphEditorState, header: Modifier, holder: NodeCoords) {
    val view = ui.slots[slot] ?: return
    SlotNodeFace(
        view, ui.offline, ui.plugged,
        onOpenSheet = { actions.openSlot(slot) },
        onReorder = { actions.reorder(slot, it) },
        onManage = actions.manage,
        onSplit = { on -> actions.setSplit(slot, on) },
        socketDrag = { socket -> drags.output(slot.nodeId, socket) },
        inputDrag = drags.input(slot.nodeId),
        header = header, holder = holder, state = state,
    )
}

@Composable
private fun SplitFace(node: GraphNode, ui: GraphUi, actions: GraphActions, drags: CableDrags, state: GraphEditorState, header: Modifier, holder: NodeCoords) {
    val (slot, id) = SplitNodes.parse(node.id) ?: return
    val view = ui.slots[slot] ?: return
    val row = view.rows.firstOrNull { it.id == id } ?: return
    val quality = view.qualities[id]
    val routed = ui.graph.isRouted(id)
    if (node.kind == NodeKind.Source) {
        SourceNodeFace(node.id, slot, row, view.live, ui.offline && slot.online, ui.plugged, quality, routed, drags, header, holder, state)
    } else if (quality != null) {
        QualityNodeFace(
            node.id, slot, row.name, quality, view.live, routed,
            onPick = { option -> actions.pickQuality(slot, id, option) },
            drags = drags, header = header, holder = holder, state = state,
        )
    }
}

// node spots land on an 8 dp grid inside the canvas's positive hit-test space so nothing ever drops out of reach
private fun snapToGrid(spot: Spot): Spot = Spot(
    ((spot.x / 8f).roundToInt() * 8f).coerceAtLeast(16f),
    ((spot.y / 8f).roundToInt() * 8f).coerceAtLeast(16f),
)
