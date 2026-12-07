package com.mochyy.mochymusic.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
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
import com.mochyy.mochymusic.tv.data.TvSavedArtist
import com.mochyy.mochymusic.tv.data.TvSavedCollection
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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

private data class TvHeroCarouselSlide(
    val id: String,
    val eyebrow: String,
    val title: String,
    val subtitle: String,
    val actionLabel: String,
    val accentColor: Color,
    val thumbnailUrl: String?,
    val onLongClick: (() -> Unit)? = null,
    val onClick: () -> Unit,
)

private data class TvCuratedHomeRows(
    val genreName: String = "Pop",
    val genreTracks: List<TvTrack> = emptyList(),
    val liveVideos: List<TvTrack> = emptyList(),
    val latestFromArtists: List<YTItem> = emptyList(),
    val artistName: String = "",
    val moreLikeArtist: List<YTItem> = emptyList(),
    val musicVideosForYou: List<TvTrack> = emptyList(),
)

@Composable
fun TvHomeScreen(
    currentTrack: TvTrack?,
    recentTracks: List<TvTrack>,
    likedTracks: List<TvTrack>,
    followedArtists: List<TvSavedArtist> = emptyList(),
    savedCollections: List<TvSavedCollection> = emptyList(),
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
    var curatedRows by remember { mutableStateOf(TvCuratedHomeRows()) }
    val scope = rememberCoroutineScope()

    val recentMusic = remember(recentTracks) { recentTracks.filterNot { it.isVideo } }
    val likedMusic = remember(likedTracks) { likedTracks.filterNot { it.isVideo } }

    val topArtistName = remember(recentMusic, likedMusic, followedArtists) {
        detectTopArtistName(recentMusic, likedMusic, followedArtists)
    }
    val inferredGenre = remember(recentMusic, likedMusic, topArtistName) {
        inferUserGenre(recentMusic + likedMusic, topArtistName)
    }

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

    // Fetch the 5 personalized Indonesian Home sections in parallel on IO
    LaunchedEffect(topArtistName, inferredGenre) {
        val artistAnchor = topArtistName ?: "Top Hits"
        val fetched = withContext(Dispatchers.IO) {
            coroutineScope {
                val genreJob = async {
                    runCatching {
                        YouTube.search("$inferredGenre top songs", YouTube.SearchFilter.FILTER_SONG).getOrNull()
                            ?.items.orEmpty()
                            .filterIsInstance<SongItem>()
                            .filterNot { it.isVideoSong }
                            .map { it.toTvTrack() }
                            .distinctBy { it.id }
                            .take(12)
                    }.getOrDefault(emptyList())
                }
                val liveJob = async {
                    val liveQuery = if (topArtistName != null) "$topArtistName live performance" else "live concert performance"
                    runCatching {
                        YouTube.search(liveQuery, YouTube.SearchFilter.FILTER_VIDEO).getOrNull()
                            ?.items.orEmpty()
                            .filterIsInstance<SongItem>()
                            .map { it.toTvTrack().copy(isVideo = true) }
                            .distinctBy { it.id }
                            .take(12)
                    }.getOrDefault(emptyList())
                }
                val latestJob = async {
                    val latestQuery = if (topArtistName != null) "$topArtistName new release" else "new music releases"
                    val albums = runCatching {
                        YouTube.search(latestQuery, YouTube.SearchFilter.FILTER_ALBUM).getOrNull()
                            ?.items.orEmpty()
                            .filterIsInstance<AlbumItem>()
                            .take(6)
                    }.getOrDefault(emptyList())
                    val songs = runCatching {
                        YouTube.search(latestQuery, YouTube.SearchFilter.FILTER_SONG).getOrNull()
                            ?.items.orEmpty()
                            .filterIsInstance<SongItem>()
                            .filterNot { it.isVideoSong }
                            .take(6)
                    }.getOrDefault(emptyList())
                    (albums + songs).distinctBy { it.id }.take(12)
                }
                val similarJob = async {
                    val similarArtists = runCatching {
                        YouTube.search("artists like $artistAnchor", YouTube.SearchFilter.FILTER_ARTIST).getOrNull()
                            ?.items.orEmpty()
                            .filterIsInstance<ArtistItem>()
                            .filterNot { it.title.equals(topArtistName, ignoreCase = true) }
                            .take(6)
                    }.getOrDefault(emptyList())
                    val similarSongs = runCatching {
                        YouTube.search("$artistAnchor mix", YouTube.SearchFilter.FILTER_SONG).getOrNull()
                            ?.items.orEmpty()
                            .filterIsInstance<SongItem>()
                            .filterNot { it.isVideoSong }
                            .take(8)
                    }.getOrDefault(emptyList())
                    (similarArtists + similarSongs).distinctBy { it.id }.take(12)
                }
                val mvJob = async {
                    val mvQuery = if (topArtistName != null) "$topArtistName official music video" else "official music video"
                    runCatching {
                        YouTube.search(mvQuery, YouTube.SearchFilter.FILTER_VIDEO).getOrNull()
                            ?.items.orEmpty()
                            .filterIsInstance<SongItem>()
                            .map { it.toTvTrack().copy(isVideo = true) }
                            .distinctBy { it.id }
                            .take(12)
                    }.getOrDefault(emptyList())
                }

                TvCuratedHomeRows(
                    genreName = inferredGenre,
                    genreTracks = genreJob.await(),
                    liveVideos = liveJob.await(),
                    latestFromArtists = latestJob.await(),
                    artistName = topArtistName ?: inferredGenre,
                    moreLikeArtist = similarJob.await(),
                    musicVideosForYou = mvJob.await(),
                )
            }
        }
        curatedRows = fetched
    }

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

    val homeVideoSongs = remember(homePage) {
        homePage?.sections
            ?.asSequence()
            ?.flatMap { it.items.asSequence() }
            ?.filterIsInstance<SongItem>()
            ?.filter { it.isVideoSong }
            ?.map { it.toTvTrack().copy(isVideo = true) }
            ?.distinctBy { it.id }
            ?.toList()
            .orEmpty()
    }

    val personalizedMixes = remember(recentMusic, likedMusic, homeMusicSongs) {
        buildPersonalizedMixes(recentMusic, likedMusic, homeMusicSongs)
    }

    val featuredPlaylist = remember(homePage) {
        homePage?.sections
            ?.asSequence()
            ?.flatMap { it.items.asSequence() }
            ?.filterIsInstance<PlaylistItem>()
            ?.firstOrNull()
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

    // Mandatory Top Carousel Slide: Continue, Back in Rotation, From your playlist,
    // Summon speed dial, Gacha Here Random plays, Because you listen to...
    val heroSlides = remember(
        currentTrack,
        recentTracks,
        recentMusic,
        likedMusic,
        savedCollections,
        homeMusicSongs,
        featuredPlaylist,
        topArtistName,
        curatedRows.genreTracks,
    ) {
        val allMusicPool = (recentMusic + likedMusic + homeMusicSongs + curatedRows.genreTracks).distinctBy { it.id }
        val usedCovers = HashSet<String>()
        fun pickCover(vararg candidates: String?): String? {
            val fresh = candidates.firstOrNull { !it.isNullOrBlank() && it !in usedCovers }
                ?: candidates.firstOrNull { !it.isNullOrBlank() }
            fresh?.let { usedCovers.add(it) }
            return fresh
        }

        val continueTrack = currentTrack ?: recentTracks.firstOrNull() ?: allMusicPool.firstOrNull()
        val rotationPool = (recentMusic.drop(2) + likedMusic + recentMusic + allMusicPool).distinctBy { it.id }.take(20)
        val savedPlaylist = savedCollections.firstOrNull { !it.isAlbum } ?: savedCollections.firstOrNull()
        val speedDialPool = (recentMusic.take(6) + likedMusic.take(6) + allMusicPool).distinctBy { it.id }.take(9)
        val becauseArtist = topArtistName ?: curatedRows.genreName
        val becausePool = (
            allMusicPool.filter { it.artist.contains(becauseArtist, ignoreCase = true) } +
                curatedRows.genreTracks +
                allMusicPool
            ).distinctBy { it.id }.take(18)

        buildList {
            // 1. Continue
            add(
                TvHeroCarouselSlide(
                    id = "slide_continue",
                    eyebrow = "CONTINUE",
                    title = continueTrack?.title ?: "Lanjutkan Mendengarkan",
                    subtitle = continueTrack?.artist ?: "Buka lagu terakhir yang kamu putar",
                    actionLabel = if (currentTrack != null) "Lanjutkan" else "Putar",
                    accentColor = Color(0xFFFB7185),
                    thumbnailUrl = pickCover(continueTrack?.thumbnailUrl),
                    onLongClick = continueTrack?.let { t -> { onTrackLongClick(t) } },
                    onClick = {
                        when {
                            currentTrack != null -> onOpenPlayer()
                            continueTrack != null -> onPlayTrack(continueTrack)
                        }
                    },
                ),
            )

            // 2. Back in Rotation
            add(
                TvHeroCarouselSlide(
                    id = "slide_rotation",
                    eyebrow = "BACK IN ROTATION",
                    title = "Back in Rotation",
                    subtitle = rotationPool.take(3).joinToString(" · ") { it.artist.substringBefore(",") }
                        .ifBlank { "Lagu favorit yang siap diputar lagi" },
                    actionLabel = "Putar Mix",
                    accentColor = Color(0xFF60A5FA),
                    thumbnailUrl = pickCover(
                        rotationPool.firstOrNull()?.thumbnailUrl,
                        rotationPool.getOrNull(1)?.thumbnailUrl,
                    ),
                    onClick = {
                        if (rotationPool.isNotEmpty()) onPlayTracks(rotationPool, 0)
                    },
                ),
            )

            // 3. From your playlist
            add(
                TvHeroCarouselSlide(
                    id = "slide_playlist",
                    eyebrow = "FROM YOUR PLAYLIST",
                    title = savedPlaylist?.title ?: featuredPlaylist?.title ?: "From your playlist",
                    subtitle = when {
                        savedPlaylist != null -> savedPlaylist.subtitle.ifBlank { "Koleksi tersimpan di Library kamu" }
                        likedMusic.isNotEmpty() -> "${likedMusic.size} lagu disukai siap diputar"
                        featuredPlaylist != null -> featuredPlaylist.author?.name ?: "Playlist pilihan"
                        else -> "Buka playlist favorit kamu"
                    },
                    actionLabel = if (savedPlaylist != null || featuredPlaylist != null) "Buka Playlist" else "Putar Favorit",
                    accentColor = Color(0xFFA78BFA),
                    thumbnailUrl = pickCover(
                        savedPlaylist?.thumbnailUrl,
                        likedMusic.firstOrNull()?.thumbnailUrl,
                        featuredPlaylist?.thumbnail,
                    ),
                    onClick = {
                        when {
                            savedPlaylist != null -> if (savedPlaylist.isAlbum) onOpenAlbum(savedPlaylist.id) else onOpenPlaylist(savedPlaylist.id)
                            likedMusic.isNotEmpty() -> onPlayTracks(likedMusic, 0)
                            featuredPlaylist != null -> onOpenPlaylist(featuredPlaylist.id)
                            allMusicPool.isNotEmpty() -> onPlayTracks(allMusicPool, 0)
                        }
                    },
                ),
            )

            // 4. Summon speed dial
            add(
                TvHeroCarouselSlide(
                    id = "slide_speed_dial",
                    eyebrow = "SUMMON SPEED DIAL",
                    title = "Summon Speed Dial",
                    subtitle = if (speedDialPool.isNotEmpty()) {
                        "${speedDialPool.size} pilihan cepat · ${speedDialPool.take(2).joinToString(", ") { it.title }}"
                    } else {
                        "Akses instan ke lagu andalanmu"
                    },
                    actionLabel = "Panggil Cepat",
                    accentColor = Color(0xFF34D399),
                    thumbnailUrl = pickCover(
                        speedDialPool.getOrNull(1)?.thumbnailUrl,
                        speedDialPool.firstOrNull()?.thumbnailUrl,
                    ),
                    onClick = {
                        if (speedDialPool.isNotEmpty()) onPlayTracks(speedDialPool, 0)
                    },
                ),
            )

            // 5. Gacha Here Random plays
            add(
                TvHeroCarouselSlide(
                    id = "slide_gacha",
                    eyebrow = "GACHA HERE RANDOM PLAYS",
                    title = "Gacha Here Random Plays",
                    subtitle = "Acak lagu kejutan setiap kali ditekan — temukan vibe baru!",
                    actionLabel = "Gacha Putar",
                    accentColor = Color(0xFFFBBF24),
                    thumbnailUrl = pickCover(
                        allMusicPool.getOrNull(3)?.thumbnailUrl,
                        allMusicPool.lastOrNull()?.thumbnailUrl,
                    ),
                    onClick = {
                        if (allMusicPool.isNotEmpty()) {
                            onPlayTracks(allMusicPool.shuffled(), 0)
                        }
                    },
                ),
            )

            // 6. Because you listen to...
            add(
                TvHeroCarouselSlide(
                    id = "slide_because",
                    eyebrow = "BECAUSE YOU LISTEN TO",
                    title = "Because you listen to $becauseArtist",
                    subtitle = "Pilihan spesial yang nyambung dengan selera $becauseArtist",
                    actionLabel = "Putar Radio",
                    accentColor = Color(0xFFF472B6),
                    thumbnailUrl = pickCover(
                        becausePool.firstOrNull()?.thumbnailUrl,
                        becausePool.getOrNull(1)?.thumbnailUrl,
                    ),
                    onClick = {
                        if (becausePool.isNotEmpty()) onPlayTracks(becausePool, 0)
                    },
                ),
            )
        }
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

    val combinedMusicVideos = remember(curatedRows.musicVideosForYou, homeVideoSongs) {
        (curatedRows.musicVideosForYou + homeVideoSongs).distinctBy { it.id }.take(14)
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
            // Mandatory Top Section: Hero Carousel Slide
            item(key = "hero_carousel_slide") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    items(heroSlides, key = { it.id }) { slide ->
                        TvHeroSlideCard(slide = slide)
                    }
                }
            }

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

            // Section 1: Karena Anda mendengarkan $genre
            if (curatedRows.genreTracks.isNotEmpty()) {
                item(key = "curated_genre") {
                    TvTrackRowSection(
                        title = "Karena Anda mendengarkan ${curatedRows.genreName}",
                        tracks = curatedRows.genreTracks,
                        onPlayTrack = onPlayTrack,
                        onTrackLongClick = onTrackLongClick,
                    )
                }
            }

            // Section 2: Pertunjukan Langsung
            if (curatedRows.liveVideos.isNotEmpty()) {
                item(key = "curated_live") {
                    TvTrackRowSection(
                        title = "Pertunjukan Langsung",
                        tracks = curatedRows.liveVideos,
                        badgeOverride = "LIVE",
                        onPlayTrack = onPlayTrack,
                        onTrackLongClick = onTrackLongClick,
                    )
                }
            }

            // Section 3: Terbaru dari artis Anda
            if (curatedRows.latestFromArtists.isNotEmpty()) {
                item(key = "curated_latest_artists") {
                    TvYtItemRowSection(
                        title = "Terbaru dari artis Anda",
                        items = curatedRows.latestFromArtists,
                        onPlayTrack = onPlayTrack,
                        onTrackLongClick = onTrackLongClick,
                        onOpenAlbum = onOpenAlbum,
                        onOpenPlaylist = onOpenPlaylist,
                        onOpenArtist = onOpenArtist,
                    )
                }
            }

            // Section 4: Lainnya seperti $artist
            if (curatedRows.moreLikeArtist.isNotEmpty() && curatedRows.artistName.isNotBlank()) {
                item(key = "curated_more_like_artist") {
                    TvYtItemRowSection(
                        title = "Lainnya seperti ${curatedRows.artistName}",
                        items = curatedRows.moreLikeArtist,
                        onPlayTrack = onPlayTrack,
                        onTrackLongClick = onTrackLongClick,
                        onOpenAlbum = onOpenAlbum,
                        onOpenPlaylist = onOpenPlaylist,
                        onOpenArtist = onOpenArtist,
                    )
                }
            }

            // Section 5: Video musik untuk Anda
            if (combinedMusicVideos.isNotEmpty()) {
                item(key = "curated_music_videos") {
                    TvTrackRowSection(
                        title = "Video musik untuk Anda",
                        tracks = combinedMusicVideos,
                        badgeOverride = "VIDEO",
                        onPlayTrack = onPlayTrack,
                        onTrackLongClick = onTrackLongClick,
                    )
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
                    TvYtItemRowSection(
                        title = section.title,
                        items = section.items,
                        onPlayTrack = onPlayTrack,
                        onTrackLongClick = onTrackLongClick,
                        onOpenAlbum = onOpenAlbum,
                        onOpenPlaylist = onOpenPlaylist,
                        onOpenArtist = onOpenArtist,
                    )
                }
            }
        }
    }
}

