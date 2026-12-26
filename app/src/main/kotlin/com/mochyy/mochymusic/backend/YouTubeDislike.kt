// sends a thumbs down to youtube music for a source pack that can like songs but has no dislike yet

package com.mochyy.mochymusic.backend

import com.mochyy.mochymusic.module.CatalogSessionConfig
import com.mochyy.mochymusic.module.catalog.parseCookieString
import com.mochyy.mochymusic.utils.AppProxy
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest

internal object YouTubeDislike {
    private const val Origin = "https://music.youtube.com"
    private const val ClientVersion = "1.20260707.12.00"
    private const val UserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

    // the account cookie goes to youtube music and nowhere it might redirect to
    private val client by lazy { AppProxy.sharedClient.newBuilder().followRedirects(false).build() }

    fun send(videoId: String, session: CatalogSessionConfig): Boolean {
        val request = request(videoId, session, System.currentTimeMillis() / 1000) ?: return false
        return client.newCall(request).execute().use { it.isSuccessful }
    }

    /** null when nobody is signed in */
    fun request(videoId: String, session: CatalogSessionConfig, seconds: Long): Request? {
        val cookie = session.cookie ?: return null
        val cookies = parseCookieString(cookie)
        val secret = listOf("SAPISID", "__Secure-1PAPISID", "__Secure-3PAPISID").firstNotNullOfOrNull { name -> cookies[name]?.takeIf { it.isNotBlank() } } ?: return null
        val hash = MessageDigest.getInstance("SHA-1").digest("$seconds $secret $Origin".toByteArray()).joinToString("") { "%02x".format(it) }
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", ClientVersion)
                    put("gl", session.locale.gl)
                    put("hl", session.locale.hl)
                    session.visitorData?.let { put("visitorData", it) }
                }
                putJsonObject("user") { session.dataSyncId?.let { put("onBehalfOfUser", it) } }
            }
            putJsonObject("target") { put("videoId", videoId) }
        }
        return Request.Builder()
            .url("$Origin/youtubei/v1/like/dislike?prettyPrint=false")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .header("User-Agent", UserAgent)
            .header("Origin", Origin)
            .header("X-Origin", Origin)
            .header("Referer", "$Origin/")
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", ClientVersion)
            .header("Cookie", cookie)
            .header("Authorization", "SAPISIDHASH ${seconds}_$hash")
            .header("X-Goog-AuthUser", session.authUser?.takeIf { it.isNotBlank() } ?: "0")
            .apply {
                session.visitorData?.let { header("X-Goog-Visitor-Id", it) }
                session.pageId?.takeIf { it.isNotBlank() }?.let { header("X-Goog-PageId", it) }
            }
            .build()
    }
}
