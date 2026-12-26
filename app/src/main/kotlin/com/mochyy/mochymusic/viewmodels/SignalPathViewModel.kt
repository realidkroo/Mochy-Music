// the sound's half of the app manager: what every audio lab effect and dac option shows on its node, and the switches behind their cables

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.AudioNormalizationKey
import com.mochyy.mochymusic.constants.AudioPassMode
import com.mochyy.mochymusic.constants.AudioPassModeKey
import com.mochyy.mochymusic.constants.CrossmixMode
import com.mochyy.mochymusic.constants.HiFiResamplerKey
import com.mochyy.mochymusic.constants.HiResOutputKey
import com.mochyy.mochymusic.constants.PreferUsbDacKey
import com.mochyy.mochymusic.constants.UsbPassthroughKey
import com.mochyy.mochymusic.constants.transitionModeOf
import com.mochyy.mochymusic.eq.AudioLabStore
import com.mochyy.mochymusic.eq.EqPresets
import com.mochyy.mochymusic.eq.EqSettings
import com.mochyy.mochymusic.eq.ReverbPresets
import com.mochyy.mochymusic.eq.audio.ReplayGainMode
import com.mochyy.mochymusic.eq.audio.SpatialMode
import com.mochyy.mochymusic.eq.stage.StagePresets
import com.mochyy.mochymusic.extensions.toEnum
import com.mochyy.mochymusic.modules.graph.DacOption
import com.mochyy.mochymusic.modules.graph.LabEffect
import com.mochyy.mochymusic.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

/** an effect as its node shows it: whether it changes the sound, and the one value worth reading */
data class EffectView(val on: Boolean, val value: String? = null)

/** the dac's options that are on, and which way passthrough goes */
data class DacView(val on: Set<DacOption> = emptySet(), val mode: AudioPassMode = AudioPassMode.Default)

