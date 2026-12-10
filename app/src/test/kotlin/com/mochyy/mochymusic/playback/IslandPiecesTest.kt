package com.mochyy.mochymusic.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandPiecesTest {
    @Test
    fun shortLineStaysWhole() = assertEquals(listOf("Time is tickin'"), islandPieces("Time is tickin'", 15))

    @Test
    fun longLineSplitsEvenlyWithoutAStrayLastWord() = assertEquals(
        listOf("Your mind's", "all trapped", "in a loop"),
        islandPieces("Your mind's all trapped in a loop", 15),
    )

    @Test
    fun aLoneLastWordJoinsThePieceBefore() = assertEquals(
        listOf("Enjoy yourself", "and have fun tonight"),
        islandPieces("Enjoy yourself and have fun tonight", 16),
    )

    @Test
    fun piecesStayNearTheWidth() {
        val line = "I have to ask you this question do you really want to know"
        islandPieces(line, 16).forEach { assertTrue(it, displayWidth(it) <= 16 + 4) }
    }

    @Test
    fun cjkCountsDoubleAndBreaksBetweenCharacters() = assertEquals(listOf("我有", "一个", "问题"), islandPieces("我有一个问题", 4))

    @Test
    fun chineseKeepsThePhrasesBetweenItsSpaces() = assertEquals(
        listOf("大樹下的妳", "紅色圍巾", "手心里捧的雨"),
        islandPieces("大樹下的妳 紅色圍巾 手心里捧的雨", 16),
    )

    @Test
    fun chineseLinePagesWithoutLosingText() {
        val line = "大樹下的妳 紅色圍巾 手牽手走過的街"
        val pieces = islandPieces(line, 16)
        assertTrue(pieces.toString(), pieces.size > 1)
        assertEquals(line.replace(" ", ""), pieces.joinToString("").replace(" ", ""))
        pieces.forEach { assertTrue(it, displayWidth(it) <= 16 + 4) }
    }
}
