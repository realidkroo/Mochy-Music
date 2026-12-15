package com.mochyy.mochymusic.playback

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.mochyy.mochymusic.constants.PreloadAheadKey
import com.mochyy.mochymusic.constants.PreloadSecondsMobileKey
import org.junit.Assert.assertEquals
import org.junit.Test

class PreloaderTest {

    @Test
    fun secondsFollowTheStreamsOwnSize() {
        // 50 MB over 250 s is 200 kB a second
        assertEquals(4_000_000L, preloadBytes(20, 50_000_000L, 250, 24_000L))
    }

    @Test
    fun unknownSizeOrLengthUsesTheUsualRate() {
        assertEquals(480_000L, preloadBytes(20, -1L, 250, 24_000L))
        assertEquals(480_000L, preloadBytes(20, 5_000_000L, null, 24_000L))
        assertEquals(480_000L, preloadBytes(20, 5_000_000L, 0, 24_000L))
    }

    @Test
    fun neverLessThanTheMinimum() {
        assertEquals(PreloadTuning.MinBytes, preloadBytes(5, 1_000L, 250, 24_000L))
    }

    @Test
    fun noSecondsMeansAllOfIt() {
        assertEquals(50_000_000L, preloadBytes(null, 50_000_000L, 250, 24_000L))
        assertEquals(Long.MAX_VALUE, preloadBytes(null, -1L, 250, 24_000L))
    }

    @Test
    fun savedSettingsStayInRange() {
        assertEquals(PreloadSettings(), PreloadSettings.from(mutablePreferencesOf()))
        // mobile data is only spent on whole songs when asked to
        assertEquals(false, PreloadSettings.from(mutablePreferencesOf()).wholeSongMobile)
        val odd = PreloadSettings.from(mutablePreferencesOf(PreloadAheadKey to 99, PreloadSecondsMobileKey to 0))
        assertEquals(PreloadSettings.Amount(4, 20), odd.wifi)
        assertEquals(PreloadSettings.Amount(1, 5), odd.mobile)
    }

    @Test
    fun youTubesStartIsSavedOnlyWhenTheSongStartsThere() {
        // no module had it
        assertEquals(true, needsYouTubeStart(null, startsOnYouTube = false, cacheOff = false))
        // the module's copy is ready, fast start isn't needed
        assertEquals(false, needsYouTubeStart(Fetch.Done(0), startsOnYouTube = true, cacheOff = false))
        // the module's copy couldn't be saved: only fast start begins on youtube
        assertEquals(true, needsYouTubeStart(Fetch.LookupOnly, startsOnYouTube = true, cacheOff = false))
        assertEquals(true, needsYouTubeStart(Fetch.Failed, startsOnYouTube = true, cacheOff = false))
        assertEquals(false, needsYouTubeStart(Fetch.Failed, startsOnYouTube = false, cacheOff = false))
        assertEquals(false, needsYouTubeStart(Fetch.LookupOnly, startsOnYouTube = true, cacheOff = true))
    }
}
