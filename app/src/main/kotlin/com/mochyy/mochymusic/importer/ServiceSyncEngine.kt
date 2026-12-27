// ServiceSyncEngine.kt

package com.mochyy.mochymusic.importer

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.backend.ServiceLinkResolver
import com.mochyy.mochymusic.constants.AppleMusicSyncHistoryKey
import com.mochyy.mochymusic.constants.AppleMusicSyncLikesKey
import com.mochyy.mochymusic.constants.AppleMusicSyncPlaylistsKey
import com.mochyy.mochymusic.constants.LastAppleMusicSyncKey
import com.mochyy.mochymusic.constants.LastNavidromeSyncKey
import com.mochyy.mochymusic.constants.NavidromeSyncHistoryKey
import com.mochyy.mochymusic.constants.NavidromeSyncLikesKey
import com.mochyy.mochymusic.constants.NavidromeSyncPlaylistsKey
import com.mochyy.mochymusic.constants.keepOtherImportsOutKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.Event
import com.mochyy.mochymusic.db.entities.PlaylistSongMap
import com.mochyy.mochymusic.db.entities.SongEntity
import com.mochyy.mochymusic.extensions.isInternetConnected
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.modules.graph.AppRoutes
import com.mochyy.mochymusic.module.IntegrationPlaylist
import com.mochyy.mochymusic.module.IntegrationTrack
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import com.mochyy.mochymusic.viewmodels.ServiceHomeProvider
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

data class ServiceSyncStatus(
    val running: Boolean = false,
    val label: String = "",
    val message: String? = null,
    val lastSyncedAtSec: Long = 0L,
    val archivedHistoryCount: Int = 0,
)

/**
 * Fast, parallelized, low-RAM two-way library sync & permanent all-time listening history archive
 * for separate Spotify, Apple Music, and Navidrome service packs.
 */
