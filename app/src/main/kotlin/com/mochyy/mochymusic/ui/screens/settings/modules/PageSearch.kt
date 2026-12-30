// what a page's search is up to: the words, where they're looked for and what came back, kept with the page so the field can float over its results

package com.mochyy.mochymusic.ui.screens.settings.modules

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.constants.PauseSearchHistoryKey
import com.mochyy.mochymusic.db.entities.LocalItem
import com.mochyy.mochymusic.db.entities.SearchHistory
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.SearchFilter
import com.mochyy.mochymusic.module.catalog.SearchSummaryPage
import com.mochyy.mochymusic.modules.skin.PageBlock
import com.mochyy.mochymusic.utils.RecentFinds
import com.mochyy.mochymusic.utils.asFind
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import com.mochyy.mochymusic.viewmodels.OnlineSearchSuggestionViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

internal enum class SearchSource(@StringRes val label: Int, val key: String) {
    Online(R.string.page_search_online, "online"),
    Library(R.string.page_search_library, "library"),
}

internal enum class SearchTab(@StringRes val label: Int, val filter: SearchFilter?) {
    All(R.string.filter_all, null),
    Songs(R.string.songs, SearchFilter.FILTER_SONG),
    Videos(R.string.page_search_videos, SearchFilter.FILTER_VIDEO),
    Albums(R.string.albums, SearchFilter.FILTER_ALBUM),
    Artists(R.string.artists, SearchFilter.FILTER_ARTIST),
    Playlists(R.string.playlists, SearchFilter.FILTER_COMMUNITY_PLAYLIST),
}

@Stable
internal class PageSearch(open: Boolean, query: String, submitted: String, source: SearchSource, tab: SearchTab) {
    /** the field is up at the top with the page's title folded away */
    var open by mutableStateOf(open)
    var query by mutableStateOf(query)
    var submitted by mutableStateOf(submitted)
    var source by mutableStateOf(source)
    var tab by mutableStateOf(tab)

    var summary by mutableStateOf<SearchSummaryPage?>(null)
    var items by mutableStateOf<List<CatalogItem>>(emptyList())
    var more by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)

    val showsResults: Boolean get() = submitted.isNotBlank() && submitted.equals(query.trim(), ignoreCase = true)

    fun submit(words: String = query) {
        if (words.isBlank()) return
        query = words
        submitted = words.trim()
    }

    fun wipe() {
        query = ""
        submitted = ""
    }

    fun forgetResults() {
        submitted = ""
        summary = null
        items = emptyList()
        more = null
    }

    companion object {
        val Saver = listSaver<PageSearch, Any>(
            save = { listOf(it.open, it.query, it.submitted, it.source.name, it.tab.name) },
            restore = { PageSearch(it[0] as Boolean, it[1] as String, it[2] as String, SearchSource.valueOf(it[3] as String), SearchTab.valueOf(it[4] as String)) },
        )
    }
}

@Composable
internal fun rememberPageSearch(subject: PageSubject): PageSearch {
    val words = remember(subject.args) { subject.args["query"]?.let { runCatching { Uri.decode(it) }.getOrDefault(it) }.orEmpty() }
    return rememberSaveable(words, saver = PageSearch.Saver) { PageSearch(words.isNotBlank(), words, words, SearchSource.Online, SearchTab.All) }
}

/** one thing in the list under the field */
internal sealed interface SearchPart {
    val key: String

    data class Heading(val title: String, val clears: Boolean = false, override val key: String) : SearchPart
    data class Find(val item: CatalogItem, val local: LocalItem? = null, val best: Boolean = false, override val key: String) : SearchPart
    data class Words(val text: String, val kept: SearchHistory?, override val key: String) : SearchPart
    data class Note(@StringRes val text: Int, val about: String? = null, override val key: String = "note") : SearchPart
    data object Tabs : SearchPart { override val key = "tabs" }
    data object Loading : SearchPart { override val key = "loading" }
    data object More : SearchPart { override val key = "more" }
    data object Browse : SearchPart { override val key = "browse" }
}

