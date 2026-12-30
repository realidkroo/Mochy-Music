package com.mochyy.mochymusic.ui.menu

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.navidrome.NavidromeModule
import com.mochyy.mochymusic.module.navidrome.NavidromeSong
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.screens.navidrome.showNavidromeSong
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import com.mochyy.mochymusic.ui.screens.search.SearchHorizontalPadding
import com.mochyy.mochymusic.viewmodels.NavidromeViewModel
import kotlinx.coroutines.launch

/** Selection for short lists such as search results, album tracks and artist top songs. */
internal class TrackSelection(
    val selected: Set<String>?,
    val toggle: (String) -> Unit,
    val open: (String) -> Unit,
    val all: () -> Unit,
    val done: () -> Unit,
    val actions: () -> Unit,
    val count: Int,
)

@Composable
internal fun rememberTrackSelection(
    nav: NavController,
    vm: NavidromeViewModel,
    ids: List<String>,
    remote: List<NavidromeSong>,
    key: Any?,
): TrackSelection {
    val menu = LocalMenuState.current
    val db = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val account = vm.accountVersion.collectAsState().value
    val ordered = remember(ids) { ids.distinct() }
    val records = remember(remote) { remote.associateBy { NavidromeModule.songMediaId(it.id) } }
    var picks by remember(key, account) { mutableStateOf<Set<String>?>(null) }
    val selected = remember(picks, ordered) { picks?.intersect(ordered.toSet()) }
    val done = { picks = null }
    BackHandler(selected != null, onBack = done)
    val toggle: (String) -> Unit = { id ->
        val current = picks.orEmpty()
        picks = if (id in current) current - id else current + id
    }
    val starOverrides = remember(key, account) { mutableStateMapOf<String, Boolean>() }
    return TrackSelection(
        selected, toggle,
        open = { id ->
            val track = records[id]
            if (track != null) {
                val current = track.copy(starred = starOverrides[id] ?: track.starred)
                menu.showNavidromeSong(current, vm, nav, { toggle(id) }) { next ->
                    scope.launch {
                        if (vm.toggleSongStarred(current, next)) {
                            starOverrides[id] = next
                            vm.songStarChanged(current, next)
                        } else TopToaster.error("Couldn’t update star")
                    }
                }
            } else scope.launch {
                val song = db.getSongById(id)
                if (song == null) TopToaster.error("Song unavailable")
                else menu.show { SongMenu(song, navController = nav, onDismiss = menu::dismiss, onSelect = { toggle(id) }) }
            }
        },
        all = { picks = if (selected?.size == ordered.size) emptySet() else ordered.toSet() },
        done = done,
        actions = {
            val targets = ordered.filter { it in selected.orEmpty() }
            scope.launch {
                val serverSongs = targets.mapNotNull(records::get)
                if (serverSongs.isNotEmpty()) vm.playlistSongIds(serverSongs)
                val found = targets.chunked(500).flatMap { db.getSongsByIds(it) }.associateBy { it.id }
                if (account == vm.accountVersion.value && targets.isNotEmpty() && targets.all(found::containsKey)) {
                    menu.show { SelectionSongMenu(targets.map(found::getValue), menu::dismiss, done) }
                } else TopToaster.error("Couldn’t find all selected songs")
            }
        },
        count = ordered.size,
    )
}

@Composable
internal fun TrackSelectionBar(selection: TrackSelection) {
    val selected = selection.selected ?: return
    Row(Modifier.fillMaxWidth().padding(horizontal = SearchHorizontalPadding), verticalAlignment = Alignment.CenterVertically) {
        Text("${selected.size} selected", color = SearchColors.Primary, modifier = Modifier.weight(1f))
        TextButton(selection.all) { Text(if (selected.size == selection.count) "Clear" else "Select all") }
        IconButton(selection.actions, enabled = selected.isNotEmpty()) {
            Icon(painterResource(R.drawable.more_vert), stringResource(R.string.more_label), tint = SearchColors.Primary)
        }
        IconButton(selection.done) { Icon(painterResource(R.drawable.close), "Done", tint = SearchColors.Primary) }
    }
}

@Composable
internal fun TrackMenuButton(open: () -> Unit) {
    IconButton(open, modifier = Modifier.size(40.dp)) {
        Icon(painterResource(R.drawable.more_vert), stringResource(R.string.more_label), Modifier.size(20.dp), tint = SearchColors.Secondary)
    }
}
