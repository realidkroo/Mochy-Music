package com.mochyy.mochymusic.modules.graph

import com.mochyy.mochymusic.ui.screens.settings.appmanager.GraphScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioRouteTest {
    private val id = "pack:music"
    private fun compile(graph: AppGraph) = GraphCompiler.compile(graph, emptyMap()).bypassedFx

    @Test
    fun onlyAStreamProviderFeedsItsOwnAudioNode() {
        val source = SplitNodes.sourceId(Slot.Stream, id)
        val audio = SplitNodes.audioId(id)
        assertEquals(audio, GraphRules.targetOf(source, SplitNodes.AudioSocket))
        assertEquals(source to SplitNodes.AudioSocket, GraphRules.feederOf(audio))
        assertEquals(Slot.Stream to id, SplitNodes.parse(audio))
        assertNull(GraphRules.targetOf(SplitNodes.sourceId(Slot.Download, id), SplitNodes.AudioSocket))
    }

    @Test
    fun splitStreamExposesFxEvenWhenTheProviderHasNoQualityControls() {
        val row = StackRow(id, "Music", StackIcon.Letter, true, false, null, null)
        val slots = mapOf(Slot.Stream to SlotView(Slot.Stream, true, true, listOf(row), emptyList(), split = true))
        val graph = GraphRules.everything().withSplit(Slot.Stream, true)
        val wire = GraphWire(SplitNodes.sourceId(Slot.Stream, id), SplitNodes.AudioSocket, SplitNodes.audioId(id))
        val expanded = GraphScene.expand(graph, slots)
        assertTrue(wire in expanded.wires)
        assertTrue(GraphRules.canConnect(expanded, wire.from, wire.socket, wire.to))
        val cut = GraphScene.expand(graph.withAudioStage(id, AudioStage.Chain, false), slots)
        assertTrue(wire !in cut.wires)
        assertEquals(NodeKind.AudioLab, cut.node(wire.to)?.kind)
        assertNull(GraphScene.expand(graph.withSplit(Slot.Stream, false), slots).node(wire.to))
    }

    @Test
    fun unplugAndReconnectPreservesIndividualRoutesAndOtherProviders() {
        val original = GraphRules.everything().withAudioStage(id, AudioStage.Equalizer, false)
        val off = original.withAudioStage(id, AudioStage.Chain, false)
        val restored = requireNotNull(AppGraph.decode(off.encode()))
        assertEquals(AudioStage.entries.toSet(), compile(restored)[id])
        assertNull(compile(restored)["other"])
        val on = restored.withAudioStage(id, AudioStage.Chain, true)
        assertEquals(setOf(AudioStage.Equalizer), compile(on)[id])
        assertTrue(compile(GraphCompiler.forget(on, id)).isEmpty())
        assertTrue(compile(requireNotNull(AppGraph.decode("{}"))).isEmpty())
    }
}
