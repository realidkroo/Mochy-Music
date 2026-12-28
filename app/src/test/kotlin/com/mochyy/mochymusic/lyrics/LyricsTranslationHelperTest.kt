package com.mochyy.mochymusic.lyrics

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When translations are on screen: right after a launch, after the user turns them off, and on the next song. */
class LyricsTranslationHelperTest {

    private val isOn get() = LyricsTranslationHelper.translationOn.value

    // one test because the helper lives as long as the app, and only its first song counts as a launch
    @Test
    fun `the saved setting is followed from the first song, and turning translations off sticks`() {
        assertFalse(isOn)
        LyricsTranslationHelper.onSongChanged(null, sessionWide = true)
        assertFalse("nothing plays yet", isOn)

        LyricsTranslationHelper.onSongChanged("first", sessionWide = true)
        assertTrue("saved as on, so the first song is translated", isOn)

        LyricsTranslationHelper.triggerClearTranslations()
        LyricsTranslationHelper.onSongChanged("first", sessionWide = true)
        assertFalse("opening the lyrics again doesn't undo show original", isOn)

        LyricsTranslationHelper.triggerManualTranslation()
        LyricsTranslationHelper.onSongChanged("second", sessionWide = true)
        assertTrue("carries over to the next song", isOn)

        LyricsTranslationHelper.onSongChanged("third", sessionWide = false)
        assertFalse("without the setting each song starts untranslated", isOn)
    }
}
