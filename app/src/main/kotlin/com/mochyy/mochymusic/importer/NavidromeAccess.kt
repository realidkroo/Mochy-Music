package com.mochyy.mochymusic.importer

import android.content.Context
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.constants.OfflineModeKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.extensions.isInternetConnected
import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.navidrome.NavidromeModule
import com.mochyy.mochymusic.utils.dataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import timber.log.Timber

/** A reversible visibility filter. Never delete a song, its history or a copy on the device. */
object NavidromeAccess {
    private val requests = MutableStateFlow(0)
    private val unavailable = MutableStateFlow<Set<String>>(emptySet())
    val hidden = unavailable.asStateFlow()

    fun refresh() = requests.update { it + 1 }

    suspend fun observe(context: Context, database: MusicDatabase) {
        val backend = ServiceIntegrationBackend
        val offline = context.dataStore.data.map { it[OfflineModeKey] ?: false }.distinctUntilChanged()
        val prefs = context.getSharedPreferences("navidrome_access", Context.MODE_PRIVATE)
        combine(backend.stateVersion, requests, offline, ::Triple).collectLatest { (version, _, offlineMode) ->
            if (version == 0) return@collectLatest
            try {
                val nav = backend.module(ServiceIds.NAVIDROME) as? NavidromeModule
                if (nav?.accountState() is AccountState.Expired) return@collectLatest
                val profile = nav?.profile()
                val ids = database.remoteNavidromeSongIds().toSet()
                if (nav == null || profile == null) {
                    unavailable.value = ids
                    return@collectLatest
                }
                val account = "${profile.profileUrl}|${profile.displayName}"
                val previous = prefs.getStringSet(account, emptySet()).orEmpty().intersect(ids)
                unavailable.value = previous
                if (offlineMode || ids.isEmpty() || !context.isInternetConnected()) return@collectLatest
                val denied = checkAccess(ids, previous, nav::visibleSongIds, nav::canAccessSong)
                currentCoroutineContext().ensureActive()
                if (version != backend.stateVersion.value || nav.profile() != profile) return@collectLatest
                unavailable.value = denied
                prefs.edit().putStringSet(account, denied).apply()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Could not check Navidrome library access")
            }
        }
    }

    internal suspend fun checkAccess(
        ids: Set<String>,
        previous: Set<String>,
        page: (Int, Int) -> List<String>?,
        checkSong: (String) -> Boolean?,
    ): Set<String> {
        val pending = ids.toMutableSet()
        val denied = previous.intersect(ids).toMutableSet()
        // Page through positive matches for big libraries. Bound the scan even on servers ignoring offsets.
        var offset = 0
        val size = 250
        while (pending.size > 25 && offset < ids.size + size) {
            currentCoroutineContext().ensureActive()
            val songs = page(offset, size) ?: break
            for (song in songs) {
                val id = NavidromeModule.songMediaId(song)
                pending.remove(id)
                denied.remove(id)
            }
            if (songs.size < size) break
            offset += songs.size
        }
        for (id in pending) {
            currentCoroutineContext().ensureActive()
            val raw = NavidromeModule.extractSongId(id) ?: continue
            when (checkSong(raw)) {
                true -> denied.remove(id)
                false -> denied.add(id)
                null -> break // Avoid hammering an unreachable server or an expired login.
            }
        }
        return denied
    }
}
