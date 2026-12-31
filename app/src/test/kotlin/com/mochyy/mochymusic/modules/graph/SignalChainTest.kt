package com.mochyy.mochymusic.modules.graph

import com.mochyy.mochymusic.ui.screens.settings.appmanager.GraphAutoLayout
import com.mochyy.mochymusic.ui.screens.settings.appmanager.GraphScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalChainTest {
    private val speaker = "phone:"
    private val headset = "bluetooth:Buds"
    private val path = SignalPath(
        on = setOf(LabEffect.Reverb, LabEffect.Equalizer),
        options = setOf(DacOption.HiRes),
        outputs = listOf(speaker, headset),
        active = headset,
    )

    // the nodes the sound passes, in order
    private fun walk(wires: List<GraphWire>): List<String> =
        generateSequence(SignalNodes.LabId) { at -> wires.firstOrNull { it.from == at && it.socket == SignalNodes.Signal }?.to }.toList()

    @Test
    fun theSoundGoesThroughWhatIsOnInEngineOrder() {
        val expected = listOf(
            SignalNodes.LabId, LabEffect.Equalizer.nodeId, LabEffect.Reverb.nodeId, LabEffect.Transition.nodeId, LabEffect.Speed.nodeId,
            SignalNodes.DacId, SignalNodes.outputId(headset), SignalNodes.PlayerId,
        )
        assertEquals(expected, walk(SignalNodes.wires(path)))
    }

    @Test
    fun withNoOutputKnownTheDacStillReachesThePlayer() {
        assertEquals(listOf(SignalNodes.DacId, SignalNodes.PlayerId), walk(SignalNodes.wires(SignalPath())).takeLast(2))
    }

    @Test
    fun onlySwitchesCanBeCut() {
        val wires = SignalNodes.wires(path)
        fun into(node: String) = wires.first { it.to == node }
        assertFalse(GraphRules.isLocked(into(LabEffect.Equalizer.nodeId)))
        assertFalse(GraphRules.isLocked(into(DacOption.HiRes.nodeId)))
        listOf(LabEffect.Transition.nodeId, LabEffect.Speed.nodeId, SignalNodes.DacId, SignalNodes.outputId(headset), SignalNodes.PlayerId)
            .forEach { assertTrue(it, GraphRules.isLocked(into(it))) }
    }

    @Test
    fun aCableFindsOnlyWhatItFits() {
        val scene = GraphScene.expand(GraphRules.everything(), emptyMap(), path)
        val fromLab = GraphRules.targetsOf(scene, SignalNodes.LabId, SignalNodes.Signal)
        assertTrue(LabEffect.Mono.nodeId in fromLab)
        assertFalse("already on", LabEffect.Equalizer.nodeId in fromLab)
        assertFalse("never a switch", LabEffect.Speed.nodeId in fromLab)
        assertEquals(setOf(SignalNodes.outputId(speaker)), GraphRules.targetsOf(scene, SignalNodes.DacId, SignalNodes.Signal))

        val (socket, feeders) = requireNotNull(GraphRules.feedersOf(scene, LabEffect.Mono.nodeId))
        assertEquals(SignalNodes.Signal, socket)
        assertTrue(SignalNodes.LabId in feeders && LabEffect.Reverb.nodeId in feeders)
        assertFalse("nothing comes out of an effect that's off", LabEffect.Loudness.nodeId in feeders)
        assertEquals(DacOption.Resampler.wire to setOf(SignalNodes.DacId), GraphRules.feedersOf(scene, DacOption.Resampler.nodeId))
    }

    @Test
    fun theCableGoesAroundWhatIsOff() {
        val wires = SignalNodes.wires(path)
        assertFalse(SignalNodes.passesBy(wires.first { it.to == LabEffect.Equalizer.nodeId }))
        assertTrue(SignalNodes.passesBy(wires.first { it.to == LabEffect.Reverb.nodeId }))
        assertFalse(SignalNodes.passesBy(wires.first { it.to == SignalNodes.DacId }))
    }

    @Test
    fun chainNodesAreNeverSaved() {
        val scene = GraphScene.expand(GraphRules.everything(), emptyMap(), path)
        assertEquals(GraphRules.everything(), GraphRules.sanitize(scene))
    }

    @Test
    fun everyNodeGetsAPlaceAndTheChainRunsDown() {
        val scene = GraphScene.expand(GraphRules.everything(), emptyMap(), path)
        val spots = GraphAutoLayout.spots(scene, emptyMap(), emptyMap(), wide = false)
        assertEquals(scene.nodes.map { it.id }.toSet(), spots.keys)
        val down = (listOf(SignalNodes.LabId) + LabEffect.entries.map { it.nodeId } + SignalNodes.DacId + SignalNodes.outputId(speaker) + SignalNodes.PlayerId)
            .map { spots.getValue(it).y }
        assertEquals(down.sorted().distinct(), down)
        assertTrue(spots.getValue(SignalNodes.LabId).x > spots.getValue(Slot.Stream.nodeId).x)
    }

    @Test
    fun anOlderGraphComesFoldedOutWithoutChangingWhatPlays() {
        val old = GraphRules.everything().withSplit(Slot.Stream, false).withQualityOff(Slot.Stream, listOf("a")).withQualityOff(Slot.Download, listOf("b")).copy(version = 2)
        val now = GraphRules.upgrade(old)
        assertEquals(GraphRules.Version, now.version)
        assertTrue(Slot.entries.filter { it.splittable }.all(now::isSplit))
        assertTrue("it was folded, so it never counted", now.qualityOff(Slot.Stream).isEmpty())
        assertEquals("it was split, so it did", setOf("b"), now.qualityOff(Slot.Download))
        assertFalse(now.isSplit(Slot.Accounts))
    }
}
