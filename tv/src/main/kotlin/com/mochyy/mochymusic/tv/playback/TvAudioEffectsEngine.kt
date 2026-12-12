package com.mochyy.mochymusic.tv.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import com.mochyy.mochymusic.tv.data.TvEqPreset
import kotlin.math.roundToInt

/**
 * Lightweight zero-bloat hardware audio DSP for Android TV.
 * Binds directly to ExoPlayer's audioSessionId using Android's native audiofx pipeline.
 */
class TvAudioEffectsEngine {
    private var boundSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudness: LoudnessEnhancer? = null

    private var currentPreset: TvEqPreset = TvEqPreset.FLAT
    private var spatialEnabled: Boolean = false
    private var loudnessEnabled: Boolean = false

    val isAttached: Boolean
        get() = boundSessionId > 0 && equalizer != null

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == boundSessionId) return
        release()
        boundSessionId = audioSessionId

        equalizer = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
        bassBoost = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
        virtualizer = runCatching { Virtualizer(0, audioSessionId) }.getOrNull()
        loudness = runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()

        applyCurrentState()
    }

    fun updateSettings(preset: TvEqPreset, spatial: Boolean, loudnessBoost: Boolean) {
        currentPreset = preset
        spatialEnabled = spatial
        loudnessEnabled = loudnessBoost
        applyCurrentState()
    }

    private fun applyCurrentState() {
        val eq = equalizer
        if (eq != null) {
            runCatching {
                val enableEq = currentPreset != TvEqPreset.FLAT
                eq.enabled = enableEq
                if (enableEq) {
                    val bands = eq.numberOfBands.toInt().coerceAtLeast(1)
                    val range = eq.bandLevelRange
                    val minMb = range[0].toInt()
                    val maxMb = range[1].toInt()
                    val offsets = currentPreset.bandOffsetsDb
                    for (band in 0 until bands) {
                        val mappedIdx = ((band.toFloat() / bands) * offsets.size).toInt()
                            .coerceIn(0, offsets.lastIndex)
                        val targetMb = (offsets[mappedIdx] * 100f).roundToInt().coerceIn(minMb, maxMb)
                        eq.setBandLevel(band.toShort(), targetMb.toShort())
                    }
                }
            }
        }

        bassBoost?.let { bb ->
            runCatching {
                val strength = currentPreset.bassBoostStrength.coerceIn(0, 1000)
                bb.enabled = strength > 0
                if (strength > 0 && bb.strengthSupported) {
                    bb.setStrength(strength.toShort())
                }
            }
        }

        virtualizer?.let { virt ->
            runCatching {
                virt.enabled = spatialEnabled
                if (spatialEnabled && virt.strengthSupported) {
                    virt.setStrength(650.toShort())
                }
            }
        }

        loudness?.let { le ->
            runCatching {
                le.enabled = loudnessEnabled
                if (loudnessEnabled) {
                    // Gentle +4.5 dB loudness normalization target without harsh clipping
                    le.setTargetGain(450)
                }
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudness?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudness = null
        boundSessionId = 0
    }
}
