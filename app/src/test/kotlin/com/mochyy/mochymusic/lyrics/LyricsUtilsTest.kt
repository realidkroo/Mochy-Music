package com.mochyy.mochymusic.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsUtilsTest {
    @Test
    fun `keeps the space when the gap between words is its own timed piece`() {
        val lines = LyricsUtils.parseLyrics(
            "[00:01.00]<00:01.00>I<00:01.40> <00:01.50>love<00:01.90> <00:02.00>you"
        )
        assertEquals("I love you", lines.single().text)
    }

    @Test
    fun `keeps the space when it comes right after the word tag`() {
        val lines = LyricsUtils.parseLyrics("[00:01.00]<00:01.00>I<00:01.50> love<00:02.00> you")
        assertEquals("I love you", lines.single().text)
    }

    @Test
    fun `one stray double space does not glue short words together`() {
        assertEquals("I love you baby", LyricsUtils.repairRichSyncPlainText("I love you  baby"))
    }

    @Test
    fun `old syllable-split text is still rejoined`() {
        assertEquals("want you", LyricsUtils.repairRichSyncPlainText("wa nt  yo u"))
    }

    @Test
    fun `lines all stamped at zero count as unsynced`() {
        val lines = LyricsUtils.parseLyrics("[00:00.00]first line\n[00:00.00]second line\n[00:00.00]third line")
        assertTrue(LyricsUtils.isUnsynced(lines))
        assertEquals(LyricsUtils.SyncKind.PLAIN, LyricsUtils.syncKind("[00:00.00]first line\n[00:00.00]second line"))
    }

    @Test
    fun `timed lines are not unsynced`() {
        val lines = LyricsUtils.parseLyrics("[00:01.00]first line\n[00:04.00]second line")
        assertFalse(LyricsUtils.isUnsynced(lines))
    }

    @Test
    fun `plain lyrics parse one entry per line`() {
        val lines = LyricsUtils.parsePlainLyrics("[ar:Someone]\nfirst line\n\nsecond line\n")
        assertEquals(listOf("first line", "second line"), lines.map { it.text })
    }

    @Test
    fun `short lrc stamps keep their lines and times`() {
        val lines = LyricsUtils.parseLyrics("[1:05]One\n[00:12.3]Two\n[00:12.50]Three\n[00:12.500]Four\n[01:05]Five")
        // parseLyrics sorts the lines by time
        assertEquals(listOf("Two", "Three", "Four", "One", "Five"), lines.map { it.text })
        assertEquals(listOf(12_300L, 12_500L, 12_500L, 65_000L, 65_000L), lines.map { it.time })
    }

    @Test
    fun `lrc line with several space separated loose stamps keeps every time`() {
        val lines = LyricsUtils.parseLyrics("[0:01.5][00:03]Repeat me")
        assertEquals(listOf("Repeat me", "Repeat me"), lines.map { it.text })
        assertEquals(listOf(1_500L, 3_000L), lines.map { it.time })
    }

    @Test
    fun `duet needs two voices, not just tags`() {
        assertTrue(LyricsUtils.hasDistinctVoices("[00:01.00]{agent:v1}one\n[00:03.00]{agent:v2}two"))
        assertFalse(LyricsUtils.hasDistinctVoices("[00:01.00]{agent:v1}one\n[00:03.00]{agent:v1}two"))
        assertTrue(LyricsUtils.hasDistinctVoices("[00:01.00]one\n[00:03.00]{agent:v2}two"))
    }
}
