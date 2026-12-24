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
    // cancel history and network work when the last search panel closes
    val viewState = query
        .flatMapLatest { query ->
            val matches = if (query.isEmpty()) channelFlow {
                // show history right away and give home a chance to finish before asking for its feed again
                if (UserRecommendationsCache.songs.value.isEmpty() &&
                    !com.mochyy.mochymusic.utils.OfflineMode.isOn &&
                    CatalogBackend.isAvailable.value
                ) {
                    launch(Dispatchers.IO) {
                        delay(250)
                        if (UserRecommendationsCache.songs.value.isNotEmpty() || com.mochyy.mochymusic.utils.OfflineMode.isOn) return@launch
                        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
                        val homeSongs = CatalogBackend.home().getOrNull()?.sections
                            ?.filterNot { it.isSpeedDial }
                            ?.flatMap { it.items.filterIsInstance<SongItem>() }
                            ?.distinctBy { it.id }
                            ?.filterExplicit(hideExplicit)
                            ?.filterVideoSongs(hideVideoSongs)
                            ?.take(12)
                            .orEmpty()
                        if (homeSongs.isNotEmpty() && UserRecommendationsCache.songs.value.isEmpty()) {
                            UserRecommendationsCache.songs.value = homeSongs
                        }
                    }
                }
                combine(
                    database.searchHistory(),
                    UserRecommendationsCache.songs,
                ) { history, userRecs ->
                    SearchSuggestionViewState(
                        history = history,
                        recommendedSongs = userRecs.take(EmptyRecommendations),
                        isLoading = false,
                    )
                }.collect { send(it) }
            } else {
                val activeService = if (!com.mochyy.mochymusic.utils.OfflineMode.isOn) {
                    ServiceHomeProvider.activeSearchModule()
                } else null

                if (activeService != null) {
                    // Active service module (Spotify, Apple Music, etc.) directly powers live search suggestions
                    delay(180)
                    val searchRes = withContext(Dispatchers.IO) {
                        runCatching { activeService.search(query, limit = 8) }.getOrNull()
                    }
                    val queries = buildList {
                        searchRes?.artists?.take(3)?.forEach { add(it.name) }
                        searchRes?.tracks?.take(4)?.forEach { add("${it.title} ${it.artist}".trim()) }
                        searchRes?.albums?.take(2)?.forEach { add(it.name) }
                    }.distinct().take(6)

                    val importSource = when (activeService.serviceId) {
                        ServiceIds.SPOTIFY -> ImportSource.SPOTIFY
                        ServiceIds.APPLE_MUSIC -> ImportSource.APPLE_MUSIC
                        ServiceIds.NAVIDROME -> ImportSource.NAVIDROME
                        else -> ImportSource.fromKey(activeService.serviceId) ?: ImportSource.OTHER
                    }
                    val matcher = if (CatalogBackend.isAvailable.value) {
                        TrackMatcher(ImportMatches.get(context), importSource)
                    } else null
                    val matchedItems = withContext(Dispatchers.IO) {
                        try {
                            searchRes?.tracks?.take(4)?.map { track ->
                                ServiceHomeProvider.toPlayableSongItem(track, activeService.serviceId, matcher, context.getString(R.string.unknown))
                            }.orEmpty().distinctBy { it.id }
                        } finally {
                            matcher?.flush()
                        }
                    }
                    database
                        .searchHistory(query)
                        .map { it.take(3) }
                        .map { history ->
                            SearchSuggestionViewState(
                                history = history,
                                suggestions = queries.filter { q -> history.none { it.query.equals(q, ignoreCase = true) } },
                                items = matchedItems,
                                isFromLink = false,
                            )
                        }
                } else if (com.mochyy.mochymusic.utils.OfflineMode.isOn || !CatalogBackend.isAvailable.value || com.mochyy.mochymusic.modules.graph.AppRoutes.searchSources().isEmpty()) {
                    // local-only mode: search only the device library with zero network requests
                    combine(
                        database.searchHistory(query).map { it.take(3) },
                        database.searchSongs(query, OfflinePreviewSize),
                        database.searchAlbums(query, OfflinePreviewSize),
                        database.searchArtists(query, OfflinePreviewSize),
                        database.searchPlaylists(query, OfflinePreviewSize),
                    ) { history, songs, albums, artists, playlists ->
                        SearchSuggestionViewState(
                            history = history,
                            items = com.mochyy.mochymusic.ui.screens.library.searchLibrary(
                                query, songs, artists, albums, playlists,
                            ),
                        )
                    }
                } else {
                    delay(120)
                    val parsedUrl = MediaUrlParser.parse(query)
                    val parsedItem = if (parsedUrl != null) fetchParsedUrlItem(parsedUrl) else null

                    val result = if (parsedUrl != null) null else CatalogBackend.searchSuggestions(query).getOrNull()
                    val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                    val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)

                    val rawItems = (listOfNotNull(parsedItem) +
                        result
                            ?.recommendedItems
                            ?.distinctBy { it.id }
                            ?.filter { it.id != parsedItem?.id }
                            .orEmpty())
                        .filterExplicit(hideExplicit)
                        .filterVideoSongs(hideVideoSongs)

                    val suggestedSongs = rawItems.filterIsInstance<SongItem>()
                    // the live suggestions often carry fewer songs than the top matches show, so a real song search fills the rest
                    val extraSongMatches = if (parsedUrl == null && suggestedSongs.size < TopMatchCount) {
                        withContext(Dispatchers.IO) {
                            CatalogBackend.search(query, SearchFilter.FILTER_SONG).getOrNull()?.items
                                ?.filterIsInstance<SongItem>()
                                ?.filterExplicit(hideExplicit)
                                ?.filterVideoSongs(hideVideoSongs)
                                ?.take(6)
                                .orEmpty()
                        }
                    } else {
                        emptyList()
                    }

                    val preview = catalogPreview(
                        rawItems, extraSongMatches, UserRecommendationsCache.songs.value,
                        hideExplicit, hideVideoSongs, parsedUrl != null,
                    )

                    database
                        .searchHistory(query)
                        .map { it.take(3) }
                        .map { history ->
                            preview.copy(
                                history = history,
                                suggestions = result
                                    ?.queries
                                    ?.filter { suggestionQuery ->
                                        history.none { it.query == suggestionQuery }
                                    }
                                    // a suggestion repeated twice gave two rows the same key and closed the app
                                    ?.distinct()
                                    .orEmpty(),
                            )
                        }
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
