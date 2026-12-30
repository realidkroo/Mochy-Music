package com.mochyy.mochymusic.viewmodels

import android.content.Context
import android.net.Uri
import androidx.media3.exoplayer.offline.Download
import com.mochyy.mochymusic.playback.DownloadUtil
import kotlinx.coroutines.flow.flowOn
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.importer.NavidromeAccess
import com.mochyy.mochymusic.importer.NavidromeLocalSync
import com.mochyy.mochymusic.importer.NavidromeLocalSyncResult
import com.mochyy.mochymusic.importer.NavidromeLocalSyncState
import com.mochyy.mochymusic.importer.ServiceSyncEngine
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.navidrome.NavidromeAlbum
import com.mochyy.mochymusic.module.navidrome.NavidromeArtist
import com.mochyy.mochymusic.module.navidrome.NavidromeGenre
import com.mochyy.mochymusic.module.navidrome.NavidromeModule
import com.mochyy.mochymusic.module.navidrome.NavidromePlaylist
import com.mochyy.mochymusic.module.navidrome.NavidromeScanStatus
import com.mochyy.mochymusic.module.navidrome.NavidromeSong
import com.mochyy.mochymusic.module.navidrome.NavidromeStarred
import com.mochyy.mochymusic.playback.ExoDownloadService
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.playback.queues.ListQueue
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import javax.inject.Inject

enum class NavidromeAlbumSort(val apiType: String, val label: String) {
    Newest("newest", "Recently added"),
    Recent("recent", "Recently played"),
    Frequent("frequent", "Most played"),
    Alphabetical("alphabeticalByName", "A–Z"),
    Starred("starred", "Starred"),
}

