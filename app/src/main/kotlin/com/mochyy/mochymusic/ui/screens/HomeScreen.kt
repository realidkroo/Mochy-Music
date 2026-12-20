// HomeScreen.kt

package com.mochyy.mochymusic.ui.screens

import com.mochyy.mochymusic.ui.component.lookCover
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.ui.component.GlassPillBackground
import com.mochyy.mochymusic.ui.component.ProgressiveGlassBackground
import com.mochyy.mochymusic.ui.component.BlurDirection
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchStrategy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import com.mochyy.mochymusic.ui.component.BlurEffectCache
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.TransformOrigin

import androidx.compose.ui.text.font.FontWeight

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import androidx.compose.animation.core.tween
import com.mochyy.mochymusic.module.catalog.AlbumItem
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.WatchEndpoint
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.constants.HomeStyle
import com.mochyy.mochymusic.constants.HomeStyleKey
import com.mochyy.mochymusic.constants.HomeHiddenSectionsKey
import com.mochyy.mochymusic.constants.HomeSectionOrderKey
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.ui.screens.profiles.rememberProfilePopupAnchor
import com.mochyy.mochymusic.constants.ThumbnailCornerRadius
import com.mochyy.mochymusic.db.entities.Album
import com.mochyy.mochymusic.db.entities.Artist
import com.mochyy.mochymusic.db.entities.LocalItem
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.models.ArtistGroup
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.playback.queues.YouTubeQueue
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.ArtistListCard
import com.mochyy.mochymusic.ui.component.BonesHost
import com.mochyy.mochymusic.ui.component.coverTintBackground
import com.mochyy.mochymusic.ui.component.HeroCarousel
import com.mochyy.mochymusic.ui.screens.recap.showRewarpStory
import com.mochyy.mochymusic.ui.screens.recap.showRewrapCard
import com.mochyy.mochymusic.ui.component.SpeedDialSheet
import com.mochyy.mochymusic.ui.screens.library.openLibraryItem
import com.mochyy.mochymusic.ui.component.HomeCardCornerRadius
import com.mochyy.mochymusic.ui.component.HomeCardSpacing
import com.mochyy.mochymusic.ui.component.HomeContentInset
import com.mochyy.mochymusic.ui.component.HomeCardHighlight
import com.mochyy.mochymusic.ui.component.HomeCompactTopBones
import com.mochyy.mochymusic.ui.component.HomeCoverCard
import com.mochyy.mochymusic.ui.component.HomeHopInCard
import com.mochyy.mochymusic.ui.component.HomeTopGlow
import com.mochyy.mochymusic.ui.component.homeRowHeight
import com.mochyy.mochymusic.ui.component.HomeSectionBones
import com.mochyy.mochymusic.ui.component.HeroCarouselBones
import com.mochyy.mochymusic.ui.launch.launchMarkTarget
import com.mochyy.mochymusic.ui.launch.launchRise
import com.mochyy.mochymusic.ui.launch.rememberLaunchHold
import com.mochyy.mochymusic.ui.launch.ReportLaunchHomeComposed
import com.mochyy.mochymusic.ui.component.HomeSectionTitle
import com.mochyy.mochymusic.ui.component.HomeTrackRow
import com.mochyy.mochymusic.ui.component.HomeVideoCard
import com.mochyy.mochymusic.utils.FeedVideoKind
import com.mochyy.mochymusic.utils.HomeVideo
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.viewmodels.HomeCategory
import com.mochyy.mochymusic.viewmodels.HomeMix
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.flow.drop
import com.mochyy.mochymusic.ui.component.LikedSongsThumbnail
import com.mochyy.mochymusic.ui.component.LocalBottomSheetPageState
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.PlaylistThumbnail
import com.mochyy.mochymusic.ui.component.RevealSeenState
import com.mochyy.mochymusic.ui.component.containerTransformSource
import com.mochyy.mochymusic.ui.component.rememberRevealSeenState
import com.mochyy.mochymusic.ui.component.revealOnAppear
import com.mochyy.mochymusic.ui.menu.AlbumMenu
import com.mochyy.mochymusic.ui.menu.ArtistMenu
import com.mochyy.mochymusic.ui.menu.SongMenu
import com.mochyy.mochymusic.ui.menu.YouTubeAlbumMenu
import com.mochyy.mochymusic.ui.menu.YouTubeArtistMenu
import com.mochyy.mochymusic.ui.menu.PlaylistMenu
import com.mochyy.mochymusic.ui.menu.YouTubePlaylistMenu
import com.mochyy.mochymusic.ui.menu.YouTubeSongMenu
import com.mochyy.mochymusic.ui.utils.SnapLayoutInfoProvider
import com.mochyy.mochymusic.ui.utils.resize
import com.mochyy.mochymusic.utils.joinByBullet
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.viewmodels.CommunityPlaylistItem
import com.mochyy.mochymusic.viewmodels.HomeViewModel
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.mochyy.mochymusic.ui.component.navigateToTab

sealed class HomeSection(val id: String) {
    data object RecentlyPlayed : HomeSection("recently_played")
    data object MostPlayed : HomeSection("most_played")
    data object History : HomeSection("history")
    data object DontForgetTheseSongs : HomeSection("dont_forget_these_songs")
    data object AccountPlaylists : HomeSection("account_playlists")
    data object Pinned : HomeSection("pinned")
    data object YourMixes : HomeSection("your_mixes")
    data object StyleMixes : HomeSection("style_mixes")
    data object FromTheCommunity : HomeSection("from_the_community")
    data object ArtistList : HomeSection("artist_list")
    data object AllTimeHits : HomeSection("all_time_hits")
    data object LiveShows : HomeSection("live_shows")
    data object MusicVideos : HomeSection("music_videos")
    data object RecommendedForYou : HomeSection("recommended_for_you")
    data class Category(val categoryId: String) : HomeSection("category_$categoryId")

    data class HomePageSection(val index: Int, val title: String) : HomeSection("home_page_section_${index}_$title")
}

/** a Home row that fades and slides up the first time it scrolls into view */
private fun LazyListScope.homeItem(
    key: String,
    revealSeen: RevealSeenState,
    contentType: String,
    content: @Composable () -> Unit,
) {
    item(key = key, contentType = contentType) {
        Box(modifier = Modifier.revealOnAppear(key, revealSeen, cascade = true)) {
            content()
        }
    }
}

// a row scrolling into view prefetches 2 cards by default, but 3 to 4 are showing, so the rest composed in the frame that revealed them
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun rememberCardRowState(): LazyListState =
    rememberLazyListState(prefetchStrategy = remember { LazyListPrefetchStrategy(nestedPrefetchItemCount = 4) })

// same for the song grids, which show about two columns of three rows
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun rememberTrackGridState(): LazyGridState =
    rememberLazyGridState(prefetchStrategy = remember { LazyGridPrefetchStrategy(nestedPrefetchItemCount = 6) })

/** a horizontally scrolling row of cards, lined up with the section title. cards cascade in once. */
@Composable
private fun <T> HomeCardRow(
    rowKey: String,
    items: List<T>,
    revealSeen: RevealSeenState,
    key: (T) -> Any,
    content: @Composable (T) -> Unit,
) {
    LazyRow(
        state = rememberCardRowState(),
        contentPadding = PaddingValues(horizontal = HomeContentInset),
        horizontalArrangement = Arrangement.spacedBy(HomeCardSpacing),
    ) {
        itemsIndexed(
            items = items,
            key = { _, item -> key(item) },
            contentType = { _, _ -> rowKey },
        ) { index, item ->
            Box(
                modifier = Modifier.revealOnAppear(
                    key = "$rowKey/${key(item)}",
                    seenState = revealSeen,
                    delayMillis = min(index, 4) * 60,
                )
            ) {
                content(item)
            }
        }
    }
}

/** the paged "list" and "Rank" sections: columns of three song rows */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun <T> HomeTrackGrid(
    items: List<T>,
    state: LazyGridState,
    rowSpacing: Dp,
    columnWidth: Dp,
    key: (Int, T) -> Any,
    content: @Composable (index: Int, item: T) -> Unit,
) {
    val rows = min(3, items.size)
    val snapLayoutInfoProvider = remember(state) {
        SnapLayoutInfoProvider(lazyGridState = state, positionInLayout = { _, _ -> 0f })
    }
    LazyHorizontalGrid(
        state = state,
        rows = GridCells.Fixed(rows),
        flingBehavior = rememberSnapFlingBehavior(snapLayoutInfoProvider),
        contentPadding = PaddingValues(horizontal = HomeContentInset),
        horizontalArrangement = Arrangement.spacedBy(39.dp),
        verticalArrangement = Arrangement.spacedBy(rowSpacing),
        modifier = Modifier
            .fillMaxWidth()
            .height(homeRowHeight() * rows + rowSpacing * (rows - 1)),
    ) {
        itemsIndexed(
            items = items,
            key = key,
            contentType = { _, _ -> "home_track_grid" },
        ) { index, item ->
            Box(modifier = Modifier.width(columnWidth)) {
                content(index, item)
            }
        }
    }
}

/** the listen now and hop in tops: room for the top bar, then the section over a glow of its own covers' colours */
@Composable
private fun HomeCompactTop(
    glowCoverUrls: List<String>,
    glowVisibility: () -> Float,
    content: @Composable ColumnScope.() -> Unit,
) {
    val topInset = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()
    Box {
        // outside the launch rise, so the glow never slides down off the top edge while the intro plays
        HomeTopGlow(
            coverUrls = glowCoverUrls,
            depth = topInset + 150.dp,
            visibility = glowVisibility,
            modifier = Modifier.matchParentSize(),
        )
        Column(modifier = Modifier.launchRise(order = 1)) {
            Spacer(Modifier.height(topInset + 78.dp))
            content()
            Spacer(Modifier.height(34.dp))
        }
    }
}

