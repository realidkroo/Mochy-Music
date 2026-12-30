package com.mochyy.mochymusic.modules.skin

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkinBarParserTest {

    private fun block(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject
    private fun bar(text: String, values: Map<String, String> = emptyMap()): SkinBar = SkinBarParser.bar(block(text).boundTo(values)!!, fromZip = true)

    @Test
    fun aPlainBarKeepsMochysOwnRoomAndPlace() {
        val plain = bar("""{ "height": 60 }""")
        assertNull(plain.room)
        assertFalse(plain.hidden)
        assertNull(plain.motion)
        assertEquals(60.dp, plain.drawnHeight(1f))
        assertEquals(8.dp, plain.topGap(1f))
        // without its own room it can't grow out of mochy's
        assertEquals(64.dp, bar("""{ "height": 72 }""").drawnHeight(1.4f))
    }

    @Test
    fun aHiddenBarLeavesALittleRoomAndAHandleWideEnoughToHit() {
        val gone = bar("""{ "show": false, "handle": { "width": 4, "height": 1 } }""")
        assertTrue(gone.hidden)
        assertEquals(26.dp, gone.room)
        assertTrue(gone.handle.width >= 48f)
        assertTrue(gone.handle.height >= 3f)
    }

    @Test
    fun aSettingCanTakeTheBarAwayOrMoveItToTheEdge() {
        val raw = """{ "height": 58, "cases": [ { "when": "bar=gone", "show": false }, { "when": "bar=edge", "edge": true, "corner": 20 } ] }"""
        assertFalse(bar(raw).hidden)
        assertTrue(bar(raw, mapOf("bar" to "gone")).hidden)
        val edge = bar(raw, mapOf("bar" to "edge"))
        assertTrue(edge.edge)
        assertEquals(58.dp, edge.room)
        assertEquals(0.dp, edge.topGap(1f))
        assertEquals(0.dp, edge.side)
    }

    @Test
    fun materialsAreShorthandForGlassFillAndLines() {
        assertTrue(bar("""{ "material": "glass" }""").glass)
        val solid = bar("""{ "material": "solid" }""")
        assertFalse(solid.glass)
        assertTrue(solid.fill.isNotEmpty())
        val clear = bar("""{ "material": "clear" }""")
        assertFalse(clear.glass)
        assertTrue(clear.fill.isEmpty())
        assertFalse(clear.shadow)
        assertFalse(clear.outline)
        val wood = bar("""{ "image": { "image": "images/wood.png", "fit": "tile", "opacity": 0.5 } }""").image!!
        assertEquals(BarImageFit.Tile, wood.fit)
        assertEquals(0.5f, wood.opacity)
    }

    @Test
    fun motionReadsReadyMadeAndOwnKeyframes() {
        val motion = bar(
            """{
              "keyframes": { "mine": { "0%": { "y": 0 }, "100%": { "y": 12 } } },
              "motion": {
                "idle": { "keyframes": "float", "after": 1500 },
                "loop": [ { "keyframes": "mine", "clock": "scroll", "over": 200 }, "breathe" ],
                "on": { "scrollDown": "squash", "tab": "nothingCalledThis", "nonsense": "pop" },
                "states": { "@down": { "y": 90, "opacity": 0 }, "@nope": { "y": 1 } },
                "transition": "spring", "mini": true
              }
            }""",
        )
        assertEquals(1500, motion.idleAfterMs)
        val moves = motion.motion!!
        assertEquals(3, moves.moves.size)
        assertEquals(BarDrive.Scroll, moves.moves[0].drive)
        assertEquals(200f, moves.moves[0].over)
        assertNull(moves.moves[1].drive)
        assertEquals(BarFlag.Idle, moves.moves[2].condition!!.flag)
        assertEquals(listOf(BarEvent.Down), moves.triggers.map { it.event })
        assertEquals(listOf(BarFlag.Down), moves.poses.map { it.condition.flag })
        assertEquals(90f, moves.poses[0].values[PoseProp.Y])
        assertTrue(moves.transition.spring)
        assertEquals(1f, moves.carryMini)
    }

    @Test
    fun liveConditionsSurviveTheSettingsAndSettingConditionsDoNot() {
        val raw = """{ "motion": { "loop": [ { "keyframes": "float", "when": "@playing" }, { "keyframes": "sway", "when": "swing" } ] } }"""
        assertEquals(listOf(BarFlag.Playing), bar(raw).motion!!.moves.mapNotNull { it.condition?.flag })
        assertEquals(2, bar(raw, mapOf("swing" to "true")).motion!!.moves.size)
    }

    @Test
    fun aCaseLeavesTheBlocksOwnLiveConditionAlone() {
        val raw = """{ "motion": { "loop": [ { "keyframes": "float", "when": "@playing", "cases": [ { "when": "slow", "duration": 5000 }, { "when": "@paused", "duration": 9000 } ] } ] } }"""
        val slow = bar(raw, mapOf("slow" to "true")).motion!!.moves.single()
        assertEquals(BarFlag.Playing, slow.condition!!.flag)
        assertEquals(5000, slow.timeline.durationMs)
    }

    @Test
    fun eachTabCanLookAndMoveItsOwnWay() {
        val tabs = bar(
            """{ "tabs": [ "home", { "tab": "search", "size": 34, "fill": "#FF0000", "raise": 12, "motion": { "on": { "tap": "jelly" } } }, { "action": "playpause" }, { "action": "queue" }, "settings" ] }""",
        ).tabs
        val search = tabs.first { it.target == BarTarget.Tab("search_input") || (it.target as? BarTarget.Tab)?.route?.startsWith("search") == true }
        assertEquals(34.dp, search.size)
        assertEquals(12.dp, search.raise)
        assertEquals(SkinColor.Fixed(Color.Red), search.fill)
        assertNotNull(search.motion)
        // the queue only makes sense with the player open, so it isn't something a tab can do
        assertEquals(listOf(ButtonKind.PlayPause), tabs.mapNotNull { (it.target as? BarTarget.Action)?.kind })
    }

    @Test
    fun aFreeLayoutNeedsAWayHomeAndToTheSettings() {
        val home = """{ "type": "button", "action": "home" }"""
        val settings = """{ "type": "button", "action": "settings" }"""
        assertNotNull(bar("""{ "blocks": [ $home, { "type": "row", "blocks": [ $settings ] } ] }""").layout)
        assertNull(bar("""{ "blocks": [ $home ] }""").layout)
        // one that comes and goes with the music doesn't count
        assertNull(bar("""{ "blocks": [ $home, { "type": "button", "action": "settings", "when": "@playing" } ] }""").layout)
    }

    @Test
    fun onlyAFloatingBarAcrossTheScreenFolds() {
        assertTrue(bar("""{ "collapse": { "onScroll": true } }""").folds)
        assertFalse(bar("""{ "collapse": { "onScroll": true }, "edge": true }""").folds)
        assertFalse(bar("""{ "collapse": { "onScroll": true }, "tabWidth": 70 }""").folds)
        assertFalse(bar("""{ "collapse": { "onScroll": true }, "show": false }""").folds)
    }

    @Test
    fun everyShaderACaseCouldPickIsFound() {
        val files = SkinBarParser.shaderFiles(block("""{ "shader": "shaders/a.agsl", "cases": [ { "when": "x", "shader": "shaders/b.agsl" }, { "when": "y", "shader": "notes.txt" } ] }"""))
        assertEquals(setOf("shaders/a.agsl", "shaders/b.agsl"), files)
    }

    @Test
    fun aFoldKeepsItsSpringInRange() {
        val plain = bar("""{ "collapse": { "onScroll": true } }""").collapse!!
        assertEquals(listOf(210f, 0.8f, 0.35f, 0.5f), listOf(plain.stiffness, plain.damping, plain.follow, plain.gel))
        val wild = bar("""{ "collapse": { "onScroll": true, "stiffness": 1, "damping": 0, "follow": 9, "gel": -2 } }""").collapse!!
        assertEquals(listOf(40f, 0.4f, 1f, 0f), listOf(wild.stiffness, wild.damping, wild.follow, wild.gel))
    }

    @Test
    fun aSidebarFoldsIntoABarThatCanBringItBack() {
        val raw = """{ "height": 60, "collapse": { "onScroll": true }, "sidebar": {
            "sections": [ { "items": ["home", "search"] }, { "title": "Playlists", "playlists": true }, { "title": "Nothing" } ],
            "folded": { "height": 46, "labels": "only", "tabs": ["home", { "tab": "search", "label": "" }] } } }"""
        val side = bar(raw).sidebar!!
        assertEquals(listOf(null, "Playlists"), side.sections.map { it.title })
        val top = side.folded!!
        assertEquals(46.dp, top.height)
        assertTrue(top.labelsOnly)
        assertNull(top.collapse)
        assertNull(top.sidebar)
        // the way back is put in when the module left it out
        assertEquals(BarTarget.Sidebar, top.tabs.first().target)
        assertEquals("", top.tabs.first { it.target == BarTarget.Tab("search_input") }.label)
    }

    @Test
    fun aWideBarKeepsToItsWidestInTheMiddle() {
        val wide = block("""{ "height": 60, "side": 20, "wide": { "height": 44, "widest": 640 } }""").laidOver("wide")!!
        val parsed = SkinBarParser.bar(wide, fromZip = true)
        assertEquals(44.dp, parsed.height)
        assertEquals(100.dp, parsed.sideIn(840.dp))
        assertEquals(20.dp, parsed.sideIn(600.dp))
        assertNull(block("""{ "height": 60 }""").laidOver("wide"))
    }

    @Test
    fun aPlayerTurnsIntoItsOtherLayoutsAndKeepsTheRest() {
        val player = SkinPlayerParser.player(
            block("""{ "padding": 30, "blocks": [ { "type": "title" } ], "queuePage": { "blocks": [ { "type": "artist" } ] },
                "landscape": { "side": { "share": 0.4, "blocks": [ { "type": "cover" } ] } }, "tablet": { "padding": 50 } }"""),
            "x", fromZip = true,
        )!!
        val sideways = player.facing(sideways = true, big = false)
        assertEquals(0.4f, sideways.side!!.share)
        assertEquals(30.dp, sideways.padding)
        // the column beside the player stands beside its pages as well
        assertNotNull(sideways.queuePage!!.side)
        assertEquals(50.dp, player.facing(sideways = false, big = true).padding)
        assertEquals(player, player.facing(sideways = false, big = false))
    }
}
