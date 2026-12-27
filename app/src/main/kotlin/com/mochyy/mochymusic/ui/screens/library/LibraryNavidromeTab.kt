// the Library → Navidrome tab: browse server albums (sorted + paginated), artists, playlists (with create), starred, and genres

package com.mochyy.mochymusic.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.navidrome.NavidromeAlbum
import com.mochyy.mochymusic.module.navidrome.NavidromeArtist
import com.mochyy.mochymusic.module.navidrome.NavidromeGenre
import com.mochyy.mochymusic.module.navidrome.NavidromeModule
import com.mochyy.mochymusic.module.navidrome.NavidromePlaylist
import com.mochyy.mochymusic.module.navidrome.NavidromeSong
import com.mochyy.mochymusic.module.navidrome.NavidromeStarred
import com.mochyy.mochymusic.ui.screens.navidrome.CoverArt
import com.mochyy.mochymusic.ui.screens.navidrome.NavidromeAlbumCard
import com.mochyy.mochymusic.ui.screens.navidrome.NavidromeSongRow
import com.mochyy.mochymusic.ui.screens.navidrome.PillButton
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import com.mochyy.mochymusic.ui.screens.search.SearchHorizontalPadding
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.viewmodels.NavidromeAlbumSort
import com.mochyy.mochymusic.viewmodels.navidromeAlbumRoute
import com.mochyy.mochymusic.viewmodels.navidromeArtistRoute
import com.mochyy.mochymusic.viewmodels.navidromeGenreRoute
import com.mochyy.mochymusic.viewmodels.navidromePlaylistRoute

enum class NavidromeSection(val label: String) {
    Albums("Albums"),
    Artists("Artists"),
    Playlists("Playlists"),
    Starred("Starred"),
    Genres("Genres"),
}

