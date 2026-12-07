package com.mochyy.mochymusic.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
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
import kotlin.math.roundToInt

private data class TvPersonalizedMix(
    val id: String,
    val eyebrow: String,
    val title: String,
    val subtitle: String,
    val tracks: List<TvTrack>,
)

private data class TvTopPickItem(
    val id: String,
    val eyebrow: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val badge: String? = null,
    val onLongClick: (() -> Unit)? = null,
    val onClick: () -> Unit,
)

@Composable
fun TvHomeScreen(
    currentTrack: TvTrack?,
    recentTracks: List<TvTrack>,
    likedTracks: List<TvTrack>,
    onOpenPlayer: () -> Unit,
    onPlayTrack: (TvTrack) -> Unit,
    onPlayTracks: (List<TvTrack>, Int) -> Unit,
    onTrackLongClick: (TvTrack) -> Unit = {},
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

    // Music mixes strictly use pure audio/discography tracks (never mix in MVs)
    val homeMusicSongs = remember(homePage) {
        homePage?.sections
            ?.asSequence()
            ?.flatMap { it.items.asSequence() }
            ?.filterIsInstance<SongItem>()
            ?.filterNot { it.isVideoSong }
            ?.map { it.toTvTrack() }
            ?.distinctBy { it.id }
            ?.toList()
            .orEmpty()
    }

    val recentMusic = remember(recentTracks) { recentTracks.filterNot { it.isVideo } }
    val likedMusic = remember(likedTracks) { likedTracks.filterNot { it.isVideo } }

    val personalizedMixes = remember(recentMusic, likedMusic, homeMusicSongs) {
        buildPersonalizedMixes(recentMusic, likedMusic, homeMusicSongs)
    }

    val featuredHomeItems = remember(homePage) {
        homePage?.sections
            ?.asSequence()
            ?.flatMap { it.items.asSequence() }
            ?.filter { it is AlbumItem || it is PlaylistItem || (it is SongItem && !it.isVideoSong) }
            ?.distinctBy { it.id }
            ?.take(3)
            ?.toList()
            .orEmpty()
    }

    val continueLabel = stringResource(R.string.continue_listening)
    val topPicks = remember(currentTrack, personalizedMixes, featuredHomeItems, continueLabel) {
        val usedCovers = HashSet<String>()
        buildList {
            if (currentTrack != null) {
                currentTrack.thumbnailUrl?.let { usedCovers.add(it) }
                add(
                    TvTopPickItem(
                        id = "pick_continue_${currentTrack.id}",
                        eyebrow = continueLabel,
                        title = currentTrack.title,
                        subtitle = currentTrack.artist,
                        thumbnailUrl = currentTrack.thumbnailUrl,
                        badge = if (currentTrack.isVideo) "VIDEO" else null,
                        onLongClick = { onTrackLongClick(currentTrack) },
                        onClick = onOpenPlayer,
                    ),
                )
            }
            personalizedMixes.forEach { mix ->
                val thumb = mix.tracks.firstOrNull { !it.thumbnailUrl.isNullOrBlank() && it.thumbnailUrl !in usedCovers }?.thumbnailUrl
                    ?: mix.tracks.firstOrNull()?.thumbnailUrl
                thumb?.let { usedCovers.add(it) }
                add(
                    TvTopPickItem(
                        id = mix.id,
                        eyebrow = mix.eyebrow,
                        title = mix.title,
                        subtitle = mix.subtitle,
                        thumbnailUrl = thumb,
                        onClick = { onPlayTracks(mix.tracks, 0) },
                    ),
                )
            }
            featuredHomeItems.forEachIndexed { idx, item ->
                if (size >= 6) return@forEachIndexed
                add(
                    TvTopPickItem(
                        id = "pick_home_${item.id}_$idx",
                        eyebrow = when (item) {
                            is AlbumItem -> "New Release"
                            is PlaylistItem -> "Featured Playlist"
                            else -> "Picked For You"
                        },
                        title = item.title,
                        subtitle = item.subtitleText().orEmpty(),
                        thumbnailUrl = item.thumbnail,
                        onLongClick = if (item is SongItem) {
                            { onTrackLongClick(item.toTvTrack()) }
                        } else null,
                        onClick = {
                            when (item) {
                                is SongItem -> onPlayTrack(item.toTvTrack())
                                is AlbumItem -> onOpenAlbum(item.browseId)
                                is PlaylistItem -> onOpenPlaylist(item.id)
                                is ArtistItem -> onOpenArtist(item.id)
                            }
                        },
                    ),
                )
            }
        }
    }

    val backdropArt = currentTrack?.thumbnailUrl
        ?: recentTracks.firstOrNull()?.thumbnailUrl
        ?: topPicks.firstOrNull()?.thumbnailUrl

    Box(modifier = Modifier.fillMaxSize()) {
        TvAmbientBackdrop(
            artworkUrl = backdropArt,
            scrimAlpha = 0.72f,
            animated = false,
            topGlowOnly = true,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = TvSpace.OverscanX,
                end = TvSpace.OverscanX,
                top = TvSpace.TopBarOverlayOffset,
                bottom = 48.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            if (topPicks.isNotEmpty()) {
                item(key = "top_picks") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Top Picks",
                            style = TvText.Title.copy(fontSize = 22.sp, lineHeight = 26.sp),
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            items(topPicks, key = { it.id }) { pick ->
                                TvEditorialCard(item = pick)
                            }
                        }
                    }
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
                                    badge = if (track.isVideo) "VIDEO" else null,
                                    size = 148.dp,
                                    onLongClick = { onTrackLongClick(track) },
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
                if (sections.isEmpty() && topPicks.isEmpty()) {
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
                                    badge = when {
                                        item is SongItem && item.isVideoSong -> "VIDEO"
                                        item is AlbumItem -> "ALBUM"
                                        item is PlaylistItem -> "PLAYLIST"
                                        else -> null
                                    },
                                    onLongClick = if (item is SongItem) {
                                        { onTrackLongClick(item.toTvTrack()) }
                                    } else null,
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

/**
 * Tall editorial poster card inspired by Apple Music tvOS Top Picks:
 * eyebrow label above the card, crisp edge-to-edge artwork on top, color-tinted footer below.
 */
@Composable
private fun TvEditorialCard(item: TvTopPickItem) {
    val cardWidth = 212.dp
    val shape = RoundedCornerShape(18.dp)
    val context = LocalContext.current
    val artPx = with(LocalDensity.current) { cardWidth.toPx().roundToInt() }.coerceIn(240, 640)
    var source by remember(item.thumbnailUrl, artPx) {
        mutableStateOf(item.thumbnailUrl?.let { largerTvArtwork(it, artPx) })
    }
    val request = remember(context, source, artPx) {
        source?.let { ImageRequest.Builder(context).data(it).size(artPx).build() }
    }

    Column(
        modifier = Modifier.width(cardWidth),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = item.eyebrow,
            style = TvText.Sub.copy(fontSize = 13.sp, color = TvColors.TextSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Column(
            modifier = Modifier
                .width(cardWidth)
                .tvFocusable(shape = shape, scaleOnFocus = 1.04f, onLongClick = item.onLongClick, onClick = item.onClick)
                .background(TvColors.Card)
                .border(1.dp, Color.White.copy(alpha = 0.12f), shape),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(192.dp)
                    .background(TvColors.Surface),
            ) {
                if (request != null) {
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onError = {
                            val orig = item.thumbnailUrl
                            if (orig != null && source != null) {
                                fallbackTvArtwork(orig, source!!)?.let { next -> source = next }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (!item.badge.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    ) {
                        Text(item.badge, style = TvText.Badge, maxLines = 1)
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp),
                contentAlignment = Alignment.Center,
            ) {
                TvAmbientBackdrop(
                    artworkUrl = item.thumbnailUrl,
                    scrimAlpha = 0.48f,
                    animated = false,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = item.title,
                        style = TvText.Item.copy(fontWeight = FontWeight.Bold, color = Color.White),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.subtitle.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.subtitle,
                            style = TvText.Sub.copy(color = Color.White.copy(alpha = 0.76f)),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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

    // Affinity model: combine liked weight + recency-decayed listening history per artist
    val artistAffinity = HashMap<String, Float>()
    val artistDisplayName = HashMap<String, String>()
    liked.forEach { t ->
        val primary = t.artist.substringBefore(",").trim()
        val key = primary.lowercase()
        if (key.isNotBlank()) {
            artistAffinity[key] = (artistAffinity[key] ?: 0f) + 3.0f
            artistDisplayName.putIfAbsent(key, primary)
        }
    }
    recent.forEachIndexed { idx, t ->
        val primary = t.artist.substringBefore(",").trim()
        val key = primary.lowercase()
        if (key.isNotBlank()) {
            artistAffinity[key] = (artistAffinity[key] ?: 0f) + (2.2f / (1f + idx * 0.18f))
            artistDisplayName.putIfAbsent(key, primary)
        }
    }

    fun affinityScore(track: TvTrack): Float {
        val key = track.artist.substringBefore(",").trim().lowercase()
        return artistAffinity[key] ?: 0f
    }

    fun diversify(pool: List<TvTrack>, maxPerArtist: Int = 2, limit: Int = 20): List<TvTrack> {
        val seenIds = HashSet<String>()
        val artistCounts = HashMap<String, Int>()
        val result = ArrayList<TvTrack>(limit)
        for (t in pool) {
            if (!seenIds.add(t.id)) continue
            val key = t.artist.substringBefore(",").trim().lowercase()
            val cnt = artistCounts[key] ?: 0
            if (cnt >= maxPerArtist) continue
            artistCounts[key] = cnt + 1
            result.add(t)
            if (result.size >= limit) break
        }
        return result
    }

    val rankedCandidates = (liked.take(10) + recent.take(12) + homeSongs)
        .distinctBy { it.id }
        .sortedByDescending { affinityScore(it) }

    val dailyPool = diversify(rankedCandidates, maxPerArtist = 2, limit = 20)
    if (dailyPool.size >= 3) {
        val artists = dailyPool.map { it.artist.substringBefore(",").trim() }.distinct().take(3).joinToString(", ")
        mixes.add(
            TvPersonalizedMix(
                id = "mix_daily",
                eyebrow = "Made For You",
                title = "Daily Mix",
                subtitle = artists,
                tracks = dailyPool,
            ),
        )
    }

    // Artist Spotlight Mix (just like Apple Music "Featuring <Top Artist>")
    val topArtistEntry = artistAffinity.entries.maxByOrNull { it.value }
    if (topArtistEntry != null && topArtistEntry.value >= 2.2f) {
        val topKey = topArtistEntry.key
        val topName = artistDisplayName[topKey] ?: topKey
        val spotlightTracks = diversify(
            (recent + liked + homeSongs).filter { it.artist.lowercase().contains(topKey) } +
                rankedCandidates.filterNot { it.artist.lowercase().contains(topKey) },
            maxPerArtist = 4,
            limit = 18,
        )
        if (spotlightTracks.size >= 3) {
            mixes.add(
                TvPersonalizedMix(
                    id = "mix_spotlight_$topKey",
                    eyebrow = "Featuring $topName",
                    title = "$topName & Similar",
                    subtitle = "Tailored from your taste",
                    tracks = spotlightTracks,
                ),
            )
        }
    }

    val repeatPool = diversify(recent + liked, maxPerArtist = 3, limit = 18)
    if (repeatPool.size >= 3) {
        mixes.add(
            TvPersonalizedMix(
                id = "mix_repeat",
                eyebrow = "Heavy Rotation",
                title = "On Repeat",
                subtitle = "Your recent favorites",
                tracks = repeatPool,
            ),
        )
    }

    val heardIds = (recent + liked).mapTo(HashSet()) { it.id }
    val unheardRanked = homeSongs.filterNot { it.id in heardIds }.sortedByDescending { affinityScore(it) }
    val discoverPool = diversify(unheardRanked + homeSongs, maxPerArtist = 1, limit = 20)
    if (discoverPool.size >= 3) {
        mixes.add(
            TvPersonalizedMix(
                id = "mix_discover",
                eyebrow = "Discover",
                title = "Discover Mix",
                subtitle = "Fresh picks · ${discoverPool.size} tracks",
                tracks = discoverPool,
            ),
        )
    }

    if (liked.size >= 3) {
        mixes.add(
            TvPersonalizedMix(
                id = "mix_liked",
                eyebrow = "Favorites",
                title = "Favorites Shuffle",
                subtitle = "${liked.size} liked songs",
                tracks = liked.shuffled().take(25),
            ),
        )
    }

    return mixes
}

private fun YTItem.subtitleText(): String? = when (this) {
    is SongItem -> artists.joinToString(", ") { it.name }
    is AlbumItem -> artists?.joinToString(", ") { it.name } ?: year?.toString()
    is PlaylistItem -> author?.name ?: songCountText
    is ArtistItem -> "Artist"
}
