package com.mochyy.mochymusic.playback

import com.mochyy.mochymusic.module.MatchedTrack
import com.mochyy.mochymusic.module.SourceStream
import com.mochyy.mochymusic.module.StreamFormat
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityAutoUpgradeTest {

    private fun stream(qualityLabel: String, codec: String? = null) = SourceStream(
        url = "https://example.org/audio",
        format = StreamFormat.Progressive,
        sourceLabel = "Test",
        qualityLabel = qualityLabel,
        codec = codec,
        sampleRateHz = 44_100,
        matched = MatchedTrack("1", "Title", "Artist", null, 180_000L, 1f),
    )

    @Test
    fun acceptsLosslessAndHighBitrateAacOverOpusOnly() {
        assertTrue(QualityAutoUpgrade.isBetterUpgradeStream(stream("FLAC", "FLAC"), "OPUS"))
        assertTrue(QualityAutoUpgrade.isBetterUpgradeStream(stream("AAC 320", "AAC"), "OPUS"))
        assertTrue(QualityAutoUpgrade.isBetterUpgradeStream(stream("AAC 320", "AAC"), "VORBIS"))

        assertFalse(QualityAutoUpgrade.isBetterUpgradeStream(stream("AAC 160", "AAC"), "OPUS"))
        assertFalse(QualityAutoUpgrade.isBetterUpgradeStream(stream("AAC 96", "AAC"), "OPUS"))
        assertFalse(QualityAutoUpgrade.isBetterUpgradeStream(stream("AAC", "AAC"), "OPUS"))
        assertFalse(QualityAutoUpgrade.isBetterUpgradeStream(stream("AAC 320", "AAC"), "AAC"))
        assertFalse(QualityAutoUpgrade.isBetterUpgradeStream(stream("AAC 320", "AAC"), "FLAC"))
    }

    @Test
    fun decodedUpgradeMatchesLosslessOrApprovedAacFromOpus() {
        assertTrue(QualityAutoUpgrade.isDecodedUpgrade("FLAC", "OPUS", "FLAC"))
        assertTrue(QualityAutoUpgrade.isDecodedUpgrade("ALAC", "AAC", "ALAC"))
        assertTrue(QualityAutoUpgrade.isDecodedUpgrade("AAC", "OPUS", "AAC"))

        assertFalse(QualityAutoUpgrade.isDecodedUpgrade("AAC", "AAC", "AAC"))
        assertFalse(QualityAutoUpgrade.isDecodedUpgrade("MP3", "OPUS", "AAC"))
        assertFalse(QualityAutoUpgrade.isDecodedUpgrade("AAC", "FLAC", "AAC"))
    }
}
