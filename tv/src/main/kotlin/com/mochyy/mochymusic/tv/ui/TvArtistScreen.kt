package com.mochyy.mochymusic.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.tv.R
import com.mochyy.mochymusic.tv.data.TvSavedArtist
import com.mochyy.mochymusic.tv.data.TvTrack
import com.mochyy.mochymusic.tv.data.toTvTrack
import com.music.innertube.YouTube
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.pages.ArtistPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun TvArtistScreen(
    artistId: String,
    followedArtists: List<TvSavedArtist>,
    onToggleFollow: (TvSavedArtist) -> Unit,
    onPlayTracks: (List<TvTrack>, Int) -> Unit,
    onPlayTrack: (TvTrack) -> Unit,
    onTrackLongClick: (TvTrack) -> Unit = {},
    onOpenAlbum: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
) {
    var page by remember(artistId) { mutableStateOf<ArtistPage?>(null) }
    var loading by remember(artistId) { mutableStateOf(true) }
    var error by remember(artistId) { mutableStateOf<String?>(null) }

    LaunchedEffect(artistId) {
        loading = true
        error = null
        val res = withContext(Dispatchers.IO) { YouTube.artist(artistId) }
        res.onSuccess { page = it }.onFailure { error = it.message ?: "Failed to load artist" }
        loading = false
    }

    val artistPage = page
    val isFollowed = remember(followedArtists, artistId) {
        followedArtists.any { it.id == artistId }
    }

    val topSongs = remember(artistPage) {
        artistPage?.sections
            ?.flatMap { it.items }
            ?.filterIsInstance<SongItem>()
            ?.map { it.toTvTrack() }
            .orEmpty()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        TvAmbientBackdrop(artworkUrl = artistPage?.artist?.thumbnail, scrimAlpha = 0.56f, animated = false)

        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.loading), style = TvText.Title)
            }
            artistPage == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(error ?: "Artist unavailable", style = TvText.Section)
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = TvSpace.OverscanX,
                        end = TvSpace.OverscanX,
                        top = TvSpace.TopBarOverlayOffset,
                        bottom = 48.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    item(key = "artist_hero") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(TvCardShape)
                                .background(Color.Black.copy(alpha = 0.36f)),
                        ) {
                            TvArtwork(
                                url = artistPage.artist.thumbnail,
                                size = 290.dp,
                                shape = TvCardShape,
                                modifier = Modifier.align(Alignment.CenterEnd),
                            )
                            Box(
                                Modifier.matchParentSize().background(
                                    Brush.horizontalGradient(
                                        0.48f to Color.Black.copy(alpha = 0.74f),
                                        0.82f to Color.Black.copy(alpha = 0.28f),
                                        1f to Color.Transparent,
                                    ),
                                ),
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .align(Alignment.CenterStart)
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = artistPage.artist.title,
                                    style = TvText.Hero,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val meta = listOfNotNull(
                                    artistPage.monthlyListenerCount?.takeIf { it.isNotBlank() },
                                    artistPage.subscriberCountText?.takeIf { it.isNotBlank() },
                                ).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(meta, style = TvText.Sub)
                                }
                                if (!artistPage.description.isNullOrBlank()) {
                                    Text(
                                        text = artistPage.description.orEmpty(),
                                        style = TvText.Sub,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (topSongs.isNotEmpty()) {
                                        TvPillButton(
                                            text = "Play Top Songs",
                                            icon = Icons.Default.PlayArrow,
                                            selected = true,
                                            onClick = { onPlayTracks(topSongs, 0) },
                                        )
                                        TvPillButton(
                                            text = stringResource(R.string.shuffle),
                                            onClick = { onPlayTracks(topSongs.shuffled(), 0) },
                                        )
                                    }
                                    TvPillButton(
                                        text = if (isFollowed) "Following" else "Follow",
                                        icon = if (isFollowed) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        selected = isFollowed,
                                        onClick = {
                                            onToggleFollow(
                                                TvSavedArtist(
                                                    id = artistId,
                                                    name = artistPage.artist.title,
                                                    thumbnailUrl = artistPage.artist.thumbnail,
                                                ),
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (topSongs.isNotEmpty()) {
                        item(key = "top_songs_header") {
                            Text("Top Songs", style = TvText.Title)
                        }
                        itemsIndexed(topSongs.take(8), key = { idx, t -> "top_${t.id}#$idx" }) { idx, track ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tvFocusable(
                                        scaleOnFocus = 1.02f,
                                        onLongClick = { onTrackLongClick(track) },
                                    ) {
                                        onPlayTracks(topSongs, idx)
                                    }
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("%02d".format(idx + 1), style = TvText.Sub, modifier = Modifier.width(30.dp))
                                TvArtwork(url = track.thumbnailUrl, size = 44.dp, shape = RoundedCornerShape(8.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(track.title, style = TvText.Item, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        track.albumTitle ?: track.artist,
                                        style = TvText.Sub,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (track.durationSec > 0) {
                                    Text(formatDuration(track.durationSec * 1000L), style = TvText.Sub)
                                }
                            }
                        }
                    }

                    val nonSongSections = artistPage.sections.filter { sec ->
                        sec.items.any { it !is SongItem }
                    }
                    itemsIndexed(nonSongSections, key = { idx, s -> "sec_${s.title}#$idx" }) { _, section ->
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(section.title, style = TvText.Title)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                itemsIndexed(section.items, key = { idx, item -> "${item.id}#$idx" }) { _, item ->
                                    val badge = when (item) {
                                        is AlbumItem -> if (section.title.contains("Single", ignoreCase = true)) "SINGLE / EP" else "ALBUM"
                                        is PlaylistItem -> "PLAYLIST"
                                        else -> null
                                    }
                                    TvMediaCard(
                                        title = item.title,
                                        subtitle = when (item) {
                                            is AlbumItem -> item.year?.toString() ?: item.artists?.joinToString(", ") { it.name }
                                            is PlaylistItem -> item.author?.name ?: item.songCountText
                                            is SongItem -> item.artists.joinToString(", ") { it.name }
                                            is ArtistItem -> "Artist"
                                        },
                                        thumbnailUrl = item.thumbnail,
                                        round = item is ArtistItem,
                                        badge = badge,
                                        onClick = {
                                            when (item) {
                                                is SongItem -> onPlayTrack(item.toTvTrack())
                                                is AlbumItem -> onOpenAlbum(item.browseId)
                                                is PlaylistItem -> onOpenPlaylist(item.id)
                                                is ArtistItem -> onOpenArtist(item.id)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
