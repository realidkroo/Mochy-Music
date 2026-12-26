// everything the sound's nodes read and switch: audio lab's effects, the dac's options and the outputs, gathered from the settings and the player

package com.mochyy.mochymusic.ui.screens.settings.appmanager

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.constants.AudioPassMode
import com.mochyy.mochymusic.modules.graph.AppGraph
import com.mochyy.mochymusic.modules.graph.AudioStage
import com.mochyy.mochymusic.modules.graph.DacOption
import com.mochyy.mochymusic.modules.graph.LabEffect
import com.mochyy.mochymusic.modules.graph.SignalNodes
import com.mochyy.mochymusic.modules.graph.SignalPath
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.modules.graph.SlotView
import com.mochyy.mochymusic.modules.graph.StackRow
import com.mochyy.mochymusic.playback.audio.AudioOutputs
import com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState
import com.mochyy.mochymusic.ui.screens.audiolab.showPassBlockersOffer
import com.mochyy.mochymusic.viewmodels.DacView
import com.mochyy.mochymusic.viewmodels.EffectView
import com.mochyy.mochymusic.viewmodels.SignalPathViewModel
import kotlinx.coroutines.flow.MutableStateFlow

/** one place the sound can come out of; [key] stays the same when the same headphones reconnect, their android id doesn't */
internal data class OutputView(val key: String, val deviceId: Int, val name: String, val kind: AudioOutputs.Kind, val active: Boolean, val chosen: Boolean)

/** what the sound's nodes show and do; the values are lambdas so a changed one only redraws its own card */
internal class SignalUi(
    val effects: () -> Map<LabEffect, EffectView>,
    val dac: () -> DacView,
    val outputs: List<OutputView>,
    val passModes: List<AudioPassMode>,
    /** the stream sources an effect can be skipped for, empty while there's just one and nothing to tell apart */
    val sources: List<StackRow>,
    val setEffect: (LabEffect, Boolean) -> Unit,
    val stepSpeed: (Float) -> Unit,
    val setOption: (DacOption, Boolean) -> Unit,
    val setPassMode: (AudioPassMode) -> Unit,
    val routeStage: (String, AudioStage, Boolean) -> Unit,
    private val sendTo: (Int?) -> Unit,
) {
    fun path() = SignalPath(
        on = effects().filterValues { it.on }.keys,
        options = dac().on,
        outputs = outputs.map { it.key },
        active = outputs.firstOrNull { it.active }?.key,
    )

    /** a cable plugged into one of these nodes or pulled out of it; false when the node isn't one of the sound's */
    fun plug(nodeId: String, on: Boolean): Boolean {
        SignalNodes.effectOf(nodeId)?.let { setEffect(it, on); return true }
        SignalNodes.optionOf(nodeId)?.let { setOption(it, on); return true }
        val output = output(nodeId) ?: return false
        if (on) sendTo(output.deviceId)
        return true
    }

    /** tapping an output plays through it, tapping the picked one hands the choice back to the phone */
    fun tapOutput(nodeId: String) {
        val output = output(nodeId) ?: return
        sendTo(if (output.chosen) null else output.deviceId)
    }

    fun output(nodeId: String): OutputView? = SignalNodes.outputKey(nodeId)?.let { key -> outputs.firstOrNull { it.key == key } }
}

@Composable
internal fun rememberSignalUi(
    viewModel: SignalPathViewModel,
    graph: AppGraph,
    slots: Map<Slot, SlotView>,
    onRoute: (String, AudioStage, Boolean) -> Unit,
): SignalUi {
    val service = LocalPlayerConnection.current?.service
    val overlay = LocalZoomOutOverlayState.current
    val effects = viewModel.effects.collectAsState()
    val dac = viewModel.dac.collectAsState()
    val devices by remember(service) { service?.audioOutputs?.devices ?: MutableStateFlow(emptyList()) }.collectAsState()
    val outputs = remember(devices) { outputViews(devices) }
    val sources = remember(graph.bypassedFx, slots) {
        val rows = slots[Slot.Stream]?.rows.orEmpty()
        if (rows.size > 1 || rows.any { it.id in graph.bypassedFx }) rows else emptyList()
    }
    return remember(viewModel, service, overlay, outputs, sources) {
        // the same offer audio passthrough's own page makes, or it would be on with nothing to hear from it
        val offerToClear = {
            val blockers = service?.passBlockers?.value.orEmpty()
            if (blockers.isNotEmpty()) overlay.showPassBlockersOffer(blockers) { service?.clearPassBlockers() }
        }
        SignalUi(
            effects = { effects.value },
            dac = { dac.value },
            outputs = outputs,
            passModes = viewModel.passModes,
            sources = sources,
            setEffect = viewModel::setEffect,
            stepSpeed = viewModel::stepSpeed,
            setOption = { option, on ->
                viewModel.setOption(option, on)
                if (option == DacOption.Passthrough && on && dac.value.mode.exclusive) offerToClear()
            },
            setPassMode = { mode ->
                val before = dac.value
                viewModel.setPassMode(mode)
                if (DacOption.Passthrough in before.on && mode.exclusive && !before.mode.exclusive) offerToClear()
            },
            routeStage = onRoute,
            sendTo = { id -> service?.setPreferredAudioDevice(id) },
        )
    }
}

// two entries for the same thing (a headset's two profiles) are one card, showing the one that plays
private fun outputViews(devices: List<AudioOutputs.Device>): List<OutputView> =
    devices.groupBy { "${it.kind.name.lowercase()}:${it.name}" }.map { (key, same) ->
        val device = same.firstOrNull { it.isActive } ?: same.first()
        OutputView(key, device.id, device.name, device.kind, active = device.isActive, chosen = same.any { it.isChosen })
    }

/** the page a sound node's own settings are on */
internal fun signalRoute(nodeId: String): String = when (SignalNodes.effectOf(nodeId)) {
    null -> if (nodeId == SignalNodes.LabId) "audio_lab" else "audio_pass"
    LabEffect.Equalizer -> "equalizer"
    LabEffect.Mixer -> "audio_mixer"
    LabEffect.Sims -> "audio_stage"
    LabEffect.Transition -> "crossmix_settings"
    else -> "audio_fx"
}