@HiltViewModel
class SignalPathViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lab: AudioLabStore,
) : ViewModel() {

    private data class Prefs(val normalize: Boolean, val transition: CrossmixMode)

    private val prefs = context.dataStore.data.map { Prefs(it[AudioNormalizationKey] ?: true, transitionModeOf(it)) }.distinctUntilChanged()

    val effects: StateFlow<Map<LabEffect, EffectView>> = combine(
        combine(lab.eq, lab.presets, lab.mixer.state, lab.stage) { eq, presets, mixer, stage ->
            val slots = (mixer.buses + mixer.master).sumOf { it.slots.size }
            val room = StagePresets.All.firstOrNull { it.id == stage.presetId }?.name
            mapOf(
                LabEffect.Equalizer to EffectView(eq.enabled, equalizerValue(eq, presets.associate { it.id to it.name })),
                LabEffect.Mixer to EffectView(mixer.enabled, context.resources.getQuantityString(R.plurals.mixer_effect_count, slots, slots)),
                LabEffect.Sims to EffectView(stage.enabled, text(room ?: R.string.lab_status_custom)),
            )
        },
        combine(lab.spatial, lab.reverb, lab.loudness, lab.eightD) { spatial, reverb, loudness, eightD ->
            val mode = if (spatial.mode == SpatialMode.Crossfeed) R.string.fx_mode_crossfeed else R.string.fx_mode_speakers
            mapOf(
                LabEffect.Surround to EffectView(spatial.surround),
                LabEffect.Spatial to EffectView(spatial.enabled, text(mode)),
                LabEffect.Mono to EffectView(spatial.mono),
                LabEffect.Reverb to EffectView(reverb.enabled, ReverbPresets.All.firstOrNull { it.id == reverb.presetId }?.name ?: text(R.string.lab_status_custom)),
                LabEffect.Loudness to EffectView(loudness.enabled, "+${String.format("%.1f", loudness.boostDb)} dB"),
                LabEffect.EightD to EffectView(eightD.enabled, String.format("%.2f Hz", eightD.rotationSpeedHz)),
            )
        },
        combine(lab.normalize, lab.volume, lab.playback, prefs) { normalize, volume, playback, prefs ->
            val gain = if (normalize.replayGainMode == ReplayGainMode.Album) R.string.fx_rg_album else R.string.fx_rg_track
            mapOf(
                LabEffect.Transition to EffectView(prefs.transition != CrossmixMode.OFF, text(prefs.transition.label)),
                LabEffect.Normalization to EffectView(prefs.normalize, text(gain)),
                LabEffect.Volume to EffectView(volume.enabled, String.format("x^%.1f", volume.exponent)),
                LabEffect.Speed to EffectView(!playback.isNormal, String.format("%.2f×", playback.speed)),
            )
        },
    ) { first, middle, last -> first + middle + last }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val dac: StateFlow<DacView> = context.dataStore.data.map { saved ->
        DacView(
            on = DacOption.entries.filterTo(LinkedHashSet()) { saved[it.key] ?: false },
            mode = saved[AudioPassModeKey].toEnum(AudioPassMode.Default),
        )
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.Eagerly, DacView())

    /** the ways passthrough can go on this android, the others would only sit there greyed out */
    val passModes: List<AudioPassMode> = AudioPassMode.entries.filter { Build.VERSION.SDK_INT >= it.minSdk }

    /** the same switches as on audio lab's own pages; speed and transitions have no plain on and off, so they're set on theirs */
    fun setEffect(effect: LabEffect, on: Boolean) {
        when (effect) {
            LabEffect.Equalizer -> lab.updateEq { it.copy(enabled = on) }
            LabEffect.Mixer -> lab.mixer.setEnabled(on)
            LabEffect.Sims -> lab.updateStage { it.copy(enabled = on) }
            LabEffect.Surround -> lab.updateSpatial { it.copy(surround = on) }
            LabEffect.Spatial -> lab.updateSpatial { it.copy(enabled = on) }
            LabEffect.Mono -> lab.updateSpatial { it.copy(mono = on) }
            LabEffect.Reverb -> lab.updateReverb { it.copy(enabled = on) }
            LabEffect.Loudness -> lab.updateLoudness { it.copy(enabled = on) }
            LabEffect.EightD -> lab.updateEightD { it.copy(enabled = on) }
            LabEffect.Normalization -> save { it[AudioNormalizationKey] = on }
            LabEffect.Volume -> lab.updateVolume { it.copy(enabled = on) }
            LabEffect.Transition, LabEffect.Speed -> Unit
        }
    }

    fun stepSpeed(by: Float) = lab.updatePlayback { it.copy(speed = ((it.speed + by) * 100).roundToInt() / 100f) }

    fun setOption(option: DacOption, on: Boolean) = save { it[option.key] = on }

    fun setPassMode(mode: AudioPassMode) = save { it[AudioPassModeKey] = mode.name }

    private fun save(change: (MutablePreferences) -> Unit) {
        viewModelScope.launch { context.dataStore.edit { change(it) } }
    }

    private fun text(@StringRes id: Int): String = context.getString(id)

    // the headphone's name when a correction is all the curve does, else the preset or custom
    private fun equalizerValue(eq: EqSettings, own: Map<String, String>): String {
        val curve = eq.presetId?.let { id -> EqPresets.BuiltIn.firstOrNull { it.id == id }?.name ?: own[id] } ?: text(R.string.lab_status_custom)
        val headphone = eq.correction?.takeIf { eq.correctionEnabled }?.model
        return if (headphone != null && eq.presetId == EqPresets.FlatId) headphone else curve
    }

    private val DacOption.key
        get() = when (this) {
            DacOption.PreferUsb -> PreferUsbDacKey
            DacOption.HiRes -> HiResOutputKey
            DacOption.Resampler -> HiFiResamplerKey
            DacOption.Passthrough -> UsbPassthroughKey
        }

    @get:StringRes
    private val CrossmixMode.label: Int
        get() = when (this) {
            CrossmixMode.OFF -> R.string.lab_transition_off
            CrossmixMode.AUTO_CROSSFADE -> R.string.lab_transition_auto
            CrossmixMode.MANUAL_CROSSFADE -> R.string.lab_transition_manual
            CrossmixMode.CROSSMIX -> R.string.lab_transition_crossmix
        }
}