@Singleton
class ServiceSyncEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val navidromeLocalSync: NavidromeLocalSync,
) {
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e ->
            Timber.w(e, "ServiceSyncEngine coroutine failed")
        },
    )
    private val perServiceMutex = ConcurrentHashMap<String, Mutex>()
    private val lastAutoSyncMs = ConcurrentHashMap<String, Long>()

    private val _status = MutableStateFlow<Map<String, ServiceSyncStatus>>(emptyMap())
    val status: StateFlow<Map<String, ServiceSyncStatus>> = _status.asStateFlow()

    private fun mutexFor(serviceId: String): Mutex = perServiceMutex.computeIfAbsent(serviceId) { Mutex() }

    private data class ServicePrefKeys(
        val syncHistory: Preferences.Key<Boolean>,
        val syncLikes: Preferences.Key<Boolean>,
        val syncPlaylists: Preferences.Key<Boolean>,
        val lastSync: Preferences.Key<Long>,
    )

    private fun keysFor(serviceId: String): ServicePrefKeys = when (serviceId) {
        ServiceIds.NAVIDROME -> ServicePrefKeys(
            syncHistory = NavidromeSyncHistoryKey,
            syncLikes = NavidromeSyncLikesKey,
            syncPlaylists = NavidromeSyncPlaylistsKey,
            lastSync = LastNavidromeSyncKey,
        )
        else -> ServicePrefKeys(
            syncHistory = AppleMusicSyncHistoryKey,
            syncLikes = AppleMusicSyncLikesKey,
            syncPlaylists = AppleMusicSyncPlaylistsKey,
            lastSync = LastAppleMusicSyncKey,
        )
    }

    fun refreshMeta(serviceId: String) {
        scope.launch {
            val lastSec = runCatching { context.dataStore.get(keysFor(serviceId).lastSync, 0L) }.getOrDefault(0L)
            val archived = ServiceHistoryArchive.count(context, serviceId)
            updateStatus(serviceId) {
                it.copy(lastSyncedAtSec = lastSec, archivedHistoryCount = archived)
            }
        }
    }

    /** syncs every signed-in service in the app graph's sync to stack, at most every 5 minutes; an expired session waits for a new sign in instead of failing over and over */
    fun syncConnectedInBackground() {
        if (!context.isInternetConnected()) return
        AppRoutes.syncTargets().filter { it in SupportedServices }.forEach { serviceId ->
            val now = System.currentTimeMillis()
            val last = lastAutoSyncMs[serviceId] ?: 0L
            if (now - last < AUTO_SYNC_COOLDOWN_MS) return@forEach
            lastAutoSyncMs[serviceId] = now
            scope.launch { runSync(serviceId, manual = false) }
        }
    }

    /** runs an explicit fast sync (all-time history + likes + playlists) for Spotify, Apple Music, or Navidrome */
    fun syncNow(serviceId: String) {
        scope.launch { runSync(serviceId, manual = true) }
    }

    /** pulls only listening history into the permanent archive & Mochy's Room Event/Stats database */
    fun syncHistoryNow(serviceId: String) {
        scope.launch {
            if (!ServiceIntegrationBackend.isSignedIn(serviceId)) return@launch
            if (!context.isInternetConnected()) {
                updateStatus(serviceId) { it.copy(message = context.getString(R.string.msg_offline_history_sync)) }
                return@launch
            }
            mutexFor(serviceId).withLock {
                updateStatus(serviceId) { it.copy(running = true, label = context.getString(R.string.msg_syncing_all_time_history), message = null) }
                try {
                    val added = syncHistoryLocked(serviceId)
                    val archived = ServiceHistoryArchive.count(context, serviceId)
                    val msg = if (added == 0) {
                        context.resources.getQuantityString(R.plurals.msg_history_up_to_date, archived, archived)
                    } else {
                        context.resources.getQuantityString(R.plurals.msg_history_added_listens, added, added, archived)
                    }
                    updateStatus(serviceId) {
                        it.copy(running = false, label = "", message = msg, archivedHistoryCount = archived)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "History sync failed for %s", serviceId)
                    updateStatus(serviceId) {
                        it.copy(running = false, label = "", message = e.message ?: context.getString(R.string.msg_history_sync_failed))
                    }
                }
            }
        }
    }

    fun clearMessage(serviceId: String) {
        updateStatus(serviceId) { it.copy(message = null) }
    }

    /** records a completed local Mochy listen into signed-in services' permanent all-time archives (zero network cost) */
    fun recordLocalPlay(song: MediaMetadata, playTimeMs: Long) {
        if (song.localUri != null || song.id.startsWith("LOCAL_")) return
        val now = System.currentTimeMillis()
        val artistStr = song.artists.joinToString(", ") { it.name }
        SupportedServices.forEach { serviceId ->
            scope.launch {
                // a pack's sign in is asked across its sandbox, so not on the main thread every song that ends
                if (!ServiceIntegrationBackend.isSignedIn(serviceId) || !AppRoutes.syncsTo(serviceId)) return@launch
                val track = IntegrationTrack(
                    id = null,
                    title = song.title,
                    artist = artistStr,
                    album = song.album?.title,
                    durationMs = song.duration.takeIf { it > 0 }?.times(1000L) ?: playTimeMs,
                    artworkUrl = song.thumbnailUrl,
                    shareUrl = ServiceLinkResolver.cachedLink(serviceId, song),
                    playedAtMs = now,
                )
                ServiceHistoryArchive.appendLocalPlay(context, serviceId, track, playedAtMs = now)
                val count = ServiceHistoryArchive.count(context, serviceId)
                updateStatus(serviceId) { it.copy(archivedHistoryCount = count) }
            }
        }
    }

    /** two-way write: pushes a Like/Unlike action from Mochy back to signed-in Navidrome / service accounts */
    fun pushLikeBySongIdIfEnabled(song: SongEntity) {
        val isLinkedNavidrome = com.mochyy.mochymusic.module.navidrome.NavidromeModule.extractSongId(song.id) != null
        if ((song.isLocal && !isLinkedNavidrome) || com.mochyy.mochymusic.utils.OfflineMode.isOn) return
        scope.launch {
            val navId = com.mochyy.mochymusic.module.navidrome.NavidromeModule.extractSongId(song.id)
            if (navId != null && ServiceIntegrationBackend.isSignedIn(ServiceIds.NAVIDROME)) {
                if (context.dataStore.get(keysFor(ServiceIds.NAVIDROME).syncLikes, true)) {
                    ServiceIntegrationBackend.module(ServiceIds.NAVIDROME)?.let { mod ->
                        runCatching { mod.setTrackLiked(navId, song.liked) }
                    }
                }
                return@launch
            }
            val full = database.song(song.id).firstOrNull()
            val artists = full?.artists?.map { it.name }.orEmpty()
            val album = full?.album?.title ?: song.albumName
            val durationMs = song.duration.takeIf { it > 0 }?.times(1000L)
            pushLikeIfEnabled(song.title, artists, album, durationMs, song.liked, importedFrom = database.importSourcesOf(song.id).toSet())
        }
    }

    /** two-way write: pushes a Like/Unlike action from Mochy back to signed-in service accounts */
    fun pushLikeIfEnabled(
        title: String,
        artists: List<String>,
        album: String?,
        durationMs: Long?,
        liked: Boolean,
        importedFrom: Set<String> = emptySet(),
    ) {
        if (com.mochyy.mochymusic.utils.OfflineMode.isOn) return
        scope.launch {
            SupportedServices.forEach { serviceId ->
                if (!ServiceIntegrationBackend.isSignedIn(serviceId)) return@forEach
                if (serviceId != ServiceIds.NAVIDROME && !AppRoutes.syncsTo(serviceId)) return@forEach
                if (!context.dataStore.get(keysFor(serviceId).syncLikes, true)) return@forEach
                if (keptOut(serviceId, importedFrom)) return@forEach
                val mod = ServiceIntegrationBackend.module(serviceId) ?: return@forEach
                val link = runCatching { mod.matchTrackLink(title, artists, album, durationMs, null) }.getOrNull() ?: return@forEach
                val trackId = extractIdFromShareUrl(link) ?: return@forEach
                runCatching { mod.setTrackLiked(trackId, liked) }
            }
        }
    }

    /** two-way write: pushes a local rename of a service-linked playlist back to the remote service */
    fun pushPlaylistRenameIfLinked(playlistId: String, newName: String) {
        if (com.mochyy.mochymusic.utils.OfflineMode.isOn) return
        scope.launch {
            val imported = database.getImportedPlaylist(playlistId) ?: return@launch
            val remoteId = imported.remoteId ?: return@launch
            val serviceId = serviceIdForImportKey(imported.source) ?: return@launch
            if (!ServiceIntegrationBackend.isSignedIn(serviceId)) return@launch
            if (serviceId != ServiceIds.NAVIDROME && !AppRoutes.syncsTo(serviceId)) return@launch
            if (!context.dataStore.get(keysFor(serviceId).syncPlaylists, true)) return@launch
            ServiceIntegrationBackend.module(serviceId)?.let { mod ->
                runCatching { mod.renameServicePlaylist(remoteId, newName) }
            }
        }
    }

    /** two-way write: pushes newly added songs in a service-linked playlist back to the remote service */
    fun pushPlaylistTracksAddedIfLinked(playlistId: String, songs: List<MediaMetadata>) {
        if (songs.isEmpty() || com.mochyy.mochymusic.utils.OfflineMode.isOn) return
        scope.launch {
            val imported = database.getImportedPlaylist(playlistId) ?: return@launch
            val remoteId = imported.remoteId ?: return@launch
            val serviceId = serviceIdForImportKey(imported.source) ?: return@launch
            if (!ServiceIntegrationBackend.isSignedIn(serviceId)) return@launch
            if (serviceId != ServiceIds.NAVIDROME && !AppRoutes.syncsTo(serviceId)) return@launch
            if (!context.dataStore.get(keysFor(serviceId).syncPlaylists, true)) return@launch
            val mod = ServiceIntegrationBackend.module(serviceId) ?: return@launch
            val sending = songs.filterNot { keptOut(serviceId, database.importSourcesOf(it.id).toSet()) }
            val remoteTrackIds = sending.mapNotNull { song ->
                if (serviceId == ServiceIds.NAVIDROME) {
                    com.mochyy.mochymusic.module.navidrome.NavidromeModule.extractSongId(song.id)?.let { return@mapNotNull it }
                }
                val link = runCatching {
                    mod.matchTrackLink(
                        title = song.title,
                        artists = song.artists.map { it.name },
                        album = song.album?.title,
                        durationMs = song.duration.takeIf { it > 0 }?.times(1000L),
                    )
                }.getOrNull()
                link?.let(::extractIdFromShareUrl)
            }
            if (remoteTrackIds.isNotEmpty()) {
                runCatching { mod.addTracksToPlaylist(remoteId, remoteTrackIds) }
            }
        }
    }

    /** two-way write: removes songs from a service-linked playlist on Navidrome */
    fun pushPlaylistTracksRemovedIfLinked(playlistId: String, songIds: List<String>) {
        if (songIds.isEmpty() || com.mochyy.mochymusic.utils.OfflineMode.isOn) return
        scope.launch {
            val imported = database.getImportedPlaylist(playlistId) ?: return@launch
            val remoteId = imported.remoteId ?: return@launch
            val serviceId = serviceIdForImportKey(imported.source) ?: return@launch
            if (!ServiceIntegrationBackend.isSignedIn(serviceId)) return@launch
            if (!context.dataStore.get(keysFor(serviceId).syncPlaylists, true)) return@launch
            val mod = ServiceIntegrationBackend.module(serviceId) ?: return@launch
            val remoteIds = songIds.mapNotNull { id ->
                com.mochyy.mochymusic.module.navidrome.NavidromeModule.extractSongId(id)
            }
            if (remoteIds.isNotEmpty()) {
                runCatching { mod.removeTracksFromPlaylist(remoteId, remoteIds) }
            }
        }
    }

    /** two-way write: deletes a Navidrome-linked playlist on the server */
    fun pushPlaylistDeletedIfLinked(playlistId: String) {
        if (com.mochyy.mochymusic.utils.OfflineMode.isOn) return
        scope.launch {
            val imported = database.getImportedPlaylist(playlistId) ?: return@launch
            val remoteId = imported.remoteId ?: return@launch
            val serviceId = serviceIdForImportKey(imported.source) ?: return@launch
            if (serviceId != ServiceIds.NAVIDROME || !ServiceIntegrationBackend.isSignedIn(serviceId)) return@launch
            if (!context.dataStore.get(keysFor(serviceId).syncPlaylists, true)) return@launch
            val nav = ServiceIntegrationBackend.module(serviceId) as? com.mochyy.mochymusic.module.navidrome.NavidromeModule ?: return@launch
            runCatching { nav.deleteServicePlaylist(remoteId) }
        }
    }

    /** whether the first sign in to [serviceId] should ask about imports first: it syncs the library, nobody answered yet, and other platforms brought music in */
    suspend fun needsImportChoice(serviceId: String): Boolean = withContext(Dispatchers.IO) {
        if (serviceId !in SupportedServices) return@withContext false
        if (context.dataStore.data.first().contains(keepOtherImportsOutKey(serviceId))) return@withContext false
        // youtube music is mochy's own library already, and the service's own imports are what it syncs anyway
        val notOthers = setOf(importSourceOf(serviceId).key, ImportSource.YOUTUBE_MUSIC.key)
        database.importedSourceCounts().first().any { it.source !in notOthers && it.songCount > 0 } ||
            database.importedPlaylists().first().any { it.source !in notOthers }
    }

    /** the person's answer: [keepOut] keeps songs other platforms brought in from going to [serviceId] */
    suspend fun setImportChoice(serviceId: String, keepOut: Boolean) {
        context.dataStore.edit { it[keepOtherImportsOutKey(serviceId)] = keepOut }
    }

    // a song only other platforms brought in stays away from a service whose first sign in chose to keep those out
    private fun keptOut(serviceId: String, importedFrom: Set<String>): Boolean {
        val others = importedFrom - ImportSource.YOUTUBE_MUSIC.key
        if (others.isEmpty() || importSourceOf(serviceId).key in importedFrom) return false
        return context.dataStore.get(keepOtherImportsOutKey(serviceId), false)
    }

    private suspend fun runSync(serviceId: String, manual: Boolean) {
        val mod = ServiceIntegrationBackend.module(serviceId) ?: return
        if (!ServiceIntegrationBackend.isSignedIn(serviceId)) return
        if (!context.isInternetConnected()) {
            if (manual) updateStatus(serviceId) { it.copy(message = context.getString(R.string.lib_transfer_failed_offline)) }
            return
        }

        val keys = keysFor(serviceId)
        val syncHistory = context.dataStore.get(keys.syncHistory, true)
        val syncLikes = context.dataStore.get(keys.syncLikes, true)
        val syncPlaylists = context.dataStore.get(keys.syncPlaylists, true)

        mutexFor(serviceId).withLock {
            updateStatus(serviceId) { it.copy(running = true, label = context.getString(R.string.msg_syncing_service, mod.info.name), message = null) }
            try {
                var historyAdded = 0
                var likesAdded = 0
                var playlistsUpdated = 0

                // Fetch recent history & playlists list concurrently so the initial round-trip is instant!
                val (prefetchedPlaylists, historyResult) = coroutineScope {
                    val plDef = async {
                        if (syncLikes || syncPlaylists) {
                            runCatching { mod.playlists(limit = if (manual) 150 else 40) }.getOrDefault(emptyList())
                        } else {
                            emptyList()
                        }
                    }
                    val histDef = async {
                        if (syncHistory) {
                            updateStatus(serviceId) { it.copy(label = context.getString(R.string.msg_archiving_listening_history)) }
                            syncHistoryLocked(serviceId)
                        } else {
                            0
                        }
                    }
                    plDef.await() to histDef.await()
                }
                historyAdded = historyResult

                if (syncLikes) {
                    val likedCol = prefetchedPlaylists.firstOrNull { it.isLiked }
                    if (likedCol != null) {
                        updateStatus(serviceId) { it.copy(label = context.getString(R.string.msg_checking_liked_songs)) }
                        likesAdded = syncLikedCollectionLocked(serviceId, likedCol, maxTracks = if (manual) 200 else 50)
                    }
                }
                if (syncPlaylists) {
                    val userPlaylists = prefetchedPlaylists.filterNot { it.isLiked || it.isLibrary }
                    if (userPlaylists.isNotEmpty()) {
                        updateStatus(serviceId) { it.copy(label = context.getString(R.string.msg_checking_playlists)) }
                        playlistsUpdated = syncPlaylistsLocked(serviceId, userPlaylists, maxPlaylists = if (manual) 30 else 8)
                    }
                }
                if (serviceId == ServiceIds.NAVIDROME) {
                    runCatching { navidromeLocalSync.syncLocalSongs() }
                }

                val nowSec = System.currentTimeMillis() / 1000L
                context.dataStore.edit { it[keys.lastSync] = nowSec }
                val archived = ServiceHistoryArchive.count(context, serviceId)

                val summary = buildList {
                    if (historyAdded > 0) add(context.resources.getQuantityString(R.plurals.msg_summary_listens_archived, historyAdded, historyAdded))
                    if (likesAdded > 0) add(context.resources.getQuantityString(R.plurals.msg_summary_liked_songs_synced, likesAdded, likesAdded))
                    if (playlistsUpdated > 0) add(context.resources.getQuantityString(R.plurals.msg_summary_playlists_updated, playlistsUpdated, playlistsUpdated))
                }.joinToString(" · ").ifEmpty {
                    context.resources.getQuantityString(R.plurals.msg_all_up_to_date, archived, archived)
                }

                updateStatus(serviceId) {
                    it.copy(
                        running = false,
                        label = "",
                        message = if (manual) summary else null,
                        lastSyncedAtSec = nowSec,
                        archivedHistoryCount = archived,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Sync failed for %s", serviceId)
                updateStatus(serviceId) {
                    it.copy(
                        running = false,
                        label = "",
                        message = if (manual) (e.message ?: context.getString(R.string.msg_sync_failed)) else null,
                    )
                }
            }
        }
    }

    /**
     * Resolves a batch of IntegrationTracks concurrently (up to 6 at a time) with instant native-module
     * fallback when CatalogBackend isn't installed or misses, keeping Apple Music / Spotify / Navidrome
     * sync fast, responsive, and never stuck on sequential YouTube lookups.
     */
    private suspend fun resolveTracksFast(
        serviceId: String,
        tracks: List<IntegrationTrack>,
        matcher: TrackMatcher?,
        onProgress: ((done: Int, total: Int) -> Unit)? = null,
    ): List<Pair<IntegrationTrack, SongItem>> {
        if (tracks.isEmpty()) return emptyList()
        val total = tracks.size
        val done = AtomicInteger(0)
        val gate = Semaphore(MATCH_CONCURRENCY)
        val useCatalog = matcher != null && CatalogBackend.isAvailable.value
        return coroutineScope {
            tracks.map { track ->
                async {
                    val item = if (useCatalog) {
                        gate.withPermit {
                            ServiceHomeProvider.toPlayableSongItem(track, serviceId, matcher, context.getString(R.string.unknown))
                        }
                    } else {
                        ServiceHomeProvider.toPlayableSongItem(track, serviceId, null, context.getString(R.string.unknown))
                    }
                    val count = done.incrementAndGet()
                    if (count == total || count % 4 == 0) {
                        onProgress?.invoke(count, total)
                    }
                    track to item
                }
            }.awaitAll()
        }
    }

    private suspend fun syncHistoryLocked(serviceId: String): Int {
        val mod = ServiceIntegrationBackend.module(serviceId) ?: return 0
        val source = importSourceOf(serviceId)
        val recent = mod.listeningHistory(limit = 50)
        if (recent.isEmpty()) return 0

        val unmirrored = ServiceHistoryArchive.mergeRemote(context, serviceId, recent)
        if (unmirrored.isEmpty()) return 0

        val batch = unmirrored.take(50)
        val matcher = if (CatalogBackend.isAvailable.value) TrackMatcher(ImportMatches.get(context), source) else null
        val byTrack = resolveTracksFast(
            serviceId = serviceId,
            tracks = batch.map { it.track },
            matcher = matcher,
            onProgress = { done, total ->
                updateStatus(serviceId) { it.copy(label = context.getString(R.string.msg_syncing_history_progress, done, total)) }
            },
        )
        matcher?.flush()

        val mirroredKeys = HashSet<String>()
        val toInsert = batch.zip(byTrack).map { (archived, pair) ->
            mirroredKeys += archived.key
            pair.second to archived
        }

        if (toInsert.isNotEmpty()) {
            val zone = ZoneId.systemDefault()
            database.withTransaction {
                for ((songItem, archived) in toInsert) {
                    val meta = songItem.toMediaMetadata()
                    insert(meta)
                    val ldt = LocalDateTime.ofInstant(Instant.ofEpochMilli(archived.playedAtMs), zone)
                    val playTime = archived.track.durationMs?.takeIf { it > 0 }
                        ?: songItem.duration?.times(1000L)?.takeIf { it > 0 }
                        ?: 180_000L
                    insert(Event(songId = songItem.id, timestamp = ldt, playTime = playTime))
                    incrementPlayCount(songItem.id, ldt.year, ldt.monthValue)
                }
            }
            ServiceHistoryArchive.markMirrored(context, serviceId, mirroredKeys)
        }
        return toInsert.size
    }

    private suspend fun syncLikedCollectionLocked(
        serviceId: String,
        likedPlaylist: IntegrationPlaylist,
        maxTracks: Int,
    ): Int {
        val mod = ServiceIntegrationBackend.module(serviceId) ?: return 0
        val source = importSourceOf(serviceId)
        val remoteTracks = mod.playlistTracks(likedPlaylist).take(maxTracks)
        if (remoteTracks.isEmpty()) return 0

        // Fast pre-filter: skip songs ALREADY liked in Mochy (0 network calls on repeat syncs!)
        val alreadyLikedKeys = runCatching {
            database.likedSongsByCreateDateAsc().first().mapTo(HashSet()) { song ->
                normalizedTrackKey(song.song.title, song.artists.firstOrNull()?.name.orEmpty())
            }
        }.getOrDefault(emptySet())
        val alreadyLikedIds = runCatching {
            database.likedSongsByCreateDateAsc().first().mapTo(HashSet()) { it.song.id }
        }.getOrDefault(emptySet())

        val candidates = remoteTracks.filter { t ->
            val key = normalizedTrackKey(t.title, t.artist)
            val svcId = t.id?.let { "svc:$serviceId:$it" }
            key !in alreadyLikedKeys && (svcId == null || svcId !in alreadyLikedIds)
        }
        if (candidates.isEmpty()) return 0

        val matcher = if (CatalogBackend.isAvailable.value) TrackMatcher(ImportMatches.get(context), source) else null
        val matched = resolveTracksFast(
            serviceId = serviceId,
            tracks = candidates,
            matcher = matcher,
            onProgress = { done, total ->
                updateStatus(serviceId) { it.copy(label = context.getString(R.string.msg_syncing_liked_songs_progress, done, total)) }
            },
        ).distinctBy { it.second.id }
        matcher?.flush()
        if (matched.isEmpty()) return 0

        var added = 0
        val zone = ZoneId.systemDefault()
        database.withTransaction {
            for ((srcTrack, item) in matched) {
                insert(item.toMediaMetadata())
                val existing = getSongById(item.id)?.song
                if (existing != null && !existing.liked) {
                    val likedAt = srcTrack.addedAtMs?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone) }
                        ?: LocalDateTime.now()
                    update(existing.copy(liked = true, likedDate = likedAt, inLibrary = existing.inLibrary ?: likedAt))
                    added++
                }
            }
        }
        return added
    }

    private suspend fun syncPlaylistsLocked(
        serviceId: String,
        remotePlaylists: List<IntegrationPlaylist>,
        maxPlaylists: Int,
    ): Int {
        val mod = ServiceIntegrationBackend.module(serviceId) ?: return 0
        val source = importSourceOf(serviceId)
        val record = PlaylistSourceRecord(database)
        val existingImported = database.importedPlaylists().first()
            .filter { it.source == source.key && it.remoteId != null }
            .associateBy { it.remoteId }
        val targets = remotePlaylists.filter { it.id in existingImported }.take(maxPlaylists)
        if (targets.isEmpty()) return 0

        val matcher = if (CatalogBackend.isAvailable.value) TrackMatcher(ImportMatches.get(context), source) else null
        var updatedCount = 0

        targets.forEachIndexed { idx, remote ->
            val imp = existingImported[remote.id] ?: return@forEachIndexed
            val localPlaylist = database.playlist(imp.playlistId).first() ?: return@forEachIndexed
            updateStatus(serviceId) {
                it.copy(label = context.getString(R.string.msg_syncing_playlist_progress, idx + 1, targets.size, remote.name))
            }
            val rawTracks = mod.playlistTracks(remote)
            if (rawTracks.isEmpty()) return@forEachIndexed
            val importedTracks = rawTracks.map { it.toImportedTrack() }

            val freshImported = record.newTracks(imp.playlistId, importedTracks)
            if (freshImported.isEmpty()) return@forEachIndexed

            val freshKeys = freshImported.mapTo(HashSet()) { normalizedTrackKey(it.title, it.artist) }
            val freshRaw = rawTracks.filter { normalizedTrackKey(it.title, it.artist) in freshKeys }
                .ifEmpty { rawTracks.takeLast(freshImported.size) }

            val matched = resolveTracksFast(
                serviceId = serviceId,
                tracks = freshRaw,
                matcher = matcher,
            ).map { it.second }.distinctBy { it.id }
            if (matched.isEmpty()) return@forEachIndexed

            val existingSongs = database.playlistSongs(imp.playlistId).first()
            val existingIds = existingSongs.mapTo(HashSet()) { it.song.id }
            var nextPos = (existingSongs.maxOfOrNull { it.map.position } ?: -1) + 1
            val toAdd = matched.filter { it.id !in existingIds }
            if (toAdd.isNotEmpty()) {
                if (localPlaylist.playlist.browseId != null) {
                    PlaylistAddedHere.add(context, localPlaylist.id, toAdd.map { it.id })
                }
                database.withTransaction {
                    toAdd.forEach { item ->
                        insert(item.toMediaMetadata())
                        insert(PlaylistSongMap(songId = item.id, playlistId = localPlaylist.id, position = nextPos++))
                    }
                }
                updatedCount++
            }
            record.remember(
                source = source,
                playlistId = imp.playlistId,
                tracks = importedTracks,
                origin = PlaylistOrigin(remoteId = remote.id, remoteUrl = remote.shareUrl),
            )
        }
        matcher?.flush()
        return updatedCount
    }

    private fun normalizedTrackKey(title: String, artist: String): String {
        val t = title.lowercase().replace(Regex("[^a-z0-9\\u00c0-\\u024f]+"), " ").trim()
        val a = artist.substringBefore(',').substringBefore('&').lowercase()
            .replace(Regex("[^a-z0-9\\u00c0-\\u024f]+"), " ").trim()
        return "$t|$a"
    }

    private fun importSourceOf(serviceId: String): ImportSource = when (serviceId) {
        ServiceIds.SPOTIFY -> ImportSource.SPOTIFY
        ServiceIds.APPLE_MUSIC -> ImportSource.APPLE_MUSIC
        ServiceIds.NAVIDROME -> ImportSource.NAVIDROME
        else -> ImportSource.OTHER
    }

    private fun serviceIdForImportKey(sourceKey: String): String? = when (sourceKey) {
        ImportSource.SPOTIFY.key -> ServiceIds.SPOTIFY
        ImportSource.APPLE_MUSIC.key -> ServiceIds.APPLE_MUSIC
        ImportSource.NAVIDROME.key -> ServiceIds.NAVIDROME
        else -> null
    }

    // an apple music song link ends with its album, so the song's own id is read from ?i= first; liking the album id liked nothing
    private fun extractIdFromShareUrl(url: String): String? = ServiceLinkResolver.trackIdOf(url)

    private fun updateStatus(serviceId: String, transform: (ServiceSyncStatus) -> ServiceSyncStatus) {
        _status.update { map ->
            val current = map[serviceId] ?: ServiceSyncStatus()
            map + (serviceId to transform(current))
        }
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Accessor {
        fun serviceSyncEngine(): ServiceSyncEngine
    }

    companion object {
        private const val AUTO_SYNC_COOLDOWN_MS = 5L * 60 * 1000
        private const val MATCH_CONCURRENCY = 6
        private val SupportedServices = listOf(ServiceIds.APPLE_MUSIC, ServiceIds.NAVIDROME)

        fun from(context: Context): ServiceSyncEngine? = runCatching {
            EntryPointAccessors.fromApplication(context.applicationContext, Accessor::class.java).serviceSyncEngine()
        }.getOrNull()
    }
}
