package com.mochyy.mochymusic.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.tv.R
import com.mochyy.mochymusic.tv.data.TvSavedCollection
import com.mochyy.mochymusic.tv.data.TvTrack
import com.mochyy.mochymusic.tv.data.toTvTrack
import com.music.innertube.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface TvDetailTarget {
    data class Album(val browseId: String) : TvDetailTarget
    data class Playlist(val playlistId: String) : TvDetailTarget
    data class Artist(val artistId: String) : TvDetailTarget
    data class Category(val title: String, val browseId: String, val params: String?) : TvDetailTarget
    data object Profile : TvDetailTarget
}

@Composable
fun TvDetailScreen(
    target: TvDetailTarget,
    savedCollections: List<TvSavedCollection>,
    onToggleSaveCollection: (TvSavedCollection) -> Unit,
    onPlayTracks: (List<TvTrack>, Int) -> Unit,
    onTrackLongClick: (TvTrack) -> Unit = {},
    onOpenArtist: (String) -> Unit,
) {
    var title by remember(target) { mutableStateOf("") }
    var subtitle by remember(target) { mutableStateOf("") }
    var yearText by remember(target) { mutableStateOf<String?>(null) }
    var artistId by remember(target) { mutableStateOf<String?>(null) }
    var coverUrl by remember(target) { mutableStateOf<String?>(null) }
    var tracks by remember(target) { mutableStateOf<List<TvTrack>>(emptyList()) }
    var loading by remember(target) { mutableStateOf(true) }
    var continuation by remember(target) { mutableStateOf<String?>(null) }
    var loadingMore by remember(target) { mutableStateOf(false) }
    var loadMoreFailed by remember(target) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val collectionId = when (target) {
        is TvDetailTarget.Album -> target.browseId
        is TvDetailTarget.Playlist -> target.playlistId.removePrefix("VL")
        is TvDetailTarget.Artist -> target.artistId
        is TvDetailTarget.Category, TvDetailTarget.Profile -> return
    }
    val isAlbum = target is TvDetailTarget.Album
    val isSaved = remember(savedCollections, collectionId, isAlbum) {
        savedCollections.any { it.isAlbum == isAlbum && (if (isAlbum) it.id else it.id.removePrefix("VL")) == collectionId }
    }

    LaunchedEffect(target) {
        loading = true
        when (target) {
            is TvDetailTarget.Album -> {
                val page = withContext(Dispatchers.IO) { YouTube.album(target.browseId).getOrNull() }
                if (page != null) {
                    title = page.album.title
                    subtitle = page.album.artists?.joinToString(", ") { it.name }.orEmpty()
                    yearText = page.album.year?.toString()
                    artistId = page.album.artists?.firstOrNull { !it.id.isNullOrBlank() }?.id
                    coverUrl = page.album.thumbnail
                    tracks = page.songs.map { it.toTvTrack() }
                }
            }
            is TvDetailTarget.Playlist -> {
                val page = withContext(Dispatchers.IO) { YouTube.playlist(target.playlistId).getOrNull() }
                if (page != null) {
                    title = page.playlist.title
                    subtitle = page.playlist.author?.name ?: page.playlist.songCountText.orEmpty()
                    artistId = page.playlist.author?.id
                    coverUrl = page.playlist.thumbnail
                    tracks = page.songs.map { it.toTvTrack() }
                    continuation = page.songsContinuation
                }
            }
            is TvDetailTarget.Artist, is TvDetailTarget.Category, TvDetailTarget.Profile -> Unit
        }
        loading = false
    }

    val typeBadge = remember(isAlbum, tracks.size) {
        if (!isAlbum) "PLAYLIST"
        else when {
            tracks.size <= 2 -> "SINGLE"
            tracks.size <= 6 -> "EP"
            else -> "ALBUM"
        }
    }

    val totalMin = remember(tracks) {
        tracks.sumOf { it.durationSec } / 60
    }

    Box(modifier = Modifier.fillMaxSize()) {
        TvAmbientBackdrop(artworkUrl = coverUrl, scrimAlpha = 0.56f, animated = false)

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = TvSpace.OverscanX,
                    end = TvSpace.OverscanX,
                    top = TvSpace.TopBarOverlayOffset,
                    bottom = 20.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            Column(
                modifier = Modifier
                    .width(292.dp)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TvArtwork(url = coverUrl, size = 228.dp, shape = TvCardShape)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TvBadge(text = typeBadge, accent = true)
                    yearText?.let { TvBadge(text = it) }
                    if (tracks.isNotEmpty()) {
                        Text("${tracks.size} tracks · ${totalMin}m", style = TvText.Sub)
                    }
                }
                Text(
                    title.ifBlank { stringResource(R.string.loading) },
                    style = TvText.Title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    val clickableArtistId = artistId
                    if (!clickableArtistId.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .tvFocusable(shape = RoundedCornerShape(8.dp), scaleOnFocus = 1.03f) {
                                    onOpenArtist(clickableArtistId)
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = subtitle,
                                style = TvText.Section.copy(color = TvColors.AccentMuted),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Text(subtitle, style = TvText.Section, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (tracks.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    TvPillButton(
                        text = if (isSaved) "Saved" else "Save to Library",
                        icon = if (isSaved) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        selected = isSaved,
                        onClick = {
                            onToggleSaveCollection(
                                TvSavedCollection(
                                    id = collectionId,
                                    title = title,
                                    subtitle = subtitle,
                                    thumbnailUrl = coverUrl,
                                    isAlbum = isAlbum,
                                ),
                            )
                        },
                    )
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
                                .tvFocusable(
                                    scaleOnFocus = 1.02f,
                                    onLongClick = { onTrackLongClick(track) },
                                ) {
                                    onPlayTracks(tracks, idx)
                                }
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("%02d".format(idx + 1), style = TvText.Sub, modifier = Modifier.width(30.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = TvText.Item, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, style = TvText.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (track.durationSec > 0) {
                                Text(formatDuration(track.durationSec * 1000L), style = TvText.Sub)
                            }
                        }
                    }
                    val next = continuation
                    if (next != null && tracks.size < 500) {
                        item(key = "playlist_more") {
                            val label = when {
                                loadingMore -> R.string.loading
                                loadMoreFailed -> R.string.retry
                                else -> R.string.tv_load_more_songs
                            }
                            TvPillButton(text = stringResource(label)) {
                                if (!loadingMore) {
                                    loadingMore = true
                                    scope.launch {
                                        val page = withContext(Dispatchers.IO) {
                                            YouTube.playlistContinuation(next).getOrNull()
                                        }
                                        loadMoreFailed = page == null
                                        if (page != null) {
                                            tracks = (tracks + page.songs.map { it.toTvTrack() }).take(500)
                                            continuation = page.continuation?.takeIf { it != next }
                                        }
                                        loadingMore = false
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
