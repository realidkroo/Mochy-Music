package com.mochyy.mochymusic.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.tv.R
import com.mochyy.mochymusic.tv.data.TvSavedArtist
import com.mochyy.mochymusic.tv.data.TvSavedCollection
import com.mochyy.mochymusic.tv.data.TvTrack

@Composable
fun TvLibraryScreen(
    likedTracks: List<TvTrack>,
    recentTracks: List<TvTrack>,
    followedArtists: List<TvSavedArtist>,
    savedCollections: List<TvSavedCollection>,
    onPlayTracks: (List<TvTrack>, Int) -> Unit,
    onTrackLongClick: (TvTrack) -> Unit = {},
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = TvSpace.OverscanX,
            end = TvSpace.OverscanX,
            top = TvSpace.TopBarOverlayOffset,
            bottom = 48.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        item(key = "title") {
            Text(stringResource(R.string.nav_library), style = TvText.Title)
        }

        item(key = "liked") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${stringResource(R.string.liked_songs)} (${likedTracks.size})", style = TvText.Section)
                    if (likedTracks.isNotEmpty()) {
                        TvPillButton(
                            text = stringResource(R.string.play_all),
                            icon = Icons.Default.PlayArrow,
                            compact = true,
                            onClick = { onPlayTracks(likedTracks, 0) },
                        )
                    }
                }
                if (likedTracks.isEmpty()) {
                    Text("Like songs from Now Playing to build your collection.", style = TvText.Sub)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        itemsIndexed(likedTracks, key = { _, t -> t.id }) { idx, track ->
                            TvMediaCard(
                                title = track.title,
                                subtitle = track.artist,
                                thumbnailUrl = track.thumbnailUrl,
                                onLongClick = { onTrackLongClick(track) },
                                onClick = { onPlayTracks(likedTracks, idx) },
                            )
                        }
                    }
                }
            }
        }

        if (followedArtists.isNotEmpty()) {
            item(key = "followed_artists") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${stringResource(R.string.followed_artists)} (${followedArtists.size})", style = TvText.Section)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(followedArtists, key = { it.id }) { artist ->
                            TvMediaCard(
                                title = artist.name,
                                subtitle = "Artist",
                                thumbnailUrl = artist.thumbnailUrl,
                                round = true,
                                onClick = { onOpenArtist(artist.id) },
                            )
                        }
                    }
                }
            }
        }

        if (savedCollections.isNotEmpty()) {
            item(key = "saved_collections") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${stringResource(R.string.saved_albums)} (${savedCollections.size})", style = TvText.Section)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(savedCollections, key = { "${it.isAlbum}_${it.id}" }) { col ->
                            TvMediaCard(
                                title = col.title,
                                subtitle = col.subtitle,
                                thumbnailUrl = col.thumbnailUrl,
                                badge = if (col.isAlbum) "ALBUM" else "PLAYLIST",
                                onClick = {
                                    if (col.isAlbum) onOpenAlbum(col.id) else onOpenPlaylist(col.id)
                                },
                            )
                        }
                    }
                }
            }
        }

        item(key = "recent") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.recently_played), style = TvText.Section)
                if (recentTracks.isEmpty()) {
                    Text("—", style = TvText.Sub)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        itemsIndexed(recentTracks, key = { _, t -> t.id }) { idx, track ->
                            TvMediaCard(
                                title = track.title,
                                subtitle = track.artist,
                                thumbnailUrl = track.thumbnailUrl,
                                onLongClick = { onTrackLongClick(track) },
                                onClick = { onPlayTracks(recentTracks, idx) },
                            )
                        }
                    }
                }
            }
        }
    }
}
