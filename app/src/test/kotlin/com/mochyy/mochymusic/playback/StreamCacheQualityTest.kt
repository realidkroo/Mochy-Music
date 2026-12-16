package com.mochyy.mochymusic.playback

import com.mochyy.mochymusic.constants.AudioQuality
import com.mochyy.mochymusic.db.entities.FormatEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamCacheQualityTest {

    private fun format(itag: Int, bitrate: Int, sampleRate: Int? = 48_000, mime: String = "audio/webm") = FormatEntity(
        id = "vid1",
        itag = itag,
        mimeType = mime,
        codecs = if (mime == "audio/webm") "opus" else "mp4a.40.2",
        bitrate = bitrate,
        sampleRate = sampleRate,
        contentLength = 3_000_000L,
        loudnessDb = -6.0,
        playbackUrl = null,
    )

    @Test
    fun `effectiveTier maps AUTO on cellular to MEDIUM and honors Data Saver`() {
        assertEquals(AudioQuality.HIGH, StreamCacheQuality.effectiveTier(AudioQuality.AUTO, networkMetered = false, dataSaverActive = false))
        assertEquals(AudioQuality.MEDIUM, StreamCacheQuality.effectiveTier(AudioQuality.AUTO, networkMetered = true, dataSaverActive = false))
        assertEquals(AudioQuality.HIGH, StreamCacheQuality.effectiveTier(AudioQuality.HIGH, networkMetered = true, dataSaverActive = false))
        assertEquals(AudioQuality.MEDIUM, StreamCacheQuality.effectiveTier(AudioQuality.MEDIUM, networkMetered = false, dataSaverActive = false))
        assertEquals(AudioQuality.LOW, StreamCacheQuality.effectiveTier(AudioQuality.HIGH, networkMetered = false, dataSaverActive = true))
        assertEquals(AudioQuality.LOW, StreamCacheQuality.effectiveTier(AudioQuality.AUTO, networkMetered = true, dataSaverActive = true))
    }

    @Test
    fun `rejects cached 64 kbps and itag 18 fallback when online on MEDIUM or HIGH`() {
        val opus64 = format(itag = 250, bitrate = 70_000)
        val heAac48 = format(itag = 139, bitrate = 50_000, sampleRate = 22_050, mime = "audio/mp4")
        val prog18 = format(itag = 18, bitrate = 108_000, sampleRate = 22_050, mime = "video/mp4")

        assertFalse(StreamCacheQuality.isAcceptableForTier(opus64, AudioQuality.MEDIUM, offline = false))
        assertFalse(StreamCacheQuality.isAcceptableForTier(opus64, AudioQuality.HIGH, offline = false))
        assertFalse(StreamCacheQuality.isAcceptableForTier(heAac48, AudioQuality.MEDIUM, offline = false))
        assertFalse(StreamCacheQuality.isAcceptableForTier(prog18, AudioQuality.HIGH, offline = false))
        assertFalse(StreamCacheQuality.isAcceptableForTier(prog18, AudioQuality.LOW, offline = false))

        // LOW accepts 64k Opus, and offline mode always allows any cached file
        assertTrue(StreamCacheQuality.isAcceptableForTier(opus64, AudioQuality.LOW, offline = false))
        assertTrue(StreamCacheQuality.isAcceptableForTier(opus64, AudioQuality.HIGH, offline = true))
        assertTrue(StreamCacheQuality.isAcceptableForTier(prog18, AudioQuality.HIGH, offline = true))
    }

    @Test
    fun `accepts 128k AAC and 160k Opus and 256k Premium cached streams`() {
        val aac128 = format(itag = 140, bitrate = 130_500, sampleRate = 44_100, mime = "audio/mp4")
        val opus160 = format(itag = 251, bitrate = 145_000, sampleRate = 48_000, mime = "audio/webm")
        val prem256 = format(itag = 774, bitrate = 256_000, sampleRate = 48_000, mime = "audio/webm")

        assertTrue(StreamCacheQuality.isAcceptableForTier(aac128, AudioQuality.MEDIUM, offline = false))
        assertTrue(StreamCacheQuality.isAcceptableForTier(aac128, AudioQuality.HIGH, offline = false))
        assertTrue(StreamCacheQuality.isAcceptableForTier(opus160, AudioQuality.HIGH, offline = false))
        assertTrue(StreamCacheQuality.isAcceptableForTier(prem256, AudioQuality.HIGH, offline = false))
    }
}
