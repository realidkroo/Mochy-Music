package com.mochyy.mochymusic.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.tv.R
import com.mochyy.mochymusic.tv.data.TvTrack
import com.mochyy.mochymusic.tv.data.toTvTrack
import com.music.innertube.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface TvDetailTarget {
    data class Album(val browseId: String) : TvDetailTarget
    data class Playlist(val playlistId: String) : TvDetailTarget
}

@Composable
fun TvDetailScreen(
    target: TvDetailTarget,
    onPlayTracks: (List<TvTrack>, Int) -> Unit,
) {
    var title by remember(target) { mutableStateOf("") }
    var subtitle by remember(target) { mutableStateOf("") }
    var coverUrl by remember(target) { mutableStateOf<String?>(null) }
    var tracks by remember(target) { mutableStateOf<List<TvTrack>>(emptyList()) }
    var loading by remember(target) { mutableStateOf(true) }

    LaunchedEffect(target) {
        loading = true
        when (target) {
            is TvDetailTarget.Album -> {
                val page = withContext(Dispatchers.IO) { YouTube.album(target.browseId).getOrNull() }
                if (page != null) {
                    title = page.album.title
                    subtitle = page.album.artists?.joinToString(", ") { it.name }.orEmpty()
                    coverUrl = page.album.thumbnail
                    tracks = page.songs.map { it.toTvTrack() }
                }
            }
            is TvDetailTarget.Playlist -> {
                val page = withContext(Dispatchers.IO) { YouTube.playlist(target.playlistId).getOrNull() }
                if (page != null) {
                    title = page.playlist.title
                    subtitle = page.playlist.author?.name ?: page.playlist.songCountText.orEmpty()
                    coverUrl = page.playlist.thumbnail
                    tracks = page.songs.map { it.toTvTrack() }
                }
            }
        }
        loading = false
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = TvSpace.OverscanX, vertical = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
    ) {
        Column(
            modifier = Modifier
                .width(260.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TvArtwork(url = coverUrl, size = 220.dp, shape = RoundedCornerShape(18.dp))
            Text(title.ifBlank { stringResource(R.string.loading) }, style = TvText.Title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = TvText.Section, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (tracks.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvPillButton(
                        text = stringResource(R.string.play_all),
                        icon = Icons.Default.PlayArrow,
                        selected = true,
                        onClick = { onPlayTracks(tracks, 0) },
                    )
                    TvPillButton(
                        text = stringResource(R.string.shuffle),
                        onClick = { onPlayTracks(tracks.shuffled(), 0) },
                    )
                }
            }
        }

        if (loading) {
            Text(stringResource(R.string.loading), style = TvText.Section)
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 36.dp),
            ) {
                itemsIndexed(tracks, key = { idx, t -> "${t.id}#$idx" }) { idx, track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .tvFocusable(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.02f) {
                                onPlayTracks(tracks, idx)
                            }
                            .background(TvColors.Surface)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${idx + 1}", style = TvText.Sub, modifier = Modifier.width(28.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(track.title, style = TvText.Item, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, style = TvText.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (track.durationSec > 0) {
                            Text(formatDuration(track.durationSec * 1000L), style = TvText.Sub)
                        }
                    }
                }
            }
        }
    }
}
