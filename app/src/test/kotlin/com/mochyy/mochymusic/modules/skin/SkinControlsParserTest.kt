package com.mochyy.mochymusic.modules.skin

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.ui.component.placePopup
import com.mochyy.mochymusic.ui.component.popupStart
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkinControlsParserTest {

    private fun block(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    @Test
    fun aSettingFillsInAnyValueAndFallsBackWhenEmpty() {
        val raw = block("""{ "switch": { "on": "${'$'}green|#30D158", "width": "${'$'}wide|64" } }""")
        val picked = SkinControlsParser.controls(raw.boundTo(mapOf("green" to "#FF0000", "wide" to "50"))!!)!!.switch!!
        assertEquals(SkinColor.Fixed(Color.Red), picked.on)
        assertEquals(50.dp, picked.width)
        val untouched = SkinControlsParser.controls(raw.boundTo(mapOf("green" to ""))!!)!!.switch!!
        assertEquals(SkinColor.Fixed(Color(0xFF30D158)), untouched.on)
        assertEquals(64.dp, untouched.width)
    }

    @Test
    fun casesLieOverTheBlockAndWhenDropsIt() {
        val raw = block(
            """{
              "switch": { "width": 64, "swell": 1.5, "cases": [ { "when": "style=square", "corner": 4 }, { "when": "calm", "swell": 1 } ] },
              "slider": { "when": "sliders", "track": 8 }
            }""",
        )
        val plain = SkinControlsParser.controls(raw.boundTo(emptyMap())!!)!!
        assertNull(plain.switch!!.corner)
        assertEquals(1.5f, plain.switch!!.swell)
        assertNull(plain.slider)
        val changed = SkinControlsParser.controls(raw.boundTo(mapOf("style" to "square", "calm" to "true", "sliders" to "true"))!!)!!
        assertEquals(4.dp, changed.switch!!.corner)
        assertEquals(1f, changed.switch!!.swell)
        assertEquals(64.dp, changed.switch!!.width)
        assertEquals(8.dp, changed.slider!!.track)
    }

    @Test
    fun aSwitchAlwaysLeavesItsThumbRoomToMove() {
        val look = SkinControlsParser.controls(block("""{ "switch": { "width": 40, "thumbWidth": 200, "inset": 3 } }"""))!!.switch!!
        assertTrue(look.thumbWidth + look.inset * 2 < look.width)
    }

    @Test
    fun nothingKnownLeavesTheControlsToMochy() {
        assertNull(SkinControlsParser.controls(block("""{ "knob": { "size": 3 } }""")))
        assertNull(SkinControlsParser.popup(block("""{ "menus": "sheet", "pages": "sheet" }""")))
    }

    @Test
    fun aPopupOpensMenusUnlessToldOtherwise() {
        val look = SkinControlsParser.popup(block("""{ "width": 9000, "rows": { "tiles": "rows", "height": 4 } }"""))
        assertNotNull(look)
        assertEquals(PopupShow.Popup, look!!.menus)
        assertEquals(PopupShow.Sheet, look.pages)
        assertEquals(380.dp, look.width)
        assertEquals(34.dp, look.rows.height)
        assertEquals(PopupTiles.Rows, look.rows.tiles)
    }

    private val room = Rect(10f, 50f, 390f, 790f)
    private val panel = Size(250f, 300f)

    @Test
    fun aPanelHangsFromAButtonUpTopAndStandsOnOneDownLow() {
        val high = placePopup(Rect(Offset(370f, 80f), 20f), panel, room, cover = true, gap = 8f)
        assertTrue(high.down)
        assertEquals(60f, high.top)
        // its right edge lines up with the button, then stays inside the margin
        assertEquals(140f, high.left)
        val low = placePopup(Rect(Offset(30f, 760f), 20f), panel, room, cover = true, gap = 8f)
        assertFalse(low.down)
        assertEquals(480f, low.top)
        assertEquals(10f, low.left)
    }

    @Test
    fun besideMeansTheTapStaysInView() {
        val below = placePopup(Rect(Offset(200f, 200f), 20f), panel, room, cover = false, gap = 8f)
        assertEquals(228f, below.top)
        val above = placePopup(Rect(Offset(200f, 700f), 20f), panel, room, cover = false, gap = 8f)
        assertEquals(672f, above.top + panel.height)
    }

    @Test
    fun aPanelNeverLeavesTheRoom() {
        val tall = Size(250f, 740f)
        for (y in 0..800 step 40) for (x in 0..400 step 40) {
            val spot = Offset(x.toFloat(), y.toFloat())
            val place = placePopup(Rect(spot, 20f), tall, room, cover = true, gap = 0f)
            assertTrue(place.top >= room.top && place.top + tall.height <= room.bottom)
            assertTrue(place.left >= room.left && place.left + tall.width <= room.right)
            val start = popupStart(Rect(spot, 20f), 20f, place, tall)
            assertTrue(start.left >= 0f && start.top >= 0f && start.right <= tall.width && start.bottom <= tall.height)
        }
    }

    @Test
    fun withNoTapThePanelSitsInTheMiddle() {
        val place = placePopup(null, panel, room, cover = true, gap = 0f)
        assertEquals(75f, place.left)
        assertEquals(270f, place.top)
    }

    @Test
    fun aPopupOnlyStretchesWhenTheLookAsks() {
        assertEquals(0f, SkinControlsParser.popup(block("""{ "width": 250 }"""))!!.liquid)
        val raw = block("""{ "width": 250, "liquid": "${'$'}stretch|0.8" }""")
        assertEquals(0.8f, SkinControlsParser.popup(raw.boundTo(emptyMap())!!)!!.liquid)
        assertEquals(1f, SkinControlsParser.popup(raw.boundTo(mapOf("stretch" to "4"))!!)!!.liquid)
    }

    @Test
    fun pillRowsMakePillsOfTheTilesToo() {
        fun rows(fields: String) = SkinControlsParser.popup(block("""{ "menus": "popup", "rows": { $fields } }"""))!!.rows
        val pills = rows(""""height": 36.8, "corner": 18.4, "tileHeight": 46, "slide": true""")
        assertTrue(pills.slide)
        assertEquals(46.dp, pills.tileHeight)
        assertTrue(pills.round > pills.tileHeight / 2)
        val plain = rows(""""corner": 12""")
        assertFalse(plain.slide)
        assertEquals(64.dp, plain.tileHeight)
        assertEquals(12.dp, plain.round)
    }
}
