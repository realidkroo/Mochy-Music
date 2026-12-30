package com.mochyy.mochymusic.linkresolver

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import com.mochyy.mochymusic.constants.MatchingAccuracyKey
import com.mochyy.mochymusic.constants.StrictRecordingVerificationKey
import com.mochyy.mochymusic.constants.VersionDetectionKey
import com.mochyy.mochymusic.modules.ModuleRegistry
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.module.catalog.SearchFilter
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.di.ModulesEntryPoint
import com.mochyy.mochymusic.module.TrackQuery
import com.mochyy.mochymusic.module.bridge.BridgedModule
import dagger.hilt.android.EntryPointAccessors

/** Asks an installed, enabled resolver pack first. Anything it can't answer falls through to Mochy Native. */
class PackLinkResolver(
    private val context: Context,
) : LinkResolver {
    override val name = "Mochy pack"

    override suspend fun resolve(sourceUrl: String, target: StreamingPlatform): ResolvedLink =
        resolve(sourceUrl, target, null)

    override suspend fun resolve(sourceUrl: String, target: StreamingPlatform, hint: SourceHint?): ResolvedLink {
        val registry = EntryPointAccessors
            .fromApplication(context.applicationContext, ModulesEntryPoint::class.java)
            .moduleRegistry()
        registry.awaitStartup()
        if (context.getSystemService(android.net.ConnectivityManager::class.java)?.activeNetwork == null) {
            throw ResolveException(ResolveException.Kind.NETWORK, "No internet connection")
        }
        val pack = enabledResolverPack(registry)
        val link = if (pack != null && hint != null) {
            val token = if (target == StreamingPlatform.TIDAL) tidalAccessToken(context) else null
            // the settings live in the app; hand the pack the ones that change its matching
            val legacyStrict = context.dataStore.get(StrictRecordingVerificationKey, true)
            // the pack can't reach the app's YouTube catalog, so the app runs the search for it
            val songs = if (target == StreamingPlatform.YOUTUBE || target == StreamingPlatform.YOUTUBE_MUSIC) {
                youTubeSongs(hint)
            } else "[]"
            // onFields blocks while the sandbox answers, so keep it off the main thread
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                pack.onFields(
                    mapOf(
                        "songs" to songs,
                        "accuracy" to (context.dataStore.get(MatchingAccuracyKey) ?: if (legacyStrict) "STRICT" else "BALANCED"),
                        "isrc" to context.dataStore.get(com.mochyy.mochymusic.constants.IsrcFirstMatchingKey, true).toString(),
                    "versions" to context.dataStore.get(VersionDetectionKey, true).toString(),
                    ),
                )
            }
            pack.resolveLink(target.id, TrackQuery(hint.title, hint.artists, durationMs = hint.durationMs,
                videoId = Regex("[?&]v=([\\w-]+)").find(sourceUrl)?.groupValues?.get(1)), token)
        } else null
        if (link == null || !link.url.startsWith("https://")) {
            throw ResolveException(ResolveException.Kind.NOT_FOUND, "The resolver pack had no link")
        }
        return ResolvedLink(target, link.url, link.title, link.artist, link.exact, "pack", name)
    }
}

private fun enabledResolverPack(registry: ModuleRegistry): BridgedModule? =
    registry.all().filterIsInstance<BridgedModule>()
        .firstOrNull { it.supportsLinkResolver && registry.isEnabled(it.info.id) }

fun isResolverPackOn(context: Context): Boolean = enabledResolverPack(
    EntryPointAccessors.fromApplication(context.applicationContext, ModulesEntryPoint::class.java).moduleRegistry(),
) != null

private suspend fun youTubeSongs(hint: SourceHint): String {
    val query = "${hint.title} ${hint.artists.firstOrNull().orEmpty()}"
    val songs = CatalogBackend.search(query, SearchFilter.FILTER_SONG).getOrNull()?.items?.filterIsInstance<SongItem>()
    return JSONArray(
        songs.orEmpty().map { song ->
            JSONObject().put("id", song.id).put("title", song.title).put("duration", song.duration ?: 0)
                .put("artists", JSONArray(song.artists.map { it.name }))
        },
    ).toString()
}
