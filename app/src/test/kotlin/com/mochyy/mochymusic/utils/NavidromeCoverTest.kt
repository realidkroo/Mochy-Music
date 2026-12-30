package com.mochyy.mochymusic.utils

import coil3.network.NetworkHeaders
import coil3.network.NetworkResponse
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavidromeCoverTest {
    private val url = "https://example.org/music/rest/getCoverArt.view?u=one&id=mf-1"
    private fun response(cache: String, type: String = "image/webp") = NetworkResponse(
        code = 200,
        headers = NetworkHeaders.Builder().set("Cache-Control", cache).set("Content-Type", type).build(),
    )

    @Test fun rejectsTemporaryImagesAndErrorBodiesOnlyForNavidrome() {
        val temporary = response("private, NO-STORE")
        assertTrue(NavidromeCoverCacheStrategy.skip(url, temporary))
        assertTrue(NavidromeCoverCacheStrategy.skip(url, response("public", "application/json; charset=utf-8")))
        assertFalse(NavidromeCoverCacheStrategy.skip(url, response("public, max-age=31536000, immutable")))
        assertFalse(NavidromeCoverCacheStrategy.skip("https://example.org/photo", temporary))
    }

    @Test fun legacyFallbackNeverCrossesUsers() {
        assertTrue(NavidromeCoverArtInterceptor.sameCoverUser(url, url.replace("example.org", "new.example.org")))
        assertFalse(NavidromeCoverArtInterceptor.sameCoverUser(url, url.replace("u=one", "u=two")))
        assertFalse(NavidromeCoverArtInterceptor.sameCoverUser(url.substringBefore('?'), url))
    }
}
