// the library's offline tab, everything that plays without a connection: downloads split into their songs, playlists, albums and artists with move to local beside them, then the cache the same way and every cached song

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

// now playing id and is playing are read inside each row so a song starting or pausing only redraws the rows and not the whole tab
internal fun LazyListScope.libraryOfflineTab(
    downloaded: ShelfTabData,
    cached: ShelfTabData,
    nowPlayingId: () -> String?,
    isPlaying: () -> Boolean,
    onPlayCached: (Song) -> Unit,
    onMenu: (Song) -> Unit,
    onManageCache: () -> Unit,
    onMoveToLocal: () -> Unit,
    navController: NavController,
) {
    if (downloaded.songs.isEmpty() && cached.songs.isEmpty()) {
        item(key = "offline_empty") {
            LibraryEmptyState(text = stringResource(R.string.lib_offline_empty))
        }
        return
    }

    // downloads split into songs, playlists, albums, artists, recently added and liked, as the local tab once showed them
    if (downloaded.songs.isNotEmpty()) {
        item(key = "offline_downloaded_header") {
            OfflineSectionHeader(stringResource(R.string.downloaded)) {
                OfflineHeaderPill(R.drawable.folder, stringResource(R.string.lib_move_to_local), onMoveToLocal)
            }
        }
        libraryShelfCards(downloaded, navController, spaceAbove = 0.dp)
    }

    if (cached.songs.isEmpty()) return

    item(key = "offline_cached_header") {
        Spacer(modifier = Modifier.height(if (downloaded.songs.isEmpty()) 0.dp else 16.dp))
        OfflineSectionHeader(stringResource(R.string.cached)) {
            OfflineHeaderPill(R.drawable.clear_all, stringResource(R.string.lib_manage_cache_pill), onManageCache)
        }
    }
    libraryShelfCards(cached, navController, spaceAbove = 0.dp)

    item(key = "offline_cached_songs_header") {
        Spacer(modifier = Modifier.height(14.dp))
        LibraryCapsLabel(stringResource(R.string.lib_cached_all_music))
        Spacer(modifier = Modifier.height(8.dp))
    }
    offlineRows(cached.songs, "offline_cached", nowPlayingId, isPlaying, onPlayCached, onMenu)
}

// a section's name in the library's caps label, with its one action as a small pill at the other end
@Composable
private fun OfflineSectionHeader(title: String, action: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(end = SearchHorizontalPadding),
    ) {
        LibraryCapsLabel(title, modifier = Modifier.weight(1f))
        action()
    }
    Spacer(modifier = Modifier.height(10.dp))
}

// a small pill beside a section's name: move to local for downloads, manage for the cache
@Composable
private fun OfflineHeaderPill(icon: Int, text: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(OfflinePillFill)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 32.dp)
            .padding(start = 10.dp, end = 14.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = SearchColors.Primary,
            modifier = Modifier.size(15.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            color = SearchColors.Primary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private val OfflinePillFill = Color(0xFF2E2E31)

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
