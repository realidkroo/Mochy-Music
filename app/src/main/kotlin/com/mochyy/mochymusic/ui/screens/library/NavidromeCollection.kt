package com.mochyy.mochymusic.ui.screens.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.detail.PlaylistDetailScaffold
import com.mochyy.mochymusic.ui.component.detail.playlistCompactHeaderHeight
import com.mochyy.mochymusic.ui.component.detail.playlistCompactHeaderTop
import com.mochyy.mochymusic.ui.screens.navidrome.NavidromeSongCollection
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import com.mochyy.mochymusic.ui.screens.search.SearchField
import com.mochyy.mochymusic.ui.screens.search.SearchHorizontalPadding
import com.mochyy.mochymusic.viewmodels.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun NavidromeCollection(
    section: NavidromeSection,
    vm: NavidromeViewModel,
    nav: NavController,
    back: () -> Unit,
    onCreate: () -> Unit,
    progress: LazyListScope.() -> Unit,
) {
    val star by vm.starred.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val albums by vm.albumPages.state.collectAsStateWithLifecycle()
    val artists by vm.artists.collectAsStateWithLifecycle()
    val genres by vm.genres.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    var sort by rememberSaveable { mutableStateOf(NavidromeAlbumSort.Alphabetical) }
    val serverAlbums = section in listOf(NavidromeSection.Albums, NavidromeSection.Newest, NavidromeSection.Recent)
    val round = section == NavidromeSection.Artists || section == NavidromeSection.StarArtists
    LaunchedEffect(section) {
        when (section) {
            NavidromeSection.Songs -> vm.songPages.start()
            NavidromeSection.Artists -> vm.loadArtists()
            NavidromeSection.Playlists -> vm.loadPlaylists(true)
            NavidromeSection.Recent -> vm.selectAlbumSort(NavidromeAlbumSort.Recent)
            NavidromeSection.Newest -> vm.selectAlbumSort(NavidromeAlbumSort.Newest)
            NavidromeSection.Albums -> vm.selectAlbumSort(sort)
            NavidromeSection.Starred, NavidromeSection.StarAlbums, NavidromeSection.StarArtists -> vm.loadStarred()
            else -> Unit
        }
    }
    if (section == NavidromeSection.Songs || section == NavidromeSection.Starred) {
        val page by vm.songPages.state.collectAsStateWithLifecycle()
        val stars = section == NavidromeSection.Starred
        NavidromeSongCollection(
            title = section.label, vm = vm, back = back, nav = nav,
            songs = if (stars) star?.songs else page.items,
            page = if (stars) null else page,
            more = vm.songPages::next, progress = progress,
            retry = if (stars && error != null) ({ vm.loadStarred(true) }) else null,
            onStar = vm::songStarChanged,
        )
        return
    }

    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var grid by rememberSaveable { mutableStateOf(serverAlbums || section == NavidromeSection.StarAlbums) }
    var sorting by remember { mutableStateOf(false) }
    val q = query.text.trim()
    // Keep filtering across page boundaries, even when the first page doesn't contain a match.
    LaunchedEffect(q, albums) {
        if (serverAlbums && q.isNotEmpty() && albums.more && !albums.failed) vm.albumPages.next()
    }
    val entries by produceState<List<CollectionEntry>?>(null, albums.items, artists, playlists, star, genres, q) {
        value = withContext(Dispatchers.Default) {
            val rows = when (section) {
                NavidromeSection.Artists, NavidromeSection.StarArtists -> {
                    val source = if (section == NavidromeSection.Artists) artists else star?.artists
                    source?.map { CollectionEntry(it.id, it.name, "${it.albumCount} albums", it.coverArtUrl) }
                }
                NavidromeSection.Genres -> genres?.map { CollectionEntry(it.name, it.name, "${it.songCount} songs · ${it.albumCount} albums", null) }
                NavidromeSection.Playlists -> playlists?.map { CollectionEntry(it.id, it.name, "${it.songCount} songs", it.coverArtUrl) }
                else -> {
                    val source = if (section == NavidromeSection.StarAlbums) star?.albums else albums.items
                    source?.map { CollectionEntry(it.id, it.name, listOfNotNull(it.artist, it.year).joinToString(" · "), it.coverArtUrl) }
                }
            }
            rows?.filter { q.isBlank() || it.title.contains(q, true) || it.subtitle?.contains(q, true) == true }
                ?.let { if (round) sortForLibraryIndex(it) { entry -> entry.title } else it }
        }
    }
    val rows = entries.orEmpty()
    fun open(item: CollectionEntry) {
        nav.navigate(when (section) {
            NavidromeSection.Genres -> navidromeGenreRoute(item.id)
            NavidromeSection.Playlists -> navidromePlaylistRoute(item.id)
            NavidromeSection.Artists, NavidromeSection.StarArtists -> navidromeArtistRoute(item.id)
            else -> navidromeAlbumRoute(item.id)
        })
    }
    val letters by produceState<Map<IndexSection, Int>>(emptyMap(), rows, grid) {
        value = if (round) withContext(Dispatchers.Default) { letterOffsets(rows, grid) { it.title } } else emptyMap()
    }
    NavCollectionFrame(rows.firstOrNull()?.thumbnailUrl, back, letters) {
        item("collection_header") {
            Column(Modifier.padding(top = playlistCompactHeaderTop(), bottom = 14.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = SearchHorizontalPadding), verticalAlignment = Alignment.CenterVertically) {
                    Text(section.label, Modifier.weight(1f), color = SearchColors.Primary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    if (section != NavidromeSection.Genres) ViewSwitch(grid) { grid = it }
                }
                Row(Modifier.padding(horizontal = SearchHorizontalPadding), verticalAlignment = Alignment.CenterVertically) {
                    Text("${rows.size}${if (serverAlbums && albums.more) "+" else ""} results", color = SearchColors.Secondary, fontSize = 13.sp)
                    Spacer(Modifier.weight(1f))
                    if (section == NavidromeSection.Playlists) TextButton(onClick = onCreate) { Text("+ New playlist") }
                    if (section == NavidromeSection.Albums) Box {
                        TextButton(onClick = { sorting = true }) { Text(sort.label); Icon(painterResource(R.drawable.sort_lines), "Sort") }
                        DropdownMenu(expanded = sorting, onDismissRequest = { sorting = false }) {
                            NavidromeAlbumSort.entries.forEach { option ->
                                DropdownMenuItem(text = { Text(option.label) }, onClick = { sorting = false; sort = option; vm.selectAlbumSort(option) })
                            }
                        }
                    }
                }
                SearchField(query, { query = it }, {}, if (serverAlbums || section == NavidromeSection.StarAlbums)
                    "Search albums or filter by artist" else "Search ${section.label.lowercase()}",
                    Modifier.fillMaxWidth().padding(horizontal = SearchHorizontalPadding, vertical = 8.dp))
            }
        }
        if (entries == null) {
            item { if (error != null && section in listOf(NavidromeSection.StarArtists, NavidromeSection.StarAlbums))
                LibraryManagePill("Couldn’t load · Retry", { vm.loadStarred(true) }) else NavLoading() }
        } else if (rows.isEmpty() && (!serverAlbums || !albums.more)) {
            item { LibraryEmptyState(text = if (q.isEmpty()) "No ${section.label.lowercase()} yet" else "No matches") }
        }
        if (grid) {
            items((rows.size + 2) / 3) { index ->
                Row(Modifier.fillMaxWidth().padding(horizontal = SearchHorizontalPadding, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(3) { column ->
                        val entry = rows.getOrNull(index * 3 + column)
                        if (entry == null) Spacer(Modifier.weight(1f))
                        else CollectionTile(entry, round, { open(entry) }, { open(entry) }, Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(rows, key = { it.id }) { row ->
                LibraryListRow(row.title, row.subtitle, row.thumbnailUrl, { open(row) }, { open(row) }, round = round)
            }
        }
        if (serverAlbums && albums.more) item("next_page") { NextPage(albums, vm.albumPages::next) }
    }
}

@Composable
internal fun NextPage(page: NavidromePage<*>, next: () -> Unit) {
    if (page.failed) LibraryManagePill("Couldn’t load · Retry", next)
    else {
        LaunchedEffect(page.items.size) { next() }
        NavLoading()
    }
}

internal fun <T> letterOffsets(rows: List<T>, grid: Boolean, title: (T) -> String): Map<IndexSection, Int> =
    buildMap {
        rows.forEachIndexed { index, item ->
            val section = indexSectionOf(title(item))
            if (section !in this) put(section, if (grid) index / 3 else index)
        }
    }

@Composable
internal fun NavCollectionFrame(
    cover: String?,
    back: () -> Unit,
    letters: Map<IndexSection, Int>,
    extraHeaders: Int = 0,
    content: LazyListScope.() -> Unit,
) {
    val list = rememberLazyListState()
    val glide = rememberIndexGlide(list, landing = indexLandingUnderBar())
    PlaylistDetailScaffold(
        sharedElementKey = null, coverUrl = cover, lazyListState = list,
        onBackClick = back, onBackLongClick = back,
        contentPadding = LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom).union(WindowInsets.ime).asPaddingValues(),
        showCover = false, roundCapsule = true, headerHeight = playlistCompactHeaderHeight(),
        overlay = {
            if (letters.size > 1) LibraryIndexRail(letters.keys.toList(), { key ->
                letters.entries.firstOrNull { it.key.key == key }?.let { glide.glideTo(it.value + 1 + extraHeaders) }
            }, Modifier.fillMaxSize())
        },
        content = content,
    )
}