internal fun LazyListScope.libraryNavidromeTab(
    section: NavidromeSection,
    onSelectSection: (NavidromeSection) -> Unit,
    albumSort: NavidromeAlbumSort,
    onSelectAlbumSort: (NavidromeAlbumSort) -> Unit,
    albums: List<NavidromeAlbum>,
    albumsLoading: Boolean,
    hasMoreAlbums: Boolean,
    onLoadMoreAlbums: () -> Unit,
    artists: List<NavidromeArtist>?,
    playlists: List<NavidromePlaylist>?,
    starred: NavidromeStarred?,
    genres: List<NavidromeGenre>?,
    localFileIds: Set<String>,
    localSyncRunning: Boolean,
    nowPlayingId: String?,
    onPlaySongs: (title: String, songs: List<NavidromeSong>, index: Int, shuffle: Boolean) -> Unit,
    onDownloadSongs: (List<NavidromeSong>) -> Unit,
    onToggleSongStar: (NavidromeSong, Boolean) -> Unit,
    onNewPlaylist: () -> Unit,
    onRefresh: () -> Unit,
    onScanServer: () -> Unit,
    onSyncLocalFiles: () -> Unit,
    onOpenSettings: () -> Unit,
    navController: NavController,
) {
    item(key = "nav_controls") {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Section selector pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = SearchHorizontalPadding),
            ) {
                NavidromeSection.entries.forEach { s ->
                    NavChip(label = s.label, selected = s == section) { onSelectSection(s) }
                }
            }
            Spacer(Modifier.height(10.dp))
            // Quick actions row (Refresh / Scan / Server settings)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = SearchHorizontalPadding),
            ) {
                SmallActionChip("Refresh", onClick = onRefresh)
                SmallActionChip(if (localSyncRunning) "Syncing local…" else "Sync local files", onClick = onSyncLocalFiles)
                SmallActionChip("Scan server", onClick = onScanServer)
                SmallActionChip("Server & quality", onClick = onOpenSettings)
                if (section == NavidromeSection.Playlists) {
                    SmallActionChip("+ New playlist", onClick = onNewPlaylist)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    when (section) {
        NavidromeSection.Albums -> {
            item(key = "nav_album_sorts") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = SearchHorizontalPadding),
                ) {
                    NavidromeAlbumSort.entries.forEach { sort ->
                        NavChip(label = sort.label, selected = sort == albumSort) { onSelectAlbumSort(sort) }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            if (albums.isEmpty() && albumsLoading) {
                item(key = "nav_alb_loading") { LoadingRow() }
            } else if (albums.isEmpty()) {
                item(key = "nav_alb_empty") { LibraryEmptyState(text = "No albums returned from your Navidrome server.") }
            } else {
                val rows = albums.chunked(2)
                itemsIndexed(rows, key = { idx, _ -> "nav_alb_row_$idx" }) { _, pair ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SearchHorizontalPadding, vertical = 5.dp),
                    ) {
                        pair.forEach { alb ->
                            NavidromeAlbumCard(
                                album = alb,
                                onClick = { navController.navigate(navidromeAlbumRoute(alb.id)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                if (hasMoreAlbums) {
                    item(key = "nav_alb_more") {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        ) {
                            if (albumsLoading) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                            } else {
                                PillButton(label = "Load more albums", primary = false, onClick = onLoadMoreAlbums)
                            }
                        }
                    }
                }
            }
        }

        NavidromeSection.Artists -> {
            when {
                artists == null -> item(key = "nav_art_loading") { LoadingRow() }
                artists.isEmpty() -> item(key = "nav_art_empty") { LibraryEmptyState(text = "No artists found on Navidrome.") }
                else -> items(artists, key = { "nav_art_${it.id}" }) { artist ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { navController.navigate(navidromeArtistRoute(artist.id)) }
                            .padding(horizontal = SearchHorizontalPadding, vertical = 8.dp),
                    ) {
                        CoverArt(url = artist.coverArtUrl, size = 48.dp, round = true)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = artist.name,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${artist.albumCount} albums",
                                color = SearchColors.Secondary,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        }

        NavidromeSection.Playlists -> {
            when {
                playlists == null -> item(key = "nav_pl_loading") { LoadingRow() }
                playlists.isEmpty() -> item(key = "nav_pl_empty") { LibraryEmptyState(text = "No playlists found on Navidrome.") }
                else -> items(playlists, key = { "nav_pl_${it.id}" }) { pl ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { navController.navigate(navidromePlaylistRoute(pl.id)) }
                            .padding(horizontal = SearchHorizontalPadding, vertical = 8.dp),
                    ) {
                        CoverArt(url = pl.coverArtUrl, size = 50.dp, round = false)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pl.name,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val sub = listOfNotNull(
                                "${pl.songCount} songs",
                                pl.owner?.takeIf { !pl.isStarredVirtual }?.let { "by $it" },
                            ).joinToString(" • ")
                            Text(text = sub, color = SearchColors.Secondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        NavidromeSection.Starred -> {
            when {
                starred == null -> item(key = "nav_st_loading") { LoadingRow() }
                starred.songs.isEmpty() && starred.albums.isEmpty() && starred.artists.isEmpty() -> {
                    item(key = "nav_st_empty") { LibraryEmptyState(text = "No starred music on Navidrome yet.") }
                }
                else -> {
                    if (starred.songs.isNotEmpty()) {
                        item(key = "nav_st_actions") {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = SearchHorizontalPadding, vertical = 4.dp),
                            ) {
                                PillButton(label = "Play all", primary = true) {
                                    onPlaySongs("Starred Songs", starred.songs, 0, false)
                                }
                                PillButton(label = "Shuffle", primary = false) {
                                    onPlaySongs("Starred Songs", starred.songs, 0, true)
                                }
                                PillButton(label = "Download", primary = false) {
                                    onDownloadSongs(starred.songs)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                        itemsIndexed(starred.songs, key = { idx, s -> "nav_st_s_${s.id}_$idx" }) { index, song ->
                            val mid = NavidromeModule.songMediaId(song.id)
                            NavidromeSongRow(
                                song = song,
                                trackNum = null,
                                isActive = nowPlayingId == mid,
                                isOnDevice = mid in localFileIds,
                                onClick = { onPlaySongs("Starred Songs", starred.songs, index, false) },
                                onDownload = { onDownloadSongs(listOf(song)) },
                                onToggleStar = { next -> onToggleSongStar(song, next) },
                            )
                        }
                    }
                    if (starred.albums.isNotEmpty()) {
                        item(key = "nav_st_albs_hdr") {
                            Spacer(Modifier.height(10.dp))
                            LibraryCapsLabel("Starred Albums")
                            Spacer(Modifier.height(6.dp))
                        }
                        val rows = starred.albums.chunked(2)
                        itemsIndexed(rows, key = { i, _ -> "nav_st_alb_$i" }) { _, pair ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = SearchHorizontalPadding, vertical = 5.dp),
                            ) {
                                pair.forEach { alb ->
                                    NavidromeAlbumCard(
                                        album = alb,
                                        onClick = { navController.navigate(navidromeAlbumRoute(alb.id)) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        NavidromeSection.Genres -> {
            when {
                genres == null -> item(key = "nav_g_loading") { LoadingRow() }
                genres.isEmpty() -> item(key = "nav_g_empty") { LibraryEmptyState(text = "No genres found on Navidrome.") }
                else -> items(genres, key = { "nav_g_${it.name}" }) { g ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { navController.navigate(navidromeGenreRoute(g.name)) }
                            .padding(horizontal = SearchHorizontalPadding, vertical = 10.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF202024)),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.music_note),
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = g.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = "${g.songCount} songs • ${g.albumCount} albums",
                                color = SearchColors.Secondary,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Color.White else Color(0xFF232326))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Color.Black else Color.White.copy(alpha = 0.8f),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SmallActionChip(label: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF19191C))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            color = SearchColors.Secondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun LoadingRow() {
    Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
    }
}