@Composable
private fun TvHeroSlideCard(slide: TvHeroCarouselSlide) {
    val shape = RoundedCornerShape(22.dp)
    val context = LocalContext.current
    val artPx = with(LocalDensity.current) { 146.dp.toPx().roundToInt() }.coerceIn(220, 512)
    var source by remember(slide.thumbnailUrl, artPx) {
        mutableStateOf(slide.thumbnailUrl?.let { largerTvArtwork(it, artPx) })
    }
    val request = remember(context, source, artPx) {
        source?.let { ImageRequest.Builder(context).data(it).size(artPx).build() }
    }

    Box(
        modifier = Modifier
            .width(500.dp)
            .height(186.dp)
            .tvFocusable(shape = shape, scaleOnFocus = 1.03f, onLongClick = slide.onLongClick, onClick = slide.onClick)
            .background(Color(0xFF17171E))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape),
    ) {
        TvAmbientBackdrop(
            artworkUrl = slide.thumbnailUrl,
            scrimAlpha = 0.42f,
            animated = false,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0xFF0E0E14).copy(alpha = 0.90f),
                        0.62f to Color(0xFF12121A).copy(alpha = 0.72f),
                        1.0f to Color(0xFF101016).copy(alpha = 0.35f),
                    ),
                ),
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = slide.eyebrow,
                        style = TvText.Badge.copy(
                            color = slide.accentColor,
                            letterSpacing = 0.8.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = slide.title,
                        style = TvText.Title.copy(fontSize = 22.sp, lineHeight = 26.sp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = slide.subtitle,
                        style = TvText.Sub.copy(color = Color.White.copy(alpha = 0.76f)),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = slide.actionLabel,
                        style = TvText.Sub.copy(fontWeight = FontWeight.SemiBold, color = Color.White),
                        maxLines = 1,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(146.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(TvColors.Surface)
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (request != null) {
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onError = {
                            val orig = slide.thumbnailUrl
                            if (orig != null && source != null) {
                                fallbackTvArtwork(orig, source!!)?.let { next -> source = next }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    MochyBrandMark(size = 44.dp, tint = slide.accentColor)
                }
            }
        }
    }
}

@Composable
private fun TvTrackRowSection(
    title: String,
    tracks: List<TvTrack>,
    badgeOverride: String? = null,
    onPlayTrack: (TvTrack) -> Unit,
    onTrackLongClick: (TvTrack) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = TvText.Section)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(tracks, key = { "${title}_${it.id}" }) { track ->
                TvMediaCard(
                    title = track.title,
                    subtitle = track.artist,
                    thumbnailUrl = track.thumbnailUrl,
                    badge = badgeOverride ?: if (track.isVideo) "VIDEO" else null,
                    size = 152.dp,
                    onLongClick = { onTrackLongClick(track) },
                    onClick = { onPlayTrack(track) },
                )
            }
        }
    }
}

