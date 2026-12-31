package com.mochyy.mochymusic.modules.web

import com.mochyy.mochymusic.modules.security.ModuleTraffic
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebModuleArtworkTest {

    @Test
    fun acceptsPermittedHttpsArtworkKeysAndRejectsDisallowedUrls() {
        val moduleId = "web.test.artwork"
        ModuleTraffic.restrict(moduleId, ModuleTraffic.domains(listOf("resources.tidal.com", "conductor.monochrome.st")))

        val sereinRow = Json.parseToJsonElement(
            """{"artworkURL":"https://resources.tidal.com/images/7d3b9810/640x640.jpg","albumArtworkURL":"https://resources.tidal.com/images/album/640x640.jpg"}"""
        ).jsonObject
        assertEquals(
            "https://resources.tidal.com/images/7d3b9810/640x640.jpg",
            permittedWebImageUrl(moduleId, sereinRow, "artworkURL", "albumArtworkURL", "artwork", "coverUrl", "cover"),
        )

        val monochromeRow = Json.parseToJsonElement(
            """{"artwork":"https://conductor.monochrome.st/default/proxy/mi/cover.jpg"}"""
        ).jsonObject
        assertEquals(
            "https://conductor.monochrome.st/default/proxy/mi/cover.jpg",
            permittedWebImageUrl(moduleId, monochromeRow, "artworkURL", "albumArtworkURL", "artwork", "coverUrl", "cover"),
        )

        val blockedHost = Json.parseToJsonElement(
            """{"artworkURL":"https://evil.example/cover.jpg","coverUrl":"http://resources.tidal.com/images/1.jpg"}"""
        ).jsonObject
        assertNull(permittedWebImageUrl(moduleId, blockedHost, "artworkURL", "albumArtworkURL", "artwork", "coverUrl", "cover"))
    }
}