/** looks things up as the words change and lays out what to show, in the order it stands on the page */
@Composable
internal fun rememberSearchParts(block: PageBlock.SearchLive, search: PageSearch): List<SearchPart> {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val suggestions: OnlineSearchSuggestionViewModel = hiltViewModel()
    val suggested by suggestions.viewState.collectAsState()

    LaunchedEffect(search.query) {
        suggestions.query.value = search.query
        if (search.query.isBlank()) search.forgetResults()
    }
    LaunchedEffect(search.submitted, search.tab, search.source) {
        val words = search.submitted.trim()
        if (words.isEmpty() || search.source != SearchSource.Online) return@LaunchedEffect
        search.loading = true
        withContext(Dispatchers.IO) {
            if (context.dataStore.get(PauseSearchHistoryKey, false) != true) runCatching { database.insert(SearchHistory(query = words)) }
            val filter = search.tab.filter
            if (filter == null) {
                search.summary = CatalogBackend.searchSummary(words).getOrNull()
                search.items = emptyList()
                search.more = null
            } else {
                val found = CatalogBackend.search(words, filter).getOrNull()
                search.items = found?.items.orEmpty()
                search.more = found?.continuation
            }
        }
        search.loading = false
    }

    val finds by remember(block.finds) { if (block.finds) RecentFinds.flow(context) else flowOf(emptyList()) }.collectAsState(emptyList())
    val history by remember(database, search.query, block.finds) {
        if (block.finds) flowOf(emptyList()) else database.searchHistory(search.query)
    }.collectAsState(emptyList())
    val shelf by remember(database, search.query, search.source) {
        if (search.source != SearchSource.Library || search.query.isBlank()) flowOf(LibraryMatches())
        else combine(database.searchSongs(search.query, 40), database.searchAlbums(search.query, 16), database.searchArtists(search.query, 16), database.searchPlaylists(search.query, 16), ::LibraryMatches).flowOn(Dispatchers.Default)
    }.collectAsState(LibraryMatches())

    val songs = context.getString(R.string.songs)
    val albums = context.getString(R.string.albums)
    val artists = context.getString(R.string.artists)
    val playlists = context.getString(R.string.playlists)
    val recent = pageLabel(block.labels, "recent", R.string.page_search_recent)
    val landing = !block.rises || search.open

    return buildList {
        when {
            search.source == SearchSource.Library && search.query.isNotBlank() -> {
                if (shelf.isEmpty) add(SearchPart.Note(R.string.page_search_no_library_matches))
                shelfOf(songs, shelf.songs)
                shelfOf(albums, shelf.albums)
                shelfOf(artists, shelf.artists)
                shelfOf(playlists, shelf.playlists)
            }
            search.source == SearchSource.Library && !block.finds -> add(SearchPart.Note(R.string.page_search_library_hint))
            search.showsResults -> results(block, search)
            search.query.isNotBlank() -> {
                suggested.suggestions.distinct().take(4).forEach { add(SearchPart.Words(it, null, "s:$it")) }
                (suggested.topMatches + suggested.items).distinctBy { it.id }.take(10).forEach { add(SearchPart.Find(it, key = "m:${it.id}")) }
            }
            else -> {
                if (landing && block.showHistory) {
                    if (finds.isNotEmpty() || history.isNotEmpty()) add(SearchPart.Heading(recent, clears = true, key = "recent"))
                    finds.forEach { add(SearchPart.Find(it, key = "r:${it.id}")) }
                    history.take(15).forEach { add(SearchPart.Words(it.query, it, "h:${it.id}")) }
                }
                if (block.browse != null && !(block.rises && search.open)) add(SearchPart.Browse)
            }
        }
    }
}

private class LibraryMatches(
    val songs: List<LocalItem> = emptyList(),
    val albums: List<LocalItem> = emptyList(),
    val artists: List<LocalItem> = emptyList(),
    val playlists: List<LocalItem> = emptyList(),
) {
    val isEmpty get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()
}

private fun MutableList<SearchPart>.shelfOf(title: String, items: List<LocalItem>) {
    if (items.isEmpty()) return
    add(SearchPart.Heading(title, key = "t:$title"))
    items.forEach { local -> local.asFind()?.let { add(SearchPart.Find(it, local, key = "l:$title:${it.id}")) } }
}

private fun MutableList<SearchPart>.results(block: PageBlock.SearchLive, search: PageSearch) {
    if (block.showFilters) add(SearchPart.Tabs)
    if (search.loading) {
        add(SearchPart.Loading)
        return
    }
    if (search.tab != SearchTab.All) {
        if (search.items.isEmpty()) add(SearchPart.Note(R.string.page_search_nothing_here))
        search.items.distinctBy { it.id }.forEach { add(SearchPart.Find(it, key = "f:${it.id}")) }
        if (!search.more.isNullOrBlank()) add(SearchPart.More)
        return
    }
    val found = search.summary?.summaries.orEmpty()
    val best = found.firstOrNull()?.items?.firstOrNull()
    if (found.isEmpty()) add(SearchPart.Note(R.string.page_search_no_results, search.submitted))
    if (best != null) add(SearchPart.Find(best, best = true, key = "best"))
    found.forEachIndexed { place, shelf ->
        val items = (if (place == 0 && best != null) shelf.items.drop(1) else shelf.items).distinctBy { it.id }
        if (items.isEmpty()) return@forEachIndexed
        add(SearchPart.Heading(shelf.title, key = "t:$place"))
        items.forEach { add(SearchPart.Find(it, key = "$place:${it.id}")) }
    }
}
