package com.mochyy.mochymusic.ui.player

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.lyrics.LyricsEntry
import com.mochyy.mochymusic.modules.skin.SkinAlign
import com.mochyy.mochymusic.ui.player.styles.lyricTextAlign
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsDirectionTest {
    private fun song(vararg lines: String) = lines.mapIndexed { i, text -> LyricsEntry(i * 1000L, text) }

    @Test
    fun `a song reads the way most of its lines do`() {
        assertTrue(lyricsReadRtl(song("مرحبا يا عالم", "Hello", "♪", "كيف الحال")))
        assertTrue(lyricsReadRtl(song("שלום עולם")))
        assertFalse(lyricsReadRtl(song("Hello", "how are you", "مرحبا")))
        assertFalse(lyricsReadRtl(emptyList()))
    }

    @Test
    fun `module lyrics start on the side the song is read from`() {
        assertEquals(TextAlign.Left, SkinAlign.Start.lyricTextAlign(rtl = false))
        assertEquals(TextAlign.Right, SkinAlign.Start.lyricTextAlign(rtl = true))
        assertEquals(TextAlign.Right, SkinAlign.End.lyricTextAlign(rtl = false))
        assertEquals(TextAlign.Left, SkinAlign.End.lyricTextAlign(rtl = true))
        assertEquals(TextAlign.Center, SkinAlign.Center.lyricTextAlign(rtl = true))
    }

    @Test
    fun `only joined letters lose the tight spacing`() {
        val tight = TextStyle(letterSpacing = (-0.05).em)
        assertEquals(0.sp, tight.spacedFor("طب وليه").letterSpacing)
        assertEquals(0.sp, tight.spacedFor("Habibi حبيبي").letterSpacing)
        assertEquals(tight, tight.spacedFor("Hello"))
        assertEquals(tight, tight.spacedFor("שלום"))
    }
}
