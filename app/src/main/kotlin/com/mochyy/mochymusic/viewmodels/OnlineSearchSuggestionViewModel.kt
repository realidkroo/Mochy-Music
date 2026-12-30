// OnlineSearchSuggestionViewModel.kt

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.filterExplicit
import com.mochyy.mochymusic.module.catalog.filterVideoSongs
import com.mochyy.mochymusic.constants.HideExplicitKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.SearchHistory
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.ui.screens.library.searchLibrary
import com.mochyy.mochymusic.utils.OfflineMode
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OnlineSearchSuggestionViewModel
@Inject
constructor(
    @ApplicationContext val context: Context,
    private val database: MusicDatabase,
) : ViewModel() {
    val query = MutableStateFlow("")
    // local + Navidrome search: merges device library with live Navidrome search3 (zero recommended songs or other streaming services)
    val viewState = query
        .combine(com.mochyy.mochymusic.backend.ServiceIntegrationBackend.stateVersion) { text, _ -> text }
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
                typedState(query)
            }
            matches.map { it.copy(forQuery = query) }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), SearchSuggestionViewState())

    // the phone's own matches show at once, and whichever source search uses adds its answer under them
    private fun typedState(query: String): Flow<SearchSuggestionViewState> {
        val onPhone = libraryMatches(query)
        val source = sourceMatches(query)
            ?: return onPhone.map { SearchSuggestionViewState(history = it.history, items = it.items) }
        return combine(
            onPhone,
            source.onStart { emit(SearchSuggestionViewState(isLoading = true)) },
        ) { mine, found ->
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            // Keep local-only matches beyond the three preview rows, even if the server has no results.
            val local = mine.items.filterExplicit(hideExplicit)
            found.copy(items = (local + found.items).distinctBy { it.id }).withLibrary(mine.history, local)
        }
    }

    private class LibraryMatches(val history: List<SearchHistory>, val items: List<CatalogItem>)

    private fun libraryMatches(query: String): Flow<LibraryMatches> = combine(
        database.searchHistory(query).map { it.take(3) },
        database.searchSongs(query, OfflinePreviewSize),
        database.searchAlbums(query, OfflinePreviewSize),
        database.searchArtists(query, OfflinePreviewSize),
        database.searchPlaylists(query, OfflinePreviewSize),
    ) { history, songs, albums, artists, playlists ->
        LibraryMatches(history, searchLibrary(query, songs, artists, albums, playlists))
    }

    // Only the signed-in self-hosted service supplements the phone's results.
    private fun sourceMatches(query: String): Flow<SearchSuggestionViewState>? {
        if (OfflineMode.isOn) return null
        val nav = com.mochyy.mochymusic.backend.ServiceIntegrationBackend.module(ServiceIds.NAVIDROME)
            as? com.mochyy.mochymusic.module.navidrome.NavidromeModule ?: return null
        if (nav.accountState() !is com.mochyy.mochymusic.module.AccountState.SignedIn) return null
        return flow {
            delay(180)
            val res = runCatching { nav.searchLibrary(query, limit = 16) }.getOrNull() ?: run {
                emit(SearchSuggestionViewState())
                return@flow
            }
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
            emit(SearchSuggestionViewState(items = mapped.distinctBy { it.id }, navidromeSongs = res.songs))
        }
    }
}

data class SearchSuggestionViewState(
    val history: List<SearchHistory> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val topMatches: List<SongItem> = emptyList(),
    val recommendedSongs: List<SongItem> = emptyList(),
    val items: List<CatalogItem> = emptyList(),
    /** the phone's own matches while a source is asked too; with nothing online they're in [items] */
    val libraryItems: List<CatalogItem> = emptyList(),
    val isFromLink: Boolean = false,
    val isLoading: Boolean = false,
    val forQuery: String = "",
    val navidromeSongs: List<com.mochyy.mochymusic.module.navidrome.NavidromeSong> = emptyList(),
)

/** what the phone already has beside what the source sent, past searches aren't offered again as suggestions */
internal fun SearchSuggestionViewState.withLibrary(
    history: List<SearchHistory>,
    library: List<CatalogItem>,
): SearchSuggestionViewState = copy(
    history = history,
    libraryItems = mixedKinds(library, LibraryPreviewSize),
    // a suggestion repeated twice gave two rows the same key and closed the app
    suggestions = suggestions.filter { words -> history.none { it.query.equals(words, ignoreCase = true) } }.distinct(),
)

/** drops what the library rows already show, so a saved song isn't listed twice on one screen */
internal fun SearchSuggestionViewState.withoutLibraryRepeats(): SearchSuggestionViewState {
    if (libraryItems.isEmpty()) return this
    val shown = libraryItems.mapTo(HashSet()) { it.id }
    return copy(
        topMatches = topMatches.filterNot { it.id in shown },
        recommendedSongs = recommendedSongs.filterNot { it.id in shown },
        items = items.filterNot { it.id in shown },
    )
}

/** one of each kind before a second of any, so songs sharing a word don't push out the playlist you meant */
internal fun mixedKinds(items: List<CatalogItem>, count: Int): List<CatalogItem> =
    items.groupBy { it::class }.values
        .flatMap { it.withIndex() }
        .sortedBy { it.index }
        .take(count)
        .map { it.value }

/** how many library rows sit above a source's answer, few enough to keep that in view over the keyboard */
private const val LibraryPreviewSize = 3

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
