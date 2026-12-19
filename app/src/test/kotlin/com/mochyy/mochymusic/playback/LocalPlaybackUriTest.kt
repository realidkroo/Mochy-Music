package com.mochyy.mochymusic.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalPlaybackUriTest {
    @Test
    fun repairOverridesOldQueuedFile() {
        assertEquals("content://media/new", localPlaybackUri("content://media/new", "file:///old.mp3"))
        assertEquals("file:///old.mp3", localPlaybackUri(" ", "file:///old.mp3"))
    }

    @Test
    fun absoluteFileNamesAreEncodedAndRemoteReferencesRejected() {
        assertEquals("file:/Music/song%20%231.mp3", localPlaybackUri("/Music/song #1.mp3", null))
        assertNull(localPlaybackUri("https://example.org/music", "LOCAL_abc"))
        assertNull(localPlaybackUri("", ""))
    }
}
