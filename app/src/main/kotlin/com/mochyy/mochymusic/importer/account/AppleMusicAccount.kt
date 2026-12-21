// AppleMusicAccount.kt

package com.mochyy.mochymusic.importer.account

import android.content.Context
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.importer.ImportedTrack
import com.mochyy.mochymusic.importer.array
import com.mochyy.mochymusic.importer.dateMs
import com.mochyy.mochymusic.importer.long
import com.mochyy.mochymusic.importer.obj
import com.mochyy.mochymusic.importer.path
import com.mochyy.mochymusic.importer.string
import com.mochyy.mochymusic.module.AppleMusicFavorites
import com.mochyy.mochymusic.module.ServiceIds
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.util.Base64

private const val HOST = "https://amp-api.music.apple.com"
private const val SERVICE = "Apple Music"
private const val LIBRARY_SONGS_ID = "apple:library-songs"

// needs two tokens from the web player, the developer token sent as the bearer and the music user token that only exists once the user signs in
object AppleMusicConnector : AccountConnector {
    /** reuses an already signed-in Apple Music module session so imports don't prompt WebView again */
    suspend fun fromExistingModule(): AccountLibrary? =
        ServiceIntegrationAccountLibrary.fromModule(ServiceIntegrationBackend.module(ServiceIds.APPLE_MUSIC))

    @Volatile private var cachedWebDevToken: String? = null

    override suspend fun connect(credentials: CapturedCredentials, context: Context): AccountLibrary? {
        val userToken = credentials.appleUserToken ?: return null
        val developerTokens = credentials.untriedBearers("apple.com").ifEmpty {
            listOfNotNull(credentials.newestBearer("apple.com") ?: fetchWebDeveloperToken())
        }
        for (developerToken in developerTokens) {
            val pairKey = "$developerToken|$userToken"
            if (credentials.isTried(pairKey)) continue
            val headers = appleHeaders(developerToken, userToken)
            val response = AccountHttp.get("$HOST/v1/me/storefront", headers, SERVICE)
            when (response.status) {
                200 -> {
                    val front = AccountHttp.parse(response.body)?.get("data")?.array()?.firstOrNull()?.obj()
                    val storefrontName = front?.get("attributes")?.obj()?.string("name")
                        ?: front?.string("id")?.uppercase()
                    return AppleMusicLibrary(
                        headers = headers,
                        context = context,
                        accountName = storefrontName?.let { "Apple Music ($it)" },
                    )
                }
                408, 429, in 500..599 -> throw AccountRetryLater(response.retryAfterSeconds?.coerceIn(2, 30) ?: 5)
                else -> credentials.markTried(pairKey)
            }
        }
        return null
    }

    // falls back to apple's public web-player developer jwt when the user-token cookie lands before any api bearer header
    private suspend fun fetchWebDeveloperToken(): String? {
        cachedWebDevToken?.takeIf { jwtExpiryMs(it) > System.currentTimeMillis() + 60_000L }?.let { return it }
        val webHeaders = mapOf("User-Agent" to DESKTOP_USER_AGENT, "Accept-Language" to "en-US,en;q=0.9")
        val page = runCatching { AccountHttp.get("https://music.apple.com/us/new", webHeaders, SERVICE) }.getOrNull()
            ?.takeIf { it.status in 200..299 } ?: return null
        val scripts = Regex("""/assets/index(?:-legacy)?[~-][a-zA-Z0-9_-]+\.js""").findAll(page.body).map { it.value }.distinct()
        for (path in scripts) {
            val script = runCatching { AccountHttp.get("https://music.apple.com$path", webHeaders, SERVICE) }.getOrNull()
                ?.takeIf { it.status in 200..299 } ?: continue
            val token = Regex("""eyJ[a-zA-Z0-9_-]+\.eyJ[a-zA-Z0-9_-]+\.[a-zA-Z0-9_-]+""").findAll(script.body)
                .map { it.value }
                .filter { jwtExpiryMs(it) > System.currentTimeMillis() + 60_000L }
                .sortedByDescending { jwtPayload(it)?.contains("AMPWebPlay") == true }
                .firstOrNull()
            if (token != null) {
                cachedWebDevToken = token
                return token
            }
        }
        return null
    }

    private fun jwtPayload(jwt: String): String? {
        val part = jwt.split('.').getOrNull(1) ?: return null
        val padded = part + "=".repeat((4 - part.length % 4) % 4)
        return runCatching { String(Base64.getUrlDecoder().decode(padded), Charsets.UTF_8) }.getOrNull()
    }

