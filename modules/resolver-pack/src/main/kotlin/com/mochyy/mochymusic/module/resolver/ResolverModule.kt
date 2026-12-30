package com.mochyy.mochymusic.module.resolver

import com.mochyy.mochymusic.linkresolver.HttpResponse
import com.mochyy.mochymusic.linkresolver.HttpTransport
import com.mochyy.mochymusic.linkresolver.MatchingAccuracy
import com.mochyy.mochymusic.linkresolver.MochyNativeResolver
import com.mochyy.mochymusic.linkresolver.NativeResolverCredentials
import com.mochyy.mochymusic.linkresolver.ResolveException
import com.mochyy.mochymusic.linkresolver.ResolverEnvironment
import com.mochyy.mochymusic.linkresolver.SourceHint
import com.mochyy.mochymusic.linkresolver.StreamingPlatform
import com.mochyy.mochymusic.module.HttpRequest
import com.mochyy.mochymusic.module.LinkResolverModule
import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.module.ModuleField
import com.mochyy.mochymusic.module.ModuleFields
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleInfo
import com.mochyy.mochymusic.module.ResolvedShareLink
import com.mochyy.mochymusic.module.TrackQuery
import com.mochyy.mochymusic.module.catalog.CatalogArtistRef
import com.mochyy.mochymusic.module.catalog.SongItem
import java.io.IOException
import org.json.JSONArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ResolverModule : LinkResolverModule, ModuleFields {
    override val info = ModuleInfo("linkresolver", "Link resolver", "1.6.0", "Cross-platform streaming link resolution")
    override val adds = setOf(ModuleFeature.Integration)
    private lateinit var host: ModuleHost

    @Volatile private var accuracy = MatchingAccuracy.STRICT
    @Volatile private var isrcFirst = true
    @Volatile private var versionDetection = true

    @Volatile private var songs = emptyList<SongItem>()

    // no options on the module page: the app owns the settings and passes them in before a lookup
    override val fields = emptyList<ModuleField>()

    override fun onFields(values: Map<String, String>) {
        accuracy = if (values["accuracy"] == "BALANCED") MatchingAccuracy.BALANCED else MatchingAccuracy.STRICT
        isrcFirst = values["isrc"] != "false"
        versionDetection = values["versions"] != "false"
        songs = parseSongs(values["songs"].orEmpty())
    }

    override fun attach(host: ModuleHost) {
        this.host = host
    }

    private val transport = HttpTransport { request ->
        withContext(Dispatchers.IO) {
            try {
                val response = host.http(
                    HttpRequest(request.url, request.method, request.headers, request.body?.toByteArray(),
                        request.body?.let { request.contentType }),
                )
                HttpResponse(response.code, response.text)
            } catch (e: IOException) {
                throw e
            } catch (e: Exception) {
                throw IOException(e.message, e)
            }
        }
    }

    override suspend fun resolveLink(platformId: String, track: TrackQuery, accessToken: String?): ResolvedShareLink? {
        val target = StreamingPlatform.entries.firstOrNull { it.id == platformId } ?: return null
        val resolver = MochyNativeResolver(
            transport,
            ResolverEnvironment(
                matchingAccuracy = accuracy,
                isrcFirstMatching = isrcFirst,
                versionDetection = versionDetection,
                log = { message, _ -> host.log(message) },
                cachedTidalToken = { accessToken },
                searchSongs = { songs },
            ),
            // placeholders: with a token from the app, the real credentials are never needed here
            accessToken?.let { NativeResolverCredentials("app", "app") } ?: NativeResolverCredentials(),
        )
        val source = track.videoId?.let { "https://music.youtube.com/watch?v=$it" }.orEmpty()
        return try {
            val link = resolver.resolve(source, target, SourceHint(track.title, track.artists, track.durationMs))
            ResolvedShareLink(link.url, link.title, link.artist, link.exact)
        } catch (e: ResolveException) {
            host.log("${target.label}: ${e.message}")
            null
        }
    }

    private fun parseSongs(json: String): List<SongItem> = runCatching {
        val array = JSONArray(json)
        (0 until array.length()).map { i ->
            val song = array.getJSONObject(i)
            val artists = song.getJSONArray("artists")
            SongItem(
                id = song.getString("id"),
                title = song.getString("title"),
                artists = (0 until artists.length()).map { CatalogArtistRef(name = artists.getString(it), id = null) },
                duration = song.getInt("duration").takeIf { it > 0 },
                thumbnail = "",
            )
        }
    }.getOrDefault(emptyList())
}
