// AutoPlaylistViewModel.kt

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.constants.HideExplicitKey
import com.mochyy.mochymusic.constants.HideVideoSongsKey
import com.mochyy.mochymusic.constants.LikedSongSortDescendingKey
import com.mochyy.mochymusic.constants.LikedSongSortType
import com.mochyy.mochymusic.constants.LikedSongSortTypeKey
import com.mochyy.mochymusic.constants.SongSortDescendingKey
import com.mochyy.mochymusic.constants.SongSortType
import com.mochyy.mochymusic.constants.SongSortTypeKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.ImportedSong
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.extensions.filterExplicit
import com.mochyy.mochymusic.extensions.filterVideoSongs
import com.mochyy.mochymusic.extensions.toEnum
import com.mochyy.mochymusic.importer.ImportSource
import com.mochyy.mochymusic.playback.CachedSongs
import com.mochyy.mochymusic.ui.component.detail.FeaturedArtistUi
import com.mochyy.mochymusic.ui.component.detail.featuredArtistsOf
import com.mochyy.mochymusic.utils.SyncUtils
import com.mochyy.mochymusic.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

// liked songs that came from one place; source null means liked here in mochy
@Immutable
data class LikedSourceSection(val source: ImportSource?, val songs: List<Song>)

// precomputed playlist payload built off the main thread so opening big playlists never loops over thousands of songs during composition
@Immutable
data class AutoPlaylistSongs(
    val songs: List<Song>,
    val sections: List<LikedSourceSection> = emptyList(),
    val totalSeconds: Int = 0,
    val coverUrl: String? = null,
    val downloadSongIds: List<String> = emptyList(),
    val featuredArtists: List<FeaturedArtistUi> = emptyList(),
)

