// the sound's way out as the app graph shows it: audio lab, every effect in the order the engine runs them, the dac, its options, the outputs and the player

package com.mochyy.mochymusic.modules.graph

/** every effect on audio lab's pages, in the order a song goes through them; [stage] is the skip a single source can have for it */
enum class LabEffect(val wire: String, val stage: AudioStage? = null, val optional: Boolean = true) {
    Equalizer("eq", AudioStage.Equalizer),
    Mixer("mixer", AudioStage.Mixer),
    Sims("3d", AudioStage.Sims),
    Surround("surround"),
    Spatial("spatial", AudioStage.Spatial),
    // the engine runs mono inside spatial, so a source that skips one skips both
    Mono("mono", AudioStage.Spatial),
    Reverb("reverb", AudioStage.Reverb),
    Loudness("loudness", AudioStage.Loudness),
    EightD("8d", AudioStage.EightD),
    Transition("transition", optional = false),
    Normalization("normalization"),
    Volume("volume"),
    Speed("speed", optional = false),
    ;

    val nodeId: String get() = "fx:$wire"
}

/** what the dac node can be told to do, each its own node beside it */
enum class DacOption(val wire: String) {
    PreferUsb("prefer_usb"),
    HiRes("hi_res"),
    Resampler("resampler"),
    Passthrough("passthrough"),
    ;

    val nodeId: String get() = "dac:$wire"
}

/** what's switched on along the way right now; [outputs] are the output nodes' keys and [active] the one that plays */
data class SignalPath(
    val on: Set<LabEffect> = emptySet(),
    val options: Set<DacOption> = emptySet(),
    val outputs: List<String> = emptyList(),
    val active: String? = null,
)

/** the chain's nodes and the cables between them, built from what's on every time and never saved */
object SignalNodes {
    const val LabId = "lab"
    const val DacId = "dac"
    const val PlayerId = "player"

    /** the socket the sound leaves a chain node by */
    const val Signal = "signal"

    private const val OutputPrefix = "out:"

    fun outputId(key: String) = OutputPrefix + key

    fun outputKey(nodeId: String?): String? = nodeId?.takeIf { it.startsWith(OutputPrefix) }?.removePrefix(OutputPrefix)

    fun effectOf(nodeId: String?): LabEffect? = LabEffect.entries.firstOrNull { it.nodeId == nodeId }

    fun optionOf(nodeId: String?): DacOption? = DacOption.entries.firstOrNull { it.nodeId == nodeId }

    fun contains(nodeId: String?): Boolean =
        nodeId == LabId || nodeId == DacId || nodeId == PlayerId || effectOf(nodeId) != null || optionOf(nodeId) != null || outputKey(nodeId) != null

    /** the order of the effects is the engine's, so a cable from anywhere on the chain switches an effect on where it belongs */
    fun fits(fromId: String, toId: String): Boolean = when {
        fromId == DacId -> outputKey(toId) != null
        fromId == LabId || effectOf(fromId) != null -> fromId != toId && effectOf(toId)?.optional == true
        else -> false
    }

    /** cables that only follow what's playing: nothing to cut on the way into the dac, an output, the player, or an effect that's always there */
    fun isLocked(wire: GraphWire): Boolean = wire.socket == Signal && effectOf(wire.to)?.optional != true

    fun nodes(path: SignalPath): List<GraphNode> = buildList {
        add(GraphNode(LabId, NodeKind.AudioLab))
        LabEffect.entries.forEach { add(GraphNode(it.nodeId, NodeKind.Effect)) }
        add(GraphNode(DacId, NodeKind.Dac))
        DacOption.entries.forEach { add(GraphNode(it.nodeId, NodeKind.DacOption)) }
        path.outputs.forEach { add(GraphNode(outputId(it), NodeKind.Output)) }
        add(GraphNode(PlayerId, NodeKind.Player))
    }

    /** one cable from audio lab through every effect that's on, past the ones that aren't, to the player */
    fun wires(path: SignalPath): List<GraphWire> = buildList {
        var last = LabId
        for (effect in LabEffect.entries) {
            if (effect.optional && effect !in path.on) continue
            add(GraphWire(last, Signal, effect.nodeId))
            last = effect.nodeId
        }
        add(GraphWire(last, Signal, DacId))
        path.options.forEach { add(GraphWire(DacId, it.wire, it.nodeId)) }
        val output = path.active?.takeIf { it in path.outputs }?.let(::outputId)
        if (output != null) add(GraphWire(DacId, Signal, output))
        add(GraphWire(output ?: DacId, Signal, PlayerId))
    }

    /** whether a chain cable runs past an effect that's off, so it's drawn around that card and not behind it */
    fun passesBy(wire: GraphWire): Boolean {
        if (wire.socket != Signal) return false
        val from = if (wire.from == LabId) -1 else effectOf(wire.from)?.ordinal ?: return false
        val to = if (wire.to == DacId) LabEffect.entries.size else effectOf(wire.to)?.ordinal ?: return false
        return to - from > 1
    }
}
