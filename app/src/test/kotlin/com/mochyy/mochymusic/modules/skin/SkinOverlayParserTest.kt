package com.mochyy.mochymusic.modules.skin

import com.mochyy.mochymusic.modules.web.WebModuleManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// what a manifest lets move over the app and its opening scene, as the wiki writes them
class SkinOverlayParserTest {

    private fun read(overlay: String) = requireNotNull(SkinOverlayParser.overlay(manifest(overlay).overlay, fromZip = true))

    private fun manifest(overlay: String, opening: String = "null") = requireNotNull(
        WebModuleManifest.parse("""{ "id": "rainy", "name": "Rainy", "overlay": $overlay, "opening": $opening }"""),
    )

    @Test
    fun rainNeedsNothingButItsName() {
        val rain = read("""{ "kind": "rain" }""")
        assertEquals(OverlayShape.Streak, rain.shape)
        assertTrue(rain.splash)
        assertTrue(rain.motion.aims)
        assertNull(rain.pile)
    }

    @Test
    fun aKindIsOnlyWhereItStarts() {
        val slow = read("""{ "kind": "rain", "speed": 200, "splash": false, "colors": ["#FF0000", "nope"] }""")
        assertEquals(200f, slow.motion.speed, 0f)
        assertEquals(OverlayKind.Rain.motion.size, slow.motion.size, 0f)
        assertEquals(1, slow.colors.size)
        assertFalse(slow.lands)
    }

    @Test
    fun ownPicturesNeedNoKind() {
        val hearts = read("""{ "art": ["heart.webp"], "direction": "up" }""")
        assertEquals(listOf("heart.webp"), hearts.art)
        assertEquals(OverlayWay.Up, hearts.motion.way)
        assertEquals(OverlayKind.Plain, OverlayKind.of("something newer"))
    }

    @Test
    fun aSettingPicksTheKind() {
        val any = read("""{ "kind": "${'$'}sky", "count": 20 }""")
        assertEquals(OverlayShape.Streak, any.chosen(mapOf("sky" to "rain"))?.shape)
        assertEquals(OverlayShape.Leaf, any.chosen(mapOf("sky" to "Leaves"))?.shape)
        assertEquals(20, any.chosen(mapOf("sky" to "rain"))?.count)
        assertNull(any.chosen(mapOf("sky" to "off")))
    }

    @Test
    fun numbersStayInRange() {
        val wild = read("""{ "amount": "${'$'}much", "size": 900, "speed": -3, "spin": 9999, "wind": -9999, "count": 5000 }""")
        assertEquals("much", wild.amountKey)
        assertEquals(120f, wild.motion.size, 0f)
        assertEquals(0f, wild.motion.speed, 0f)
        assertEquals(720f, wild.motion.spin, 0f)
        assertEquals(-800f, wild.motion.wind, 0f)
        assertTrue("${wild.count} huge pieces cover the app", wild.count <= 12)
    }

    @Test
    fun snowPilesUpAndAnythingElseCan() {
        assertNotNull(read("""{ "kind": "snow" }""").pile)
        assertNull(read("""{ "kind": "snow", "pile": false }""").pile)
        assertNull(read("""{ "kind": "leaves" }""").pile)
        val leaves = read("""{ "kind": "leaves", "pile": { "top": "#D9772B" } }""")
        assertEquals(parseHexColor("#D9772B"), leaves.pile?.top)
        assertFalse(read("""{ "kind": "rain", "pile": true }""").splash)
    }

    @Test
    fun aStackNeedsAPile() {
        assertNull(read("""{ "kind": "rain", "stack": { "tallest": 3 } }""").stack)
        val stack = requireNotNull(
            read(
                """
                { "kind": "snow", "stack": { "tallest": 40, "when": "build", "parts": [
                  { "art": "hat.webp", "y": -1.4 },
                  { "art": "arms.webp", "on": "second", "from": 3, "behind": true },
                  { "art": "tail.webp", "on": "somewhere" }
                ] } }
                """,
            ).stack,
        )
        assertEquals(7, stack.tallest)
        assertEquals(listOf(StackSpot.Top, StackSpot.Second), stack.parts.map { it.on })
        assertTrue(stack.parts[1].behind)
        assertTrue(requireNotNull(stack.condition).holdsFor(mapOf("build" to "true")))
        assertFalse(requireNotNull(stack.condition).holdsFor(mapOf("build" to "false")))
    }

    @Test
    fun aKeyCarriesOverWhatItDoesNotSay() {
        val scene = """
            { "seconds": 60, "plays": "${'$'}opening", "sky": ["#071130", "nope", "#4A6FA5"], "layers": [
              { "art": "moon.webp", "keys": [ { "at": 0.1, "x": 0.7, "alpha": 0 }, { "at": 0.4, "alpha": 1, "ease": "bounce" } ] },
              { "art": "no-keys.webp" }
            ] }
        """
        val opening = requireNotNull(SkinOpeningParser.opening(manifest("null", scene).opening, fromZip = true))
        assertEquals(5f, opening.seconds, 0f)
        assertEquals("opening", opening.playsKey)
        assertEquals(2, opening.sky.size)
        val keys = opening.layers.single().keys
        assertEquals(0.7f, keys[1].x, 0f)
        assertEquals(OpeningEase.Bounce, keys[1].ease)
    }

    @Test
    fun aLinkBringsNeither() {
        val linked = manifest("""{ "kind": "rain" }""", """{ "layers": [ { "art": "a.webp", "keys": [ { "at": 0 } ] } ] }""")
        assertNull(SkinOverlayParser.overlay(linked.overlay, fromZip = false))
        assertNull(SkinOpeningParser.opening(linked.opening, fromZip = false))
        assertTrue(linked.changesLook)
    }
}