private fun buildAutoPlaylistSongs(
    songs: List<Song>,
    sections: List<LikedSourceSection> = emptyList(),
): AutoPlaylistSongs {
    var totalSeconds = 0
    var coverUrl: String? = null
    val downloadIds = ArrayList<String>(songs.size)
    val artists = ArrayList<com.mochyy.mochymusic.db.entities.ArtistEntity>(songs.size)
    for (i in 0 until songs.size) {
        val song = songs[i]
        val entity = song.song
        totalSeconds += entity.duration
        if (coverUrl == null && !entity.thumbnailUrl.isNullOrEmpty()) {
            coverUrl = entity.thumbnailUrl
        }
        if (!entity.isLocal) {
            downloadIds.add(entity.id)
        }
        artists.addAll(song.artists)
    }
    return AutoPlaylistSongs(
        songs = songs,
        sections = sections,
        totalSeconds = totalSeconds,
        coverUrl = coverUrl,
        downloadSongIds = downloadIds,
        featuredArtists = featuredArtistsOf(artists, id = { it.id }, name = { it.name }),
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AutoPlaylistViewModel
@Inject
constructor(
    @ApplicationContext context: Context,
    private val database: MusicDatabase,
    savedStateHandle: SavedStateHandle,
    private val syncUtils: SyncUtils,
    private val cachedSongs: CachedSongs,
) : ViewModel() {
    val playlist = savedStateHandle.get<String>("playlist")!!

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    private data class ListPrefs(
        val sortType: SongSortType,
        val descending: Boolean,
        val likedSortType: LikedSongSortType,
        val likedDescending: Boolean,
        val hideExplicit: Boolean,
        val hideVideoSongs: Boolean,
    )

    /** null until the first load */
    val content: StateFlow<AutoPlaylistSongs?> =
        context.dataStore.data
            .map {
                ListPrefs(
                    sortType = it[SongSortTypeKey].toEnum(SongSortType.CREATE_DATE),
                    descending = it[SongSortDescendingKey] ?: true,
                    likedSortType = it[LikedSongSortTypeKey].toEnum(LikedSongSortType.CREATE_DATE),
                    likedDescending = it[LikedSongSortDescendingKey] ?: true,
                    hideExplicit = it[HideExplicitKey] ?: false,
                    hideVideoSongs = it[HideVideoSongsKey] ?: false,
                )
            }
            .distinctUntilChanged()
            .flatMapLatest { prefs ->
                val visible: (List<Song>) -> List<Song> = {
                    it.filterExplicit(prefs.hideExplicit).filterVideoSongs(prefs.hideVideoSongs)
                }
                val (sortType, descending) = prefs.sortType to prefs.descending
                when (playlist) {
                    "liked" -> if (prefs.likedSortType == LikedSongSortType.IMPORT_ORDER) {
                        combine(
                            database.likedSongs(SongSortType.CREATE_DATE, prefs.likedDescending),
                            database.likedImportSources(),
                        ) { songs, imported -> bySource(visible(songs), imported) }
                    } else {
                        database.likedSongs(prefs.likedSortType.songSortType, prefs.likedDescending)
                            .map { buildAutoPlaylistSongs(visible(it)) }
                    }

                    "downloaded" -> database.downloadedSongs(sortType, descending)
                        .map { buildAutoPlaylistSongs(visible(it)) }

                    // the offline tab's liked card, only the liked songs among the downloads
                    "downloaded_liked" -> database.downloadedSongs(sortType, descending)
                        .map { songs -> buildAutoPlaylistSongs(visible(songs.filter { it.song.liked })) }

                    "uploaded" -> database.uploadedSongs(sortType, descending)
                        .map { buildAutoPlaylistSongs(visible(it)) }

                    // local is the user's own files, downloads are on the downloaded page
                    "local" -> database.localFilesShown(context, sortType, descending)
                        .map { buildAutoPlaylistSongs(visible(it)) }

                    // the local page's liked songs, only the liked ones among the user's own files, sorted like any song list since the page shows the song sort for it and not liked's
                    "local_liked" -> database.localFilesShown(context, sortType, descending)
                        .map { songs -> buildAutoPlaylistSongs(visible(songs.filter { it.song.liked })) }

                    // the cached page and its liked songs, what the player kept whole from streaming, most recently played first which is the cache's own date added
                    "cached" -> cachedSongs.songs
                        .map { songs -> buildAutoPlaylistSongs(visible(songs.sortedForSongSort(sortType, descending) { it.asReversed() })) }

                    "cached_liked" -> cachedSongs.songs
                        .map { songs ->
                            val liked = songs.filter { it.song.liked }
                            buildAutoPlaylistSongs(visible(liked.sortedForSongSort(sortType, descending) { it.asReversed() }))
                        }

                    "songs" -> database.songs(sortType, descending)
                        .map { buildAutoPlaylistSongs(visible(it)) }

                    "recently_added" -> database.songs(SongSortType.CREATE_DATE, true)
                        .map { buildAutoPlaylistSongs(visible(it)) }

                    else -> flowOf(AutoPlaylistSongs(emptyList()))
                }
            }
            .distinctUntilChanged()
            .onEach { putCached(playlist, it) }
            .flowOn(Dispatchers.Default)
            // stops a moment after the page stops watching since the cached lists look at the player's cache every couple of seconds which shouldn't go on from the background, the last list is kept so coming back shows it at once
            .stateIn(
                viewModelScope,
                kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000),
                getCached(playlist),
            )

    // liked songs by the service each was imported from, the ones liked here frist and then the services in the library's order, inside each the order they were liked in since an imported like keeps the date it was liked on the service
    private fun bySource(songs: List<Song>, imported: List<ImportedSong>): AutoPlaylistSongs {
        // a song that came from two services goes with the one it came from first
        val sourceOf = imported
            .groupBy { it.songId }
            .mapValues { (_, rows) ->
                val first = rows.minWith(compareBy<ImportedSong>({ it.importedAt }, { ImportSource.fromKey(it.source)?.ordinal ?: Int.MAX_VALUE }))
                ImportSource.fromKey(first.source) ?: ImportSource.OTHER
            }
        val bySource = songs.groupBy { sourceOf[it.id] }
        // nothing imported: one plain list, no headings
        if (bySource.keys.all { it == null }) return buildAutoPlaylistSongs(songs)
        val sections = (listOf<ImportSource?>(null) + ImportSource.entries).mapNotNull { source ->
            bySource[source]?.let { LikedSourceSection(source, it) }
        }
        return buildAutoPlaylistSongs(songs = sections.flatMap { it.songs }, sections = sections)
    }

    private companion object {
        // small lru of recently opened auto playlists so liked stays warm on frame zero even after visiting another auto list
        private const val MaxCachedPlaylists = 4
        private val cachedPlaylists = object : LinkedHashMap<String, AutoPlaylistSongs>(MaxCachedPlaylists, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AutoPlaylistSongs>?): Boolean =
                size > MaxCachedPlaylists
        }

        fun getCached(key: String): AutoPlaylistSongs? = synchronized(cachedPlaylists) { cachedPlaylists[key] }

        fun putCached(key: String, value: AutoPlaylistSongs) {
            synchronized(cachedPlaylists) { cachedPlaylists[key] = value }
        }
    }

    fun syncLikedSongs() {
        viewModelScope.launch(Dispatchers.IO) { syncUtils.syncLikedSongs() }
    }

    fun syncUploadedSongs() {
        viewModelScope.launch(Dispatchers.IO) { syncUtils.syncUploadedSongs() }
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            _isRefreshing.value = true
            when (playlist) {
                "liked" -> syncUtils.syncLikedSongsSuspend()
                "uploaded" -> syncUtils.syncUploadedSongsSuspend()
            }
            _isRefreshing.value = false
        }
    }
}

/** Import order lists by the date liked, then splits that by service. */
private val LikedSongSortType.songSortType: SongSortType
    get() = when (this) {
        LikedSongSortType.CREATE_DATE, LikedSongSortType.IMPORT_ORDER -> SongSortType.CREATE_DATE
        LikedSongSortType.NAME -> SongSortType.NAME
        LikedSongSortType.ARTIST -> SongSortType.ARTIST
        LikedSongSortType.PLAY_TIME -> SongSortType.PLAY_TIME
    }