    private fun jwtExpiryMs(jwt: String): Long {
        val payload = jwtPayload(jwt) ?: return 0L
        val exp = Regex(""""exp"\s*:\s*(\d+)""").find(payload)?.groupValues?.get(1)?.toLongOrNull() ?: return 0L
        return exp * 1000L
    }

    fun appleHeaders(developerToken: String, userToken: String) = mapOf(
        "Authorization" to "Bearer $developerToken",
        "Media-User-Token" to userToken,
        "Origin" to "https://music.apple.com",
        "Referer" to "https://music.apple.com/",
        "Accept" to "application/json",
    )
}

/** Apple artwork URLs are templates: {w}x{h}, and sometimes {c} (crop) and {f} (format). */
private fun artworkUrl(template: String): String =
    template.replace("{w}", "600").replace("{h}", "600").replace("{c}", "bb").replace("{f}", "jpg")

private class AppleMusicLibrary(
    private val headers: Map<String, String>,
    private val context: Context,
    override val accountName: String? = null,
) : AccountLibrary {

    override suspend fun playlists(): List<RemotePlaylist> {
        val result = mutableListOf<RemotePlaylist>()
        forEachPage("$HOST/v1/me/library/playlists?limit=100") { item ->
            val id = item.string("id") ?: return@forEachPage
            val attributes = item["attributes"].obj()
            val name = attributes?.string("name") ?: context.getString(R.string.msg_untitled_playlist)
            val isFavorites = attributes != null && AppleMusicFavorites.isFavoriteSongs(
                name = attributes.string("name"),
                explicitFlag = (attributes["isFavoriteSongs"] as? JsonPrimitive)?.booleanOrNull,
            )
            result += RemotePlaylist(
                id = id,
                name = name,
                trackCount = null,
                subtitle = if (isFavorites) context.getString(R.string.msg_imports_as_liked_songs) else null,
                isLiked = isFavorites,
                coverUrl = attributes?.get("artwork").obj()?.string("url")?.let(::artworkUrl),
            )
        }
        // loved songs first, like the other services list Liked songs first, then the whole library
        result.sortBy { if (it.isLiked) 0 else 1 }
        val libraryAt = result.indexOfLast { it.isLiked } + 1
        result.add(
            libraryAt,
            RemotePlaylist(
                id = LIBRARY_SONGS_ID,
                name = context.getString(R.string.msg_library_songs),
                trackCount = null,
                subtitle = context.getString(R.string.msg_apple_library_songs_subtitle),
                isLibrary = true,
            ),
        )
        return result
    }

    override suspend fun tracks(playlist: RemotePlaylist): List<ImportedTrack> {
        val url = if (playlist.id == LIBRARY_SONGS_ID) "$HOST/v1/me/library/songs?limit=100&include=catalog"
        else "$HOST/v1/me/library/playlists/${playlist.id}/tracks?limit=100&include=catalog"
        val tracks = mutableListOf<ImportedTrack>()
        forEachPage(url) { item ->
            val attributes = item["attributes"].obj() ?: return@forEachPage
            val title = attributes.string("name") ?: return@forEachPage
            val catalogObj = item["relationships"].obj()
                ?.get("catalog").obj()
                ?.get("data")?.array()?.firstOrNull()?.obj()
            val catalogAttrs = catalogObj?.get("attributes")?.obj()
            val catalogId = attributes["playParams"].obj()?.string("catalogId") ?: catalogObj?.string("id")
            val isrc = attributes.string("isrc") ?: catalogAttrs?.string("isrc")
            tracks += ImportedTrack(
                title = title,
                artist = attributes.string("artistName").orEmpty(),
                album = attributes.string("albumName"),
                durationMs = attributes.long("durationInMillis"),
                addedAtMs = dateMs(attributes.string("dateAdded")),
                sourceId = catalogId?.let { "apple:song:$it" } ?: item.string("id")?.let { "apple:library-song:$it" },
                isrc = isrc,
            )
        }
        return tracks
    }

    /** Apple pages with a relative "next"; an empty playlist answers 404 instead of an empty list. */
    private suspend fun forEachPage(firstUrl: String, onItem: (JsonObject) -> Unit) {
        var next: String? = firstUrl
        var pages = 0
        while (next != null && pages++ < MAX_PAGES) {
            val page = AccountHttp.getJson(next, headers, SERVICE, notFoundAsNull = true) ?: return
            page["data"].array().forEach { it.obj()?.let(onItem) }
            next = (page.path("next") as? kotlinx.serialization.json.JsonPrimitive)?.content
                ?.takeIf { it.startsWith("/v1/") }
                ?.let { path -> HOST + path + if ("limit=" in path) "" else (if ('?' in path) "&" else "?") + "limit=100" }
        }
    }

    private companion object {
        const val MAX_PAGES = 400
    }
}
