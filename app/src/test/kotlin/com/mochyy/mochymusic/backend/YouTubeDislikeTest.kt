package com.mochyy.mochymusic.backend

import com.mochyy.mochymusic.module.CatalogSessionConfig
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeDislikeTest {

    @Test
    fun aDislikeIsSignedForTheAccountThatIsPicked() {
        val session = CatalogSessionConfig(cookie = "SID=x; SAPISID=secret", dataSyncId = "channel", authUser = "1", pageId = "channel")
        val request = YouTubeDislike.request("abc", session, 1000)!!
        assertEquals("https://music.youtube.com/youtubei/v1/like/dislike?prettyPrint=false", request.url.toString())
        // sha-1 of "1000 secret https://music.youtube.com"
        assertEquals("SAPISIDHASH 1000_a481b3dedd7ad4254e67bfd6f46f176abce5b8e8", request.header("Authorization"))
        assertEquals("1", request.header("X-Goog-AuthUser"))
        assertEquals("channel", request.header("X-Goog-PageId"))
        val body = Buffer().also { request.body!!.writeTo(it) }.readUtf8()
        assertTrue(body, "\"target\":{\"videoId\":\"abc\"}" in body && "\"onBehalfOfUser\":\"channel\"" in body)
    }

    @Test
    fun nobodySignedInSendsNothing() {
        assertNull(YouTubeDislike.request("abc", CatalogSessionConfig(), 1000))
        assertNull(YouTubeDislike.request("abc", CatalogSessionConfig(cookie = "SID=x"), 1000))
    }
}
