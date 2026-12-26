// OnlineSearchSuggestionViewModel.kt

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.SearchFilter
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.WatchEndpoint
import com.mochyy.mochymusic.module.catalog.filterExplicit
import com.mochyy.mochymusic.module.catalog.filterVideoSongs
import com.mochyy.mochymusic.module.catalog.MediaUrlParser
import com.mochyy.mochymusic.constants.HideExplicitKey
import com.mochyy.mochymusic.constants.HideVideoSongsKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.SearchHistory
import com.mochyy.mochymusic.importer.ImportMatches
import com.mochyy.mochymusic.importer.ImportSource
import com.mochyy.mochymusic.importer.TrackMatcher
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OnlineSearchSuggestionViewModel
@Inject
constructor(
    @ApplicationContext val context: Context,
    database: MusicDatabase,
) : ViewModel() {
    val query = MutableStateFlow("")
    // local + Navidrome search: merges device library with live Navidrome search3 (zero recommended songs or other streaming services)
    val viewState = query
        .flatMapLatest { query ->
            val matches = if (query.isEmpty()) {
                database.searchHistory().map { history ->
                    SearchSuggestionViewState(
                        history = history,
                        recommendedSongs = emptyList(),
                        isLoading = false,
                    )
                }
            } else {
                val navidromeFlow = kotlinx.coroutines.flow.flow {
                    emit(emptyList<CatalogItem>())
                    if (com.mochyy.mochymusic.utils.OfflineMode.isOn) return@flow
                    val nav = com.mochyy.mochymusic.backend.ServiceIntegrationBackend.module(ServiceIds.NAVIDROME)
                        as? com.mochyy.mochymusic.module.navidrome.NavidromeModule ?: return@flow
                    if (nav.accountState() !is com.mochyy.mochymusic.module.AccountState.SignedIn) return@flow
                    delay(180)
                    val res = runCatching { nav.searchLibrary(query, limit = 16) }.getOrNull() ?: return@flow
                    val mapped = buildList<CatalogItem> {
                        res.songs.forEach { s ->
                            add(
                                SongItem(
                                    id = com.mochyy.mochymusic.module.navidrome.NavidromeModule.songMediaId(s.id),
                                    title = s.title,
                                    artists = listOf(
                                        com.mochyy.mochymusic.module.catalog.CatalogArtistRef(
                                            name = s.artist,
                                            id = s.artistId?.let { "svc:${ServiceIds.NAVIDROME}:art:$it" },
                                        ),
                                    ),
                                    album = s.album?.takeIf { it.isNotBlank() }?.let { albName ->
                                        com.mochyy.mochymusic.module.catalog.CatalogAlbumRef(
                                            name = albName,
                                            id = s.albumId?.let { "svc:${ServiceIds.NAVIDROME}:alb:$it" } ?: "svc:${ServiceIds.NAVIDROME}:alb:${albName.hashCode()}",
                                        )
                                    },
                                    duration = s.durationSec.takeIf { it > 0 },
                                    thumbnail = s.coverArtUrl.orEmpty(),
                                    explicit = false,
                                ),
                            )
                        }
                        res.albums.forEach { a ->
                            add(
                                com.mochyy.mochymusic.module.catalog.AlbumItem(
                                    browseId = "svc:${ServiceIds.NAVIDROME}:alb:${a.id}",
                                    playlistId = "",
                                    title = a.name,
                                    artists = a.artist.takeIf { it.isNotBlank() }?.let {
                                        listOf(com.mochyy.mochymusic.module.catalog.CatalogArtistRef(name = it, id = a.artistId?.let { aid -> "svc:${ServiceIds.NAVIDROME}:art:$aid" }))
                                    },
                                    year = a.year,
                                    thumbnail = a.coverArtUrl.orEmpty(),
                                ),
                            )
                        }
                        res.artists.forEach { ar ->
                            add(
                                ArtistItem(
                                    id = "svc:${ServiceIds.NAVIDROME}:art:${ar.id}",
                                    title = ar.name,
                                    thumbnail = ar.coverArtUrl,
                                ),
                            )
                        }
                        res.playlists.forEach { pl ->
                            add(
                                com.mochyy.mochymusic.module.catalog.PlaylistItem(
                                    id = "svc:${ServiceIds.NAVIDROME}:pl:${pl.id}",
                                    title = pl.name,
                                    author = com.mochyy.mochymusic.module.catalog.CatalogArtistRef(name = pl.owner ?: "Navidrome", id = null),
                                    songCountText = "${pl.songCount} songs",
                                    thumbnail = pl.coverArtUrl,
                                    playEndpoint = null,
                                    shuffleEndpoint = null,
                                    radioEndpoint = null,
                                ),
                            )
                        }
                    }
                    emit(mapped)
                }
                val localFlow = combine(
                    database.searchHistory(query).map { it.take(3) },
                    database.searchSongs(query, OfflinePreviewSize),
                    database.searchAlbums(query, OfflinePreviewSize),
                    database.searchArtists(query, OfflinePreviewSize),
                    database.searchPlaylists(query, OfflinePreviewSize),
                ) { history, songs, albums, artists, playlists ->
                    history to com.mochyy.mochymusic.ui.screens.library.searchLibrary(
                        query, songs, artists, albums, playlists,
                    )
                }
                combine(localFlow, navidromeFlow) { (history, localItems), navItems ->
                    SearchSuggestionViewState(
                        history = history,
                        items = (localItems + navItems).distinctBy { it.id },
                    )
                }
            }
            matches.map { it.copy(forQuery = query) }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), SearchSuggestionViewState())

    private suspend fun fetchParsedUrlItem(parsedUrl: MediaUrlParser.ParsedUrl): CatalogItem? {
        return try {
            when (parsedUrl) {
                is MediaUrlParser.ParsedUrl.Track -> CatalogBackend.queue(listOf(parsedUrl.id)).getOrNull()?.firstOrNull()
                is MediaUrlParser.ParsedUrl.Artist -> CatalogBackend.artist(parsedUrl.id).getOrNull()?.artist
                is MediaUrlParser.ParsedUrl.Album -> CatalogBackend.album(parsedUrl.id, withSongs = false).getOrNull()?.album
                is MediaUrlParser.ParsedUrl.Playlist -> CatalogBackend.playlist(parsedUrl.id).getOrNull()?.playlist
            }
        } catch (_: Exception) {
            null
        }
    }
}

