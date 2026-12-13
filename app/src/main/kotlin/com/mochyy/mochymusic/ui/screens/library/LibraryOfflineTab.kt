// the library's offline tab, everything that plays without a connection: songs downloaded for offline and songs the player kept whole while streaming, a card for each, then the newest downloads and every cached song

package com.mochyy.mochymusic.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import com.mochyy.mochymusic.ui.screens.search.SearchHorizontalPadding
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.ui.component.SongSwipeBox
import com.mochyy.mochymusic.ui.component.librarySwipeAction
import com.mochyy.mochymusic.ui.component.queueSwipeAction

// how many of the newest downloads show under the cards, the downloaded card opens the rest
private const val JustDownloadedRows = 8

// now playing id and is playing are read inside each row so a song starting or pausing only redraws the rows and not the whole tab
internal fun LazyListScope.libraryOfflineTab(
    cached: ShelfTabData,
    downloads: List<Song>,
    nowPlayingId: () -> String?,
    isPlaying: () -> Boolean,
    onPlayDownload: (Song) -> Unit,
    onPlayCached: (Song) -> Unit,
    onMenu: (Song) -> Unit,
    onManageCache: () -> Unit,
    onMoveToLocal: () -> Unit,
    navController: NavController,
) {
    if (downloads.isEmpty() && cached.songs.isEmpty()) {
        item(key = "offline_empty") {
            LibraryEmptyState(text = stringResource(R.string.lib_offline_empty))
        }
        return
    }

    item(key = "offline_cards") {
        LibraryCardGrid(
            listOf(
                LibraryCardEntry(stringResource(R.string.downloaded), downloads.size, downloads.take(2).map { it.song.thumbnailUrl }, {
                    navController.navigate("auto_playlist/downloaded")
                }),
                LibraryCardEntry(stringResource(R.string.cached), cached.songs.size, cached.songs.take(2).map { it.song.thumbnailUrl }, {
                    navController.navigate("auto_playlist/cached")
                }),
            ),
        )
    }

    // above the lists rather than under them: with hundreds of songs cached it would be a long way down
    item(key = "offline_manage") {
        Spacer(modifier = Modifier.height(12.dp))
        LibraryManagePill(text = stringResource(R.string.lib_manage_cache_pill), onClick = onManageCache)
    }

    if (downloads.isNotEmpty()) {
        item(key = "offline_downloads_header") {
            Spacer(modifier = Modifier.height(24.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(end = SearchHorizontalPadding),
            ) {
                LibraryCapsLabel(stringResource(R.string.lib_offline_just_downloaded), modifier = Modifier.weight(1f))
                MoveToLocalPill(onClick = onMoveToLocal)
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        offlineRows(downloads.take(JustDownloadedRows), "offline_download", nowPlayingId, isPlaying, onPlayDownload, onMenu)
    }

    if (cached.songs.isNotEmpty()) {
        item(key = "offline_cached_header") {
            Spacer(modifier = Modifier.height(24.dp))
            LibraryCapsLabel(stringResource(R.string.lib_cached_all_music))
            Spacer(modifier = Modifier.height(8.dp))
        }
        offlineRows(cached.songs, "offline_cached", nowPlayingId, isPlaying, onPlayCached, onMenu)
    }
}

// turns the downloads into real files in a folder of the user's own, where they move to the local tab
@Composable
private fun MoveToLocalPill(onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(MoveToLocalFill)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 32.dp)
            .padding(start = 10.dp, end = 14.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.folder),
            contentDescription = null,
            tint = SearchColors.Primary,
            modifier = Modifier.size(15.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.lib_move_to_local),
            color = SearchColors.Primary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private val MoveToLocalFill = Color(0xFF2E2E31)

// left queues the song, right adds it to the library or takes it out, as on Songs
private fun LazyListScope.offlineRows(
    songs: List<Song>,
    keyPrefix: String,
    nowPlayingId: () -> String?,
    isPlaying: () -> Boolean,
    onPlay: (Song) -> Unit,
    onMenu: (Song) -> Unit,
) {
    items(songs, key = { "${keyPrefix}_${it.id}" }, contentType = { "offline_song" }) { song ->
        SongSwipeBox(
            slab = false,
            library = { librarySwipeAction(song.song) },
            queue = { queueSwipeAction { song.toMediaItem() } },
        ) {
            val active = nowPlayingId() == song.id
            LibraryListRow(
                title = song.song.title,
                subtitle = song.artists.joinToString { it.name }.ifBlank { null },
                thumbnailUrl = song.song.thumbnailUrl,
                isActive = active,
                isPlaying = active && isPlaying(),
                songId = song.id,
                onClick = { onPlay(song) },
                onLongClick = { onMenu(song) },
            )
        }
    }
}
