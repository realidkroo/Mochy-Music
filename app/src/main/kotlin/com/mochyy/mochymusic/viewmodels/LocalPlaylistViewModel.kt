// LocalPlaylistViewModel.kt

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.constants.HideVideoSongsKey
import com.mochyy.mochymusic.constants.PlaylistSongSortDescendingKey
import com.mochyy.mochymusic.constants.PlaylistSongSortType
import com.mochyy.mochymusic.constants.PlaylistSongSortTypeKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.PlaylistSong
import com.mochyy.mochymusic.db.entities.PlaylistTransition
import com.mochyy.mochymusic.extensions.reversed
import com.mochyy.mochymusic.extensions.toEnum
import com.mochyy.mochymusic.mixit.MixItFallbackMode
import com.mochyy.mochymusic.playlistcover.PlaylistCovers
import com.mochyy.mochymusic.utils.SyncUtils
import com.mochyy.mochymusic.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class LocalPlaylistViewModel
@Inject
constructor(
    @ApplicationContext context: Context,
    private val database: MusicDatabase,
    private val syncUtils: SyncUtils,
    private val sharedPlaylists: com.mochyy.mochymusic.social.SharedPlaylists,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val playlistId = savedStateHandle.get<String>("playlistId")!!
    val startInMixIt: Boolean = savedStateHandle.get<Boolean>("mixIt") ?: false
    val playlist =
        database
            .playlist(playlistId)
            .onEach { if (it != null) putCachedPlaylist(playlistId, it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), getCachedPlaylist(playlistId))

    /** Who's in the shared copy on mochy's server, owner first; empty for a playlist that only lives here. */
    val members: StateFlow<List<com.mochyy.mochymusic.social.SharedMember>> =
        playlist
            .map { it?.playlist?.let(sharedPlaylists::members).orEmpty() }
            .distinctUntilChanged()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** An hour-long invite link; the playlist goes onto mochy's server first if it isn't there yet. */
    suspend fun invite() = sharedPlaylists.invite(playlistId)

    /** The owner deletes the shared copy, anyone else leaves it; the songs stay here either way. */
    suspend fun stopSharing(): Boolean = sharedPlaylists.stopSharing(playlistId)

    /** Catches a shared playlist up with everyone else's edits; the page calls it while it's open. */
    suspend fun syncShared() = sharedPlaylists.sync(playlistId)

    // the same two way merge as the automatic sync, so songs added here that youtube doesn't have yet stay instead of being wiped
    suspend fun syncNow(): Boolean {
        val browseId = playlist.value?.playlist?.browseId ?: return false
        return syncUtils.syncPlaylistNow(browseId, playlistId)
    }

    /** Custom Mix It transitions saved for consecutive song pairs in this playlist. */
    val transitions: StateFlow<Map<Pair<String, String>, PlaylistTransition>> =
        database
            .playlistTransitions(playlistId)
            .map { list -> list.associateBy { it.fromSongId to it.toSongId } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun setMixItEnabled(enabled: Boolean) {
        database.query { setPlaylistMixItEnabled(playlistId, enabled) }
    }

    fun setMixItFallback(fallback: MixItFallbackMode) {
        val stored = if (fallback == MixItFallbackMode.APP_DEFAULT) null else fallback.name
        database.query { setPlaylistMixItFallback(playlistId, stored) }
    }

    fun clearAllTransitions() {
        database.query { clearPlaylistTransitions(playlistId) }
    }

    // where an imported playlist came from, for crediting whoever made it there
    val imported =
        database
            .importedPlaylist(playlistId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val playlistSongs: StateFlow<List<PlaylistSong>> =
        combine(
            database.playlistSongs(playlistId).combine(com.mochyy.mochymusic.importer.NavidromeAccess.hidden) { songs, hidden ->
                if (hidden.isEmpty()) songs else songs.filterNot { it.song.id in hidden }
            },
            context.dataStore.data
                .map {
                    Triple(
                        it[PlaylistSongSortTypeKey].toEnum(PlaylistSongSortType.CUSTOM),
                        it[PlaylistSongSortDescendingKey] ?: true,
                        it[HideVideoSongsKey] ?: false
                    )
                }.distinctUntilChanged(),
        ) { songs, (sortType, sortDescending, hideVideoSongs) ->
            val filteredSongs = if (hideVideoSongs) {
                songs.filter { !it.song.song.isVideo }
            } else {
                songs
            }
            when (sortType) {
                PlaylistSongSortType.CUSTOM -> filteredSongs
                PlaylistSongSortType.CREATE_DATE -> filteredSongs.sortedBy { it.map.id }
                PlaylistSongSortType.NAME -> {
                    val collator = Collator.getInstance(Locale.getDefault())
                    collator.strength = Collator.PRIMARY
                    filteredSongs.sortedWith(compareBy(collator) { it.song.song.title })
                }
                PlaylistSongSortType.YEAR -> filteredSongs.sortedBy { it.song.song.year ?: it.song.album?.year }
                PlaylistSongSortType.DURATION -> filteredSongs.sortedBy { it.song.song.duration }
                PlaylistSongSortType.ALBUM -> filteredSongs.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) {
                    it.song.song.albumName ?: it.song.album?.title.orEmpty()
                })
                PlaylistSongSortType.ARTIST -> filteredSongs.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) {
                    it.song.artists.firstOrNull()?.name.orEmpty()
                })
                PlaylistSongSortType.PLAY_TIME -> filteredSongs.sortedBy { it.song.song.totalPlayTime }
            }.reversed(sortDescending && sortType != PlaylistSongSortType.CUSTOM)
        }
            .distinctUntilChanged()
            .onEach { putCachedSongs(playlistId, it) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), getCachedSongs(playlistId))

    init {
        viewModelScope.launch {
            // let the opening cover morph settle before syncing or rewriting positions in room
            delay(650)
            playlist.first { it != null }?.playlist?.browseId?.let { browseId ->
                syncUtils.syncPlaylist(browseId, playlistId)
            }
        }

        // a generated cover takes its colours from the playlist's top song and carries its title so when either changes it is drawn again, and any other cover like a picture the user chose, a remote playlist's own image or the collage of songs is left exactly as it is
        viewModelScope.launch {
            delay(650)
            combine(playlist.filterNotNull(), database.playlistSongs(playlistId)) { entity, songs ->
                val top = songs.minWithOrNull(compareBy({ it.map.position }, { it.map.id }))?.song
                Triple(entity.playlist, top?.id, top?.song?.thumbnailUrl)
            }
                .distinctUntilChanged()
                .collect { (entity, topSongId, artworkUrl) ->
                    PlaylistCovers.refreshIfStale(context, database, entity, topSongId, artworkUrl)
                }
        }

        viewModelScope.launch(Dispatchers.IO) {
            delay(650)
            val sortedSongs =
                database.playlistSongs(playlistId).first().sortedWith(compareBy({ it.map.position }, { it.map.id }))
            if (sortedSongs.indices.any { sortedSongs[it].map.position != it }) {
                database.transaction {
                    sortedSongs.forEachIndexed { index, playlistSong ->
                        if (playlistSong.map.position != index) {
                            update(playlistSong.map.copy(position = index))
                        }
                    }
                }
            }
        }
    }

    private companion object {
        private const val MaxCached = 4
        private val cachedPlaylists = object : LinkedHashMap<String, com.mochyy.mochymusic.db.entities.Playlist>(MaxCached, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, com.mochyy.mochymusic.db.entities.Playlist>?): Boolean =
                size > MaxCached
        }
        private val cachedSongs = object : LinkedHashMap<String, List<PlaylistSong>>(MaxCached, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<PlaylistSong>>?): Boolean =
                size > MaxCached
        }

        fun getCachedPlaylist(id: String): com.mochyy.mochymusic.db.entities.Playlist? =
            synchronized(cachedPlaylists) { cachedPlaylists[id] }

        fun putCachedPlaylist(id: String, value: com.mochyy.mochymusic.db.entities.Playlist) {
            synchronized(cachedPlaylists) { cachedPlaylists[id] = value }
        }

        fun getCachedSongs(id: String): List<PlaylistSong> =
            synchronized(cachedSongs) { cachedSongs[id].orEmpty() }

        fun putCachedSongs(id: String, value: List<PlaylistSong>) {
            synchronized(cachedSongs) { cachedSongs[id] = value }
        }
    }
}
