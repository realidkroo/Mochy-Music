package com.mochyy.mochymusic.ui.screens.navidrome

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalDownloadUtil
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.navidrome.NavidromeModule
import com.mochyy.mochymusic.module.navidrome.NavidromeSong
import com.mochyy.mochymusic.ui.component.*
import com.mochyy.mochymusic.ui.menu.*
import com.mochyy.mochymusic.viewmodels.NavidromeViewModel
import com.mochyy.mochymusic.viewmodels.navidromeAlbumRoute
import com.mochyy.mochymusic.viewmodels.navidromeArtistRoute

/** Keep the full server record, even for search hits that have never been played on this phone. */
internal fun PopupSheetState.showNavidromeSong(
    song: NavidromeSong,
    vm: NavidromeViewModel,
    nav: NavController,
    onSelect: () -> Unit,
    onRemove: (() -> Unit)? = null,
    onToggleStar: (Boolean) -> Unit,
) {
    val version = vm.accountVersion.value
    show {
        val account by vm.accountVersion.collectAsStateWithLifecycle()
        if (version != account) {
            LaunchedEffect(Unit) { dismiss() }
            return@show
        }
        val context = LocalContext.current
        val player = LocalPlayerConnection.current
        val id = NavidromeModule.songMediaId(song.id)
        val local by vm.localFileSongIds.collectAsStateWithLifecycle()
        val state = LocalDownloadUtil.current.downloadStates[id]
        var adding by remember { mutableStateOf(false) }
        var details by remember { mutableStateOf(false) }
        var confirmRemove by remember { mutableStateOf(false) }
        val tracks = listOf(song)
        val metadata = listOfNotNull(
            song.artist, song.suffix?.uppercase(),
            song.durationSec.takeIf { it > 0 }?.let { "%d:%02d".format(it / 60, it % 60) },
        ).joinToString(" · ")
        SheetHeader(song.coverArtUrl, song.title, metadata)
        MenuHeaderGap()
        LazyColumn(contentPadding = PaddingValues(bottom = menuFootRoom())) {
            item {
                SongQueueCards(
                    onNext = { vm.queueSongs(player, tracks, next = true); dismiss() },
                    onQueue = { vm.queueSongs(player, tracks, next = false); dismiss() },
                )
                MenuGroupGap(10.dp)
            }
            item {
                Material3MenuGroup(listOfNotNull(
                    songAction(if (song.starred) R.drawable.favorite else R.drawable.favorite_border,
                        { if (song.starred) "Unstar on Navidrome" else "Star on Navidrome" }) {
                        onToggleStar(!song.starred)
                        dismiss()
                    },
                    if (id in local) null else songDownloadAction(
                        state, onDownload = { vm.downloadSongs(tracks) { TopToaster.show(it) } },
                        onRemove = { vm.removeDownloads(tracks) },
                    ),
                    songAction(R.drawable.playlist_add, { stringResource(R.string.add_to_an_playlist) }) { adding = true },
                    selectSongAction(onSelect, ::dismiss),
                    song.albumId?.takeIf { it.isNotBlank() }?.let { album ->
                        songAction(R.drawable.album, { stringResource(R.string.view_album) }) {
                            dismiss()
                            nav.navigate(navidromeAlbumRoute(album))
                        }
                    },
                    song.artistId?.takeIf { it.isNotBlank() }?.let { artist ->
                        songAction(R.drawable.artist, { stringResource(R.string.view_artist) }) {
                            dismiss()
                            nav.navigate(navidromeArtistRoute(artist))
                        }
                    },
                    songAction(R.drawable.share, { stringResource(R.string.share) }) {
                        dismiss()
                        shareTrackText(context, song.title, song.artist, song.album)
                    },
                    songAction(R.drawable.info, { stringResource(R.string.details) }) { details = true },
                    onRemove?.let {
                        songAction(R.drawable.delete, { stringResource(R.string.remove_from_playlist) }) { confirmRemove = true }
                    },
                ))
            }
        }
        AddToPlaylistDialog(adding, onGetSong = { vm.playlistSongIds(tracks) }, onDismiss = { adding = false },
            topSongId = id, topSongArtworkUrl = song.coverArtUrl)
        if (details) {
            val info = listOfNotNull(
                metadata, song.album, song.year, song.genre, song.bitRateKbps?.let { "$it kbps" },
                song.sampleRateHz?.let { "$it Hz" }, song.bitDepth?.let { "$it bit" },
                "${song.playCount} plays", if (id in local) "Local file" else "Navidrome",
            )
            AlertDialog(onDismissRequest = { details = false }, title = { Text(song.title) },
                text = { Text(info.joinToString("\n")) },
                confirmButton = { TextButton({ details = false }) { Text("OK") } })
        }
        if (confirmRemove) AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(stringResource(R.string.remove_from_playlist)) },
            text = { Text("Remove “${song.title}” from this playlist?") },
            confirmButton = { TextButton({ confirmRemove = false; onRemove?.invoke(); dismiss() }) { Text("Remove") } },
            dismissButton = { TextButton({ confirmRemove = false }) { Text("Cancel") } },
        )
    }
}
