// the sound's nodes: audio lab, a card per effect, the dac and its options, each output and the player, one green cable down through all of them

package com.mochyy.mochymusic.ui.screens.settings.appmanager

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.graph.AppGraph
import com.mochyy.mochymusic.modules.graph.AudioStage
import com.mochyy.mochymusic.modules.graph.DacOption
import com.mochyy.mochymusic.modules.graph.LabEffect
import com.mochyy.mochymusic.modules.graph.SignalNodes
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.playback.audio.AudioOutputs
import com.mochyy.mochymusic.playback.audio.pass.AudioPass
import com.mochyy.mochymusic.ui.screens.audiolab.khz
import com.mochyy.mochymusic.ui.screens.audiolab.title
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.viewmodels.EffectView

@Composable
internal fun AudioLabNodeFace(ui: SignalUi, graph: AppGraph, fed: Boolean, header: Modifier, holder: NodeCoords, state: GraphEditorState, drags: CableDrags) {
    val on by remember(ui) { derivedStateOf { ui.effects().values.count { it.on } } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        SubInputPort(SignalNodes.LabId, GraphColors.Signal, fed, Modifier, holder, state)
        Spacer(Modifier.width(4.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            NodeCard(SignalLayout.CardWidth.dp, modifier = header) {
                NodeTitle(stringResource(R.string.settings_audio_lab_category), pluralStringResource(R.plurals.graph_effects_on, on, on))
                SourceRoutes(ui, graph, AudioStage.Chain)
            }
            ChainOutput(SignalNodes.LabId, lit = true, holder, state, drags)
        }
    }
}

/** one effect: its cable and its round switch are the same thing, and each source can skip it on its own */
@Composable
internal fun EffectNodeFace(effect: LabEffect, ui: SignalUi, graph: AppGraph, header: Modifier, holder: NodeCoords, state: GraphEditorState, drags: CableDrags) {
    // only this effect's own change redraws its card
    val view by remember(ui, effect) { derivedStateOf { ui.effects()[effect] ?: EffectView(on = false) } }
    val wired = view.on || !effect.optional
    val title = stringResource(effect.title)
    val caption = when {
        effect == LabEffect.Transition || effect == LabEffect.Speed -> view.value.orEmpty()
        view.on -> view.value ?: stringResource(R.string.graph_on)
        else -> stringResource(R.string.stack_off)
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        ChainInput(effect.nodeId, lit = wired, holder, state, if (effect.optional) drags.input(effect.nodeId) else Modifier)
        NodeCard(SignalLayout.CardWidth.dp, modifier = header) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardText(title, caption, lit = view.on, Modifier.weight(1f))
                when {
                    effect == LabEffect.Speed -> SpeedSteps(ui.stepSpeed)
                    effect.optional -> PowerToggle(title, view.on) { ui.setEffect(effect, it) }
                }
            }
            effect.stage?.let { SourceRoutes(ui, graph, it, lit = view.on) }
        }
        ChainOutput(effect.nodeId, lit = wired, holder, state, drags)
    }
}

@Composable
internal fun DacNodeFace(ui: SignalUi, plugged: Set<String>, header: Modifier, holder: NodeCoords, state: GraphEditorState, drags: CableDrags) {
    val ports = DacOption.entries.map { DockPort(it.wire, stringResource(it.title), null) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ChainInput(SignalNodes.DacId, lit = true, holder, state)
            NodeCard(SignalLayout.CardWidth.dp, modifier = header) {
                CardText(stringResource(R.string.audiopass_info_dac), dacCaption(ui.outputs), lit = true)
            }
            ChainOutput(SignalNodes.DacId, lit = true, holder, state, drags)
        }
        Spacer(Modifier.width(6.dp))
        PortDock(SignalNodes.DacId, ports, offline = false, plugged, { drags.output(SignalNodes.DacId, it) }, holder, state)
    }
}

/** one of the dac's options; passthrough also lists the ways it can go once it's on */
@Composable
internal fun DacOptionNodeFace(option: DacOption, ui: SignalUi, header: Modifier, holder: NodeCoords, state: GraphEditorState, drags: CableDrags) {
    val dac = ui.dac()
    val on = option in dac.on
    val title = stringResource(option.title)
    Row(verticalAlignment = Alignment.CenterVertically) {
        SubInputPort(option.nodeId, GraphColors.Signal, on, drags.input(option.nodeId), holder, state)
        Spacer(Modifier.width(4.dp))
        NodeCard(SignalLayout.CardWidth.dp, modifier = header) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp,
                    color = if (on) Color.White else GraphColors.Soft, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                PowerToggle(title, on) { ui.setOption(option, it) }
            }
            if (option == DacOption.Passthrough && on) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ui.passModes.forEach { mode -> ModeRow(stringResource(mode.title), selected = mode == dac.mode) { ui.setPassMode(mode) } }
                }
            }
        }
    }
}