private val HomeCardShape by squarable { RoundedCornerShape(HomeCardCornerRadius) }
private val CommunityThumbShape by squarable { RoundedCornerShape(12.dp) }
private val CommunityCardScrim = Brush.verticalGradient(
    colors = listOf(
        Color.Transparent,
        Color.Transparent,
        Color.Black.copy(alpha = 0.7f),
        Color.Black.copy(alpha = 0.9f),
    )
)

@Composable
fun CommunityPlaylistCard(
    item: CommunityPlaylistItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tintCovers = remember(item.songs) { item.songs.take(3).mapNotNull { it.thumbnail } }

    Card(
        modifier = modifier
            .width(276.dp)
            .height(344.dp)
            .containerTransformSource("playlist-${item.playlist.id}", coverUrl = item.playlist.thumbnail)
            .clip(HomeCardShape),
        shape = HomeCardShape,
        onClick = onClick
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .coverTintBackground(tintCovers, seed = item.playlist.id)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = 35f
                            scaleX = 1.3f
                            scaleY = 1.3f
                            translationX = 40.dp.toPx()
                            translationY = -30.dp.toPx()
                        }
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxSize()
                            .wrapContentSize(Alignment.Center)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item.songs.take(3).forEach { song ->
                                AsyncImage(
                                    model = song.thumbnail.resize(256, 256),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.lookCover()
                                        .size(84.dp)
                                        .clip(CommunityThumbShape)
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item.songs.drop(3).take(2).forEach { song ->
                                AsyncImage(
                                    model = song.thumbnail.resize(256, 256),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.lookCover()
                                        .size(84.dp)
                                        .clip(CommunityThumbShape)
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(brush = CommunityCardScrim)
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 24.dp, bottom = 28.dp, end = 16.dp, top = 16.dp)
            ) {
                Text(
                    text = item.playlist.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(
                    text = item.playlist.songCountText ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }
    }
}

private val AllTimeHitsGradient = Brush.verticalGradient(
    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
)

@Composable
fun AllTimeHitsCard(
    item: CatalogItem,
    modifier: Modifier = Modifier,
) {
    val artistName = remember(item) {
        when (item) {
            is SongItem -> item.artists.joinToString(", ") { it.name }
            is AlbumItem -> item.artists?.joinToString(", ") { it.name } ?: ""
            is ArtistItem -> item.title
            is PlaylistItem -> item.author?.name ?: ""
        }
    }

    Box(
        modifier = modifier
            .height(160.dp)
            .clip(RoundedCornerShape(HomeCardCornerRadius))
    ) {
        val context = LocalContext.current
        val request = remember(context, item.thumbnail) {
            item.thumbnail?.let { url ->
                val resized = url.resize(320, 320)
                ImageRequest.Builder(context).data(resized).memoryCacheKey("$resized@320").size(320).build()
            }
        }
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.lookCover().fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(brush = AllTimeHitsGradient)
        )
        Text(
            text = artistName,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
private val HomeMarkWidth = 31.dp
private val HomeMarkHeight = 34.dp
private val HomeTopBarRise = 16.dp

// home before the player service is up, the top bar, hero and bones in exactly the same places so the swap to the real thing can't be seen
@Composable
private fun HomeShell() {
    val homeStyle by rememberEnumPreference(HomeStyleKey, defaultValue = HomeStyle.MOCHYY)
    val profilePicUri by rememberPreference(ProfilePicUriKey, "")
    val profileImageUrl = profilePicUri
        .takeIf { it.isNotBlank() }
        ?.let { if (it.contains("://")) it else "file://$it" }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (homeStyle == HomeStyle.MOCHYY) {
                HeroCarouselBones(modifier = Modifier.launchRise(order = 1))
            } else {
                Spacer(Modifier.height(WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding() + 82.dp))
                BonesHost(modifier = Modifier.launchRise(order = 1)) {
                    HomeCompactTopBones(isHopIn = homeStyle == HomeStyle.HOP_IN)
                }
                Spacer(Modifier.height(34.dp))
            }
            BonesHost(modifier = Modifier.launchRise(order = 2)) {
                repeat(2) {
                    HomeSectionBones()
                    Spacer(modifier = Modifier.height(34.dp))
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding() + 14.dp,
                    bottom = 16.dp,
                    start = HomeContentInset,
                    end = 30.dp
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_mochy_mark),
                contentDescription = "Mochy",
                tint = Color.White,
                modifier = Modifier
                    .launchMarkTarget()
                    .size(HomeMarkWidth, HomeMarkHeight)
            )
            Box(
                modifier = Modifier
                    .launchRise(order = 0, distance = HomeTopBarRise)
                    .height(44.dp),
                contentAlignment = Alignment.Center
            ) {
                if (profileImageUrl != null) {
                    AsyncImage(
                        model = profileImageUrl,
                        placeholder = painterResource(R.drawable.person),
                        error = painterResource(R.drawable.person),
                        contentDescription = stringResource(R.string.profile_label),
                        modifier = Modifier.lookCover()
                            .size(36.dp)
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.person),
                            contentDescription = stringResource(R.string.profile_label),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HomeScreen(
    navController: NavController,
    snackbarHostState: SnackbarHostState,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val playerBottomSheetState = com.mochyy.mochymusic.ui.component.LocalPlayerBottomSheetState.current
    // the player service comes up a beat after the first frame; Home's skeleton doesn't wait for it
    val playerConnection = LocalPlayerConnection.current ?: run {
        HomeShell()
        return
    }
    val haptic = LocalHapticFeedback.current

    // read only where they're used inside each card, track row and the hero, never out here, a play or pause used to recompose the whole of home and hitched mid scroll
    val isPlayingState = playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadataState = playerConnection.mediaMetadata.collectAsState()
    // handed to the cards as a lambda so only the active cover's indicator reads it
    val isPlayingNow: () -> Boolean = remember(isPlayingState) { { isPlayingState.value } }

    val forgottenFavorites by viewModel.forgottenFavorites.collectAsStateWithLifecycle()
    val keepListening by viewModel.keepListening.collectAsStateWithLifecycle()
    val accountPlaylists by viewModel.accountPlaylists.collectAsStateWithLifecycle()
    val localPlaylists by viewModel.localPlaylists.collectAsStateWithLifecycle()
    val homeStyle by rememberEnumPreference(HomeStyleKey, defaultValue = HomeStyle.MOCHYY)
    val usesHero = homeStyle == HomeStyle.MOCHYY
    // route playlist loading through viewmodel instead of querying room directly in composition
    val playlistPicks = if (!usesHero) emptyList() else remember(localPlaylists, viewModel, playerConnection) {
        localPlaylists.orEmpty()
            .filter { it.playlist.isEditable && it.songCount > 0 && it.id != "liked" }
            .shuffled()
            .take(2)
            .map { playlist ->
                com.mochyy.mochymusic.ui.component.PlaylistPickItem(
                    id = playlist.id,
                    name = playlist.playlist.name,
                    thumbnailUrl = playlist.playlist.thumbnailUrl ?: playlist.thumbnails.firstOrNull(),
                ) {
                    viewModel.loadPlaylistSongs(playlist.id) { loaded ->
                        val songs = loaded.sortedBy { it.map.position }.map { it.song.toMediaItem() }
                        if (songs.isEmpty()) return@loadPlaylistSongs
                        playerConnection.playQueue(
                            ListQueue(
                                title = playlist.playlist.name,
                                items = songs,
                                playlistId = playlist.id,
                                disableShuffle = playlist.playlist.mixItEnabled,
                            ),
                        )
                    }
                }
            }
    }
    // a new install's hero, what was just imported or else a song from each artist picked in onboarding, or the artists themselves if their songs couldn't be fetched
    val starterSongs = if (usesHero) viewModel.starterSongs.collectAsStateWithLifecycle().value else null
    // only the fallback for a new library needs the artist list
    val needsArtists = remember(starterSongs, localPlaylists) {
        starterSongs?.isEmpty() == true && localPlaylists.orEmpty().none { it.songCount > 0 && it.id != "liked" }
    }
    val libraryArtists = if (needsArtists) viewModel.libraryArtists.collectAsStateWithLifecycle().value else emptyList()
    val starterItems = if (!usesHero) emptyList() else remember(localPlaylists, libraryArtists, starterSongs) {
        val imported = localPlaylists.orEmpty().asSequence()
            .filter { it.songCount > 0 && it.id != "liked" }
            .take(5)
            .map {
                com.mochyy.mochymusic.ui.component.StarterItem(
                    kind = com.mochyy.mochymusic.ui.component.StarterItem.Kind.Playlist,
                    id = it.id,
                    title = it.playlist.name,
                    detail = "${it.songCount} songs",
                    thumbnailUrl = it.thumbnails.firstOrNull() ?: it.playlist.thumbnailUrl,
                )
            }.toList()
        val songs = starterSongs
        imported.ifEmpty {
            when {
                // still being asked for; the hero holds its bones meanwhile
                songs == null -> emptyList()
                songs.isNotEmpty() -> songs.map {
                    com.mochyy.mochymusic.ui.component.StarterSongItem(it.song, it.artistName, it.artistThumbnail)
                }
                else -> libraryArtists.map {
                    com.mochyy.mochymusic.ui.component.StarterItem(
                        kind = com.mochyy.mochymusic.ui.component.StarterItem.Kind.Artist,
                        id = it.id,
                        title = it.artist.name,
                        detail = "",
                        thumbnailUrl = it.artist.thumbnailUrl,
                    )
                }
            }
        }
    }
    val homePage by viewModel.homePage.collectAsStateWithLifecycle()
    val userRecommendedSongs by viewModel.userRecommendedSongs.collectAsStateWithLifecycle()
    val promotedHomeSectionIndex by viewModel.promotedHomeSectionIndex.collectAsStateWithLifecycle()
    val dailyDiscover by viewModel.dailyDiscover.collectAsStateWithLifecycle()
    val similarRecommendations by viewModel.similarRecommendations.collectAsStateWithLifecycle()
    val communityPlaylists by viewModel.communityPlaylists.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val mostPlayedSongsForHome by viewModel.mostPlayedSongsForHome.collectAsStateWithLifecycle()
    val recentHistorySongs by viewModel.recentHistorySongs.collectAsStateWithLifecycle()
    val artistListItems by viewModel.artistListItems.collectAsStateWithLifecycle()
    val allTimeHits by viewModel.allTimeHits.collectAsStateWithLifecycle()
    val liveRow by viewModel.liveRow.collectAsStateWithLifecycle()
    val musicVideoRow by viewModel.musicVideoRow.collectAsStateWithLifecycle()
    val feedVideoKinds by viewModel.feedVideoKinds.collectAsStateWithLifecycle()
    val feedVideoRows by viewModel.feedVideoRows.collectAsStateWithLifecycle()
    val homeCategories by viewModel.homeCategories.collectAsStateWithLifecycle()
    val yourMixes by viewModel.yourMixes.collectAsStateWithLifecycle()
    val yourMixesLoading by viewModel.yourMixesLoading.collectAsStateWithLifecycle()
    val savedMixKeys by viewModel.savedMixKeys.collectAsStateWithLifecycle()
    val styleMixes by viewModel.styleMixes.collectAsStateWithLifecycle()
    val activeHomeServiceName by viewModel.activeHomeServiceName.collectAsStateWithLifecycle()

    val speedDialItems by viewModel.speedDialItems.collectAsStateWithLifecycle()
    val pinnedItems by viewModel.pinnedItems.collectAsStateWithLifecycle()
    // keep last played song as a state holder so starting a new track only updates the hero slot
    val lastPlayedSongState = viewModel.lastPlayedSong.collectAsStateWithLifecycle()

    val isLoading: Boolean by viewModel.isLoading.collectAsStateWithLifecycle()
    val isLoadingMore by viewModel.isLoadingMore.collectAsStateWithLifecycle()
    val catalogAvailable by com.mochyy.mochymusic.backend.CatalogBackend.isAvailable.collectAsState()
    // keeplistening stays null until the first local load lands, and right after a launch home shows its bones through the intro and reveals its content after
    val launchHold = rememberLaunchHold()
    ReportLaunchHomeComposed()
    val isFirstLoad = isLoading || keepListening == null || launchHold
    val revealSeen = rememberRevealSeenState()

    val startListeningGridState = rememberTrackGridState()
    val quickPicksLazyGridState = rememberTrackGridState()
    val historyGridState = rememberTrackGridState()
    val accountPlaylistsRowState = rememberCardRowState()
    val recommendedForYouGridState = rememberTrackGridState()
    val forgottenFavoritesLazyGridState = rememberTrackGridState()

    val accountName by viewModel.accountName.collectAsStateWithLifecycle()
    val accountImageUrl by viewModel.accountImageUrl.collectAsStateWithLifecycle()
    val profilePicUri by rememberPreference(ProfilePicUriKey, "")
    val homeSectionOrder by rememberPreference(HomeSectionOrderKey, "")
    val homeHiddenSections by rememberPreference(HomeHiddenSectionsKey, "")

    val localProfileImageUrl = profilePicUri
        .takeIf { it.isNotBlank() }
        ?.let { if (it.contains("://")) it else "file://$it" }
    val profileImageUrl = localProfileImageUrl ?: accountImageUrl
    val context = LocalContext.current
    val profileImageRequest = remember(context, profileImageUrl) {
        profileImageUrl?.let { imageUrl ->
            ImageRequest.Builder(context)
                .data(imageUrl)
                .size(128, 128)
                .diskCachePolicy(CachePolicy.ENABLED)
                .diskCacheKey(imageUrl)
                .build()
        }
    }


    val scope = rememberCoroutineScope()

    val lazylistState = rememberLazyListState()

    val carouselHeightDp = com.mochyy.mochymusic.ui.component.heroHeight()
    val collapseDistancePx = with(LocalDensity.current) {
        if (homeStyle == HomeStyle.MOCHYY) carouselHeightDp.toPx() else 140.dp.toPx()
    }

    val firstItemScrollOffsetState = remember(collapseDistancePx) {
        derivedStateOf {
            if (lazylistState.firstVisibleItemIndex == 0) {
                lazylistState.firstVisibleItemScrollOffset.toFloat()
            } else {
                collapseDistancePx
            }
        }
    }
    val heroScrollProgressState = remember(collapseDistancePx, firstItemScrollOffsetState) {
        derivedStateOf {
            (firstItemScrollOffsetState.value / collapseDistancePx).coerceIn(0f, 1f)
        }
    }

    // key derived providers on scroll progress state so rotation or home style changes never capture stale delegates
    val heroScrollProgressProvider = remember(heroScrollProgressState) { { heroScrollProgressState.value } }
    val topGlowVisibility = remember(heroScrollProgressState) { { 1f - heroScrollProgressState.value } }
    val disableBlurState = rememberPreference(com.mochyy.mochymusic.constants.DisableBlurKey, defaultValue = false)
    val obscuredState = com.mochyy.mochymusic.LocalAppContentObscured.current
    val heroGlassActive = remember(obscuredState, heroScrollProgressState) {
        derivedStateOf {
            heroScrollProgressState.value > 0f &&
                !obscuredState.value &&
                !com.mochyy.mochymusic.ui.theme.LookTheme.noBlur &&
                !disableBlurState.value
        }
    }

    // home's own entry, the one a tap on its tab flags, following the current entry recomposed all of home on every navigation in the heavy first frame of a page opening
    val backStackEntry = androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current
        as? androidx.navigation.NavBackStackEntry
    val scrollToTop = remember(backStackEntry) {
        backStackEntry?.savedStateHandle?.getStateFlow("scrollToTop", false)
    }?.collectAsState()

    LaunchedEffect(scrollToTop?.value) {
        if (scrollToTop?.value == true) {
            lazylistState.animateScrollToItem(0)
            backStackEntry?.savedStateHandle?.set("scrollToTop", false)
        }
    }

    LaunchedEffect(Unit) {
        // keyed on the page token as well as the scroll position, a short feed never scrolls so when a fresh token replaced the stale one nothing asked for the next page and home stopped affter a section or two
        snapshotFlow {
            val layoutInfo = lazylistState.layoutInfo
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            homePage?.continuation?.takeIf { lastVisibleIndex >= layoutInfo.totalItemsCount - 3 }
        }
            .distinctUntilChanged()
            .collect { continuation ->
                if (continuation != null) viewModel.loadMoreYouTubeItems(continuation)
            }
    }

    NetworkReload(
        onReload = viewModel::refresh
    )

    // no pull to refresh, home refreshes itself from what you play, the view model follows the player for skips and decides whether a refresh is due when the player is closed or home comes back
    LaunchedEffect(playerConnection) { viewModel.attachPlayer(playerConnection) }
    LaunchedEffect(playerBottomSheetState) {
        val sheet = playerBottomSheetState ?: return@LaunchedEffect
        snapshotFlow { sheet.isExpanded }
            .distinctUntilChanged()
            .drop(1)
            .collect { expanded -> if (!expanded) viewModel.onListeningBreak() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onListeningBreak() }

    val playSong: (Song) -> Unit = { song ->
        if (song.id == mediaMetadataState.value?.id) {
            playerConnection.togglePlayPause()
        } else {
            playerConnection.playQueue(YouTubeQueue.radio(song.toMediaMetadata()))
        }
    }
    val showSongMenu: (Song) -> Unit = { song ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        menuState.show {
            SongMenu(originalSong = song, navController = navController, onDismiss = menuState::dismiss)
        }
    }
    val openLocalPlaylist: (String) -> Unit = { id ->
        if (id == "liked") navController.navigate("auto_playlist/liked") else navController.navigate("local_playlist/$id")
    }

    // every square card on Home that comes from the library
    val localItemCard: @Composable (LocalItem) -> Unit = { localItem ->
        val (onClick, onLongClick) = when (localItem) {
            is Song -> Pair<() -> Unit, () -> Unit>({ playSong(localItem) }, { showSongMenu(localItem) })
            is Album -> Pair<() -> Unit, () -> Unit>(
                { navController.navigate("album/${localItem.id}") },
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    menuState.show {
                        AlbumMenu(originalAlbum = localItem, navController = navController, onDismiss = menuState::dismiss)
                    }
                }
            )
            is Artist -> Pair<() -> Unit, () -> Unit>(
                { navController.navigate("artist/${localItem.id}") },
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    menuState.show {
                        ArtistMenu(originalArtist = localItem, coroutineScope = scope, onDismiss = menuState::dismiss)
                    }
                }
            )
            is Playlist -> Pair<() -> Unit, () -> Unit>(
                { openLocalPlaylist(localItem.id) },
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (localItem.id != "liked") {
                        menuState.show {
                            PlaylistMenu(playlist = localItem, coroutineScope = scope, onDismiss = menuState::dismiss, navController = navController)
                        }
                    }
                }
            )
        }
        val playlist = localItem as? Playlist
        HomeCoverCard(
            title = localItem.title,
            subtitle = when (localItem) {
                is Song -> localItem.artists.joinToString(", ") { it.name }
                is Album -> localItem.artists.joinToString(", ") { it.name }
                is Playlist -> pluralStringResource(R.plurals.n_song, localItem.songCount, localItem.songCount)
                is Artist -> null
            },
            // a library playlist's own thumbnailUrl is always null; its covers live in thumbnails
            thumbnailUrl = playlist?.thumbnails?.firstOrNull() ?: localItem.thumbnailUrl,
            circular = localItem is Artist,
            isActive = when (localItem) {
                is Song -> localItem.id == mediaMetadataState.value?.id
                is Album -> localItem.id == mediaMetadataState.value?.album?.id
                else -> false
            },
            isPlaying = isPlayingNow,
            sharedElementKey = when (localItem) {
                is Album -> "album-${localItem.id}"
                is Playlist -> "playlist-${localItem.id}"
                else -> null
            },
            cover = when {
                playlist == null -> null
                playlist.id == "liked" -> { size ->
                    LikedSongsThumbnail(size = size, shape = RoundedCornerShape(HomeCardCornerRadius))
                }
                else -> { size ->
                    PlaylistThumbnail(
                        thumbnails = playlist.thumbnails,
                        size = size,
                        shape = RoundedCornerShape(HomeCardCornerRadius),
                        placeHolder = {
                            Icon(
                                painter = painterResource(R.drawable.queue_music),
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.size(size / 3)
                            )
                        },
                    )
                }
            },
            modifier = Modifier.combinedClickable(
                interactionSource = null,
                indication = HomeCardHighlight,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        )
    }

    // the same card for anything that came from youtube, shown over whatever sheet is up so a speed dial tile's menu goes back to the speed dial
    val showYtItemMenu: (CatalogItem) -> Unit = { item ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        menuState.show {
            when (item) {
                is SongItem -> YouTubeSongMenu(
                    song = item,
                    navController = navController,
                    onDismiss = menuState::dismiss
                )
                is AlbumItem -> YouTubeAlbumMenu(
                    albumItem = item,
                    navController = navController,
                    onDismiss = menuState::dismiss
                )
                is ArtistItem -> YouTubeArtistMenu(
                    artist = item,
                    onDismiss = menuState::dismiss
                )
                is PlaylistItem -> YouTubePlaylistMenu(
                    playlist = item,
                    coroutineScope = scope,
                    onDismiss = menuState::dismiss,
                    onImportedPlaylist = { playlistId ->
                        navController.navigate("local_playlist/$playlistId")
                    }
                )
            }
        }
    }

    // the year's story leads the hero from the 1st of december to the 6th of january, and opens from it
    val rewrapCard = if (usesHero) com.mochyy.mochymusic.ui.component.rememberRewrapHero() else null

    // the speed dial's covers for the hero card, and the sheet it summons
    val speedDialCovers = if (!usesHero) emptyList() else remember(speedDialItems) {
        speedDialItems.mapNotNull { it.thumbnail?.takeIf(String::isNotEmpty) }.distinct().take(16)
    }
    val speedDialOwner = accountName.takeUnless { it.isBlank() || it == "Guest" }
    val openSpeedDial: () -> Unit = {
        menuState.show(fullBleed = true) {
            SpeedDialSheet(
                items = viewModel.speedDialItems,
                pinnedItems = viewModel.pinnedItems,
                ownerName = speedDialOwner,
                avatarUrl = profileImageUrl,
                onOpen = { item ->
                    menuState.dismissAll()
                    openLibraryItem(item, navController, playerConnection)
                },
                onMenu = showYtItemMenu,
                onDismiss = menuState::dismissAll,
            )
        }
    }

    val ytItemCard: @Composable (CatalogItem) -> Unit = { item ->
        val activeMeta = mediaMetadataState.value
        HomeCoverCard(
            title = item.title,
            subtitle = when (item) {
                is SongItem -> item.artists.joinToString(", ") { it.name }
                is AlbumItem -> joinByBullet(item.artists?.joinToString(", ") { it.name }, item.year?.toString())
                is ArtistItem -> null
                is PlaylistItem -> joinByBullet(item.author?.name, item.songCountText)
            },
            thumbnailUrl = item.thumbnail,
            circular = item is ArtistItem,
            isActive = item.id == activeMeta?.album?.id || item.id == activeMeta?.id,
            isPlaying = isPlayingNow,
            sharedElementKey = when (item) {
                is AlbumItem -> "album-${item.id}"
                is PlaylistItem -> "playlist-${item.id}"
                else -> null
            },
            modifier = Modifier.combinedClickable(
                interactionSource = null,
                indication = HomeCardHighlight,
                onClick = {
                    when (item) {
                        is SongItem -> playerConnection.playQueue(
                            YouTubeQueue.forSong(item.endpoint, item.toMediaMetadata())
                        )
                        is AlbumItem -> navController.navigate("album/${item.id}")
                        is ArtistItem -> navController.navigate("artist/${item.id}")
                        is PlaylistItem -> when {
                            item.id == "liked" -> navController.navigate("auto_playlist/liked")
                            // a pinned library playlist keeps its local id but has no author
                            item.author?.name == "Local Playlist" || item.id.startsWith("LP") -> navController.navigate("local_playlist/${item.id}")
                            else -> navController.navigate("online_playlist/${item.id}")
                        }
                    }
                },
                onLongClick = { showYtItemMenu(item) }
            ),
        )
    }

    // the wide banner for every video row, a video plays as a video and the player shows it unless that's switched off in general settings
    val videoCard: @Composable (HomeVideo, Dp) -> Unit = { video, width ->
        HomeVideoCard(
            title = video.title,
            subtitle = video.subtitle,
            videoId = video.item.id,
            fallbackThumbnailUrl = video.item.thumbnail,
            width = width,
            isActive = video.item.id == mediaMetadataState.value?.id,
            isPlaying = isPlayingNow,
            modifier = Modifier.combinedClickable(
                interactionSource = null,
                indication = HomeCardHighlight,
                onClick = {
                    if (video.item.id == mediaMetadataState.value?.id) {
                        playerConnection.togglePlayPause()
                    } else {
                        playerConnection.playQueue(
                            YouTubeQueue.forSong(video.item.endpoint, video.item.toMediaMetadata())
                        )
                    }
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    menuState.show {
                        YouTubeSongMenu(
                            song = video.item,
                            navController = navController,
                            onDismiss = menuState::dismiss
                        )
                    }
                },
            ),
        )
    }

    // each row's card is written once up here and passed straight in, a fresh lambda at the call site makes evry composed card recompose whenever the feed list updates
    val communityCard: @Composable (CommunityPlaylistItem) -> Unit = { item ->
        CommunityPlaylistCard(
            item = item,
            onClick = { navController.navigate("online_playlist/${item.playlist.id}") }
        )
    }

    val artistGroupCard: @Composable (ArtistGroup) -> Unit = { group ->
        ArtistListCard(
            group = group,
            onClick = {
                group.artistId?.let {
                    com.mochyy.mochymusic.utils.ArtistPageCache.putPicks(it, group)
                    navController.navigate("artist/$it/similar")
                }
            },
            onItemClick = { item ->
                when (item) {
                    is SongItem -> playerConnection.playQueue(
                        YouTubeQueue.forSong(item.endpoint, item.toMediaMetadata())
                    )
                    is AlbumItem -> navController.navigate("album/${item.id}")
                    is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                    else -> {}
                }
            }
        )
    }

    val hitsCard: @Composable (CatalogItem) -> Unit = { item ->
        AllTimeHitsCard(
            item = item,
            modifier = Modifier
                .width(160.dp)
                .combinedClickable(
                    onClick = {
                        when (item) {
                            is SongItem -> playerConnection.playQueue(
                                YouTubeQueue.forSong(item.endpoint, item.toMediaMetadata())
                            )
                            is AlbumItem -> navController.navigate("album/${item.id}")
                            is ArtistItem -> navController.navigate("artist/${item.id}")
                            is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                        }
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                )
        )
    }

    // a mix card: a tap opens its song list, a long press plays it shuffled, and the button on the cover keeps it in the library
    fun playMix(mix: HomeMix, title: String, startIndex: Int = 0, shuffled: Boolean = false) {
        val items = (if (shuffled) mix.songs.shuffled() else mix.songs).map { it.toMediaItem() }
        if (items.isNotEmpty()) {
            playerConnection.playQueue(ListQueue(title = title, items = items, startIndex = startIndex.coerceIn(0, items.lastIndex)))
        }
    }
    fun saveMix(mix: HomeMix, title: String, weekly: Boolean = false) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        // the date keeps today's mix apart from the ones saved before it; a weekly one keeps one name as its songs change
        val name = if (weekly) {
            "$title · ${context.getString(R.string.mix_weekly_suffix)}"
        } else {
            "$title · ${java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("d MMM"))}"
        }
        val saved = viewModel.saveMixToLibrary(mix, name, live = weekly)
        com.mochyy.mochymusic.ui.component.TopToaster.show(
            text = when {
                !saved -> context.getString(R.string.mix_already_saved)
                weekly -> context.getString(R.string.mix_saved_weekly, name)
                else -> context.getString(R.string.mix_saved_to_library, name)
            },
            thumbnail = mix.thumbnailUrl,
            iconRes = if (saved) R.drawable.playlist_add else R.drawable.check,
        )
    }
    val mixCard: @Composable (HomeMix) -> Unit = { mix ->
        val mixTitle = mixTitle(mix)
        val savedKey = remember(mix) { viewModel.mixSavedKey(mix) }
        val openSongs = {
            menuState.show {
                MixSongsSheet(
                    mix = mix,
                    title = mixTitle,
                    savedKey = savedKey,
                    savedKeys = viewModel.savedMixKeys,
                    liveIds = viewModel.liveMixIds,
                    onPlay = { index, shuffled ->
                        menuState.dismiss()
                        playMix(mix, mixTitle, index, shuffled)
                    },
                    onSave = { saveMix(mix, mixTitle) },
                    onSaveWeekly = { saveMix(mix, mixTitle, weekly = true) },
                )
            }
        }
        val shuffleNow = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            playMix(mix, mixTitle, shuffled = true)
        }
        HomeCoverCard(
            title = mixTitle,
            subtitle = mix.subtitle,
            thumbnailUrl = mix.thumbnailUrl,
            cover = {
                MixCover(
                    mix = mix,
                    title = mixTitle,
                    saved = savedKey in savedMixKeys,
                    onOpen = openSongs,
                    onShuffle = shuffleNow,
                    onSave = { saveMix(mix, mixTitle) },
                )
            },
            modifier = Modifier.combinedClickable(
                interactionSource = null,
                indication = HomeCardHighlight,
                onClick = openSongs,
                onLongClick = shuffleNow,
            ),
        )
    }

    // the song rows of the paged grids: Most Played numbers them, History and Don't Forget don't
    val rankedTrackRow: @Composable (Int, Song) -> Unit = { index, song ->
        HomeTrackRow(
            thumbnailUrl = song.song.thumbnailUrl,
            songId = song.id,
            title = song.song.title,
            subtitle = song.artists.joinToString(", ") { it.name },
            isActive = song.id == mediaMetadataState.value?.id,
            isPlaying = isPlayingNow,
            rank = index + 1,
            onClick = { playSong(song) },
            onLongClick = { showSongMenu(song) },
            onMoreClick = { showSongMenu(song) },
        )
    }

    val trackRow: @Composable (Int, Song) -> Unit = { _, song ->
        HomeTrackRow(
            thumbnailUrl = song.song.thumbnailUrl,
            songId = song.id,
            title = song.song.title,
            subtitle = song.artists.joinToString(", ") { it.name },
            isActive = song.id == mediaMetadataState.value?.id,
            isPlaying = isPlayingNow,
            onClick = { playSong(song) },
            onLongClick = { showSongMenu(song) },
            onMoreClick = { showSongMenu(song) },
        )
    }

    val homeSections by remember {
        derivedStateOf {
            val list = mutableListOf<HomeSection>()

            // the recommendation rows are dealt out between home's own rows the way apple music and spotify mix because you like shelves in with your history
            val categories = homeCategories.orEmpty()
            var nextCategory = 0
            fun addCategories(count: Int = 1) = repeat(count) {
                categories.getOrNull(nextCategory)?.let {
                    list.add(HomeSection.Category(it.id))
                    nextCategory++
                }
            }

            if (recentlyPlayed?.isNotEmpty() == true) list.add(HomeSection.RecentlyPlayed)
            if (pinnedItems.isNotEmpty()) list.add(HomeSection.Pinned)
            if (yourMixes?.isNotEmpty() == true || yourMixesLoading) list.add(HomeSection.YourMixes)
            if (styleMixes?.isNotEmpty() == true) list.add(HomeSection.StyleMixes)
            if (userRecommendedSongs.isNotEmpty()) list.add(HomeSection.RecommendedForYou)
            if (mostPlayedSongsForHome?.isNotEmpty() == true) list.add(HomeSection.MostPlayed)
            addCategories()
            if (communityPlaylists?.isNotEmpty() == true) list.add(HomeSection.FromTheCommunity)
            if (recentHistorySongs?.isNotEmpty() == true) list.add(HomeSection.History)
            addCategories()
            // the two video banners sit apart, so the big frames break the feed up instead of piling up
            if (liveRow?.isNotEmpty() == true) list.add(HomeSection.LiveShows)
            addCategories()
            if (artistListItems?.isNotEmpty() == true) list.add(HomeSection.ArtistList)
            addCategories()
            if (accountPlaylists?.isNotEmpty() == true || localPlaylists?.isNotEmpty() == true) list.add(HomeSection.AccountPlaylists)
            addCategories()
            if (forgottenFavorites?.isNotEmpty() == true) list.add(HomeSection.DontForgetTheseSongs)
            addCategories()
            if (musicVideoRow?.isNotEmpty() == true) list.add(HomeSection.MusicVideos)
            addCategories(categories.size)

            // youtube's live and video shelves sit in the rows above, and its speed dial behind the hero when there is one
            var insertedHits = false
            val showHits = allTimeHits?.isNotEmpty() == true
            homePage?.sections.orEmpty().forEachIndexed { index, section ->
                val kind = feedVideoKinds[index]
                if (index == promotedHomeSectionIndex || kind == FeedVideoKind.Live || kind == FeedVideoKind.MusicVideos ||
                    (section.isSpeedDial && homeStyle == HomeStyle.MOCHYY)
                ) return@forEachIndexed
                list.add(HomeSection.HomePageSection(index, section.title))
                if (showHits && !insertedHits) {
                    list.add(HomeSection.AllTimeHits)
                    insertedHits = true
                }
            }
            if (showHits && !insertedHits) list.add(HomeSection.AllTimeHits)

            applyHomeLayout(list, homeSectionOrder, homeHiddenSections)
        }
    }

    // keep the restored row position on a tab switch, reset only when new picks arrive
    LaunchedEffect(quickPicksLazyGridState) {
        snapshotFlow { mostPlayedSongsForHome }.drop(1).collect { quickPicksLazyGridState.scrollToItem(0) }
    }
    LaunchedEffect(forgottenFavoritesLazyGridState) {
        snapshotFlow { forgottenFavorites }.drop(1).collect { forgottenFavoritesLazyGridState.scrollToItem(0) }
    }

    val baseTypography = MaterialTheme.typography
    val homeTypography = remember(baseTypography) {
        val tightenSp = 0.6f
        fun tighten(style: androidx.compose.ui.text.TextStyle) =
            style.copy(letterSpacing = (style.letterSpacing.value - tightenSp).sp)
        baseTypography.copy(
            titleLarge = tighten(baseTypography.titleLarge),
            titleMedium = tighten(baseTypography.titleMedium),
            titleSmall = tighten(baseTypography.titleSmall),
            bodyLarge = tighten(baseTypography.bodyLarge),
            bodyMedium = tighten(baseTypography.bodyMedium),
            bodySmall = tighten(baseTypography.bodySmall),
            labelLarge = tighten(baseTypography.labelLarge),
            labelMedium = tighten(baseTypography.labelMedium),
            labelSmall = tighten(baseTypography.labelSmall),
        )
    }

    val windowWidthDp = with(LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp() }
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme,
        shapes = MaterialTheme.shapes,
        typography = homeTypography,
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopStart
        ) {
            val maxWidth = windowWidthDp
            // a song column is 304 of 401 in the Figma, so the next one peeks in from the edge
            val trackColumnWidth = if (maxWidth * 0.475f >= 320.dp) maxWidth * 0.475f else maxWidth * 0.76f
            // a video banner is 314 of 402, so the next one peeks in the same way
            val videoCardWidth = minOf(maxWidth * 0.78f, 340.dp)
            val videoRowCard: @Composable (HomeVideo) -> Unit = { video -> videoCard(video, videoCardWidth) }
            val hopInColumns = if (maxWidth >= 600.dp) 3 else 2

            val hopInCard: @Composable (LocalItem, Modifier) -> Unit = { localItem, cardModifier ->
                val (onClick, onLongClick) = when (localItem) {
                    is Song -> Pair<() -> Unit, () -> Unit>({ playSong(localItem) }, { showSongMenu(localItem) })
                    is Album -> Pair<() -> Unit, () -> Unit>(
                        { navController.navigate("album/${localItem.id}") },
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                AlbumMenu(originalAlbum = localItem, navController = navController, onDismiss = menuState::dismiss)
                            }
                        }
                    )
                    is Artist -> Pair<() -> Unit, () -> Unit>(
                        { navController.navigate("artist/${localItem.id}") },
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                ArtistMenu(originalArtist = localItem, coroutineScope = scope, onDismiss = menuState::dismiss)
                            }
                        }
                    )
                    is Playlist -> Pair<() -> Unit, () -> Unit>(
                        { openLocalPlaylist(localItem.id) },
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (localItem.id != "liked") {
                                menuState.show {
                                    PlaylistMenu(playlist = localItem, coroutineScope = scope, onDismiss = menuState::dismiss, navController = navController)
                                }
                            }
                        }
                    )
                }
                val playlist = localItem as? Playlist
                HomeHopInCard(
                    title = localItem.title,
                    subtitle = when (localItem) {
                        is Song -> localItem.artists.joinToString(", ") { it.name }
                        is Album -> localItem.artists.joinToString(", ") { it.name }
                        is Playlist -> pluralStringResource(R.plurals.n_song, localItem.songCount, localItem.songCount)
                        is Artist -> null
                    },
                    thumbnailUrl = playlist?.thumbnails?.firstOrNull() ?: localItem.thumbnailUrl,
                    isActive = when (localItem) {
                        is Song -> localItem.id == mediaMetadataState.value?.id
                        is Album -> localItem.id == mediaMetadataState.value?.album?.id
                        else -> false
                    },
                    isPlaying = isPlayingNow,
                    onClick = onClick,
                    onLongClick = onLongClick,
                    sharedElementKey = when (localItem) {
                        is Album -> "album-${localItem.id}"
                        is Playlist -> "playlist-${localItem.id}"
                        else -> null
                    },
                    cover = when {
                        playlist == null -> null
                        playlist.id == "liked" -> { size, shape ->
                            LikedSongsThumbnail(size = size, shape = shape)
                        }
                        else -> { size, shape ->
                            PlaylistThumbnail(
                                thumbnails = playlist.thumbnails,
                                size = size,
                                shape = shape,
                                placeHolder = {
                                    Icon(
                                        painter = painterResource(R.drawable.queue_music),
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.6f),
                                        modifier = Modifier.size(size / 3)
                                    )
                                },
                            )
                        }
                    },
                    modifier = cardModifier,
                )
            }

            val homeGlassState = remember { GlassState() }

            Box(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                val backgroundColor = Color.Black
                CompositionLocalProvider(
                    com.mochyy.mochymusic.ui.component.LocalGridItemPadding provides 0.dp
                ) {
                    LazyColumn(
                        modifier = Modifier.glassRoot(
                            homeGlassState,
                            isActive = { heroGlassActive.value }
                        ),
                        state = lazylistState,
                        contentPadding = PaddingValues(
                            bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
                        )
                    ) {
                when (homeStyle) {
                    HomeStyle.MOCHYY -> {
                        item(key = "hero", contentType = "hero") {
                            val gachaPool by viewModel.gachaPool.collectAsStateWithLifecycle()
                            HeroCarousel(
                                keepListening = keepListening,
                                lastPlayedSong = mediaMetadataState.value ?: lastPlayedSongState.value,
                                dailyDiscover = dailyDiscover,
                                playerConnection = playerConnection,
                                navController = navController,
                                heroScrollProgressProvider = heroScrollProgressProvider,
                                isLoading = isFirstLoad || starterSongs == null,
                                hold = launchHold,
                                gachaPool = gachaPool,
                                starterItems = starterItems,
                                playlistPicks = playlistPicks,
                                similarRecommendations = similarRecommendations,
                                onRepeat = mostPlayedSongsForHome,
                                forgottenFavorites = forgottenFavorites,
                                speedDialCovers = speedDialCovers,
                                onSummonSpeedDial = openSpeedDial,
                                rewrap = rewrapCard,
                                onOpenRewrap = remember(menuState) { { menuState.showRewarpStory() } },
                                onShareRewrap = remember(menuState) { { card -> menuState.showRewrapCard(card.bundle) } },
                                modifier = Modifier.launchRise(order = 1),
                            )
                        }
                    }
                    HomeStyle.LISTEN_NOW -> {
                        item(key = "hero_listen_now", contentType = "hero_compact") {
                            // no glow under the launch bones; it fades in with the songs
                            val startListeningSongs = remember(keepListening, recentHistorySongs, mostPlayedSongsForHome, forgottenFavorites) {
                                buildList<Song> {
                                    keepListening?.filterIsInstance<Song>()?.forEach { add(it) }
                                    recentHistorySongs?.forEach { add(it) }
                                    mostPlayedSongsForHome?.forEach { add(it) }
                                    forgottenFavorites?.forEach { add(it) }
                                }
                                    .distinctBy { it.id }
                                    .take(18)
                            }
                            val glowCoverUrls = remember(startListeningSongs, launchHold) {
                                if (launchHold) emptyList() else startListeningSongs.mapNotNull { it.thumbnailUrl }.take(2)
                            }
                            HomeCompactTop(glowCoverUrls, topGlowVisibility) {
                                if (launchHold || (isFirstLoad && startListeningSongs.isEmpty())) {
                                    BonesHost {
                                        HomeCompactTopBones(isHopIn = false)
                                    }
                                } else if (startListeningSongs.isNotEmpty()) {
                                    HomeSectionTitle(title = stringResource(R.string.home_start_listening))
                                    HomeTrackGrid(
                                        items = startListeningSongs,
                                        state = startListeningGridState,
                                        rowSpacing = 6.dp,
                                        columnWidth = trackColumnWidth,
                                        key = { _, song -> "listen_now_${song.id}" },
                                        content = trackRow,
                                    )
                                }
                            }
                        }
                    }
                    HomeStyle.HOP_IN -> {
                        item(key = "hero_hop_in", contentType = "hero_compact") {
                            // a library playlist's own thumbnailUrl is always null; its covers live in thumbnails
                            val hopInLocalItems = remember(recentlyPlayed, keepListening, localPlaylists, mostPlayedSongsForHome) {
                                buildList<LocalItem> {
                                    recentlyPlayed?.forEach { add(it) }
                                    keepListening?.forEach { add(it) }
                                    localPlaylists?.filter { it.songCount > 0 }?.forEach { add(it) }
                                    mostPlayedSongsForHome?.forEach { add(it) }
                                }
                                    .distinctBy { "${it.javaClass.simpleName}_${it.id}" }
                                    .take(6)
                            }
                            val glowCoverUrls = remember(hopInLocalItems, launchHold) {
                                if (launchHold) emptyList()
                                else hopInLocalItems.mapNotNull { (it as? Playlist)?.thumbnails?.firstOrNull() ?: it.thumbnailUrl }.take(2)
                            }
                            HomeCompactTop(glowCoverUrls, topGlowVisibility) {
                                if (launchHold || (isFirstLoad && hopInLocalItems.isEmpty())) {
                                    BonesHost {
                                        HomeCompactTopBones(isHopIn = true)
                                    }
                                } else if (hopInLocalItems.isNotEmpty()) {
                                    HomeSectionTitle(title = stringResource(R.string.home_hop_in))
                                    val rows = remember(hopInLocalItems, hopInColumns) {
                                        hopInLocalItems.take(hopInColumns * 2).chunked(hopInColumns)
                                    }
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = HomeContentInset),
                                    ) {
                                        rows.forEach { rowItems ->
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                rowItems.forEach { item ->
                                                    hopInCard(item, Modifier.weight(1f))
                                                }
                                                repeat(hopInColumns - rowItems.size) {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(34.dp))
                            }
                        }
                    }
                }

                if (!launchHold && !catalogAvailable && activeHomeServiceName == null) {
                    item(key = "byos_offline_banner", contentType = "byos_banner") {
                        ByosOfflineBanner(
                            onOpenModules = {
                                navController.navigate(com.mochyy.mochymusic.ui.screens.settings.modules.ModulesRoute)
                            },
                            modifier = Modifier.padding(horizontal = HomeContentInset, vertical = 14.dp),
                        )
                    }
                }

                // nothing but bones while the launch intro plays; the rows reveal once it lands
                if (!launchHold) homeSections.forEach { section ->
                    when (section) {
                        HomeSection.Pinned -> {
                            pinnedItems.takeIf { it.isNotEmpty() }?.let { items ->
                                homeItem("pinned_title", revealSeen, "title") {
                                    HomeSectionTitle(title = stringResource(R.string.library_pinned))
                                }
                                homeItem("pinned_list", revealSeen, "cardRow") {
                                    HomeCardRow("pinned", items, revealSeen, key = { it.id }, content = ytItemCard)
                                }
                            }
                        }
                        HomeSection.StyleMixes -> {
                            homeItem("style_mixes_title", revealSeen, "title") {
                                HomeSectionTitle(title = stringResource(R.string.home_style_mixes))
                            }
                            homeItem("style_mixes_list", revealSeen, "cardRow") {
                                HomeCardRow("style_mixes", styleMixes.orEmpty(), revealSeen, key = { it.id }, content = mixCard)
                            }
                        }
                        HomeSection.YourMixes -> {
                            homeItem("your_mixes_title", revealSeen, "title") {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        HomeSectionTitle(title = stringResource(R.string.home_your_mixes))
                                    }
                                    MixRebuildButton(
                                        loading = yourMixesLoading,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.rebuildYourMixes()
                                        },
                                    )
                                }
                            }
                            val mixes = yourMixes.orEmpty()
                            if (mixes.isNotEmpty()) {
                                homeItem("your_mixes_list", revealSeen, "cardRow") {
                                    HomeCardRow("your_mixes", mixes, revealSeen, key = { it.id }, content = mixCard)
                                }
                            } else {
                                homeItem("your_mixes_building", revealSeen, "text") {
                                    Text(
                                        text = stringResource(R.string.mix_building),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.6f),
                                        modifier = Modifier.padding(horizontal = HomeContentInset, vertical = 12.dp),
                                    )
                                }
                            }
                        }
                        HomeSection.RecentlyPlayed -> {
                            recentlyPlayed?.takeIf { it.isNotEmpty() }?.let { items ->
                                homeItem("recently_played_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.recently_played),
                                        onClick = { navController.navigate("section_detail/recently_played") }
                                    )
                                }
                                homeItem("recently_played_list", revealSeen, "cardRow") {
                                    HomeCardRow("recently_played", items, revealSeen, key = { it.id }, content = localItemCard)
                                }
                            }
                        }
                        HomeSection.MostPlayed -> {
                            mostPlayedSongsForHome?.takeIf { it.isNotEmpty() }?.let { mostPlayed ->
                                homeItem("most_played_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.home_most_played),
                                        onClick = { navController.navigate("section_detail/most_played") },
                                    )
                                }
                                homeItem("most_played_list", revealSeen, "trackGrid") {
                                    HomeTrackGrid(
                                        items = mostPlayed,
                                        state = quickPicksLazyGridState,
                                        rowSpacing = 6.dp,
                                        columnWidth = trackColumnWidth,
                                        key = { _, song -> song.id },
                                        content = rankedTrackRow,
                                    )
                                }
                            }
                        }
                        HomeSection.History -> {
                            recentHistorySongs?.takeIf { it.isNotEmpty() }?.let { history ->
                                homeItem("history_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.home_history),
                                        onClick = { navController.navigate("history") }
                                    )
                                }
                                homeItem("history_list", revealSeen, "trackGrid") {
                                    HomeTrackGrid(
                                        items = history,
                                        state = historyGridState,
                                        rowSpacing = 6.dp,
                                        columnWidth = trackColumnWidth,
                                        key = { index, song -> "history_${index}_${song.id}" },
                                        content = trackRow,
                                    )
                                }
                            }
                        }
                        HomeSection.FromTheCommunity -> {
                            communityPlaylists?.takeIf { it.isNotEmpty() }?.let { playlists ->
                                homeItem("community_playlists_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.from_the_community),
                                        onClick = { navController.navigate("section_detail/from_the_community") }
                                    )
                                }
                                homeItem("community_playlists_content", revealSeen, "cardRow") {
                                    HomeCardRow("community_playlists", playlists, revealSeen, key = { it.playlist.id }, content = communityCard)
                                }
                            }
                        }
                        HomeSection.ArtistList -> {
                            artistListItems?.takeIf { it.isNotEmpty() }?.let { items ->
                                homeItem("artist_list_title", revealSeen, "title") {
                                    // just a title: each box below is its own artist's page
                                    HomeSectionTitle(title = stringResource(R.string.artist_list))
                                }
                                homeItem("artist_list_content", revealSeen, "cardRow") {
                                    HomeCardRow("artist_list", items, revealSeen, key = { "${it.artistId}_${it.artistName}" }, content = artistGroupCard)
                                }
                            }
                        }
                        HomeSection.AllTimeHits -> {
                            allTimeHits?.takeIf { it.isNotEmpty() }?.let { hits ->
                                homeItem("all_time_hits_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.all_time_hits),
                                        onClick = { navController.navigate("section_detail/all_time_hits") }
                                    )
                                }
                                homeItem("all_time_hits_list", revealSeen, "cardRow") {
                                    HomeCardRow("all_time_hits", hits, revealSeen, key = { it.id }, content = hitsCard)
                                }
                            }
                        }
                        HomeSection.LiveShows, HomeSection.MusicVideos -> {
                            val isLive = section == HomeSection.LiveShows
                            (if (isLive) liveRow else musicVideoRow)?.takeIf { it.isNotEmpty() }?.let { videos ->
                                homeItem("${section.id}_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = stringResource(if (isLive) R.string.live_shows else R.string.music_videos_for_you),
                                        onClick = { navController.navigate("section_detail/${section.id}") }
                                    )
                                }
                                homeItem("${section.id}_list", revealSeen, "cardRow") {
                                    HomeCardRow(section.id, videos, revealSeen, key = { it.item.id }, content = videoRowCard)
                                }
                            }
                        }
                        is HomeSection.Category -> {
                            homeCategories?.firstOrNull { it.id == section.categoryId }?.let { category ->
                                homeItem("${section.id}_title", revealSeen, "title") {
                                    val title = when (category.kind) {
                                        HomeCategory.Kind.NewFromArtists -> stringResource(R.string.home_new_from_your_artists)
                                        else -> category.title
                                    }
                                    HomeSectionTitle(
                                        label = category.label ?: when (category.kind) {
                                            HomeCategory.Kind.BecauseYouLike -> stringResource(R.string.home_because_you_like)
                                            HomeCategory.Kind.MoreLikeArtist -> stringResource(R.string.home_more_like)
                                            HomeCategory.Kind.YourGenre -> stringResource(R.string.home_because_you_listen_to)
                                            HomeCategory.Kind.NewGenre -> stringResource(R.string.home_try_something_new)
                                            HomeCategory.Kind.NewFromArtists -> null
                                            HomeCategory.Kind.ServiceShelf -> stringResource(R.string.home_service_for_you)
                                        },
                                        title = title,
                                        thumbnail = category.thumbnailUrl?.let { thumbnailUrl ->
                                            {
                                                AsyncImage(
                                                    model = thumbnailUrl.resize(90, 90),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.lookCover()
                                                        .size(30.dp)
                                                        .clip(
                                                            if (category.kind == HomeCategory.Kind.MoreLikeArtist) {
                                                                CircleShape
                                                            } else {
                                                                RoundedCornerShape(ThumbnailCornerRadius)
                                                            }
                                                        )
                                                )
                                            }
                                        },
                                        onClick = category.endpoint?.let { endpoint ->
                                            {
                                                if (category.kind == HomeCategory.Kind.MoreLikeArtist) {
                                                    navController.navigate("artist/${endpoint.browseId}")
                                                } else {
                                                    navController.navigate("genre/${endpoint.browseId}?params=${endpoint.params}")
                                                }
                                            }
                                        },
                                    )
                                }
                                homeItem("${section.id}_list", revealSeen, "cardRow") {
                                    HomeCardRow(section.id, category.items, revealSeen, key = { it.id }, content = ytItemCard)
                                }
                            }
                        }
                        HomeSection.AccountPlaylists -> {
                            if (!localPlaylists.isNullOrEmpty() || !accountPlaylists.isNullOrEmpty()) {
                                homeItem("account_playlists_title", revealSeen, "title") {
                                    Box {
                                        HomeSectionTitle(
                                            label = stringResource(R.string.home_your_playlists),
                                            title = accountName,
                                            thumbnail = {
                                                if (profileImageUrl != null) {
                                                    AsyncImage(
                                                        model = profileImageRequest,
                                                        placeholder = painterResource(id = R.drawable.person),
                                                        error = painterResource(id = R.drawable.person),
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.lookCover()
                                                            .size(30.dp)
                                                            .clip(CircleShape)
                                                    )
                                                } else {
                                                    Icon(
                                                        painter = painterResource(id = R.drawable.person),
                                                        contentDescription = null,
                                                        tint = Color.White.copy(alpha = 0.69f),
                                                        modifier = Modifier.size(30.dp)
                                                    )
                                                }
                                            },
                                        )

                                    }
                                }

                                homeItem("account_playlists_list", revealSeen, "cardRow") {
                                    LazyRow(
                                        state = accountPlaylistsRowState,
                                        contentPadding = PaddingValues(horizontal = HomeContentInset),
                                        horizontalArrangement = Arrangement.spacedBy(HomeCardSpacing)
                                    ) {
                                        localPlaylists?.let { items ->
                                            items(
                                                items = items,
                                                key = { "local_${it.id}" },
                                                contentType = { "localPlaylist" },
                                            ) { item ->
                                                localItemCard(item)
                                            }
                                        }
                                        accountPlaylists?.let { items ->
                                            items(
                                                items = items,
                                                key = { "yt_${it.id}" },
                                                contentType = { "ytPlaylist" },
                                            ) { item ->
                                                ytItemCard(item)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.DontForgetTheseSongs -> {
                            forgottenFavorites?.takeIf { it.isNotEmpty() }?.let { forgottenFavorites ->
                                homeItem("forgotten_favorites_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = stringResource(R.string.dont_forget_these_songs),
                                        onClick = { navController.navigate("section_detail/forgotten_favorites") },
                                    )
                                }
                                homeItem("forgotten_favorites_list", revealSeen, "trackGrid") {
                                    HomeTrackGrid(
                                        items = forgottenFavorites,
                                        state = forgottenFavoritesLazyGridState,
                                        rowSpacing = 6.dp,
                                        columnWidth = trackColumnWidth,
                                        key = { _, song -> song.id },
                                        content = trackRow,
                                    )
                                }
                            }
                        }
                        HomeSection.RecommendedForYou -> {
                            val recs = userRecommendedSongs
                            if (recs.isNotEmpty()) {
                                val owner = speedDialOwner
                                homeItem("recommended_for_you_title", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = if (owner != null) {
                                            stringResource(R.string.home_recommended_for_user, owner)
                                        } else {
                                            stringResource(R.string.home_recommended_for_you)
                                        },
                                        label = stringResource(R.string.home_recommended_eyebrow),
                                    )
                                }
                                homeItem("recommended_for_you_list", revealSeen, "trackGrid") {
                                    HomeTrackGrid(
                                        items = recs,
                                        state = recommendedForYouGridState,
                                        rowSpacing = 6.dp,
                                        columnWidth = trackColumnWidth,
                                        key = { _, song -> song.id },
                                    ) { _, song ->
                                        HomeTrackRow(
                                            thumbnailUrl = song.thumbnail,
                                            songId = song.id,
                                            title = song.title,
                                            subtitle = song.artists.joinToString(", ") { it.name },
                                            isActive = song.id == mediaMetadataState.value?.id,
                                            isPlaying = isPlayingNow,
                                            onClick = {
                                                playerConnection.playQueue(
                                                    YouTubeQueue.forSong(song.endpoint, song.toMediaMetadata())
                                                )
                                            },
                                            onLongClick = { showYtItemMenu(song) },
                                            onMoreClick = { showYtItemMenu(song) },
                                        )
                                    }
                                }
                            }
                        }
                        is HomeSection.HomePageSection -> {
                            val sectionData = homePage?.sections?.getOrNull(section.index)
                            sectionData?.let {
                                homeItem("home_section_title_${section.id}", revealSeen, "title") {
                                    HomeSectionTitle(
                                        title = sectionData.title,
                                        label = sectionData.label,
                                        thumbnail = sectionData.thumbnail?.let { thumbnailUrl ->
                                            {
                                                val shape = if (sectionData.endpoint?.isArtistEndpoint == true) {
                                                    CircleShape
                                                } else {
                                                    RoundedCornerShape(ThumbnailCornerRadius)
                                                }
                                                val iconRequest = remember(context, thumbnailUrl) {
                                                    val resized = thumbnailUrl.resize(96, 96)
                                                    ImageRequest.Builder(context).data(resized).memoryCacheKey("$resized@96").size(96).build()
                                                }
                                                AsyncImage(
                                                    model = iconRequest,
                                                    contentDescription = null,
                                                    modifier = Modifier.lookCover()
                                                        .size(30.dp)
                                                        .clip(shape)
                                                )
                                            }
                                        },
                                        onClick = sectionData.endpoint?.let { endpoint ->
                                            {
                                                val browseId = endpoint.browseId?.takeIf { it.isNotBlank() }
                                                if (browseId != null) {
                                                    when {
                                                        browseId == "FEmusic_moods_and_genres" ->
                                                            navController.navigate("mood_and_genres")
                                                        endpoint.params != null ->
                                                            navController.navigate(
                                                                "youtube_browse/${android.net.Uri.encode(browseId)}?params=${android.net.Uri.encode(endpoint.params)}"
                                                            )
                                                        else ->
                                                            navController.navigate("browse/${android.net.Uri.encode(browseId)}")
                                                    }
                                                }
                                            }
                                        },
                                    )
                                }

                                homeItem("home_section_list_${section.id}", revealSeen, "cardRow") {
                                    val videos = feedVideoRows[section.index]
                                    if (videos != null) {
                                        HomeCardRow(
                                            "home_section_${section.id}",
                                            videos,
                                            revealSeen,
                                            key = { it.item.id },
                                            content = videoRowCard,
                                        )
                                    } else {
                                        HomeCardRow("home_section_${section.id}", sectionData.items, revealSeen, key = { it.id }, content = ytItemCard)
                                    }
                                }
                            }
                        }
                    }

                    item(key = "section_spacer_${section.id}", contentType = "spacer") {
                        Spacer(modifier = Modifier.height(34.dp))
                    }
                }

                // only while something is really on its way, a page token alone used to leave these bones up forever when the next page couldn't load
                if (launchHold || (isFirstLoad && speedDialItems.isEmpty() && keepListening.isNullOrEmpty()) || isLoadingMore) {
                    item(key = "loading_bones", contentType = "bones") {
                        BonesHost(
                            modifier = Modifier
                                .animateItem(
                                    fadeInSpec = tween(220),
                                    placementSpec = null,
                                    fadeOutSpec = tween(220),
                                )
                                .launchRise(order = 2)
                        ) {
                            repeat(2) {
                                HomeSectionBones()
                                Spacer(modifier = Modifier.height(34.dp))
                            }
                        }
                    }
                }

                item(key = "bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(30.dp))
                }
            }
            }

            if (!com.mochyy.mochymusic.ui.theme.LookTheme.hideTopBar) {
            Box(
                modifier = Modifier.fillMaxWidth()
            ) {

                com.mochyy.mochymusic.ui.utils.OwnScope {
                val showHeroOverlay by remember(heroScrollProgressProvider) { derivedStateOf { heroScrollProgressProvider() > 0.01f } }
                if (showHeroOverlay) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                alpha = heroScrollProgressProvider().coerceIn(0f, 1f)
                            }
                    ) {
                        ProgressiveGlassBackground(
                            state = homeGlassState,
                            maxBlurRadius = { 50f },
                            foundationColor = backgroundColor,
                            direction = BlurDirection.BottomToTop,
                            steps = 3,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    val progressiveBar = com.mochyy.mochymusic.ui.component.rememberProgressiveBlur()
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .drawWithCache {
                                // every stop is black, so the fade is built once and only its alpha follows the scroll
                                val fade = if (progressiveBar) {
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.9f),
                                        0.3f to Color.Black.copy(alpha = 0.6f),
                                        0.6f to Color.Black.copy(alpha = 0.3f),
                                        1f to Color.Transparent
                                    )
                                } else {
                                    androidx.compose.ui.graphics.SolidColor(Color.Black.copy(alpha = com.mochyy.mochymusic.ui.component.FlatBarScrimAlpha))
                                }
                                onDrawBehind {
                                    drawRect(brush = fade, alpha = heroScrollProgressProvider().coerceIn(0f, 1f))
                                }
                            }
                    )
                }
                }

                com.mochyy.mochymusic.ui.utils.OwnScope {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            top = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding() + 14.dp,
                            bottom = 16.dp,
                            start = HomeContentInset,
                            end = 30.dp
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isScrolled by remember(heroScrollProgressState) { derivedStateOf { heroScrollProgressState.value > 0.5f } }
                    val topBarProgressState = animateFloatAsState(
                        targetValue = if (isScrolled) 1f else 0f,
                        animationSpec = com.mochyy.mochymusic.ui.utils.MochyMotion.Header,
                        label = "topBarProgress"
                    )

                    // the brand mark over the hero, swapped for a bold home once the hero scrolls away, and it's where the launch intro lands the splash mark
                    Box(contentAlignment = Alignment.CenterStart) {
                        Icon(
                            painter = painterResource(R.drawable.ic_mochy_mark),
                            contentDescription = "Mochy",
                            tint = com.mochyy.mochymusic.ui.theme.LookTheme.ink ?: Color.White,
                            modifier = Modifier
                                .launchMarkTarget()
                                .size(HomeMarkWidth, HomeMarkHeight)
                                .graphicsLayer {
                                    val p = topBarProgressState.value
                                    val a = 1f - p
                                    alpha = a
                                    val scale = 1f - p * 0.25f
                                    scaleX = scale
                                    scaleY = scale
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                    // drop the blur once hidden and step by 3 px so the fade reuses ~5 tiny targets
                                    val blurPx = ((p * 15f) / 3f).toInt() * 3f
                                    renderEffect = if (a > 0.001f && blurPx > 0.5f) BlurEffectCache.element(blurPx) else null
                                }
                        )

                        Text(
                            text = stringResource(R.string.home),
                            style = TextStyle(
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 32.sp,
                                letterSpacing = (-0.06).em,
                            ),
                            color = com.mochyy.mochymusic.ui.theme.LookTheme.ink ?: Color.White,
                            maxLines = 1,
                            modifier = Modifier.graphicsLayer {
                                val p = topBarProgressState.value
                                alpha = p
                                // drop the blur while at alpha 0 and step by 3 px so the title fade reuses ~5 tiny targets
                                val blurPx = (((1f - p) * 15f) / 3f).toInt() * 3f
                                renderEffect = if (p > 0.001f && blurPx > 0.5f) BlurEffectCache.element(blurPx) else null
                            }
                        )
                    }

                    val (profileAnchorMod, openProfilePopup) = rememberProfilePopupAnchor(
                        anchorId = "home",
                        navController = navController,
                        popupSheets = menuState,
                        showEditHome = true,
                    )
                    Box(
                        modifier = Modifier
                            .launchRise(order = 0, distance = HomeTopBarRise)
                            .graphicsLayer {
                                val scale = 1f - (topBarProgressState.value * 0.1f)
                                scaleX = scale
                                scaleY = scale
                                transformOrigin = TransformOrigin(1f, 0.5f)
                            }
                            .height(44.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = openProfilePopup),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            val avatarBoundsModifier = profileAnchorMod
                            if (profileImageUrl != null) {
                                AsyncImage(
                                    model = profileImageRequest,
                                    placeholder = painterResource(R.drawable.person),
                                    error = painterResource(R.drawable.person),
                                    contentDescription = stringResource(R.string.profile_label),
                                    modifier = avatarBoundsModifier
                                        .size(36.dp)
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = avatarBoundsModifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.person),
                                        contentDescription = stringResource(R.string.profile_label),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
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


        }
    }
    }
}

