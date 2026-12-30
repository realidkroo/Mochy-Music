// what the canvas draws: the saved graph, a node per source and quality of every split slot, and the sound's own way to the player

package com.mochyy.mochymusic.ui.screens.settings.appmanager

import com.mochyy.mochymusic.modules.graph.AppGraph
import com.mochyy.mochymusic.modules.graph.GraphNode
import com.mochyy.mochymusic.modules.graph.GraphWire
import com.mochyy.mochymusic.modules.graph.NodeKind
import com.mochyy.mochymusic.modules.graph.SignalNodes
import com.mochyy.mochymusic.modules.graph.SignalPath
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.modules.graph.SlotView
import com.mochyy.mochymusic.modules.graph.SplitNodes

internal object GraphScene {

    // a source's cable is there unless it's paused in the slot, its quality's cable unless that quality node is unplugged
    fun expand(graph: AppGraph, slots: Map<Slot, SlotView>, path: SignalPath = SignalPath()): AppGraph {
        val nodes = graph.nodes.toMutableList()
        val wires = graph.wires.toMutableList()
        for (slot in Slot.entries) {
            if (!graph.isSplit(slot)) continue
            val view = slots[slot] ?: continue
            for (row in view.rows) {
                val source = SplitNodes.sourceId(slot, row.id)
                nodes += GraphNode(source, NodeKind.Source)
                if (!row.paused) wires += GraphWire(slot.nodeId, row.id, source)
                val quality = view.qualities[row.id]
                val qualityNode = SplitNodes.qualityId(slot, row.id)
                if (quality != null) {
                    nodes += GraphNode(qualityNode, NodeKind.Quality)
                    if (quality.plugged) wires += GraphWire(source, SplitNodes.QualitySocket, qualityNode)
                }
                // the sound leaves by the last node it went through, so a plugged quality sits between its source and audio lab
                if (slot == Slot.Stream && graph.isRouted(row.id)) {
                    wires += GraphWire(if (quality?.plugged == true) qualityNode else source, SplitNodes.AudioSocket, SignalNodes.LabId)
                }
            }
        }
        if (graph.has(Slot.Stream) && !graph.isSplit(Slot.Stream)) {
            val rows = slots[Slot.Stream]?.rows.orEmpty()
            if (rows.isEmpty() || rows.any { graph.isRouted(it.id) }) wires += GraphWire(Slot.Stream.nodeId, SplitNodes.AudioSocket, SignalNodes.LabId)
        }
        return graph.copy(nodes = nodes + SignalNodes.nodes(path), wires = wires + SignalNodes.wires(path))
    }

    /** the nodes of sources that are unplugged, a quality behind one included */
    fun resting(scene: AppGraph): Set<String> {
        val plugged = scene.wires.mapTo(HashSet()) { it.to }
        return scene.nodes.filter { it.kind == NodeKind.Source && it.id !in plugged }.flatMapTo(HashSet()) { node ->
            val (slot, id) = SplitNodes.parse(node.id) ?: return@flatMapTo emptyList()
            listOf(node.id, SplitNodes.qualityId(slot, id))
        }
    }
}