@Composable
internal fun OutputNodeFace(output: OutputView, header: Modifier, holder: NodeCoords, state: GraphEditorState, drags: CableDrags) {
    val nodeId = SignalNodes.outputId(output.key)
    val ink = if (output.active) Color.White else GraphColors.Soft
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        ChainInput(nodeId, lit = output.active, holder, state, drags.input(nodeId))
        NodeCard(SignalLayout.OutputWidth.dp, modifier = header) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(output.kind.icon, null, tint = ink, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                CardText(outputName(output), if (output.chosen) stringResource(R.string.graph_output_picked) else stringResource(if (output.active) R.string.graph_on else R.string.stack_off), lit = output.active)
            }
        }
        ChainPort(state.outKey(nodeId, SignalNodes.Signal), lit = output.active, compatible = false, onTop = false, holder = holder, state = state)
    }
}

/** where it all ends up: the song playing now */
@Composable
internal fun PlayerNodeFace(header: Modifier, holder: NodeCoords, state: GraphEditorState) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        ChainInput(SignalNodes.PlayerId, lit = true, holder, state)
        NodeCard(SignalLayout.PlayerWidth.dp, modifier = header) {
            val player = LocalPlayerConnection.current
            if (player == null) CardText(stringResource(R.string.graph_player), stringResource(R.string.not_playing), lit = false) else NowPlaying(player)
        }
    }
}

@Composable
private fun NowPlaying(player: PlayerConnection) {
    val song by player.mediaMetadata.collectAsState()
    val playing by player.isPlaying.collectAsState()
    Row(verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(
            model = song?.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(9.dp)).background(GraphColors.Row),
        )
        Spacer(Modifier.width(10.dp))
        CardText(
            song?.title ?: stringResource(R.string.graph_player),
            song?.artists?.joinToString { it.name } ?: stringResource(R.string.not_playing),
            lit = song != null, Modifier.weight(1f),
        )
        if (song != null) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(GraphColors.Row).clickable { player.togglePlayPause() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(if (playing) R.drawable.pause else R.drawable.play),
                    stringResource(if (playing) R.string.pause else R.string.play), tint = Color.White, modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

// ---- the pieces ----

@Composable
private fun ChainInput(nodeId: String, lit: Boolean, holder: NodeCoords, state: GraphEditorState, drag: Modifier = Modifier) =
    ChainPort(state.inKey(nodeId), lit, compatible = state.wireDrag?.fitsInput(nodeId) == true, onTop = true, holder = holder, state = state, drag = drag)

// an effect that's off has nothing coming through, so there's no cable to pull out of it
@Composable
private fun ChainOutput(nodeId: String, lit: Boolean, holder: NodeCoords, state: GraphEditorState, drags: CableDrags) = ChainPort(
    state.outKey(nodeId, SignalNodes.Signal), lit, compatible = state.wireDrag?.fitsOutput(nodeId, SignalNodes.Signal) == true, onTop = false,
    holder = holder, state = state, drag = if (lit) drags.output(nodeId, SignalNodes.Signal) else Modifier,
)

@Composable
private fun ChainPort(key: String, lit: Boolean, compatible: Boolean, onTop: Boolean, holder: NodeCoords, state: GraphEditorState, drag: Modifier = Modifier) = RectPort(
    key = key,
    holder = holder,
    state = state,
    color = if (lit || compatible) GraphColors.Signal else GraphColors.PortIdle,
    compatible = compatible,
    width = 24.dp,
    height = 6.dp,
    touchWidth = 64.dp,
    touchHeight = SignalLayout.PortRoom.dp,
    contentAlignment = if (onTop) Alignment.BottomCenter else Alignment.TopCenter,
    drag = drag,
)

@Composable
private fun CardText(title: String, caption: String, lit: Boolean, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = if (lit) Color.White else GraphColors.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(caption, fontFamily = InterFontFamily, fontSize = 11.sp, color = GraphColors.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** a small power switch on a card's title, the same as plugging its cable in or out */
@Composable
private fun PowerToggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(if (on) GraphColors.Signal.copy(alpha = 0.2f) else GraphColors.Row)
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = label }
            .drawWithCache {
                val ink = if (on) GraphColors.Signal else GraphColors.Soft
                val stroke = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round)
                val r = 5.5.dp.toPx()
                onDrawBehind {
                    drawArc(ink, -60f, 300f, useCenter = false, topLeft = center - Offset(r, r), size = Size(r * 2, r * 2), style = stroke)
                    drawLine(ink, center - Offset(0f, r * 1.25f), center - Offset(0f, r * 0.2f), stroke.width, StrokeCap.Round)
                }
            },
    )
}

