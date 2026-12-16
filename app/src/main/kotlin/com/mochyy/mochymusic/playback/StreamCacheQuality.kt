package com.mochyy.mochymusic.playback

import com.mochyy.mochymusic.constants.AudioQuality
import com.mochyy.mochymusic.db.entities.FormatEntity

// decides when a temporary playerCache copy is good enough for the active quality tier, so a low-bitrate mobile or emergency fallback stream never stays pinned on wi-fi
internal object StreamCacheQuality {
    // itag 18 is the emergency 360p progressive video fallback (22 kHz low-quality AAC); 139/249/250/599/600 are YouTube's <= 70 kbps low tier
    const val ProgressiveFallbackItag = 18
    private val LowQualityItags = setOf(ProgressiveFallbackItag, 139, 249, 250, 599, 600)
    private const val MinMediumBitrateBps = 100_000
    private const val MinStandardSampleRateHz = 44_100

    /** effective YouTube quality tier for the current setting, network and data saver state */
    fun effectiveTier(quality: AudioQuality, networkMetered: Boolean, dataSaverActive: Boolean): AudioQuality = when {
        dataSaverActive -> AudioQuality.LOW
        quality == AudioQuality.LOW -> AudioQuality.LOW
        quality == AudioQuality.MEDIUM -> AudioQuality.MEDIUM
        quality == AudioQuality.AUTO -> if (networkMetered) AudioQuality.MEDIUM else AudioQuality.HIGH
        else -> AudioQuality.HIGH
    }

    /** cache tag so a cached stream URL for one effective tier isn't reused after switching networks or quality */
    fun urlTierKey(quality: AudioQuality, networkMetered: Boolean, dataSaverActive: Boolean): String =
        effectiveTier(quality, networkMetered, dataSaverActive).name

    /** true when the cached format satisfies the active tier (or when offline, where any cached copy should still play) */
    fun isAcceptableForTier(
        format: FormatEntity?,
        wantedTier: AudioQuality,
        offline: Boolean,
    ): Boolean {
        if (offline || format == null) return true
        // emergency progressive fallback (itag 18) is never kept as a permanent cached copy while online
        if (format.itag == ProgressiveFallbackItag) return false
        if (wantedTier == AudioQuality.LOW) return true
        if (format.itag in LowQualityItags) return false
        if (format.bitrate in 1 until MinMediumBitrateBps) return false
        if (format.sampleRate != null && format.sampleRate in 1 until MinStandardSampleRateHz) return false
        return true
    }
}