data class SearchSuggestionViewState(
    val history: List<SearchHistory> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val topMatches: List<SongItem> = emptyList(),
    val recommendedSongs: List<SongItem> = emptyList(),
    val items: List<CatalogItem> = emptyList(),
    val isFromLink: Boolean = false,
    val isLoading: Boolean = false,
    val forQuery: String = "",
)

/** how many of each kind offline search shows */
private const val OfflinePreviewSize = 8

/** Build separate lists so a song appears once even when the home feed repeats it. */
internal fun catalogPreview(
    items: List<CatalogItem>,
    extraSongs: List<SongItem>,
    homeSongs: List<SongItem>,
    hideExplicit: Boolean,
    hideVideoSongs: Boolean,
    fromLink: Boolean,
): SearchSuggestionViewState {
    val songs = (items.filterIsInstance<SongItem>() + extraSongs).distinctBy { it.id }
    val top = songs.take(TopMatchCount)
    val recommendations = (songs.drop(TopMatchCount) + homeSongs)
        .distinctBy { it.id }
        .filter { it.id != top.firstOrNull()?.id }
        .filterExplicit(hideExplicit)
        .filterVideoSongs(hideVideoSongs)
        .take(TypingRecommendations)
    val others = items.filterNot { it is SongItem }.toMutableList()
    // A linked credit avoids an extra artist search on every keystroke.
    if (!fromLink && others.none { it is ArtistItem }) {
        top.firstOrNull()?.artists?.firstOrNull { !it.id.isNullOrBlank() }?.let {
            others.add(ArtistItem(id = requireNotNull(it.id), title = it.name))
        }
    }
    return SearchSuggestionViewState(
        topMatches = top, recommendedSongs = recommendations, items = others,
        isFromLink = fromLink, isLoading = false,
    )
}

private const val TopMatchCount = 1
private const val TypingRecommendations = 3
private const val EmptyRecommendations = 5