@Composable
private fun TvYtItemRowSection(
    title: String,
    items: List<YTItem>,
    onPlayTrack: (TvTrack) -> Unit,
    onTrackLongClick: (TvTrack) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = TvText.Section)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            itemsIndexed(items, key = { idx, item -> "${title}_${item.id}#$idx" }) { _, item ->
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

private fun detectTopArtistName(
    recent: List<TvTrack>,
    liked: List<TvTrack>,
    followed: List<TvSavedArtist>,
): String? {
    val scores = HashMap<String, Float>()
    val names = HashMap<String, String>()
    followed.forEach { a ->
        val key = a.name.trim().lowercase()
        if (key.isNotBlank()) {
            scores[key] = (scores[key] ?: 0f) + 2.5f
            names.putIfAbsent(key, a.name.trim())
        }
    }
    liked.forEach { t ->
        val primary = t.artist.substringBefore(",").trim()
        val key = primary.lowercase()
        if (key.isNotBlank()) {
            scores[key] = (scores[key] ?: 0f) + 3.0f
            names.putIfAbsent(key, primary)
        }
    }
    recent.forEachIndexed { idx, t ->
        val primary = t.artist.substringBefore(",").trim()
        val key = primary.lowercase()
        if (key.isNotBlank()) {
            scores[key] = (scores[key] ?: 0f) + (2.2f / (1f + idx * 0.18f))
            names.putIfAbsent(key, primary)
        }
    }
    val topKey = scores.entries.maxByOrNull { it.value }?.key ?: return null
    return names[topKey]
}

private fun inferUserGenre(tracks: List<TvTrack>, topArtist: String?): String {
    val sample = (tracks.take(20).joinToString(" ") { "${it.artist} ${it.title}" } + " " + topArtist.orEmpty()).lowercase()
    val hasHangul = sample.any { it in '\uAC00'..'\uD7A3' }
    val hasKana = sample.any { it in '\u3040'..'\u30FF' }
    val kpopArtists = listOf(
        "aespa", "illit", "ateez", "nct", "bts", "blackpink", "newjeans", "seventeen",
        "twice", "exo", "stray kids", "le sserafim", "ive", "txt", "tomorrow x together",
        "enhypen", "itzy", "red velvet", "riize", "babymonster", "kiss of life", "iu",
        "jung kook", "jimin", "taeyeon", "g-idle", "(g)i-dle", "nmixx", "zerobaseone", "boynextdoor",
    )
    val indoArtists = listOf(
        "tulus", "hindia", "nadin amizah", "bernadya", "mahalini", "tiara andini",
        "rizky febian", "feast", "sheila on 7", "dewa 19", "the groove", "maliq",
        "sal priadi", "pamungkas", "yura yunita", "juicy luicy", "raisa", "isiana",
    )
    return when {
        hasHangul || kpopArtists.any { it in sample } -> "K-Pop"
        hasKana || listOf("yoasobi", "ado", "kenshi yonezu", "fujii kaze", "radwimps", "official hige").any { it in sample } -> "J-Pop"
        indoArtists.any { it in sample } -> "Pop Indonesia"
        listOf("ncs", "nocopyrightsounds", "alan walker", "marshmello", "martin garrix", "edm", "dubstep").any { it in sample } -> "Electronic"
        listOf("kendrick", "drake", "travis scott", "eminem", "sza", "metro boomin", "hip-hop", "rap").any { it in sample } -> "Hip-Hop & R&B"
        listOf("weeknd", "frank ocean", "daniel caesar", "keshi", "joji", "r&b").any { it in sample } -> "R&B"
        listOf("linkin park", "coldplay", "radiohead", "arctic monkeys", "one ok rock", "rock").any { it in sample } -> "Rock"
        else -> "Pop"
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
