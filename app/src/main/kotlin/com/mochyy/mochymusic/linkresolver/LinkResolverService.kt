// LinkResolverService.kt

package com.mochyy.mochymusic.linkresolver

import android.content.Context
import com.mochyy.mochymusic.constants.LinkResolversKey
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import kotlinx.coroutines.CancellationException
import timber.log.Timber

/** Builds a [ResolverSession] from the saved resolver list, and keeps the last few so reopening the sheet is free. */
object LinkResolverService {
    private const val MAX_SESSIONS = 6
    private const val SAMPLE_TRACK = "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC"
    private val transport by lazy { OkHttpTransport() }
    private val sessions = object : LinkedHashMap<String, ResolverSession>(MAX_SESSIONS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResolverSession>?) = size > MAX_SESSIONS
    }

    fun configs(context: Context): List<ResolverConfig> =
        ResolverConfigs.decode(context.dataStore.get(LinkResolversKey, ""))

    /** The session for [sourceUrl] under the current resolver settings; disabled resolvers are left out. */
    @Synchronized
    fun session(context: Context, sourceUrl: String): ResolverSession {
        val enabled = configs(context).filter { it.enabled }
        val key = ResolverConfigs.encode(enabled) + "|" + sourceUrl
        return sessions.getOrPut(key) {
            ResolverSession(enabled.map { ResolverConfigs.build(it, transport) }, sourceUrl)
        }
    }

    /** Asks [config] to resolve a known track once; true when it answers with a usable link. */
    suspend fun test(config: ResolverConfig): Boolean = try {
        ResolverConfigs.build(config, transport).resolve(SAMPLE_TRACK, StreamingPlatform.TIDAL)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.tag("LinkResolver").w(e, "Test failed for %s", config.name)
        false
    }

    fun logFailure(failure: ResolveFailure) {
        Timber.tag("LinkResolver").w(failure, "Every resolver failed")
    }
}