@Composable
private fun SpeedSteps(onStep: (Float) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(Triple("−", R.string.graph_speed_down, -0.05f), Triple("+", R.string.graph_speed_up, 0.05f)).forEach { (sign, label, by) ->
            val description = stringResource(label)
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(GraphColors.Row).clickable { onStep(by) }.semantics { contentDescription = description },
                contentAlignment = Alignment.Center,
            ) {
                Text(sign, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
            }
        }
    }
}

/** the sources whose songs go through here, tap one to let it skip; a source cut off from audio lab skips everything */
@Composable
private fun SourceRoutes(ui: SignalUi, graph: AppGraph, stage: AudioStage, lit: Boolean = true) {
    if (ui.sources.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        ui.sources.forEach { source ->
            val routed = graph.isRouted(source.id)
            val through = if (stage == AudioStage.Chain) routed else routed && stage.wire !in graph.bypassedFx[source.id].orEmpty()
            Box(
                Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (through && lit) GraphColors.Signal.copy(alpha = 0.22f) else GraphColors.Row)
                    .toggleable(value = through, enabled = routed || stage == AudioStage.Chain, role = Role.Switch) { ui.routeStage(source.id, stage, it) }
                    .semantics { contentDescription = source.name },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.graphicsLayer { alpha = if (through) 1f else 0.3f }) { StackIconView(source.icon, source.name, 20) }
            }
        }
    }
}

@Composable
private fun ModeRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) GraphColors.Row else Color.Transparent)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp,
            color = if (selected) Color.White else GraphColors.Soft, maxLines = 1, modifier = Modifier.weight(1f),
        )
        if (selected) Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.Signal))
    }
}

// what goes to the dac right now while a song has it to itself, else the output it's feeding
@Composable
private fun dacCaption(outputs: List<OutputView>): String {
    val pass = LocalPlayerConnection.current?.service?.audioPass
    val status = pass?.let { p -> remember(p) { p.status }.collectAsState().value }
    if (status is AudioPass.Status.Playing) {
        val rate = stringResource(R.string.audiopass_value_khz, khz(status.sampleRate))
        return stringResource(R.string.audiopass_joined, rate, stringResource(R.string.audiopass_value_bits, status.bits.toString()))
    }
    return outputs.firstOrNull { it.active }?.let { outputName(it) } ?: stringResource(R.string.audiopass_kind_speaker)
}

@Composable
private fun outputName(output: OutputView): String = output.name.ifBlank {
    stringResource(
        when (output.kind) {
            AudioOutputs.Kind.PHONE -> R.string.audiopass_kind_speaker
            AudioOutputs.Kind.WIRED -> R.string.audiopass_status_wired
            AudioOutputs.Kind.USB -> R.string.audiopass_kind_usb
            AudioOutputs.Kind.BLUETOOTH -> R.string.audiopass_status_bluetooth
            AudioOutputs.Kind.HDMI -> R.string.hdmi
        },
    )
}

private val AudioOutputs.Kind.icon: ImageVector
    get() = when (this) {
        AudioOutputs.Kind.PHONE -> Icons.Filled.PhoneAndroid
        AudioOutputs.Kind.WIRED -> Icons.Filled.Headphones
        AudioOutputs.Kind.USB -> Icons.Filled.Usb
        AudioOutputs.Kind.BLUETOOTH -> Icons.Filled.Bluetooth
        AudioOutputs.Kind.HDMI -> Icons.Filled.Tv
    }

private val LabEffect.title: Int
    get() = when (this) {
        LabEffect.Equalizer -> R.string.lab_equalizer
        LabEffect.Mixer -> R.string.mixer_card_title
        LabEffect.Sims -> R.string.lab_effect_stage
        LabEffect.Surround -> R.string.lab_effect_surround
        LabEffect.Spatial -> R.string.lab_effect_spatial
        LabEffect.Mono -> R.string.lab_effect_mono
        LabEffect.Reverb -> R.string.lab_effect_reverb
        LabEffect.Loudness -> R.string.lab_effect_loudness
        LabEffect.EightD -> R.string.lab_effect_eight_d
        LabEffect.Transition -> R.string.lab_transition
        LabEffect.Normalization -> R.string.lab_effect_normalization
        LabEffect.Volume -> R.string.lab_effect_volume
        LabEffect.Speed -> R.string.fx_speed
    }

private val DacOption.title: Int
    get() = when (this) {
        DacOption.PreferUsb -> R.string.audiopass_prefer_usb
        DacOption.HiRes -> R.string.audiopass_hires
        DacOption.Resampler -> R.string.audiopass_resampler
        DacOption.Passthrough -> R.string.audiopass_passthrough
    }
