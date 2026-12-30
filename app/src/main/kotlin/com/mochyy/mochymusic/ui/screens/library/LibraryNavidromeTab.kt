package com.mochyy.mochymusic.ui.screens.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.navidrome.*
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.menu.TrackSelectionBar
import com.mochyy.mochymusic.ui.menu.rememberTrackSelection
import com.mochyy.mochymusic.ui.component.LikedCover
import com.mochyy.mochymusic.ui.screens.navidrome.NavidromeSongRow
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import com.mochyy.mochymusic.ui.screens.search.SearchHorizontalPadding
import com.mochyy.mochymusic.viewmodels.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class NavidromeSection(val label: String) {
    Home("Navidrome"), Songs("Songs"), Albums("Albums"), Artists("Artists"), Playlists("Playlists"),
    Starred("Starred Songs"), StarAlbums("Starred Albums"), StarArtists("Starred Artists"),
    Genres("Genres"), Newest("Recently Added"), Recent("Recently Played"),
}

@Composable
internal fun navidromeOverview(
    vm: NavidromeViewModel,
    nav: NavController,
    query: String,
    account: Int,
    onOpen: (NavidromeSection) -> Unit,
    onDownloads: () -> Unit,
): LazyListScope.() -> Unit {
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val sync by vm.localSyncState.collectAsStateWithLifecycle()
    val starred by vm.starred.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val newest by vm.newest.collectAsStateWithLifecycle()
    val artists by vm.artists.collectAsStateWithLifecycle()
    val genres by vm.genres.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val songs by vm.songPages.state.collectAsStateWithLifecycle()
    val albums by vm.albumPages.state.collectAsStateWithLifecycle()
    val albumSort by vm.albumSort.collectAsStateWithLifecycle()
    var manage by remember(account) { mutableStateOf(false) }
    if (manage) ManageNavidrome(vm, nav, onDownloads) { manage = false }

    if (query.isNotBlank()) return key(account, query.trim()) {
        navidromeResults(vm, nav, query.trim(), playlists.orEmpty())
    }

    return {
        if (sync.running) item("sync") {
            Column(Modifier.padding(horizontal = SearchHorizontalPadding, vertical = 12.dp)) {
                Text("Syncing local files · ${sync.checked} of ${sync.total}", color = SearchColors.Primary)
                LinearProgressIndicator(progress = { sync.checked.toFloat() / sync.total.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
        item("nav_categories") {
            val art = newest.orEmpty().map { it.coverArtUrl }
            val artistArt = artists?.take(4)?.map { it.coverArtUrl }
                ?: starred?.artists?.take(4)?.map { it.coverArtUrl }.orEmpty()
            val completeAlbums = !albums.more && albumSort in listOf(NavidromeAlbumSort.Newest, NavidromeAlbumSort.Alphabetical)
            LibraryCardGrid(listOf(
                LibraryCardEntry("Songs", songs.items.size.takeUnless { songs.more },
                    starred?.songs?.take(4)?.map { it.coverArtUrl }.orEmpty().ifEmpty { art },
                    { onOpen(NavidromeSection.Songs) }),
                LibraryCardEntry("Playlists", playlists?.size, playlists.orEmpty().take(4).map { it.coverArtUrl },
                    { onOpen(NavidromeSection.Playlists) }),
                LibraryCardEntry("Albums", albums.items.size.takeIf { completeAlbums }, art, { onOpen(NavidromeSection.Albums) }),
                LibraryCardEntry("Artists", artists?.size, artistArt.ifEmpty { recent.orEmpty().take(4).map { it.coverArtUrl } },
                    { onOpen(NavidromeSection.Artists) }, roundCovers = true),
            ))
        }
        item("nav_starred") {
            Column(Modifier.padding(horizontal = SearchHorizontalPadding, vertical = 10.dp)) {
                LibraryWideCard("Starred Songs", starred?.songs?.size,
                    starred?.songs.orEmpty().take(4).map { it.coverArtUrl }, { onOpen(NavidromeSection.Starred) },
                    art = { LikedCover(it) })
                if (error != null) TextButton(onClick = { vm.loadStarred(true) }) { Text("Starred music unavailable · Retry") }
            }
            LibraryCardGrid(listOf(
                LibraryCardEntry("Starred Albums", starred?.albums?.size, starred?.albums.orEmpty().take(4).map { it.coverArtUrl },
                    { onOpen(NavidromeSection.StarAlbums) }),
                LibraryCardEntry("Starred Artists", starred?.artists?.size, starred?.artists.orEmpty().take(4).map { it.coverArtUrl },
                    { onOpen(NavidromeSection.StarArtists) }, roundCovers = true),
            ))
        }
        item("nav_discover") {
            Column(Modifier.padding(horizontal = SearchHorizontalPadding, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LibraryWideCard("Recently Added", null, newest.orEmpty().map { it.coverArtUrl }, { onOpen(NavidromeSection.Newest) })
                LibraryWideCard("Genres", genres?.size, recent.orEmpty().takeLast(3).map { it.coverArtUrl }, { onOpen(NavidromeSection.Genres) })
            }
        }
        if (!recent.isNullOrEmpty()) item("nav_recent") {
            Row(Modifier.fillMaxWidth().clickable { onOpen(NavidromeSection.Recent) }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                LibrarySectionTitle("Recently Played", Modifier.weight(1f))
                Icon(painterResource(R.drawable.ic_chevron_right), "View all", Modifier.padding(end = SearchHorizontalPadding), tint = SearchColors.Secondary)
            }
            LazyRow(contentPadding = PaddingValues(horizontal = SearchHorizontalPadding), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(recent.orEmpty()) { album ->
                    LibraryGridArtwork(album.coverArtUrl, Modifier.size(104.dp).clickable { nav.navigate(navidromeAlbumRoute(album.id)) })
                }
            }
        }
        item("nav_manage") {
            LibraryManagePill("Manage Navidrome", { manage = true }, Modifier.padding(vertical = 18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageNavidrome(vm: NavidromeViewModel, nav: NavController, downloads: () -> Unit, close: () -> Unit) {
    val sync by vm.localSyncState.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = close, containerColor = SearchColors.Tile,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
            LibrarySectionTitle("Manage Navidrome")
            Text("Signed in", color = SearchColors.Secondary, modifier = Modifier.padding(horizontal = SearchHorizontalPadding, vertical = 8.dp))
            @Composable fun action(icon: Int, label: String, enabled: Boolean = true, run: () -> Unit) {
                Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { close(); run() }
                    .padding(horizontal = SearchHorizontalPadding, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(icon), null, Modifier.size(22.dp), tint = SearchColors.Secondary)
                    Text(label, Modifier.padding(start = 16.dp), color = SearchColors.Primary)
                }
            }
            action(R.drawable.refresh, "Refresh library") { vm.refreshAll() }
            action(R.drawable.sync, if (sync.running) "Syncing local files…" else "Sync local files", !sync.running) {
                vm.syncLocalFiles {
                    vm.loadStarred(true)
                    TopToaster.show("Checked ${it.checked} · Linked ${it.matched} · Synced ${it.likesSynced} likes · Removed ${it.duplicateDownloadsRemoved} duplicate downloads")
                }
            }
            action(R.drawable.manage_search, "Scan server") {
                vm.triggerServerScan { TopToaster.show(if (it != null) "Server scan requested" else "Couldn’t start server scan") }
            }
            action(R.drawable.download, "Manage downloads", run = downloads)
            action(R.drawable.settings, "Server & streaming quality") { nav.navigate("integration/${ServiceIds.NAVIDROME}") }
        }
    }
}

@Composable
private fun navidromeResults(
    vm: NavidromeViewModel,
    nav: NavController,
    query: String,
    playlists: List<NavidromePlaylist>,
): LazyListScope.() -> Unit {
    val player = LocalPlayerConnection.current
    val playing = player?.mediaMetadata?.collectAsStateWithLifecycle()
    val local by vm.localFileSongIds.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var results by remember { mutableStateOf<NavidromeSearchResults?>(null) }
    LaunchedEffect(query) {
        delay(350)
        results = withContext(Dispatchers.IO) {
            runCatching { vm.navidromeModule()?.searchLibrary(query, includePlaylists = false) }.getOrNull()
        } ?: NavidromeSearchResults()
    }
    val matches = remember(playlists, query) { playlists.filter { it.name.contains(query, true) } }
    val tracks = results?.songs.orEmpty()
    val selection = rememberTrackSelection(nav, vm, tracks.map { NavidromeModule.songMediaId(it.id) }, tracks, query)
    return results@{
        val data = results
        if (data == null) {
            item { NavLoading() }
            return@results
        }
        if (data.songs.isEmpty() && data.albums.isEmpty() && data.artists.isEmpty() && matches.isEmpty()) {
            item { LibraryEmptyState(text = "No matches on Navidrome") }
        }
        if (data.songs.isNotEmpty()) item { LibraryCapsLabel("Songs"); TrackSelectionBar(selection) }
        itemsIndexed(data.songs) { i, song ->
            val mid = NavidromeModule.songMediaId(song.id)
            NavidromeSongRow(song, null, playing?.value?.id == mid, mid in local,
                onClick = { vm.playSongs(player, query, data.songs, i) },
                vm = vm, nav = nav, onSelect = { selection.toggle(mid) },
                selected = selection.selected?.contains(mid),
                onToggleStar = { next -> scope.launch {
                    if (vm.toggleSongStarred(song, next)) {
                        vm.songStarChanged(song, next)
                        results = results?.let { current -> current.copy(songs = current.songs.map {
                            if (it.id == song.id) it.copy(starred = next) else it
                        }) }
                    }
                } })
        }
        if (data.artists.isNotEmpty()) item { LibraryCapsLabel("Artists") }
        items(data.artists) { artist ->
            val open = { nav.navigate(navidromeArtistRoute(artist.id)) }
            LibraryListRow(artist.name, "${artist.albumCount} albums", artist.coverArtUrl, open, open, round = true)
        }
        if (data.albums.isNotEmpty()) item { LibraryCapsLabel("Albums") }
        items(data.albums) { album ->
            val open = { nav.navigate(navidromeAlbumRoute(album.id)) }
            LibraryListRow(album.name, album.artist, album.coverArtUrl, open, open)
        }
        if (matches.isNotEmpty()) item { LibraryCapsLabel("Playlists") }
        items(matches) { playlist ->
            val open = { nav.navigate(navidromePlaylistRoute(playlist.id)) }
            LibraryListRow(playlist.name, "${playlist.songCount} songs", playlist.coverArtUrl, open, open)
        }
    }
}

@Composable
internal fun NavLoading() {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(24.dp), color = SearchColors.Primary, strokeWidth = 2.dp)
    }
}
