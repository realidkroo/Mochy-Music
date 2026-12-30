package com.mochyy.mochymusic.ui.screens.navidrome

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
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
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.navidrome.NavidromeModule
import com.mochyy.mochymusic.module.navidrome.NavidromeSong
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.component.detail.CircleAction
import com.mochyy.mochymusic.ui.component.detail.PlayPill
import com.mochyy.mochymusic.ui.component.detail.playlistCompactHeaderTop
import com.mochyy.mochymusic.ui.menu.AddToPlaylistDialog
import com.mochyy.mochymusic.ui.screens.library.*
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import com.mochyy.mochymusic.ui.screens.search.SearchField
import com.mochyy.mochymusic.ui.screens.search.SearchHorizontalPadding
import com.mochyy.mochymusic.viewmodels.NavidromePage
import com.mochyy.mochymusic.viewmodels.NavidromeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Results(
    val list: List<NavidromeSong>,
    val seconds: Int,
    val letters: Map<IndexSection, Int>,
    val hasDates: Boolean,
)

@Composable
internal fun NavidromeSongCollection(
    title: String,
    vm: NavidromeViewModel,
    songs: List<NavidromeSong>?,
    back: () -> Unit,
    nav: androidx.navigation.NavController,
    onStar: (NavidromeSong, Boolean) -> Unit,
    page: NavidromePage<NavidromeSong>? = null,
    more: () -> Unit = {},
    retry: (() -> Unit)? = null,
    progress: (LazyListScope.() -> Unit)? = null,
    onRemove: ((NavidromeSong) -> Unit)? = null,
    extra: (@Composable () -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val player = LocalPlayerConnection.current
    val menu = com.mochyy.mochymusic.ui.component.LocalMenuState.current
    val playing = player?.mediaMetadata?.collectAsStateWithLifecycle()
    val local by vm.localFileSongIds.collectAsStateWithLifecycle()
    val downloaded by vm.downloadedIds.collectAsStateWithLifecycle()
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var filters by rememberSaveable { mutableStateOf(SongFilters()) }
    var order by rememberSaveable { mutableStateOf(SongOrder.Original) }
    var descending by rememberSaveable { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var filterSheet by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var addList by remember { mutableStateOf<List<NavidromeSong>?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var downloadList by remember { mutableStateOf<List<NavidromeSong>?>(null) }
    var selection by remember(query.text, filters, order, descending) { mutableStateOf<Set<String>?>(null) }
    val q = query.text.trim()
    val filtered = filters != SongFilters()
    val deviceFilter = Facet.Availability in filters.choices
    val indexing = page?.more == true && (filterSheet || filtered || q.isNotEmpty() || order != SongOrder.Original || descending)
    LaunchedEffect(indexing, page, q) {
        if (indexing && !page.failed && !page.loading) {
            // Avoid starting a full catalog scan for a transient keystroke.
            if (q.isNotEmpty()) kotlinx.coroutines.delay(180)
            more()
        }
    }

    val results by key(q, filters, order, descending, grid) {
        produceState<Results?>(null, songs, if (deviceFilter) local else null, if (deviceFilter) downloaded else null) {
            val source = songs ?: return@produceState
            value = withContext(Dispatchers.Default) {
                val matches = browseSongs(source, q, filters, order, descending, local, downloaded)
                val letters = when (order) {
                    SongOrder.Title -> letterOffsets(matches, grid) { it.title }
                    SongOrder.Artist -> letterOffsets(matches, grid) { it.artist }
                    else -> emptyMap()
                }
                Results(matches, matches.sumOf { it.durationSec }, letters, source.any { it.starredAt != null })
            }
        }
    }
    val rows = results?.list.orEmpty()
    val selected = selection
    val targets = remember(rows, selected) { if (selected == null) rows else rows.filter { it.id in selected } }
    val exit = { if (selection != null) selection = null else back() }
    val letters = if (grid && selected != null) emptyMap() else results?.letters.orEmpty()
    BackHandler(selection != null) { selection = null }
    fun toggle(song: NavidromeSong) {
        val ids = selection.orEmpty()
        selection = if (song.id in ids) ids - song.id else ids + song.id
    }
    fun star(song: NavidromeSong, next: Boolean) {
        scope.launch {
            if (vm.toggleSongStarred(song, next)) onStar(song, next) else TopToaster.error("Couldn’t update star")
        }
    }
    if (filterSheet) NavidromeFilterSheet(songs.orEmpty(), filters, page?.more == true && !page.failed, { filterSheet = false }) {
        filters = it
        filterSheet = false
    }
    AddToPlaylistDialog(
        isVisible = showAdd,
        onGetSong = { vm.playlistSongIds(addList.orEmpty()) },
        onDismiss = { showAdd = false },
    )
    downloadList?.let { batch ->
        AlertDialog(onDismissRequest = { downloadList = null }, title = { Text("Download ${batch.size} songs?") },
            text = { Text("Songs already on this device or queued will be skipped.") },
            confirmButton = { TextButton(onClick = {
                downloadList = null
                vm.downloadSongs(batch) { TopToaster.show(it) }
            }) { Text("Download") } },
            dismissButton = { TextButton({ downloadList = null }) { Text("Cancel") } })
    }
    NavCollectionFrame(songs?.firstOrNull()?.coverArtUrl, exit, letters, if (progress == null) 0 else 1) {
        item("song_header") {
            Column(Modifier.padding(top = playlistCompactHeaderTop(), bottom = 10.dp).padding(horizontal = SearchHorizontalPadding)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), color = SearchColors.Primary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    ViewSwitch(grid) { grid = it }
                }
                val stats = when {
                    selected != null -> "${targets.size} of ${rows.size} selected"
                    page?.failed == true -> "${rows.size} songs · Couldn’t load more"
                    indexing -> "${rows.size} matches · ${songs.orEmpty().size} checked"
                    page?.more == true -> "${rows.size} songs loaded"
                    else -> "${rows.size} songs · ${listeningTime(results?.seconds ?: 0)}"
                }
                Text(stats, color = SearchColors.Secondary, fontSize = 13.sp)
                extra?.invoke()
                SearchField(query, { query = it }, {}, "Search ${title.lowercase()}", Modifier.fillMaxWidth().padding(vertical = 10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { filterSheet = true }) {
                        Icon(painterResource(R.drawable.tune), null, Modifier.size(18.dp))
                        Text(" Filters")
                    }
                    Box {
                        TextButton(onClick = { sortMenu = true }) {
                            Icon(painterResource(R.drawable.sort_lines), null, Modifier.size(18.dp))
                            Text(if (order == SongOrder.Original) " Sort" else " ${order.label} ${if (descending) "↓" else "↑"}")
                        }
                        DropdownMenu(sortMenu, { sortMenu = false }) {
                            SongOrder.entries.filter { it != SongOrder.Starred || results?.hasDates == true }.forEach { option ->
                                DropdownMenuItem(text = { Text(option.label) }, onClick = {
                                    order = option
                                    descending = option in listOf(SongOrder.Starred, SongOrder.Plays, SongOrder.Year)
                                    sortMenu = false
                                }, trailingIcon = { if (option == order) Icon(painterResource(R.drawable.check), null) })
                            }
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text(if (descending) "↑ Ascending" else "↓ Descending") },
                                onClick = { descending = !descending; sortMenu = false })
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { selection = if (selected == null) emptySet() else null }) {
                        Text(if (selected == null) "Select" else "Done")
                    }
                }
                if (filtered) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { filters = SongFilters() }) { Text("Clear all") }
                    Facet.entries.forEach { facet ->
                        val label = filters.summary(facet)
                        if (label.isNotEmpty()) InputChip(selected = true, onClick = { filters = filters.clear(facet) },
                            label = { Text(label, maxLines = 1) }, trailingIcon = { Icon(painterResource(R.drawable.close), "Remove ${facet.label}", Modifier.size(16.dp)) })
                    }
                }
                if (selected != null && !indexing) TextButton(onClick = {
                    selection = if (targets.size == rows.size) emptySet() else rows.mapTo(mutableSetOf()) { it.id }
                }) { Text(if (targets.size == rows.size) "Clear selection" else "Select all ${rows.size}") }
                if (targets.isNotEmpty() && !indexing) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        PlayPill(false) { vm.playSongs(player, title, targets) }
                        CircleAction(R.drawable.shuffle, "Shuffle", { vm.playSongs(player, title, targets, shuffle = true) })
                        Spacer(Modifier.weight(1f))
                        if (selected != null) {
                            CircleAction(R.drawable.playlist_play, "Play next", { vm.queueSongs(player, targets, true); selection = null })
                            CircleAction(R.drawable.queue_music, "Add to queue", { vm.queueSongs(player, targets, false); selection = null })
                        }
                        CircleAction(R.drawable.playlist_add, "Add to playlist", { addList = targets; showAdd = true })
                        CircleAction(R.drawable.download, "Download", { downloadList = targets })
                    }
                }
                if (indexing && page.failed) LibraryManagePill("Retry", more)
                else if (indexing) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (retry != null) LibraryManagePill("Couldn’t refresh · Retry", retry)
            }
        }
        progress?.invoke(this)
        when {
            results == null && retry == null -> item { NavLoading() }
            rows.isEmpty() && page?.more != true && retry == null -> item {
                LibraryEmptyState(text = if (filtered || q.isNotEmpty()) "No matching songs" else "No songs yet")
            }
            grid && selected == null -> items((rows.size + 2) / 3) { i ->
                Row(Modifier.fillMaxWidth().padding(horizontal = SearchHorizontalPadding, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(3) { column ->
                        val index = i * 3 + column
                        val song = rows.getOrNull(index)
                        if (song == null) Spacer(Modifier.weight(1f)) else {
                            val mid = NavidromeModule.songMediaId(song.id)
                            val status = when (mid) { in local -> "Local"; in downloaded -> "Downloaded"; else -> "Stream" }
                            CollectionTile(CollectionEntry(song.id, song.title, "$status · ${song.artist}", song.coverArtUrl),
                                false, { vm.playSongs(player, title, rows, index) }, {
                                    menu.showNavidromeSong(song, vm, nav, { toggle(song) },
                                        onRemove?.let { remove -> { remove(song) } }) { star(song, it) }
                                }, Modifier.weight(1f))
                        }
                    }
                }
            }
            else -> itemsIndexed(rows, key = { i, s -> "${s.id}_$i" }) { index, song ->
                val mid = NavidromeModule.songMediaId(song.id)
                NavidromeSongRow(song, null, playing?.value?.id == mid, mid in local,
                    vm = vm, nav = nav,
                    onClick = { vm.playSongs(player, title, rows, index) },
                    onSelect = { toggle(song) }, selected = selected?.contains(song.id),
                    onToggleStar = { next -> star(song, next) },
                    onRemove = onRemove?.let { remove -> { remove(song) } },
                )
            }
        }
        if (page?.more == true) item("next") { NextPage(page, more) }
    }
}
