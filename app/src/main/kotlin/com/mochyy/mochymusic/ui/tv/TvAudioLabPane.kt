// TvAudioLabPane.kt

package com.mochyy.mochymusic.ui.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.AudioNormalizationKey
import com.mochyy.mochymusic.constants.CrossfadeDurationKey
import com.mochyy.mochymusic.constants.CrossmixMode
import com.mochyy.mochymusic.constants.CrossmixModeKey
import com.mochyy.mochymusic.constants.DefaultTransitionMode
import com.mochyy.mochymusic.constants.TransportFadeEnabledKey
import com.mochyy.mochymusic.di.AudioLabEntryPoint
import com.mochyy.mochymusic.eq.EqPresets
import com.mochyy.mochymusic.eq.ReverbPresets
import com.mochyy.mochymusic.eq.audio.ReplayGainMode
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import dagger.hilt.android.EntryPointAccessors
import kotlin.math.roundToInt

// TV-adapted Audio Lab: full D-pad control over EQ, Loudness, Reverb, 8D, Transitions, and Speed (headphone-only spatial hidden)
@Composable
internal fun TvAudioLabPane(firstFocus: FocusRequester) {
    val context = LocalContext.current
    val store = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, AudioLabEntryPoint::class.java).audioLabStore()
    }
    val eq by store.eq.collectAsState()
    val userPresets by store.presets.collectAsState()
    val loudness by store.loudness.collectAsState()
    val reverb by store.reverb.collectAsState()
    val eightD by store.eightD.collectAsState()
    val playback by store.playback.collectAsState()
    val normalize by store.normalize.collectAsState()

    var audioNorm by rememberPreference(AudioNormalizationKey, true)
    var transitionMode by rememberEnumPreference(CrossmixModeKey, DefaultTransitionMode)
    var crossfadeSeconds by rememberPreference(CrossfadeDurationKey, 5f)
    var transportFade by rememberPreference(TransportFadeEnabledKey, true)

    val allPresetIds = remember(userPresets) {
        EqPresets.BuiltIn.map { it.id to it.name } + userPresets.map { it.id to it.name }
    }
    val activePresetName = remember(eq.presetId, allPresetIds) {
        allPresetIds.firstOrNull { it.first == eq.presetId }?.second ?: "Custom"
    }

    TvSettingsList {
        item("hdr") {
            TvSettingHeader(
                title = stringResource(R.string.tv_settings_audio_lab),
                subtitle = "Equalizer, sound effects, transitions, and playback tuning",
            )
        }

        // ---- Equalizer ----
        item("eq_lbl") { TvSettingSectionLabel(stringResource(R.string.tv_equalizer)) }
        item("eq_on") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_equalizer),
                subtitle = if (eq.enabled) "Active · $activePresetName" else "Off",
                checked = eq.enabled,
                onCheckedChange = { enabled -> store.updateEq { it.copy(enabled = enabled) } },
                modifier = Modifier.focusRequester(firstFocus),
            )
        }
        item("eq_presets") {
            TvSettingChipGroup(
                title = stringResource(R.string.tv_eq_preset),
                subtitle = activePresetName,
                options = allPresetIds,
                selected = allPresetIds.firstOrNull { it.first == eq.presetId } ?: allPresetIds.first(),
                labelOf = { it.second },
                onSelect = { (id, _) ->
                    val builtIn = EqPresets.BuiltIn.firstOrNull { it.id == id }
                    val custom = userPresets.firstOrNull { it.id == id }
                    when {
                        builtIn != null -> store.updateEq {
                            it.copy(enabled = true, nodes = builtIn.nodes, presetId = builtIn.id, preamp = 0.0)
                        }
                        custom != null -> store.updateEq {
                            it.copy(enabled = true, nodes = custom.nodes, presetId = custom.id, preamp = custom.preamp)
                        }
                    }
                },
            )
        }
        item("eq_auto_preamp") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_eq_auto_preamp),
                subtitle = "Prevent clipping automatically when boosting frequencies",
                checked = eq.autoPreamp,
                onCheckedChange = { auto -> store.updateEq { it.copy(autoPreamp = auto) } },
            )
        }
        item("eq_preamp") {
            TvSettingStepperRow(
                title = stringResource(R.string.tv_eq_preamp),
                subtitle = "Use Left / Right to adjust gain",
                valueText = "%+.1f dB".format(eq.preamp),
                onDecrement = { store.setEqPreamp((eq.preamp - 0.5).coerceAtLeast(-12.0)) },
                onIncrement = { store.setEqPreamp((eq.preamp + 0.5).coerceAtMost(12.0)) },
            )
        }

        // ---- Loudness ----
        item("loud_lbl") { TvSettingSectionLabel(stringResource(R.string.tv_loudness)) }
        item("loud_on") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_loudness),
                subtitle = if (loudness.enabled) "+%.1f dB boost".format(loudness.boostDb) else "Off",
                checked = loudness.enabled,
                onCheckedChange = { on -> store.updateLoudness { it.copy(enabled = on) } },
            )
        }
        if (loudness.enabled) {
            item("loud_boost") {
                TvSettingStepperRow(
                    title = stringResource(R.string.tv_loudness_boost),
                    subtitle = "Use Left / Right to adjust boost",
                    valueText = "+%.1f dB".format(loudness.boostDb),
                    onDecrement = { store.updateLoudness { it.copy(boostDb = (it.boostDb - 1f).coerceAtLeast(0f)) } },
                    onIncrement = { store.updateLoudness { it.copy(boostDb = (it.boostDb + 1f).coerceAtMost(12f)) } },
                )
            }
            item("loud_comp") {
                TvSettingStepperRow(
                    title = stringResource(R.string.tv_loudness_compression),
                    subtitle = "Use Left / Right to adjust dynamics",
                    valueText = "${(loudness.compression * 100f).roundToInt()}%",
                    onDecrement = { store.updateLoudness { it.copy(compression = (it.compression - 0.1f).coerceAtLeast(0f)) } },
                    onIncrement = { store.updateLoudness { it.copy(compression = (it.compression + 0.1f).coerceAtMost(1f)) } },
                )
            }
        }

        // ---- Reverb ----
        item("rev_lbl") { TvSettingSectionLabel(stringResource(R.string.tv_reverb)) }
        item("rev_on") {
            val roomName = ReverbPresets.All.firstOrNull { it.id == reverb.presetId }?.name ?: "Custom"
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_reverb),
                subtitle = if (reverb.enabled) "$roomName · ${(reverb.mix * 100f).roundToInt()}% mix" else "Off",
                checked = reverb.enabled,
                onCheckedChange = { on -> store.updateReverb { it.copy(enabled = on) } },
            )
        }
        if (reverb.enabled) {
            item("rev_room") {
                val activeRoom = ReverbPresets.All.firstOrNull { it.id == reverb.presetId } ?: ReverbPresets.Default
                TvSettingChipGroup(
                    title = stringResource(R.string.tv_reverb_room),
                    subtitle = activeRoom.name,
                    options = ReverbPresets.All,
                    selected = activeRoom,
                    labelOf = { it.name },
                    onSelect = { preset -> store.updateReverb { it.withPreset(preset).copy(enabled = true) } },
                )
            }
            item("rev_mix") {
                TvSettingStepperRow(
                    title = stringResource(R.string.tv_reverb_mix),
                    subtitle = "Use Left / Right to adjust wet mix",
                    valueText = "${(reverb.mix * 100f).roundToInt()}%",
                    onDecrement = { store.updateReverb { it.copy(mix = (it.mix - 0.05f).coerceAtLeast(0f)) } },
                    onIncrement = { store.updateReverb { it.copy(mix = (it.mix + 0.05f).coerceAtMost(1f)) } },
                )
            }
        }

        // ---- 8D Audio ----
        item("8d_lbl") { TvSettingSectionLabel(stringResource(R.string.tv_eight_d)) }
        item("8d_on") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_eight_d),
                subtitle = if (eightD.enabled) "%.2f Hz · ${(eightD.depth * 100f).roundToInt()}%% depth".format(eightD.rotationSpeedHz) else "Off",
                checked = eightD.enabled,
                onCheckedChange = { on -> store.updateEightD { it.copy(enabled = on) } },
            )
        }
        if (eightD.enabled) {
            item("8d_speed") {
                TvSettingStepperRow(
                    title = stringResource(R.string.tv_eight_d_speed),
                    subtitle = "Use Left / Right to adjust rotation",
                    valueText = "%.2f Hz".format(eightD.rotationSpeedHz),
                    onDecrement = { store.updateEightD { it.copy(rotationSpeedHz = (it.rotationSpeedHz - 0.05f).coerceAtLeast(0.05f)) } },
                    onIncrement = { store.updateEightD { it.copy(rotationSpeedHz = (it.rotationSpeedHz + 0.05f).coerceAtMost(0.50f)) } },
                )
            }
        }

        // ---- Transitions ----
        item("trans_lbl") { TvSettingSectionLabel(stringResource(R.string.tv_transitions)) }
        item("trans_mode") {
            val modes = remember {
                listOf(
                    CrossmixMode.CROSSMIX,
                    CrossmixMode.AUTO_CROSSFADE,
                    CrossmixMode.MANUAL_CROSSFADE,
                    CrossmixMode.OFF,
                )
            }
            TvSettingChipGroup(
                title = stringResource(R.string.tv_transition_mode),
                subtitle = tvCrossmixLabel(transitionMode),
                options = modes,
                selected = transitionMode,
                labelOf = ::tvCrossmixLabel,
                onSelect = { transitionMode = it },
            )
        }
        if (transitionMode != CrossmixMode.OFF) {
            item("crossfade_sec") {
                TvSettingStepperRow(
                    title = stringResource(R.string.tv_crossfade_duration),
                    subtitle = "Use Left / Right to adjust overlap",
                    valueText = "${crossfadeSeconds.roundToInt()}s",
                    onDecrement = { crossfadeSeconds = (crossfadeSeconds - 1f).coerceAtLeast(1f) },
                    onIncrement = { crossfadeSeconds = (crossfadeSeconds + 1f).coerceAtMost(12f) },
                )
            }
        }
        item("transport_fade") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_transport_fade),
                subtitle = "Gentle fade when pausing, resuming, or skipping",
                checked = transportFade,
                onCheckedChange = { transportFade = it },
            )
        }

        // ---- Normalization & Speed ----
        item("norm_lbl") { TvSettingSectionLabel("Level & Speed") }
        item("norm_on") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_normalization),
                subtitle = "Keep volume consistent across tracks",
                checked = audioNorm,
                onCheckedChange = { audioNorm = it },
            )
        }
        item("rg_mode") {
            TvSettingChipGroup(
                title = stringResource(R.string.tv_replaygain_mode),
                subtitle = normalize.replayGainMode.name,
                options = ReplayGainMode.entries,
                selected = normalize.replayGainMode,
                labelOf = { it.name },
                onSelect = { mode -> store.updateNormalize { it.copy(replayGainMode = mode) } },
            )
        }
        item("speed") {
            TvSettingStepperRow(
                title = stringResource(R.string.tv_playback_speed),
                subtitle = "Use Left / Right to step speed, OK to reset to 1.00x",
                valueText = "%.2fx".format(playback.speed),
                onDecrement = { store.updatePlayback { it.copy(speed = ((it.speed * 20f).roundToInt() - 1).coerceAtLeast(10) / 20f) } },
                onIncrement = { store.updatePlayback { it.copy(speed = ((it.speed * 20f).roundToInt() + 1).coerceAtMost(40) / 20f) } },
                onClick = { store.updatePlayback { it.copy(speed = 1f, pitchSemitones = 0f) } },
            )
        }
        item("preserve_pitch") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_preserve_pitch),
                subtitle = "Keep vocal pitch natural when changing speed",
                checked = playback.preservePitch,
                onCheckedChange = { preserve -> store.updatePlayback { it.copy(preservePitch = preserve) } },
            )
        }
    }
}

private fun tvCrossmixLabel(mode: CrossmixMode): String = when (mode) {
    CrossmixMode.CROSSMIX -> "Crossmix"
    CrossmixMode.AUTO_CROSSFADE -> "Auto crossfade"
    CrossmixMode.MANUAL_CROSSFADE -> "Manual crossfade"
    CrossmixMode.OFF -> "Off"
}
