// LinkResolverService.kt

package com.mochyy.mochymusic.linkresolver

import android.content.Context
import com.mochyy.mochymusic.constants.AllowApproximateResultsKey
import com.mochyy.mochymusic.constants.IsrcFirstMatchingKey
import com.mochyy.mochymusic.constants.ResolverDiagnosticsKey
import com.mochyy.mochymusic.constants.ResolverDiagnosticsLogKey
import com.mochyy.mochymusic.constants.StrictRecordingVerificationKey
import com.mochyy.mochymusic.constants.MatchingAccuracyKey
import com.mochyy.mochymusic.constants.UseResolutionCacheKey
import com.mochyy.mochymusic.constants.VersionDetectionKey
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.datastore.preferences.core.edit
import timber.log.Timber

/** Builds resolver sessions from saved settings and keeps a small per-track cache. */
object LinkResolverService {
    private const val MAX_SESSIONS = 6
    private val diagnosticsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessions = object : LinkedHashMap<String, ResolverSession>(MAX_SESSIONS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResolverSession>?) = size > MAX_SESSIONS
    }

    /** A single first-party resolver serves every supported destination. */
    @Synchronized
    fun session(context: Context, sourceUrl: String, hint: SourceHint? = null): ResolverSession {
        val allowApproximate = context.dataStore.get(AllowApproximateResultsKey, false)
        val cacheEnabled = context.dataStore.get(UseResolutionCacheKey, true)
        val accuracy = context.dataStore.get(MatchingAccuracyKey)
            ?: if (context.dataStore.get(StrictRecordingVerificationKey, true)) "STRICT" else "BALANCED"
        val isrcFirst = context.dataStore.get(IsrcFirstMatchingKey, true)
        val versionDetection = context.dataStore.get(VersionDetectionKey, true)
        val key = listOf(allowApproximate, accuracy, isrcFirst, versionDetection, sourceUrl, hint).joinToString("|")
        val create = {
            ResolverSession(
                // only the pack resolves links; without it there is nothing to ask
                listOf(PackLinkResolver(context.applicationContext)),
                sourceUrl,
                allowApproximateResults = allowApproximate,
                timeoutMs = 30_000L,
                hint = hint,
            )
        }
        return if (cacheEnabled) sessions.getOrPut(key, create) else {
            sessions.clear()
            create()
        }
    }

    fun logFailure(context: Context, failure: ResolveFailure) {
        if (!context.dataStore.get(ResolverDiagnosticsKey, false)) return
        Timber.tag("LinkResolver").w(failure, "Every resolver failed")
        appendDiagnostic(context, failure.message ?: "Resolution failed")
    }

    internal fun appendDiagnostic(context: Context, message: String) {
        val line = "${System.currentTimeMillis()} ${message.replace('\n', ' ').take(700)}"
        diagnosticsScope.launch {
            context.applicationContext.dataStore.edit { prefs ->
                val old = prefs[ResolverDiagnosticsLogKey].orEmpty()
                prefs[ResolverDiagnosticsLogKey] = (old.lineSequence().filter { it.isNotBlank() }.toList().takeLast(199) + line).joinToString("\n")
            }
        }
    }

    suspend fun readDiagnostics(context: Context): String =
        context.applicationContext.dataStore.data.first()[ResolverDiagnosticsLogKey].orEmpty()
}
