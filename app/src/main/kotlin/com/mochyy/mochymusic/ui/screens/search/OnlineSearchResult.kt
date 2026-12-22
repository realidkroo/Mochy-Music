// OnlineSearchResult.kt

package com.mochyy.mochymusic.ui.screens.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.Dp
import com.mochyy.mochymusic.ui.utils.isWideLayout
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import android.os.Build
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.backend.ServiceLinkResolver
import com.mochyy.mochymusic.module.IntegrationAlbum
import com.mochyy.mochymusic.module.IntegrationArtist
import com.mochyy.mochymusic.module.IntegrationPlaylist
import com.mochyy.mochymusic.module.IntegrationSearchResult
import com.mochyy.mochymusic.module.IntegrationTrack
import com.mochyy.mochymusic.module.catalog.SearchFilter.Companion.FILTER_ALBUM
import com.mochyy.mochymusic.module.catalog.SearchFilter.Companion.FILTER_ARTIST
import com.mochyy.mochymusic.module.catalog.SearchFilter.Companion.FILTER_COMMUNITY_PLAYLIST
import com.mochyy.mochymusic.module.catalog.SearchFilter.Companion.FILTER_EPISODES
import com.mochyy.mochymusic.module.catalog.SearchFilter.Companion.FILTER_FEATURED_PLAYLIST
import com.mochyy.mochymusic.module.catalog.SearchFilter.Companion.FILTER_SONG
import com.mochyy.mochymusic.module.catalog.SearchFilter.Companion.FILTER_VIDEO
import com.mochyy.mochymusic.module.catalog.AlbumItem
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.PauseSearchHistoryKey
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.db.entities.SearchHistory
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.extensions.togglePlayPause
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.playback.queues.YouTubeQueue
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.rememberRevealSeenState
import com.mochyy.mochymusic.ui.component.revealOnAppear
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.screens.profiles.rememberProfilePopupAnchor
import com.mochyy.mochymusic.ui.component.RoundedHighlight
import com.mochyy.mochymusic.ui.component.SongSwipeBox
import com.mochyy.mochymusic.ui.component.librarySwipeAction
import com.mochyy.mochymusic.ui.component.queueSwipeAction
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.ui.menu.YouTubeAlbumMenu
import com.mochyy.mochymusic.ui.menu.YouTubeArtistMenu
import com.mochyy.mochymusic.ui.menu.YouTubePlaylistMenu
import com.mochyy.mochymusic.ui.menu.YouTubeSongMenu
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.utils.resize
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.viewmodels.OnlineSearchViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.mochyy.mochymusic.ui.component.navigateToTab
import com.mochyy.mochymusic.ui.component.RemoteFocus

private sealed interface SearchCategory {
    val labelRes: Int
    data class Catalog(override val labelRes: Int, val filter: com.mochyy.mochymusic.module.catalog.SearchFilter?) : SearchCategory
    data object MochyUsers : SearchCategory {
        override val labelRes: Int = R.string.search_category_users
    }
}

private val SearchCategories: List<SearchCategory> = listOf(
    SearchCategory.Catalog(R.string.search_category_all, null),
    SearchCategory.Catalog(R.string.search_category_music, FILTER_SONG),
    SearchCategory.Catalog(R.string.search_category_artist, FILTER_ARTIST),
    SearchCategory.MochyUsers,
    SearchCategory.Catalog(R.string.search_category_video, FILTER_VIDEO),
    SearchCategory.Catalog(R.string.search_category_album, FILTER_ALBUM),
    SearchCategory.Catalog(R.string.search_category_playlist, FILTER_COMMUNITY_PLAYLIST),
    SearchCategory.Catalog(R.string.search_category_episodes, FILTER_EPISODES),
    SearchCategory.Catalog(R.string.search_category_featured, FILTER_FEATURED_PLAYLIST),
)

private val ServiceSearchCategories: List<SearchCategory> = listOf(
    SearchCategory.Catalog(R.string.search_category_all, null),
    SearchCategory.Catalog(R.string.search_category_music, FILTER_SONG),
    SearchCategory.Catalog(R.string.search_category_artist, FILTER_ARTIST),
    SearchCategory.MochyUsers,
    SearchCategory.Catalog(R.string.search_category_album, FILTER_ALBUM),
    SearchCategory.Catalog(R.string.search_category_playlist, FILTER_COMMUNITY_PLAYLIST),
)

