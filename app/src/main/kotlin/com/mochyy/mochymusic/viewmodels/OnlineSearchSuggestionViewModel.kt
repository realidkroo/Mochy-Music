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
import com.mochyy.mochymusic.module.ServiceIntegrationModule
import com.mochyy.mochymusic.modules.graph.AppRoutes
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
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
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
    // cancel history and network work when the last search panel closes
    val viewState = query
        .flatMapLatest { query ->
            val matches = if (query.isEmpty()) channelFlow {
                // show history right away and give home a chance to finish before asking for its feed again
                if (UserRecommendationsCache.songs.value.isEmpty() &&
                    !OfflineMode.isOn &&
                    CatalogBackend.isAvailable.value
                ) {
                    launch(Dispatchers.IO) {
                        delay(250)
                        if (UserRecommendationsCache.songs.value.isNotEmpty() || OfflineMode.isOn) return@launch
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
            found.withLibrary(mine.history, mine.items.filterExplicit(hideExplicit))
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

    // the service or catalog search asks right now, or null when nothing online is there to ask
    private fun sourceMatches(query: String): Flow<SearchSuggestionViewState>? {
        if (OfflineMode.isOn) return null
        ServiceHomeProvider.activeSearchModule()?.let { return serviceMatches(it, query) }
        if (!CatalogBackend.isAvailable.value || AppRoutes.searchSources().isEmpty()) return null
        return catalogMatches(query)
    }

    // spotify, apple music and other services answer the typing themselves
    private fun serviceMatches(service: ServiceIntegrationModule, query: String): Flow<SearchSuggestionViewState> = flow {
        delay(180)
        val found = runCatching { service.search(query, limit = 8) }.getOrNull()
        val queries = buildList {
            found?.artists?.take(3)?.forEach { add(it.name) }
            found?.tracks?.take(4)?.forEach { add("${it.title} ${it.artist}".trim()) }
            found?.albums?.take(2)?.forEach { add(it.name) }
        }.distinct().take(6)

        val importSource = when (service.serviceId) {
            ServiceIds.SPOTIFY -> ImportSource.SPOTIFY
            ServiceIds.APPLE_MUSIC -> ImportSource.APPLE_MUSIC
            ServiceIds.NAVIDROME -> ImportSource.NAVIDROME
            else -> ImportSource.OTHER
        }
        val matcher = if (CatalogBackend.isAvailable.value) {
            TrackMatcher(ImportMatches.get(context), importSource)
        } else null
        val matchedItems = try {
            found?.tracks?.take(4)?.map { track ->
                ServiceHomeProvider.toPlayableSongItem(track, service.serviceId, matcher, context.getString(R.string.unknown))
            }.orEmpty().distinctBy { it.id }
        } finally {
            matcher?.flush()
        }
        emit(SearchSuggestionViewState(suggestions = queries, items = matchedItems))
    }

    private fun catalogMatches(query: String): Flow<SearchSuggestionViewState> = flow {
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

        fun preview(extraSongs: List<SongItem>, homeSongs: List<SongItem>) = catalogPreview(
            rawItems, extraSongs, homeSongs, hideExplicit, hideVideoSongs, parsedUrl != null,
        ).copy(suggestions = result?.queries.orEmpty())

        // the live suggestions often carry fewer songs than the top matches show, so a real song search fills the rest
        val needsSongs = parsedUrl == null && rawItems.count { it is SongItem } < TopMatchCount
        val extraSongs = if (needsSongs) {
            // what's here already doesn't wait for that second search
            emit(preview(emptyList(), emptyList()).copy(isLoading = true))
            CatalogBackend.search(query, SearchFilter.FILTER_SONG).getOrNull()?.items
                ?.filterIsInstance<SongItem>()
                ?.filterExplicit(hideExplicit)
                ?.filterVideoSongs(hideVideoSongs)
                ?.take(6)
                .orEmpty()
        } else {
            emptyList()
        }
        emit(preview(extraSongs, UserRecommendationsCache.songs.value))
    }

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
    /** the phone's own matches while a source is asked too; with nothing online they're in [items] */
    val libraryItems: List<CatalogItem> = emptyList(),
    val isFromLink: Boolean = false,
    val isLoading: Boolean = false,
    val forQuery: String = "",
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
private const val EmptyRecommendations = 5
