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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Calendar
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

private data class TvPersonalizedMix(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val tracks: List<TvTrack>,
)

@Composable
fun TvHomeScreen(
    currentTrack: TvTrack?,
    recentTracks: List<TvTrack>,
    likedTracks: List<TvTrack>,
    onOpenPlayer: () -> Unit,
    onPlayTrack: (TvTrack) -> Unit,
    onPlayTracks: (List<TvTrack>, Int) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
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

    val homeSongs = remember(homePage) {
        homePage?.sections
            ?.asSequence()
            ?.flatMap { it.items.asSequence() }
            ?.filterIsInstance<SongItem>()
            ?.map { it.toTvTrack() }
            ?.distinctBy { it.id }
            ?.toList()
            .orEmpty()
    }

    val heroTrack: TvTrack? = remember(recentTracks, likedTracks, homeSongs) {
        recentTracks.firstOrNull() ?: likedTracks.firstOrNull() ?: homeSongs.firstOrNull()
    }

    // Lightweight on-device personalized mixes with MMR artist diversity (max 2 per artist)
    val personalizedMixes = remember(recentTracks, likedTracks, homeSongs) {
        buildPersonalizedMixes(recentTracks, likedTracks, homeSongs)
    }

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        TvAmbientBackdrop(
            artworkUrl = (currentTrack ?: heroTrack)?.thumbnailUrl,
            scrimAlpha = 0.68f,
            animated = false,
        )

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
            item(key = "greeting") {
                Text(greeting, style = TvText.Title)
            }

            if (currentTrack != null) {
                item(key = "continue_listening") {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .tvFocusable(scaleOnFocus = 1.01f, onClick = onOpenPlayer)
                            .background(Color.White.copy(alpha = 0.10f))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TvArtwork(url = currentTrack.thumbnailUrl, size = 48.dp, shape = TvCardShape)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(R.string.continue_listening), style = TvText.Sub)
                            Text(currentTrack.title, style = TvText.Item, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

        if (heroTrack != null) {
            item(key = "hero") {
                TvCompactHero(
                    track = heroTrack,
                    onPlay = { onPlayTrack(heroTrack) },
                    onOpenArtist = heroTrack.artistId?.let { id -> { onOpenArtist(id) } },
                )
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

        if (personalizedMixes.isNotEmpty()) {
            item(key = "personalized_mixes") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.for_you_mixes), style = TvText.Section)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(personalizedMixes, key = { it.id }) { mix ->
                            TvMediaCard(
                                title = mix.title,
                                subtitle = mix.subtitle,
                                thumbnailUrl = mix.tracks.firstOrNull()?.thumbnailUrl,
                                badge = mix.badge,
                                size = 152.dp,
                                onClick = { onPlayTracks(mix.tracks, 0) },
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
            if (sections.isEmpty() && heroTrack == null) {
                item(key = "empty") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.empty_home), style = TvText.Section)
                        TvPillButton(text = stringResource(R.string.retry), icon = Icons.Default.Refresh, onClick = ::load)
                    }
                }
            }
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
                                badge = when (item) {
                                    is AlbumItem -> "ALBUM"
                                    is PlaylistItem -> "PLAYLIST"
                                    else -> null
                                },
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

private fun buildPersonalizedMixes(
    recent: List<TvTrack>,
    liked: List<TvTrack>,
    homeSongs: List<TvTrack>,
): List<TvPersonalizedMix> {
    val mixes = mutableListOf<TvPersonalizedMix>()

    fun diversify(pool: List<TvTrack>, maxPerArtist: Int = 2, limit: Int = 20): List<TvTrack> {
        val seenIds = HashSet<String>()
        val artistCounts = HashMap<String, Int>()
        val result = ArrayList<TvTrack>(limit)
        for (t in pool) {
            if (!seenIds.add(t.id)) continue
            val key = t.artist.lowercase()
            val cnt = artistCounts[key] ?: 0
            if (cnt >= maxPerArtist) continue
            artistCounts[key] = cnt + 1
            result.add(t)
            if (result.size >= limit) break
        }
        return result
    }

    val dailyPool = diversify(liked.take(8) + recent.take(8) + homeSongs.take(12))
    if (dailyPool.size >= 3) {
        val artists = dailyPool.map { it.artist.substringBefore(",") }.distinct().take(3).joinToString(", ")
        mixes.add(
            TvPersonalizedMix(
                id = "mix_daily",
                title = "Daily Mix",
                subtitle = artists,
                badge = "FOR YOU",
                tracks = dailyPool,
            ),
        )
    }

    val heardIds = (recent + liked).mapTo(HashSet()) { it.id }
    val discoverPool = diversify(homeSongs.filterNot { it.id in heardIds } + homeSongs, maxPerArtist = 1)
    if (discoverPool.size >= 3) {
        mixes.add(
            TvPersonalizedMix(
                id = "mix_discover",
                title = "Discover Mix",
                subtitle = "Fresh picks · ${discoverPool.size} tracks",
                badge = "EXPLORE",
                tracks = discoverPool,
            ),
        )
    }

    val repeatPool = diversify(recent + liked, maxPerArtist = 3)
    if (repeatPool.size >= 3) {
        mixes.add(
            TvPersonalizedMix(
                id = "mix_repeat",
                title = "On Repeat",
                subtitle = "Your recent favorites",
                badge = "REPLAY",
                tracks = repeatPool,
            ),
        )
    }

    if (liked.size >= 3) {
        mixes.add(
            TvPersonalizedMix(
                id = "mix_liked",
                title = "Favorites Shuffle",
                subtitle = "${liked.size} liked songs",
                badge = "LIKED",
                tracks = liked.shuffled().take(25),
            ),
        )
    }

    return mixes
}

@Composable
private fun TvCompactHero(
    track: TvTrack,
    onPlay: () -> Unit,
    onOpenArtist: (() -> Unit)?,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TvCardShape)
            .background(TvColors.Surface),
    ) {
        if (!LocalLowPowerMode.current) {
            TvAmbientBackdrop(artworkUrl = track.thumbnailUrl, modifier = Modifier.matchParentSize(), scrimAlpha = 0.46f)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvArtwork(url = track.thumbnailUrl, size = 150.dp, shape = TvCardShape)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(track.title, style = TvText.Hero, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(track.artist, style = TvText.Section.copy(color = TvColors.TextSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvPillButton(
                        text = stringResource(R.string.play),
                        icon = Icons.Default.PlayArrow,
                        selected = true,
                        onClick = onPlay,
                    )
                    if (onOpenArtist != null) {
                        TvPillButton(text = "View Artist", onClick = onOpenArtist)
                    }
                }
            }
        }
    }
}

private fun YTItem.subtitleText(): String? = when (this) {
    is SongItem -> artists.joinToString(", ") { it.name }
    is AlbumItem -> artists?.joinToString(", ") { it.name } ?: year?.toString()
    is PlaylistItem -> author?.name ?: songCountText
    is ArtistItem -> "Artist"
}
