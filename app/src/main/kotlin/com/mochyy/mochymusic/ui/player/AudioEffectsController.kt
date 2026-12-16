package com.mochyy.mochymusic.ui.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer

object AudioEffectsController {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId == 0) return
        release()
        runCatching {
            equalizer = Equalizer(0, audioSessionId).apply { enabled = true }
            bassBoost = BassBoost(0, audioSessionId).apply { enabled = true }
        }
    }

    fun getBandCount(): Short = equalizer?.numberOfBands ?: 5

    fun getBandLevelRange(): ShortArray = equalizer?.bandLevelRange ?: shortArrayOf(-1500, 1500)

    fun setBandLevel(band: Short, level: Short) {
        runCatching { equalizer?.setBandLevel(band, level) }
    }

    fun setBassStrength(strength: Short) {
        runCatching { bassBoost?.setStrength(strength.coerceIn(0, 1000)) }
    }

    fun applyPreset(index: Short) {
        runCatching { equalizer?.usePreset(index) }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
    }
}