@Composable
fun OnlineSearchResult(
    navController: NavController,
    viewModel: OnlineSearchViewModel = hiltViewModel(),
    pureBlack: Boolean = false,
) {
    val database = LocalDatabase.current
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    val pauseSearchHistory by rememberPreference(PauseSearchHistoryKey, defaultValue = false)
    val profilePicStr by rememberPreference(ProfilePicUriKey, defaultValue = "")

    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val searchFilter by viewModel.filter.collectAsState()
    var showingUsers by rememberSaveable(viewModel.query) { mutableStateOf(viewModel.query.trim().startsWith("@")) }
    val web = viewModel.webProvider
    val activeServiceName = web?.second ?: viewModel.activeServiceName
    val catalogAvailable by CatalogBackend.isAvailable.collectAsState()
    val summary = viewModel.summaryPage
    val serviceResult = viewModel.serviceResult
    val activeCategories = if (activeServiceName != null) ServiceSearchCategories else SearchCategories
    val summaryFailed = viewModel.summaryFailed
    val itemsPage by remember(searchFilter) {
        derivedStateOf { searchFilter?.value?.let { viewModel.viewStateMap[it] } }
    }
    val filterFailed by remember(searchFilter) {
        derivedStateOf { searchFilter?.value?.let { viewModel.failedFilters[it] == true } ?: false }
    }

    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(viewModel.query, TextRange(viewModel.query.length)))
    }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    val suggestionViewModel: com.mochyy.mochymusic.viewmodels.OnlineSearchSuggestionViewModel = hiltViewModel()
    val suggestionState = if (searchActive && web == null) suggestionViewModel.viewState.collectAsState().value
        else com.mochyy.mochymusic.viewmodels.SearchSuggestionViewState()
    val peopleViewModel: com.mochyy.mochymusic.viewmodels.PeopleSearchViewModel = hiltViewModel()
    val peopleState by peopleViewModel.state.collectAsState()
    val activeListState = rememberLazyListState()

    val listState = rememberLazyListState()
    val glassState = remember { GlassState() }
    val collapse = rememberCollapseProgress(listState)
    val searchActiveProgress = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (searchActive) 1f else 0f,
        animationSpec = com.mochyy.mochymusic.ui.utils.MochyMotion.Morph,
        label = "resultSearchActive",
    )
    val headerMorph = remember(viewModel.query) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(viewModel.query) {
        headerMorph.snapTo(0f)
        headerMorph.animateTo(1f, com.mochyy.mochymusic.ui.utils.MochyMotion.Morph)
    }
    val progressProvider = remember(collapse, searchActiveProgress) {
        { maxOf(collapse.value, searchActiveProgress.value) }
    }

    LaunchedEffect(searchActive, query.text, viewModel.query, web, showingUsers) {
        peopleViewModel.limit.value = if (searchActive) 5 else 20
        peopleViewModel.includeSelf.value = !searchActive
        peopleViewModel.query.value = if (web != null || (!showingUsers && !searchActive)) "" else if (searchActive) query.text else viewModel.query
        if (searchActive) {
            suggestionViewModel.query.value = query.text
        }
    }

    val selectedIndex = remember(showingUsers, searchFilter, activeCategories) {
        if (showingUsers) {
            activeCategories.indexOfFirst { it is SearchCategory.MochyUsers }.coerceAtLeast(0)
        } else {
            activeCategories.indexOfFirst { it is SearchCategory.Catalog && it.filter?.value == searchFilter?.value }.coerceAtLeast(0)
        }
    }

    LaunchedEffect(searchFilter, showingUsers, viewModel.selectedSource) { listState.scrollToItem(0) }

    LaunchedEffect(listState, itemsPage) {
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= info.totalItemsCount - 4
        }.collect { nearEnd ->
            if (nearEnd && itemsPage?.continuation != null) viewModel.loadMore()
        }
    }

    BackHandler {
        if (searchActive) {
            searchActive = false
            query = TextFieldValue(viewModel.query, TextRange(viewModel.query.length))
            focusManager.clearFocus()
        } else {
            navController.navigateUp()
        }
    }

    val submit: (String) -> Unit = remember(navController, pauseSearchHistory, viewModel.selectedSource) {
        { raw ->
            val text = raw.trim()
            searchActive = false
            focusManager.clearFocus()
            if (text.isNotEmpty() && text != viewModel.query) {
                navController.navigate(searchRoute(text, viewModel.selectedSource)) {
                    popUpTo(searchRoute(viewModel.query, viewModel.originalProvider)) {
                        inclusive = true
                    }
                }
                if (!pauseSearchHistory) {
                    coroutineScope.launch(Dispatchers.IO) {
                        database.query { insert(SearchHistory(query = text)) }
                    }
                }
            }
        }
    }

    val recentContext = androidx.compose.ui.platform.LocalContext.current
    val onItemClick: (CatalogItem) -> Unit = { item ->
        // kept for the search page's recent searches
        RecentSearches.add(recentContext, item)
        when (item) {
            is SongItem -> {
                if (item.id == mediaMetadata?.id) {
                    playerConnection.player.togglePlayPause()
                } else {
                    playerConnection.playQueue(YouTubeQueue.radio(item.toMediaMetadata()))
                }
            }

            is AlbumItem -> navController.navigate("album/${item.id}")
            is ArtistItem -> navController.navigate("artist/${item.id}")
            is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
        }
    }

    val onItemLongClick: (CatalogItem) -> Unit = { item ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        menuState.show {
            when (item) {
                is SongItem -> YouTubeSongMenu(item, navController, menuState::dismiss)
                is AlbumItem -> YouTubeAlbumMenu(item, navController, menuState::dismiss)
                is ArtistItem -> YouTubeArtistMenu(item, menuState::dismiss)
                is PlaylistItem -> YouTubePlaylistMenu(
                    playlist = item,
                    coroutineScope = coroutineScope,
                    onDismiss = menuState::dismiss,
                )
            }
        }
    }

    val bottomInset = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    // on its side the field is in the pane at the left (SearchSidePane): only the kinds of result sit over the list
    val landscape = com.mochyy.mochymusic.ui.utils.isLandscapeLayout()
    val statusTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()

    val top = remember(summary, viewModel.query) {
        summary?.let { pickTopResult(it.summaries.flatMap { section -> section.items }, viewModel.query) }
    }

    val obscured = com.mochyy.mochymusic.LocalAppContentObscured.current
    val screenWidthDp = with(androidx.compose.ui.platform.LocalDensity.current) {
        androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SearchColors.page(pureBlack))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // recorded while scrolling too, so the bar's blur never drops out mid-scroll
                .glassRoot(glassState, isActive = { progressProvider() > 0.01f && !obscured.value })
        ) {
            // wide screens show the results two to a row, so the rows aren't mostly empty space
            val columns = if (screenWidthDp >= 600.dp) 2 else 1
            // fresh pill-to-row morph state per category so tapping a category pill smoothly morphs its rows in
            val revealSeen = remember(showingUsers, searchFilter?.value, viewModel.selectedSource) {
                com.mochyy.mochymusic.ui.component.RevealSeenState()
            }
            val rowsHeight = (if (viewModel.sources.size > 1) 42.dp else 0.dp) + (if (web == null) 42.dp else 0.dp)
            val fixedTop = if (landscape) statusTop + SearchTopClearance + rowsHeight else
                searchActiveTopPadding() + (if (rowsHeight > 0.dp) rowsHeight + 4.dp else 0.dp)
            val expanded = if (landscape) 8.dp else searchTopBarHeight() - searchActiveTopPadding()
            if (web != null) {
                ProviderResults(web.first, viewModel.query, fixedTop, bottomInset, listState = listState, extra = expanded)
            } else LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = fixedTop + expanded,
                    bottom = bottomInset + 24.dp,
                ),
            ) {
                if (showingUsers) {
                    when {
                        peopleState.loading -> item(key = "users_loading") {
                            SearchPillLoader()
                        }
                        peopleState.unofficial -> item(key = "users_unofficial") {
                            SearchStatusMessage(message = stringResource(R.string.socials_unofficial))
                        }
                        peopleState.signedOut -> item(key = "users_signed_out") {
                            SearchStatusMessage(
                                message = stringResource(R.string.search_users_sign_in),
                                actionLabel = stringResource(R.string.search_users_sign_in_action),
                                onAction = { navController.navigate(com.mochyy.mochymusic.ui.screens.social.SocialRoutes.Socials) },
                            )
                        }
                        peopleState.tooShort -> item(key = "users_short") {
                            SearchStatusMessage(message = stringResource(R.string.search_users_min_chars))
                        }
                        peopleState.offline -> item(key = "users_offline") {
                            SearchStatusMessage(
                                message = stringResource(R.string.socials_offline),
                                actionLabel = stringResource(R.string.retry),
                                onAction = peopleViewModel::retry,
                            )
                        }
                        peopleState.people.isEmpty() -> item(key = "users_empty") {
                            SearchStatusMessage(message = stringResource(R.string.search_users_empty))
                        }
                        else -> {
                            items(
                                items = peopleState.people,
                                key = { "mochy_user_result_${it.id}" },
                                contentType = { "mochyUser" },
                            ) { person ->
                                Column(Modifier.pillMorphIn("user_${person.id}", revealSeen, cascade = true)) {
                                    com.mochyy.mochymusic.ui.screens.social.PersonRow(
                                        person = person,
                                        isMe = peopleState.myId != null && person.id == peopleState.myId,
                                        onOpen = {
                                            navController.navigate(com.mochyy.mochymusic.ui.screens.social.SocialRoutes.profile(person.handle))
                                        },
                                        onFollow = { peopleViewModel.toggleFollow(person) },
                                        textColor = SearchColors.Primary,
                                        softColor = SearchColors.Secondary,
                                    )
                                    SearchRule(horizontalPadding = SearchHorizontalPadding)
                                }
                            }
                        }
                    }
                } else if (activeServiceName != null) {
                    val result = serviceResult
                    if (viewModel.serviceSearching && result == null) {
                        item(key = "service_loading") {
                            SearchPillLoader()
                        }
                    } else if (result == null || (result.tracks.isEmpty() && result.artists.isEmpty() && result.albums.isEmpty() && result.playlists.isEmpty())) {
                        item(key = "service_empty") {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(220.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.search_no_results),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                                    color = SearchColors.Secondary,
                                )
                            }
                        }
                    } else {
                        val showTracks = searchFilter == null || searchFilter == FILTER_SONG
                        val showArtists = searchFilter == null || searchFilter == FILTER_ARTIST
                        val showAlbums = searchFilter == null || searchFilter == FILTER_ALBUM
                        val showPlaylists = searchFilter == null || searchFilter == FILTER_COMMUNITY_PLAYLIST

                        // Native Top Result card on "All" tab
                        if (searchFilter == null) {
                            val topTrack = result.tracks.firstOrNull()
                            val topArtist = result.artists.firstOrNull()?.takeIf {
                                it.name.equals(viewModel.query.trim(), ignoreCase = true)
                            }
                            if (topArtist != null) {
                                item(key = "svc_top_header") {
                                    SearchSectionHeader(title = stringResource(R.string.search_top_results), ruleAbove = false)
                                }
                                item(key = "svc_top_card") {
                                    ServiceTopResultCard(
                                        title = topArtist.name,
                                        subtitle = listOfNotNull(stringResource(R.string.item_kind_artist), topArtist.genres.firstOrNull(), activeServiceName).joinToString(" · "),
                                        artworkUrl = topArtist.artworkUrl,
                                        circle = true,
                                        onClick = { viewModel.startArtistRadio(topArtist, playerConnection) },
                                        onSecondaryAction = { submit(topArtist.name) },
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                }
                            } else if (topTrack != null) {
                                item(key = "svc_top_header") {
                                    SearchSectionHeader(title = stringResource(R.string.search_top_results), ruleAbove = false)
                                }
                                item(key = "svc_top_card") {
                                    ServiceTopResultCard(
                                        title = topTrack.title,
                                        subtitle = listOfNotNull(topTrack.artist.takeIf { it.isNotBlank() }, activeServiceName).joinToString(" · "),
                                        artworkUrl = topTrack.artworkUrl,
                                        circle = false,
                                        onClick = { viewModel.playServiceTrack(topTrack, playerConnection) },
                                        onSecondaryAction = { viewModel.startServiceRadio(topTrack, playerConnection) },
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                }
                            }
                        }

                        var renderedAny = searchFilter == null && (result.tracks.isNotEmpty() || result.artists.isNotEmpty())
                        if (showTracks && result.tracks.isNotEmpty()) {
                            val tracksToShow = if (searchFilter == null) result.tracks.take(4) else result.tracks
                            item(key = "svc_tracks_header") {
                                SearchSectionHeader(
                                    title = stringResource(R.string.search_category_music),
                                    ruleAbove = renderedAny,
                                )
                            }
                            renderedAny = true
                            items(
                                items = tracksToShow,
                                key = { t -> "svc_track_${t.id ?: "${t.title}_${t.artist}"}" },
                            ) { track ->
                                ServiceSearchTrackRow(
                                    track = track,
                                    busy = viewModel.serviceBusyTrackKey == viewModel.trackKey(track),
                                    onPlay = { viewModel.playServiceTrack(track, playerConnection) },
                                    onRadio = { viewModel.startServiceRadio(track, playerConnection) },
                                    onCopyLink = {
                                        val url = track.shareUrl ?: return@ServiceSearchTrackRow
                                        if (ServiceLinkResolver.copyToClipboard(recentContext, track.title, url)) {
                                            TopToaster.show(
                                                recentContext.getString(R.string.song_share_service_link_copied, activeServiceName),
                                                thumbnail = track.artworkUrl,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                        if (showArtists && result.artists.isNotEmpty()) {
                            val artistsToShow = if (searchFilter == null) result.artists.take(6) else result.artists
                            item(key = "svc_artists_header") {
                                SearchSectionHeader(title = stringResource(R.string.search_category_artist), ruleAbove = renderedAny)
                            }
                            renderedAny = true
                            items(
                                items = artistsToShow,
                                key = { a -> "svc_artist_${a.id}" },
                            ) { artist ->
                                ServiceSearchMetaRow(
                                    title = artist.name,
                                    subtitle = artist.genres.take(2).joinToString(" · ").ifBlank { activeServiceName },
                                    artworkUrl = artist.artworkUrl,
                                    circle = true,
                                    shareUrl = artist.shareUrl,
                                    onClick = { submit(artist.name) },
                                    onRadio = { viewModel.startArtistRadio(artist, playerConnection) },
                                    onCopyLink = { url ->
                                        if (ServiceLinkResolver.copyToClipboard(recentContext, artist.name, url)) {
                                            TopToaster.show(
                                                recentContext.getString(R.string.song_share_service_link_copied, activeServiceName),
                                                thumbnail = artist.artworkUrl,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                        if (showAlbums && result.albums.isNotEmpty()) {
                            val albumsToShow = if (searchFilter == null) result.albums.take(3) else result.albums
                            item(key = "svc_albums_header") {
                                SearchSectionHeader(title = stringResource(R.string.search_category_album), ruleAbove = renderedAny)
                            }
                            renderedAny = true
                            items(
                                items = albumsToShow,
                                key = { a -> "svc_album_${a.id}" },
                            ) { album ->
                                ServiceSearchMetaRow(
                                    title = album.name,
                                    subtitle = listOfNotNull(album.artist.takeIf { it.isNotBlank() }, album.releaseYear).joinToString(" · "),
                                    artworkUrl = album.artworkUrl,
                                    circle = false,
                                    shareUrl = album.shareUrl,
                                    onClick = { submit("${album.name} ${album.artist}".trim()) },
                                    onCopyLink = { url ->
                                        if (ServiceLinkResolver.copyToClipboard(recentContext, album.name, url)) {
                                            TopToaster.show(
                                                recentContext.getString(R.string.song_share_service_link_copied, activeServiceName),
                                                thumbnail = album.artworkUrl,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                        if (showPlaylists && result.playlists.isNotEmpty()) {
                            val playlistsToShow = if (searchFilter == null) result.playlists.take(6) else result.playlists
                            item(key = "svc_playlists_header") {
                                SearchSectionHeader(title = stringResource(R.string.search_category_playlist), ruleAbove = renderedAny)
                            }
                            items(
                                items = playlistsToShow,
                                key = { p -> "svc_playlist_${p.id}" },
                            ) { playlist ->
                                ServiceSearchMetaRow(
                                    title = playlist.name,
                                    subtitle = listOfNotNull(playlist.ownerName, playlist.trackCount?.let { pluralStringResource(R.plurals.sweep_ui1_track_count, it, it) }).joinToString(" · "),
                                    artworkUrl = playlist.artworkUrl,
                                    circle = false,
                                    shareUrl = playlist.shareUrl,
                                    onClick = {
                                        playlist.shareUrl?.let { url ->
                                            if (ServiceLinkResolver.copyToClipboard(recentContext, playlist.name, url)) {
                                                TopToaster.show(
                                                    recentContext.getString(R.string.song_share_service_link_copied, activeServiceName),
                                                    thumbnail = playlist.artworkUrl,
                                                )
                                            }
                                        }
                                    },
                                    onCopyLink = { url ->
                                        if (ServiceLinkResolver.copyToClipboard(recentContext, playlist.name, url)) {
                                            TopToaster.show(
                                                recentContext.getString(R.string.song_share_service_link_copied, activeServiceName),
                                                thumbnail = playlist.artworkUrl,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                } else if (!catalogAvailable) {
                    item(key = "byos_online_search_notice") {
                        com.mochyy.mochymusic.ui.screens.ByosOfflineBanner(
                            onOpenModules = {
                                navController.navigate(com.mochyy.mochymusic.ui.screens.settings.modules.ModulesRoute)
                            },
                            modifier = Modifier.padding(horizontal = SearchHorizontalPadding, vertical = 16.dp),
                        )
                    }
                } else if (searchFilter == null) {

                    val page = summary
                    if (page == null) {
                        if (summaryFailed) {
                            item(key = "summary_error") {
                                SearchStatusMessage(
                                    message = stringResource(R.string.error_unknown),
                                    actionLabel = stringResource(R.string.retry),
                                    onAction = viewModel::retry,
                                )
                            }
                        } else {
                            item(key = "loading") {
                                SearchPillLoader()
                            }
                        }
                    } else {
                        if (top != null) {
                            item(key = "top_header") {
                                SearchSectionHeader(
                                    title = stringResource(R.string.search_top_results),
                                    ruleAbove = false,
                                    modifier = Modifier.pillMorphIn("top_header_${top.id}", revealSeen, cascade = true),
                                )
                            }
                            item(key = "top_card") {
                                val active = mediaMetadata?.id == top.id
                                Column(Modifier.pillMorphIn("top_card_${top.id}", revealSeen, cascade = true)) {
                                    TopResultCard(
                                        item = top,
                                        isActive = active,
                                        isPlaying = active && isPlaying,
                                        onClick = { onItemClick(top) },
                                        onLongClick = { onItemLongClick(top) },
                                    )
                                    Spacer(modifier = Modifier.height(22.dp))
                                }
                            }
                        }

                        var renderedSection = false
                        if (peopleState.people.isNotEmpty()) {
                            val ruleAbove = top != null
                            renderedSection = true
                            item(key = "summary_users_header") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = SearchHorizontalPadding)
                                        .pillMorphIn("summary_users_header", revealSeen, cascade = true),
                                ) {
                                    if (ruleAbove) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(1.dp)
                                                .background(SearchColors.Divider)
                                        )
                                        Spacer(modifier = Modifier.height(18.dp))
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.search_category_users),
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = SearchColors.Primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (peopleState.people.size > 3) {
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = stringResource(R.string.search_users_see_all),
                                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                                color = SearchColors.Primary,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(SearchColors.Tile)
                                                    .clickable { showingUsers = true }
                                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                }
                            }
                            items(
                                items = peopleState.people.take(3),
                                key = { "summary_user_${it.id}" },
                                contentType = { "mochyUser" },
                            ) { person ->
                                Column(Modifier.pillMorphIn("summary_user_${person.id}", revealSeen, cascade = true)) {
                                    com.mochyy.mochymusic.ui.screens.social.PersonRow(
                                        person = person,
                                        isMe = peopleState.myId != null && person.id == peopleState.myId,
                                        onOpen = {
                                            navController.navigate(com.mochyy.mochymusic.ui.screens.social.SocialRoutes.profile(person.handle))
                                        },
                                        onFollow = { peopleViewModel.toggleFollow(person) },
                                        textColor = SearchColors.Primary,
                                        softColor = SearchColors.Secondary,
                                    )
                                    SearchRule(horizontalPadding = SearchHorizontalPadding)
                                }
                            }
                            item(key = "summary_users_gap") {
                                Spacer(modifier = Modifier.height(14.dp))
                            }
                        }

                        page.summaries.forEachIndexed { index, section ->
                            val rows = section.items.filter { it.id != top?.id }
                            if (rows.isNotEmpty()) {
                                // a row's own rule already closes the previous section
                                val ruleAbove = !renderedSection && top != null
                                renderedSection = true
                                item(key = "summary_header_${index}_${section.title}") {
                                    SearchSectionHeader(
                                        title = if (index == 0) stringResource(R.string.search_exact_matches) else section.title,
                                        ruleAbove = ruleAbove,
                                        modifier = Modifier.pillMorphIn("summary_header_${index}_${rows.first().id}", revealSeen, cascade = true),
                                    )
                                }
                                val chunked = rows.chunked(columns)
                                items(
                                    items = chunked,
                                    key = { chunk -> "c${columns}_summary_${index}_${chunk.first().id}" },
                                    contentType = { "resultRow" },
                                ) { rowItems ->
                                    Box(Modifier.pillMorphIn("summary_${index}_${rowItems.first().id}", revealSeen, cascade = true)) {
                                        ResultRowChunk(
                                            items = rowItems,
                                            columns = columns,
                                            mediaMetadataId = mediaMetadata?.id,
                                            onItemClick = onItemClick,
                                            onItemLongClick = onItemLongClick,
                                        )
                                    }
                                }
                                item(key = "summary_gap_$index") {
                                    Spacer(modifier = Modifier.height(18.dp))
                                }
                            }
                        }
                        if (top == null && !renderedSection) {
                            item(key = "summary_empty") {
                                SearchStatusMessage(message = stringResource(R.string.search_no_results))
                            }
                        }
                    }
                } else {
                    val page = itemsPage
                    if (page == null) {
                        if (filterFailed) {
                            item(key = "filter_error") {
                                SearchStatusMessage(
                                    message = stringResource(R.string.error_unknown),
                                    actionLabel = stringResource(R.string.retry),
                                    onAction = viewModel::retry,
                                )
                            }
                        } else {
                            item(key = "filter_loading") {
                                SearchPillLoader()
                            }
                        }
                    } else if (page.items.isEmpty()) {
                        item(key = "filter_empty") {
                            SearchStatusMessage(message = stringResource(R.string.search_no_results))
                        }
                    } else {
                        val chunked = page.items.chunked(columns)
                        items(
                            items = chunked,
                            key = { chunk -> "c${columns}_${chunk.first().id}" },
                            contentType = { "resultRow" },
                        ) { rowItems ->
                            Box(Modifier.pillMorphIn("filtered_${rowItems.first().id}", revealSeen, cascade = true)) {
                                ResultRowChunk(
                                    items = rowItems,
                                    columns = columns,
                                    mediaMetadataId = mediaMetadata?.id,
                                    onItemClick = onItemClick,
                                    onItemLongClick = onItemLongClick,
                                )
                            }
                        }
                    }
                }
            }
        }

        val selectCategory: (Int) -> Unit = { index ->
            when (val picked = activeCategories.getOrNull(index)) {
                is SearchCategory.MochyUsers -> showingUsers = true
                is SearchCategory.Catalog -> {
                    showingUsers = false
                    viewModel.filter.value = picked.filter
                }
                null -> Unit
            }
        }

        if (landscape) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to SearchColors.page(pureBlack),
                            0.7f to SearchColors.page(pureBlack).copy(alpha = 0.9f),
                            1f to Color.Transparent,
                        )
                    )
                    .padding(top = statusTop + SearchTopClearance - 4.dp, bottom = 14.dp),
            ) {
                SearchHeaderRows(viewModel, activeCategories, selectedIndex, selectCategory)
            }
        } else {
            val showActiveOverlay by remember { derivedStateOf { searchActiveProgress.value > 0.005f } }
            if (showActiveOverlay) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val titleTravelPx = remember(density) { with(density) { SearchTitleBlockHeight.toPx() } }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = searchActiveProgress.value.coerceIn(0f, 1f) }
                        .background(SearchColors.page(pureBlack)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = searchActiveProgress.value.coerceIn(0f, 1f)
                                translationY = (1f - p) * titleTravelPx
                                scaleX = 0.94f + 0.06f * p
                                scaleY = 0.96f + 0.04f * p
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                            }
                    ) {
                        if (web != null) ProviderResults(web.first, query.text, searchActiveTopPadding(), bottomInset, typing = true)
                        else SearchActiveContent(
                            listState = activeListState,
                            query = query.text,
                            state = suggestionState,
                            onFill = { text -> query = TextFieldValue(text, TextRange(text.length)) },
                            onSubmit = submit,
                            onDeleteHistory = { entry ->
                                coroutineScope.launch(Dispatchers.IO) {
                                    database.query { delete(entry) }
                                }
                            },
                            navController = navController,
                            topPadding = searchActiveTopPadding(),
                            people = peopleState.people,
                            myId = peopleState.myId,
                            onToggleFollow = peopleViewModel::toggleFollow,
                        )
                    }
                }
            }
            SearchGlassTopBar(
                glassState = glassState,
                progressProvider = progressProvider,
                pureBlack = pureBlack,
                title = stringResource(R.string.search),
                trailing = {
                    val (anchorMod, openPopup) = rememberProfilePopupAnchor(
                        anchorId = "search_result",
                        navController = navController,
                        popupSheets = menuState,
                        showEditHome = false,
                    )
                    SearchAvatar(
                        imageUrl = profilePicStr.ifBlank { null },
                        onClick = openPopup,
                        modifier = anchorMod,
                    )
                },
                below = if (searchActive || (web != null && viewModel.sources.size == 1)) null else {
                    {
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val dropPx = remember(density) { with(density) { 14.dp.toPx() } }
                        Box(
                            modifier = Modifier.graphicsLayer {
                                val p = headerMorph.value.coerceIn(0f, 1f)
                                alpha = p
                                translationY = -(1f - p) * dropPx
                                scaleY = 0.88f + 0.12f * p
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                            },
                        ) {
                            SearchHeaderRows(viewModel, activeCategories, selectedIndex, selectCategory)
                        }
                    }
                },
            ) {
                SearchField(
                    value = query,
                    onValueChange = {
                        query = it
                        searchActive = true
                    },
                    onSearch = submit,
                    focused = searchActive,
                    onFocusChanged = { focused ->
                        if (focused) searchActive = true
                    },
                    placeholder = if (activeServiceName != null) {
                        stringResource(R.string.search_service_placeholder, activeServiceName)
                    } else {
                        stringResource(R.string.search_placeholder_tracks_albums)
                    },
                    leading = {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = null,
                            tint = SearchColors.Secondary,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = RemoteFocus,
                                ) {
                                    if (searchActive) {
                                        searchActive = false
                                        query = TextFieldValue(viewModel.query, TextRange(viewModel.query.length))
                                        focusManager.clearFocus()
                                    } else {
                                        navController.navigateUp()
                                    }
                                },
                        )
                    },
                    trailing = if (query.text.isNotEmpty()) {
                        {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = null,
                                tint = SearchColors.Secondary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = RemoteFocus,
                                    ) {
                                        query = TextFieldValue("")
                                        searchActive = true
                                    },
                            )
                        }
                    } else null,
                )
            }
        }
    }
}

// youtube's own first pick, unless another result matches the typed words clearly better; taking the first song anywhere showed songs nobody searched for
private fun pickTopResult(items: List<CatalogItem>, query: String): CatalogItem? {
    if (items.isEmpty()) return null
    val words = searchWords(query)
    if (words.isEmpty()) return items.first()
    val typed = words.joinToString(" ")

    items.filterIsInstance<ArtistItem>()
        .firstOrNull { searchWords(it.title).joinToString(" ") == typed }
        ?.let { return it }

    // the highest score wins, and on a tie the one youtube put first
    var best: CatalogItem? = null
    var bestScore = 0
    items.forEach { item ->
        val score = matchScore(item, words, typed)
        if (score > bestScore) {
            best = item
            bestScore = score
        }
    }
    return best ?: items.first()
}

// how well an item's title and credits cover the typed words: all of them beats some, the exact title beats both, and a music video gives way to the song
private fun matchScore(item: CatalogItem, words: List<String>, typed: String): Int {
    val title = searchWords(item.title)
    val credits = when (item) {
        is SongItem -> item.artists.flatMap { searchWords(it.name) }
        is AlbumItem -> item.artists.orEmpty().flatMap { searchWords(it.name) }
        is PlaylistItem -> item.author?.name?.let(::searchWords).orEmpty()
        else -> emptyList()
    }
    val known = (title + credits).toHashSet()
    val found = words.count { it in known }
    if (found == 0) return 0
    var score = found * 100 / words.size
    if (title.joinToString(" ") == typed) score += 100 else if (found == words.size) score += 40
    if (item is SongItem && item.isVideoSong) score -= 5
    return score.coerceAtLeast(1)
}

// lowercase words without accents, so "Beyoncé" and "beyonce" match
internal fun searchWords(text: String): List<String> =
    AccentMarks.replace(java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD), "")
        .split(WordBreaks)
        .filter { it.isNotEmpty() }

private val AccentMarks = Regex("\\p{M}+")
private val WordBreaks = Regex("[^\\p{L}\\p{N}]+")

@Composable
private fun TopResultCard(
    item: CatalogItem,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kind = when (item) {
        is SongItem -> when {
            item.isPodcastEpisode -> stringResource(R.string.item_kind_episode)
            item.isVideoSong -> stringResource(R.string.item_kind_video)
            else -> stringResource(R.string.item_kind_song)
        }
        is AlbumItem -> stringResource(R.string.item_kind_album)
        is ArtistItem -> stringResource(R.string.item_kind_artist)
        is PlaylistItem -> stringResource(R.string.item_kind_playlist)
    }
    val detail = when (item) {
        is SongItem -> listOfNotNull(
            kind,
            episodeShowName(item)
                ?.takeIf { it.isNotBlank() }
                ?.let { stringResource(R.string.search_by_artist, it) },
            item.duration?.let { formatDuration(it) },
        ).joinToString("  •  ")

        is AlbumItem -> listOfNotNull(
            kind,
            item.artists?.joinToString { it.name }?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.search_by_artist, it) },
            item.year?.toString(),
        ).joinToString("  •  ")

        is ArtistItem -> kind
        is PlaylistItem -> listOfNotNull(kind, item.author?.name?.let { stringResource(R.string.search_by_artist, it) }, item.songCountText)
            .joinToString("  •  ")
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SearchHorizontalPadding)
            .clip(RoundedCornerShape(16.dp))
            .background(SearchColors.Tile)
            .searchCardBorder(16.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {

        if (item.thumbnail != null) {
            AsyncImage(
                model = item.thumbnail?.resize(256, 256),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        alpha = 0.55f
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            renderEffect = com.mochyy.mochymusic.ui.component.BlurEffectCache.get(
                                70f,
                                android.graphics.Shader.TileMode.CLAMP
                            )
                        }
                    },
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.35f),
                            0.55f to Color.Black.copy(alpha = 0.62f),
                            1f to Color.Black.copy(alpha = 0.88f),
                        )
                    )
            )
        }

        Column(modifier = Modifier.padding(16.dp)) {
        SearchArtwork(
            url = item.thumbnail,
            size = 108.dp,
            circle = item is ArtistItem,
            corner = 8.dp,
            sharedElementKey = com.mochyy.mochymusic.ui.component.coverTransitionKey(item),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = SearchColors.Primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = SearchColors.Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (item !is ArtistItem) {
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(
                            if (isActive && isPlaying) R.drawable.ic_untitled_pause else R.drawable.play
                        ),
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun ResultRowChunk(
    items: List<CatalogItem>,
    columns: Int,
    mediaMetadataId: String?,
    onItemClick: (CatalogItem) -> Unit,
    onItemLongClick: (CatalogItem) -> Unit,
) {
    if (columns > 1) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SearchHorizontalPadding - 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.forEach { item ->
                ResultRow(
                    item = item,
                    isActive = mediaMetadataId == item.id,
                    onClick = { onItemClick(item) },
                    onLongClick = { onItemLongClick(item) },
                    onMenu = { onItemLongClick(item) },
                    horizontalPadding = 8.dp,
                    modifier = Modifier.weight(1f),
                )
            }
            repeat(columns - items.size) {
                Spacer(Modifier.weight(1f))
            }
        }
    } else {
        val item = items.first()
        ResultRow(
            item = item,
            isActive = mediaMetadataId == item.id,
            onClick = { onItemClick(item) },
            onLongClick = { onItemLongClick(item) },
            onMenu = { onItemLongClick(item) },
        )
    }
}

// no play state here: rows only tint the active title, so a play or pause leaves every row alone
@Composable
private fun ResultRow(
    item: CatalogItem,
    isActive: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = SearchHorizontalPadding,
) {
    val albumLabel = stringResource(R.string.item_kind_album)
    val artistLabel = stringResource(R.string.item_kind_artist)
    val playlistLabel = stringResource(R.string.item_kind_playlist)
    val subtitle = when (item) {
        // a filtered podcast episode carries the air date as its artist and the show as its album;
        // the summary rows already resolve the show into the artist line
        is SongItem -> listOfNotNull(
            episodeShowName(item)?.takeIf { it.isNotBlank() },
            item.duration?.let { formatDuration(it) },
        ).joinToString("  •  ")

        is AlbumItem -> listOfNotNull(
            albumLabel,
            item.artists?.joinToString { it.name }?.takeIf { it.isNotBlank() },
        ).joinToString("  •  ")

        is ArtistItem -> artistLabel
        is PlaylistItem -> listOfNotNull(playlistLabel, item.author?.name).joinToString("  •  ")
    }

    val row: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    interactionSource = null,
                    indication = ResultRowHighlight,
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .padding(horizontal = horizontalPadding, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SearchArtwork(
                url = item.thumbnail,
                size = 46.dp,
                circle = item is ArtistItem,
                sharedElementKey = com.mochyy.mochymusic.ui.component.coverTransitionKey(item),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),

                    color = if (isActive) Color(0xFF7FD1FF) else SearchColors.Primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = SearchColors.Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            SearchOverflowDots(onClick = onMenu)
        }
    }

    Column(modifier = modifier) {
        // songs slide to queue or save to the library; Settings > Gesture sets which side does which
        if (item is SongItem) {
            SongSwipeBox(
                library = { librarySwipeAction(item) },
                queue = { queueSwipeAction { item.toMediaItem() } },
            ) {
                row()
            }
        } else {
            row()
        }
        SearchRule(horizontalPadding = horizontalPadding)
    }
}

// pressing a result lights a pill from one side of the screen to the other
private val ResultRowHighlight = RoundedHighlight(cornerRadius = 100.dp, spillX = (-10).dp)

/** the show a podcast episode belongs to; songs keep their artists line */
private fun episodeShowName(item: SongItem): String? =
    if (item.isPodcastEpisode) item.album?.name ?: item.artists.joinToString { it.name }
    else item.artists.joinToString { it.name }

private fun formatDuration(seconds: Int): String {
    val hours = seconds / 3600
    val minutes = seconds % 3600 / 60
    val remainder = seconds % 60
    // podcast episodes run past an hour, where 90:00 reads wrong
    return if (hours > 0) {
        "$hours:${minutes.toString().padStart(2, '0')}:${remainder.toString().padStart(2, '0')}"
    } else {
        "$minutes:${remainder.toString().padStart(2, '0')}"
    }
}

@Composable
private fun ServiceTopResultCard(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    circle: Boolean,
    onClick: () -> Unit,
    onSecondaryAction: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SearchHorizontalPadding)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = RemoteFocus,
                onClick = onClick,
            )
            .padding(14.dp),
    ) {
        AsyncImage(
            model = artworkUrl?.resize(240, 240),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(64.dp)
                .clip(if (circle) CircleShape else RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.08f)),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = SearchColors.Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = RemoteFocus,
                    onClick = onSecondaryAction,
                ),
        ) {
            Icon(
                painter = painterResource(R.drawable.radio),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun ServiceSearchTrackRow(
    track: IntegrationTrack,
    busy: Boolean,
    onPlay: () -> Unit,
    onRadio: () -> Unit,
    onCopyLink: () -> Unit,
) {
    val subtitle = buildString {
        append(track.artist)
        track.durationMs?.takeIf { it > 0 }?.let { ms ->
            if (isNotEmpty()) append(" · ")
            append(formatDuration((ms / 1000L).toInt()))
        }
    }
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    enabled = !busy,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ResultRowHighlight,
                    onClick = onPlay,
                )
                .padding(horizontal = SearchHorizontalPadding, vertical = 8.dp),
        ) {
            AsyncImage(
                model = track.artworkUrl?.resize(144, 144),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
                    color = if (busy) Color.White.copy(alpha = 0.55f) else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = SearchColors.Secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (track.id != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(
                            enabled = !busy,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = RemoteFocus,
                            onClick = onRadio,
                        ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.radio),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (track.shareUrl != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = RemoteFocus,
                            onClick = onCopyLink,
                        ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.link),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        SearchRule(horizontalPadding = SearchHorizontalPadding)
    }
}

@Composable
private fun ServiceSearchMetaRow(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    circle: Boolean,
    shareUrl: String?,
    onClick: () -> Unit,
    onRadio: (() -> Unit)? = null,
    onCopyLink: (String) -> Unit,
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ResultRowHighlight,
                    onClick = onClick,
                )
                .padding(horizontal = SearchHorizontalPadding, vertical = 8.dp),
        ) {
            AsyncImage(
                model = artworkUrl?.resize(144, 144),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(if (circle) CircleShape else RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = SearchColors.Secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onRadio != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = RemoteFocus,
                            onClick = onRadio,
                        ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.radio),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (shareUrl != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = RemoteFocus,
                            onClick = { onCopyLink(shareUrl) },
                        ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.link),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        SearchRule(horizontalPadding = SearchHorizontalPadding)
    }
}

// the sources in the app graph's search stack, when there's more than one, over the result kinds
@Composable
private fun SearchHeaderRows(
    viewModel: OnlineSearchViewModel,
    categories: List<SearchCategory>,
    selectedIndex: Int,
    onSelectCategory: (Int) -> Unit,
) {
    androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        val sources = viewModel.sources
        if (sources.size > 1) {
            SearchCategoryRow(
                categories = sources.map { it.second },
                selectedIndex = sources.indexOfFirst { it.first == viewModel.selectedSource }.coerceAtLeast(0),
                onSelect = { index -> viewModel.selectSource(sources[index].first) },
            )
        }
        if (viewModel.webProvider == null) SearchCategoryRow(
            categories = categories.map { stringResource(it.labelRes) },
            selectedIndex = selectedIndex,
            onSelect = onSelectCategory,
        )
    }
}

@Composable
internal fun SearchStatusMessage(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                color = SearchColors.Secondary,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = SearchColors.Primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable(onClick = onAction)
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
        }
    }
}
