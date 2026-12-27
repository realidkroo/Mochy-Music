package com.mochyy.mochymusic.modules.graph

import com.mochyy.mochymusic.ui.screens.settings.appmanager.GraphScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioRouteTest {
    private val id = "pack:music"
    private val source = SplitNodes.sourceId(Slot.Stream, id)
    private val quality = SplitNodes.qualityId(Slot.Stream, id)
    private val row = StackRow(id, "Music", StackIcon.Letter, true, false, null, null)

    private fun compile(graph: AppGraph) = GraphCompiler.compile(graph, emptyMap()).bypassedFx

    private fun stream(plugged: Boolean?) = mapOf(
        Slot.Stream to SlotView(
            Slot.Stream, true, true, listOf(row), emptyList(), split = true,
            qualities = if (plugged == null) emptyMap() else mapOf(id to QualityView(id, emptyList(), "", plugged)),
        ),
    )

    private fun soundFrom(node: String) = GraphWire(node, SplitNodes.AudioSocket, SignalNodes.LabId)

    @Test
    fun everyStreamSourceFeedsTheOneAudioLab() {
        assertEquals(SignalNodes.LabId, GraphRules.targetOf(source, SplitNodes.AudioSocket))
        assertEquals(SignalNodes.LabId, GraphRules.targetOf(quality, SplitNodes.AudioSocket))
        assertEquals(SignalNodes.LabId, GraphRules.targetOf(Slot.Stream.nodeId, SplitNodes.AudioSocket))
        assertNull(GraphRules.targetOf(SplitNodes.sourceId(Slot.Download, id), SplitNodes.AudioSocket))
    }

    @Test
    fun theSoundLeavesByThePluggedQualityElseTheSource() {
        val graph = GraphRules.everything()
        assertTrue(soundFrom(source) in GraphScene.expand(graph, stream(plugged = null)).wires)
        assertTrue(soundFrom(source) in GraphScene.expand(graph, stream(plugged = false)).wires)
        val behindQuality = GraphScene.expand(graph, stream(plugged = true))
        assertTrue(soundFrom(quality) in behindQuality.wires)
        assertFalse(soundFrom(source) in behindQuality.wires)
    }

    @Test
    fun cuttingTheCableKeepsAudioLabOnTheCanvas() {
        val cut = GraphScene.expand(GraphRules.everything().withAudioStage(id, AudioStage.Chain, false), stream(plugged = null))
        assertTrue(cut.wires.none { it.to == SignalNodes.LabId })
        assertEquals(NodeKind.AudioLab, cut.node(SignalNodes.LabId)?.kind)
        assertTrue(GraphRules.canConnect(cut, source, SplitNodes.AudioSocket, SignalNodes.LabId))
    }

    @Test
    fun aFoldedStreamSendsOneCableForAllItsSources() {
        val folded = GraphRules.everything().withSplit(Slot.Stream, false)
        assertTrue(soundFrom(Slot.Stream.nodeId) in GraphScene.expand(folded, stream(plugged = null)).wires)
        val cut = GraphScene.expand(folded.withAudioStage(id, AudioStage.Chain, false), stream(plugged = null))
        assertFalse(soundFrom(Slot.Stream.nodeId) in cut.wires)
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
