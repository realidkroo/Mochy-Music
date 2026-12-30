// where the sound's chain sits: audio lab level with stream, each effect under the last, then the dac with its options beside it, the outputs and the player

package com.mochyy.mochymusic.ui.screens.settings.appmanager

import com.mochyy.mochymusic.modules.graph.AppGraph
import com.mochyy.mochymusic.modules.graph.DacOption
import com.mochyy.mochymusic.modules.graph.LabEffect
import com.mochyy.mochymusic.modules.graph.SignalNodes
import com.mochyy.mochymusic.modules.graph.Spot

/** the cards whose height depends on what they show: how many source icons sit on one, and how many ways passthrough can go */
internal data class SignalShape(val sources: Int = 0, val passModes: Int = 0)

internal object SignalLayout {

    const val CardWidth = 212f
    const val OutputWidth = 160f
    const val PlayerWidth = 236f

    /** the room a chain port takes above or under its card, sized for a finger */
    const val PortRoom = 22f

    // audio lab's own input port, left of its card
    private const val LabInput = 34f
    private const val Gap = 14f
    private const val CardHeight = 64f
    private const val IconRow = 33f
    private const val IconsPerRow = 5
    private const val ModeRow = 34f
    private const val OptionStep = 320f
    private const val OutputGap = 14f

    fun spots(scene: AppGraph, x: Float, top: Float, shape: SignalShape): Map<String, Spot> {
        val out = LinkedHashMap<String, Spot>()
        val routes = if (shape.sources == 0) 0f else (shape.sources + IconsPerRow - 1) / IconsPerRow * IconRow + 3f
        var y = top
        out[SignalNodes.LabId] = Spot(x - LabInput, y)
        y += CardHeight + routes + PortRoom + Gap
        for (effect in LabEffect.entries) {
            out[effect.nodeId] = Spot(x, y)
            y += CardHeight + (if (effect.stage != null) routes else 0f) + PortRoom * 2 + Gap
        }
        out[SignalNodes.DacId] = Spot(x, y)
        y += CardHeight + PortRoom * 2 + Gap

        // the options end level with the dac, with room kept for passthrough's modes so switching it on moves nothing
        val passthrough = CardHeight + shape.passModes * ModeRow
        var optionY = y - passthrough - (CardHeight + Gap) * (DacOption.entries.size - 1)
        for (option in DacOption.entries) {
            out[option.nodeId] = Spot(x + OptionStep, optionY)
            optionY += CardHeight + Gap
        }

        val outputs = scene.nodes.filter { SignalNodes.outputKey(it.id) != null }
        outputs.forEachIndexed { index, node ->
            out[node.id] = Spot(x + (CardWidth - OutputWidth) / 2f + index * (OutputWidth + OutputGap), y)
        }
        if (outputs.isNotEmpty()) y += CardHeight + PortRoom * 2 + Gap
        out[SignalNodes.PlayerId] = Spot(x + (CardWidth - PlayerWidth) / 2f, y)
        return out
    }
}
