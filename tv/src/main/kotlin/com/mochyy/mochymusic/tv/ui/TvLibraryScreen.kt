package com.mochyy.mochymusic.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.tv.R
import com.mochyy.mochymusic.tv.data.TvTrack

@Composable
fun TvLibraryScreen(
    likedTracks: List<TvTrack>,
    recentTracks: List<TvTrack>,
    onPlayTracks: (List<TvTrack>, Int) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = TvSpace.OverscanX,
            end = TvSpace.OverscanX,
            top = 16.dp,
            bottom = 48.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        item(key = "title") {
            Text(stringResource(R.string.nav_library), style = TvText.Title)
        }

        item(key = "liked") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.liked_songs), style = TvText.Section)
                    if (likedTracks.isNotEmpty()) {
                        TvPillButton(
                            text = stringResource(R.string.play_all),
                            icon = Icons.Default.PlayArrow,
                            onClick = { onPlayTracks(likedTracks, 0) },
                        )
                    }
                }
                if (likedTracks.isEmpty()) {
                    Text("—", style = TvText.Sub)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        itemsIndexed(likedTracks, key = { _, t -> t.id }) { idx, track ->
                            TvMediaCard(
                                title = track.title,
                                subtitle = track.artist,
                                thumbnailUrl = track.thumbnailUrl,
                                onClick = { onPlayTracks(likedTracks, idx) },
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
                                onClick = { onPlayTracks(recentTracks, idx) },
                            )
                        }
                    }
                }
            }
        }
    }
}