@HiltViewModel
class NavidromeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val downloadUtil: DownloadUtil,
    private val serviceSyncEngine: ServiceSyncEngine,
    private val navidromeLocalSync: NavidromeLocalSync,
) : ViewModel() {

    val localFileSongIds: StateFlow<Set<String>> = database.navidromeLocalFileSongIds()
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val localSyncState: StateFlow<NavidromeLocalSyncState> = navidromeLocalSync.state

    val accountVersion = ServiceIntegrationBackend.stateVersion
    fun signedIn() = ServiceIntegrationBackend.isSignedIn(ServiceIds.NAVIDROME)

    private val browseScope = CoroutineScope(
        viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext[Job]),
    )

    private val _albumSort = MutableStateFlow(NavidromeAlbumSort.Newest)
    val albumSort: StateFlow<NavidromeAlbumSort> = _albumSort.asStateFlow()

    internal val albumPages = NavidromePages<NavidromeAlbum>(browseScope, 100, { it.id }) { offset, size ->
        navidromeModule()?.albumList(type = _albumSort.value.apiType, size = size, offset = offset)
    }
    internal val songPages = NavidromePages<NavidromeSong>(browseScope, 250, { it.id }) { offset, size ->
        navidromeModule()?.songPage(offset, size)
    }
    val downloadedIds = downloadUtil.downloads.map { downloads ->
        downloads.filter { (id, entry) -> id.startsWith("svc:navidrome:") && entry.state == Download.STATE_COMPLETED }.keys.toSet()
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private val _recent = MutableStateFlow<List<NavidromeAlbum>?>(null)
    val recent = _recent.asStateFlow()
    private val _newest = MutableStateFlow<List<NavidromeAlbum>?>(null)
    val newest = _newest.asStateFlow()

    private val _artists = MutableStateFlow<List<NavidromeArtist>?>(null)
    val artists: StateFlow<List<NavidromeArtist>?> = _artists.asStateFlow()

    private val _playlists = MutableStateFlow<List<NavidromePlaylist>?>(null)
    val playlists: StateFlow<List<NavidromePlaylist>?> = _playlists.asStateFlow()

    private val _genres = MutableStateFlow<List<NavidromeGenre>?>(null)
    val genres: StateFlow<List<NavidromeGenre>?> = _genres.asStateFlow()

    private val _starred = MutableStateFlow<NavidromeStarred?>(null)
    val starred: StateFlow<NavidromeStarred?> = _starred.asStateFlow()

    private val _scanStatus = MutableStateFlow<NavidromeScanStatus?>(null)
    val scanStatus: StateFlow<NavidromeScanStatus?> = _scanStatus.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    // Detail screens have their own view models. Invalidate the overview after a successful edit.
    companion object {
        private val edits = MutableStateFlow(0)
    }
    val editVersion = edits.asStateFlow()
    private var previewVersion = edits.value
    private var starJob: Job? = null
    private var previewLoaded = false

    fun navidromeModule(): NavidromeModule? =
        ServiceIntegrationBackend.module(ServiceIds.NAVIDROME) as? NavidromeModule

    fun selectAlbumSort(sort: NavidromeAlbumSort) {
        if (_albumSort.value != sort) {
            albumPages.reset()
            _albumSort.value = sort
        }
        albumPages.start()
    }

    fun loadOverview() {
        val mod = navidromeModule() ?: return
        val changed = previewVersion != edits.value
        if (previewLoaded && !changed) return
        previewVersion = edits.value
        previewLoaded = true
        loadStarred(force = changed)
        loadPlaylists(force = changed)
        loadGenres()
        browseScope.launch {
            _newest.value = withContext(Dispatchers.IO) { runCatching { mod.albumList("newest", 4) }.getOrDefault(emptyList()) }
            _recent.value = withContext(Dispatchers.IO) { runCatching { mod.albumList("recent", 8) }.getOrDefault(emptyList()) }
        }
    }

    fun loadArtists(force: Boolean = false) {
        if (!force && _artists.value != null) return
        val mod = navidromeModule() ?: return
        browseScope.launch {
            _artists.value = withContext(Dispatchers.IO) {
                runCatching { mod.allArtists() }.getOrDefault(emptyList())
            }
        }
    }

    fun loadPlaylists(force: Boolean = false) {
        if (!force && _playlists.value != null) return
        val mod = navidromeModule() ?: return
        browseScope.launch {
            _playlists.value = withContext(Dispatchers.IO) {
                runCatching { mod.allPlaylists(includeStarred = false) }.getOrDefault(emptyList())
            }
        }
    }

    fun loadGenres(force: Boolean = false) {
        if (!force && _genres.value != null) return
        val mod = navidromeModule() ?: return
        browseScope.launch {
            _genres.value = withContext(Dispatchers.IO) {
                runCatching { mod.allGenres() }.getOrDefault(emptyList())
            }
        }
    }

    fun loadStarred(force: Boolean = false) {
        if (!force && (_starred.value != null || starJob?.isActive == true)) return
        val mod = navidromeModule() ?: return
        starJob?.cancel()
        starJob = browseScope.launch {
            _error.value = null
            val result = withContext(Dispatchers.IO) { runCatching { mod.starredPage() }.getOrNull() }
            if (result == null) _error.value = "Couldn’t refresh starred music" else _starred.value = result
        }
    }

    fun songStarChanged(song: NavidromeSong, next: Boolean) {
        songPages.replace { if (it.id == song.id) it.copy(starred = next) else it }
        _starred.value?.let { current ->
            val rest = current.songs.filterNot { it.id == song.id }
            _starred.value = current.copy(songs = if (next) listOf(song.copy(starred = true)) + rest else rest)
        }
    }

    suspend fun playlistSongIds(songs: List<NavidromeSong>): List<String> = withContext(Dispatchers.IO) {
        val metas = songs.map { it.toMediaMetadata() }
        database.withTransaction { metas.forEach { insert(it) } }
        metas.map { it.id }
    }

    private var loadedVersion = accountVersion.value

    fun prepareBrowse(version: Int) {
        if (loadedVersion == version) return
        loadedVersion = version
        clearBrowseResults()
    }

    private fun clearBrowseResults() {
        // A response already in flight for a previous account must not repopulate the tab.
        browseScope.coroutineContext.cancelChildren()
        previewLoaded = false
        albumPages.reset()
        songPages.reset()
        _newest.value = null
        _recent.value = null
        _artists.value = null
        _playlists.value = null
        _genres.value = null
        _starred.value = null
        _scanStatus.value = null
        _error.value = null
    }

    fun refreshAll() {
        clearBrowseResults()
        NavidromeAccess.refresh()
        loadOverview()
    }

    fun triggerServerScan(onResult: (NavidromeScanStatus?) -> Unit = {}) {
        val mod = navidromeModule() ?: return
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO) { runCatching { mod.triggerServerScan() }.getOrNull() }
            _scanStatus.value = status
            onResult(status)
        }
    }

    fun syncNow() {
        serviceSyncEngine.syncNow(ServiceIds.NAVIDROME)
    }

    suspend fun loadAlbumDetail(albumId: String): NavidromeAlbum? = withContext(Dispatchers.IO) {
        navidromeModule()?.let { runCatching { it.albumDetail(albumId) }.getOrNull() }
    }

    suspend fun loadArtistDetail(artistId: String): NavidromeArtist? = withContext(Dispatchers.IO) {
        navidromeModule()?.let { runCatching { it.artistDetail(artistId) }.getOrNull() }
    }

    suspend fun loadPlaylistDetail(playlistId: String): NavidromePlaylist? = withContext(Dispatchers.IO) {
        navidromeModule()?.let { runCatching { it.playlistDetail(playlistId) }.getOrNull() }
    }

    suspend fun createPlaylist(name: String, comment: String? = null): NavidromePlaylist? = withContext(Dispatchers.IO) {
        val mod = navidromeModule() ?: return@withContext null
        val created = runCatching { mod.createServicePlaylist(name, comment) }.getOrNull() ?: return@withContext null
        edits.update { it + 1 }
        NavidromePlaylist(
            id = created.id,
            name = created.name,
            comment = created.description,
            owner = created.ownerName,
            songCount = 0,
            coverArtUrl = created.artworkUrl,
        )
    }

    suspend fun renamePlaylist(playlistId: String, newName: String): Boolean = withContext(Dispatchers.IO) {
        val ok = navidromeModule()?.let { runCatching { it.renameServicePlaylist(playlistId, newName) }.getOrDefault(false) } == true
        if (ok) edits.update { it + 1 }
        ok
    }

    suspend fun deletePlaylist(playlistId: String): Boolean = withContext(Dispatchers.IO) {
        val ok = navidromeModule()?.let { runCatching { it.deleteServicePlaylist(playlistId) }.getOrDefault(false) } == true
        if (ok) edits.update { it + 1 }
        ok
    }

    suspend fun removeSongFromPlaylist(playlistId: String, songId: String): Boolean = withContext(Dispatchers.IO) {
        val mod = navidromeModule() ?: return@withContext false
        if (playlistId == NavidromeModule.StarredId) {
            return@withContext runCatching { mod.setTrackLiked(songId, false) }.getOrDefault(false)
        }
        runCatching { mod.removeTracksFromPlaylist(playlistId, listOf(songId)) }.getOrDefault(false)
            .also { if (it) edits.update { count -> count + 1 } }
    }

    suspend fun addSongsToPlaylist(playlistId: String, songIds: List<String>): Boolean = withContext(Dispatchers.IO) {
        val ok = navidromeModule()?.let { runCatching { it.addTracksToPlaylist(playlistId, songIds) }.getOrDefault(false) } == true
        if (ok) edits.update { it + 1 }
        ok
    }

    suspend fun toggleSongStarred(song: NavidromeSong, starred: Boolean): Boolean = withContext(Dispatchers.IO) {
        val mod = navidromeModule() ?: return@withContext false
        val ok = runCatching { mod.setTrackLiked(song.id, starred) }.getOrDefault(false)
        if (ok) {
            if (!previewLoaded) edits.update { it + 1 }
            val meta = song.toMediaMetadata()
            database.withTransaction {
                insert(meta)
                getSongById(meta.id)?.song?.let { existing ->
                    update(existing.copy(liked = starred, likedDate = if (starred) LocalDateTime.now() else null))
                }
            }
        }
        ok
    }

    suspend fun toggleAlbumStarred(albumId: String, starred: Boolean): Boolean = withContext(Dispatchers.IO) {
        val ok = navidromeModule()?.let { runCatching { it.setAlbumStarred(albumId, starred) }.getOrDefault(false) } == true
        if (ok) edits.update { it + 1 }
        ok
    }

    suspend fun toggleArtistStarred(artistId: String, starred: Boolean): Boolean = withContext(Dispatchers.IO) {
        val ok = navidromeModule()?.let { runCatching { it.setArtistStarred(artistId, starred) }.getOrDefault(false) } == true
        if (ok) edits.update { it + 1 }
        ok
    }

    fun queueSongs(player: PlayerConnection?, songs: List<NavidromeSong>, next: Boolean) {
        if (player == null || songs.isEmpty()) return
        val account = accountVersion.value
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) {
                val ids = playlistSongIds(songs)
                val saved = ids.chunked(500).flatMap { database.getSongsByIds(it) }.associateBy { it.id }
                songs.mapIndexed { index, song -> saved[ids[index]]?.toMediaItem() ?: song.toMediaMetadata().toMediaItem() }
            }
            if (accountVersion.value != account) return@launch
            if (next) player.playNext(items) else player.addToQueue(items)
        }
    }

    fun playSongs(
        playerConnection: PlayerConnection?,
        title: String,
        songs: List<NavidromeSong>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
    ) {
        if (songs.isEmpty() || playerConnection == null) return
        val ordered = if (shuffle) songs.shuffled() else songs
        val metas = ordered.map { it.toMediaMetadata() }
        // persist metadata so liking, history, and offline downloads work cleanly
        viewModelScope.launch(Dispatchers.IO) {
            database.query {
                metas.forEach { insert(it) }
            }
        }
        playerConnection.playQueue(
            ListQueue(
                title = title,
                items = metas.map { it.toMediaItem() },
                startIndex = if (shuffle) 0 else startIndex.coerceIn(0, ordered.lastIndex),
            ),
        )
    }

    fun syncLocalFiles(onResult: (NavidromeLocalSyncResult) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { navidromeLocalSync.syncLocalSongs() }
                    .getOrDefault(NavidromeLocalSyncResult())
            }
            onResult(result)
        }
    }

    /**
     * Queues offline downloads for songs not already matched to a local phone file.
     * If a local-file sync is currently running, waits for it to finish first so matched files
     * are never downloaded twice.
     */
    fun downloadSongs(
        songs: List<NavidromeSong>,
        onStatus: ((String) -> Unit)? = null,
    ) {
        if (songs.isEmpty()) return
        downloadTracks(onStatus) { songs.map { it.toMediaMetadata() } }
    }

    fun downloadSavedSongs(songs: List<Song>, onStatus: (String) -> Unit) {
        if (songs.isEmpty()) return
        downloadTracks(onStatus) { songs.map { it.toMediaMetadata() } }
    }

    private fun downloadTracks(onStatus: ((String) -> Unit)?, tracks: () -> List<MediaMetadata>) {
        val account = accountVersion.value
        val wasSyncing = navidromeLocalSync.state.value.running
        if (wasSyncing) {
            onStatus?.invoke("Waiting for local sync to finish before downloading…")
        }
        viewModelScope.launch(Dispatchers.IO) {
            if (navidromeLocalSync.state.value.running) {
                navidromeLocalSync.state.first { !it.running }
            }
            val onDevice = database.navidromeLocalFileSongIdsBlocking().toHashSet()
            val downloads = downloadUtil.downloads.value
            if (accountVersion.value != account) return@launch
            val songs = tracks()
            val toDownload = songs.distinctBy { it.id }.filterNot {
                val id = it.id
                id in onDevice || when (downloads[id]?.state) {
                    Download.STATE_COMPLETED, Download.STATE_DOWNLOADING, Download.STATE_QUEUED, Download.STATE_RESTARTING -> true
                    else -> false
                }
            }
            val skipped = songs.size - toDownload.size
            if (toDownload.isEmpty()) {
                withContext(Dispatchers.Main) {
                    onStatus?.invoke(
                        if (songs.size == 1) "\"${songs[0].title}\" is already saved or queued on this device"
                        else "All ${songs.size} songs are already saved or queued on this device",
                    )
                }
                return@launch
            }
            database.query {
                toDownload.forEach { insert(it) }
            }
            withContext(Dispatchers.Main) {
                if (accountVersion.value != account) return@withContext
                toDownload.forEach { meta ->
                    val request = DownloadRequest.Builder(meta.id, meta.id.toUri())
                        .setCustomCacheKey(meta.id)
                        .setData(meta.title.toByteArray())
                        .build()
                    DownloadService.sendAddDownload(context, ExoDownloadService::class.java, request, false)
                }
                onStatus?.invoke(
                    when {
                        toDownload.size == 1 && skipped == 0 -> "Downloading \"${toDownload[0].title}\""
                        skipped > 0 -> "Downloading ${toDownload.size} song(s) (skipped $skipped already saved or queued)"
                        else -> "Downloading ${toDownload.size} song(s) for offline playback"
                    },
                )
            }
        }
    }

    fun removeDownloads(songs: List<NavidromeSong>) {
        if (songs.isEmpty()) return
        songs.forEach { song ->
            DownloadService.sendRemoveDownload(
                context,
                ExoDownloadService::class.java,
                NavidromeModule.songMediaId(song.id),
                false,
            )
        }
    }


}

