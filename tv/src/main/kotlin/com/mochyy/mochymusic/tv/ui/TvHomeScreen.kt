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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.tv.R
import com.mochyy.mochymusic.tv.data.TvTrack
import com.mochyy.mochymusic.tv.data.toTvTrack
import com.music.innertube.YouTube
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.YTItem
import com.music.innertube.pages.HomePage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TvHomeScreen(
    recentTracks: List<TvTrack>,
    onPlayTrack: (TvTrack) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
) {
    var homePage by remember { mutableStateOf<HomePage?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun load() {
        scope.launch {
            loading = true
            error = null
            val result = withContext(Dispatchers.IO) { YouTube.home() }
            result.onSuccess { homePage = it }
                .onFailure { error = it.message ?: "Failed to load home" }
            loading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    val heroTrack: TvTrack? = remember(recentTracks, homePage) {
        recentTracks.firstOrNull()
            ?: homePage?.sections
                ?.asSequence()
                ?.flatMap { it.items.asSequence() }
                ?.filterIsInstance<SongItem>()
                ?.firstOrNull()
                ?.toTvTrack()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = TvSpace.OverscanX,
            end = TvSpace.OverscanX,
            top = 16.dp,
            bottom = 48.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (heroTrack != null) {
            item(key = "hero") {
                TvCompactHero(track = heroTrack, onPlay = { onPlayTrack(heroTrack) })
            }
        }

        if (recentTracks.isNotEmpty()) {
            item(key = "recent") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.recently_played), style = TvText.Section)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(recentTracks, key = { it.id }) { track ->
                            TvMediaCard(
                                title = track.title,
                                subtitle = track.artist,
                                thumbnailUrl = track.thumbnailUrl,
                                onClick = { onPlayTrack(track) },
                            )
                        }
                    }
                }
            }
        }

        if (loading && homePage == null) {
            item(key = "loading") {
                Text(stringResource(R.string.loading), style = TvText.Section)
            }
        } else if (error != null && homePage == null) {
            item(key = "error") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(error ?: stringResource(R.string.empty_home), style = TvText.Section)
                    TvPillButton(text = stringResource(R.string.retry), icon = Icons.Default.Refresh, onClick = ::load)
                }
            }
        } else {
            val sections = homePage?.sections.orEmpty().filter { it.items.isNotEmpty() }
            itemsIndexed(sections, key = { idx, s -> "${s.title}#$idx" }) { _, section ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(section.title, style = TvText.Section)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        itemsIndexed(section.items, key = { idx, item -> "${item.id}#$idx" }) { _, item ->
                            TvMediaCard(
                                title = item.title,
                                subtitle = item.subtitleText(),
                                thumbnailUrl = item.thumbnail,
                                round = item is ArtistItem,
                                onClick = {
                                    when (item) {
                                        is SongItem -> onPlayTrack(item.toTvTrack())
                                        is AlbumItem -> onOpenAlbum(item.browseId)
                                        is PlaylistItem -> onOpenPlaylist(item.id)
                                        is ArtistItem -> item.radioEndpoint?.videoId?.let { vid ->
                                            onPlayTrack(TvTrack(vid, item.title, item.title, item.thumbnail))
                                        }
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

@Composable
private fun TvCompactHero(track: TvTrack, onPlay: () -> Unit) {
    val lowPower = LocalLowPowerMode.current
    val bgModifier = if (lowPower) {
        Modifier.background(TvColors.Surface)
    } else {
        Modifier.background(
            Brush.horizontalGradient(
                listOf(Color(0xFF1F1F24), Color(0xFF101012)),
            ),
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .then(bgModifier)
            .padding(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TvArtwork(url = track.thumbnailUrl, size = 132.dp, shape = RoundedCornerShape(16.dp))
        Spacer(Modifier.width(24.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(track.title, style = TvText.Hero, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, style = TvText.Section, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Box {
                TvPillButton(
                    text = stringResource(R.string.play),
                    icon = Icons.Default.PlayArrow,
                    selected = true,
                    onClick = onPlay,
                )
            }
        }
    }
}

private fun YTItem.subtitleText(): String? = when (this) {
    is SongItem -> artists.joinToString(", ") { it.name }
    is AlbumItem -> artists?.joinToString(", ") { it.name } ?: year?.toString()
    is PlaylistItem -> author?.name ?: songCountText
    is ArtistItem -> null
}