/** a mix's cover: its first song's art under the mix's colour, the mix's name and a button that saves it, ticked once it's saved */
@Composable
private fun MixCover(
    mix: HomeMix,
    title: String,
    saved: Boolean,
    onOpen: () -> Unit,
    onShuffle: () -> Unit,
    onSave: () -> Unit,
) {
    val tint = Color(mix.color)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .combinedClickable(onClick = onOpen, onLongClick = onShuffle),
    ) {
        AsyncImage(
            model = mix.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to tint.copy(alpha = 0.15f),
                        0.55f to tint.copy(alpha = 0.6f),
                        1f to tint.copy(alpha = 0.95f),
                    ),
                ),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 2,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, end = 46.dp, bottom = 10.dp),
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = if (saved) 0.55f else 0.35f))
                .clickable(onClick = onSave),
        ) {
            Icon(
                painter = painterResource(if (saved) R.drawable.check else R.drawable.playlist_add),
                contentDescription = stringResource(if (saved) R.string.mix_already_saved else R.string.mix_save_to_library),
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** the round button next to "Your mixes" that makes new ones; a spinner while they're being made */
@Composable
private fun MixRebuildButton(loading: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(end = HomeContentInset, bottom = 6.dp)
            .size(36.dp)
            .clip(CircleShape)
            .clickable(enabled = !loading, onClick = onClick),
    ) {
        if (loading) {
            androidx.compose.material3.CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.8f),
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.refresh),
                contentDescription = stringResource(R.string.mix_rebuild),
                tint = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** a mix's songs, opened by tapping it: play it, shuffle it, save it (once or renewed weekly), or start from any song */
@Composable
private fun MixSongsSheet(
    mix: HomeMix,
    title: String,
    savedKey: String,
    savedKeys: kotlinx.coroutines.flow.StateFlow<Set<String>>,
    liveIds: kotlinx.coroutines.flow.StateFlow<Set<String>>,
    onPlay: (index: Int, shuffled: Boolean) -> Unit,
    onSave: () -> Unit,
    onSaveWeekly: () -> Unit,
) {
    val saved = savedKey in savedKeys.collectAsState().value
    val weekly = mix.id in liveIds.collectAsState().value
    LazyColumn(
        contentPadding = PaddingValues(
            bottom = 8.dp + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding(),
        ),
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (mix.subtitle.isNotBlank()) {
                    Text(
                        text = mix.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            com.mochyy.mochymusic.ui.component.NewActionGrid(
                actions = listOf(
                    com.mochyy.mochymusic.ui.component.NewAction(
                        icon = { Icon(painterResource(R.drawable.play), contentDescription = null, modifier = Modifier.size(28.dp)) },
                        text = stringResource(R.string.play),
                        onClick = { onPlay(0, false) },
                    ),
                    com.mochyy.mochymusic.ui.component.NewAction(
                        icon = { Icon(painterResource(R.drawable.shuffle), contentDescription = null, modifier = Modifier.size(28.dp)) },
                        text = stringResource(R.string.shuffle),
                        onClick = { onPlay(0, true) },
                    ),
                    com.mochyy.mochymusic.ui.component.NewAction(
                        icon = {
                            Icon(
                                painterResource(if (saved) R.drawable.check else R.drawable.playlist_add),
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                            )
                        },
                        text = stringResource(if (saved) R.string.mix_already_saved else R.string.mix_save_to_library),
                        onClick = { if (!saved) onSave() },
                    ),
                    com.mochyy.mochymusic.ui.component.NewAction(
                        icon = {
                            Icon(
                                painterResource(if (weekly) R.drawable.check else R.drawable.refresh),
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                            )
                        },
                        text = stringResource(if (weekly) R.string.mix_weekly_on else R.string.mix_save_weekly),
                        onClick = { if (!weekly) onSaveWeekly() },
                    ),
                ),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        itemsIndexed(mix.songs, key = { index, song -> "${index}_${song.id}" }) { index, song ->
            com.mochyy.mochymusic.ui.component.MediaMetadataListItem(
                mediaMetadata = song,
                modifier = Modifier.clickable { onPlay(index, false) },
            )
        }
    }
}

/** a mix's name: the mood's own ("Chill mix") or built from the genre or artist it grew from */
@Composable
private fun mixTitle(mix: HomeMix): String =
    mix.mood?.let { stringResource(it.titleRes) }
        ?: stringResource(R.string.mix_style_title, mix.styleName.orEmpty())