/** Converts a [NavidromeSong] to a Mochy [MediaMetadata] preserving Navidrome track/album/artist IDs. */
fun NavidromeSong.toMediaMetadata(): MediaMetadata = MediaMetadata(
    id = NavidromeModule.songMediaId(id),
    title = title,
    artists = listOf(
        MediaMetadata.Artist(
            id = artistId?.let { "svc:${ServiceIds.NAVIDROME}:art:$it" },
            name = artist,
        ),
    ),
    duration = durationSec,
    thumbnailUrl = coverArtUrl,
    album = album?.takeIf { it.isNotBlank() }?.let {
        MediaMetadata.Album(
            id = albumId?.let { aid -> "svc:${ServiceIds.NAVIDROME}:alb:$aid" } ?: "svc:${ServiceIds.NAVIDROME}:alb:${it.hashCode()}",
            title = it,
        )
    },
    explicit = false,
)

fun navidromeAlbumRoute(albumId: String): String = "navidrome/album/${Uri.encode(albumId)}"
fun navidromeArtistRoute(artistId: String): String = "navidrome/artist/${Uri.encode(artistId)}"
fun navidromePlaylistRoute(playlistId: String): String = "navidrome/playlist/${Uri.encode(playlistId)}"
fun navidromeGenreRoute(genre: String): String = "navidrome/genre/${Uri.encode(genre)}"
