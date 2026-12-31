// SearchScreen.kt

package com.mochyy.mochymusic.ui.screens.search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.unit.Dp
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.ui.screens.Screens
import com.mochyy.mochymusic.module.catalog.AlbumItem
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.WatchEndpoint
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.MediaUrlParser
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.PauseSearchHistoryKey
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.db.entities.SearchHistory
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.playback.queues.YouTubeQueue
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.RevealSeenState
import com.mochyy.mochymusic.ui.component.rememberRevealSeenState
import com.mochyy.mochymusic.ui.component.revealOnAppear
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.ui.menu.AlbumMenu
import com.mochyy.mochymusic.ui.menu.ArtistMenu
import com.mochyy.mochymusic.ui.menu.PlaylistMenu
import com.mochyy.mochymusic.ui.menu.SongMenu
import com.mochyy.mochymusic.ui.menu.YouTubeAlbumMenu
import com.mochyy.mochymusic.ui.menu.YouTubeArtistMenu
import com.mochyy.mochymusic.ui.menu.YouTubePlaylistMenu
import com.mochyy.mochymusic.ui.menu.YouTubeSongMenu
import com.mochyy.mochymusic.ui.screens.library.openLibraryItem
import com.mochyy.mochymusic.ui.screens.profiles.rememberProfilePopupAnchor
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.viewmodels.MoodAndGenresViewModel
import com.mochyy.mochymusic.viewmodels.coverKey
import com.mochyy.mochymusic.viewmodels.OnlineSearchSuggestionViewModel
import com.mochyy.mochymusic.viewmodels.SearchSuggestionViewState
import com.mochyy.mochymusic.viewmodels.withoutLibraryRepeats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.mochyy.mochymusic.ui.component.navigateToTab
import com.mochyy.mochymusic.ui.component.RemoteFocus

/** set on the search page's entry to open its field with the keyboard up */
internal const val SearchFocusKey = "focusSearch"

/** opens the search page's field, ready to type (the Search tab's double tap) */
fun NavController.requestSearchFocus() {
    runCatching { getBackStackEntry(Screens.Search.route) }.getOrNull()
        ?.savedStateHandle?.set(SearchFocusKey, true)
}

@Composable
fun SearchScreen(
    navController: NavController,
    pureBlack: Boolean,
) {
    // on its side the field and its history stay in the pane at the left (SearchSidePane), so this side shows the categories
    if (com.mochyy.mochymusic.ui.utils.isLandscapeLayout()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SearchColors.page(pureBlack))
        ) {
            SearchBrowseContent(
                listState = rememberLazyListState(),
                navController = navController,
                columns = 3,
                topPadding = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding() + SearchTopClearance,
            )
        }
        return
    }
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val playerConnection = LocalPlayerConnection.current
    val pauseSearchHistory by rememberPreference(PauseSearchHistoryKey, defaultValue = false)
    val offlineMode by rememberPreference(com.mochyy.mochymusic.constants.OfflineModeKey, defaultValue = false)
    val catalogAvailable by com.mochyy.mochymusic.backend.CatalogBackend.isAvailable.collectAsState()
    // the app graph's search stack decides who search opens on; a sign in or out can change it too
    val routePlan by com.mochyy.mochymusic.modules.graph.AppRoutes.plan.collectAsState()
    val svcVersion by com.mochyy.mochymusic.backend.ServiceIntegrationBackend.stateVersion.collectAsState()
    val activeServiceName = remember(routePlan, svcVersion) {
        com.mochyy.mochymusic.viewmodels.ServiceHomeProvider.activeSearchModule()?.info?.name
    }
    // nothing in the search stack can answer (unplugged, emptied, or no catalog and no service): search stays on your library
    val modules = playerConnection?.service?.sourceModules
    val sourceEntries = modules?.entries?.collectAsState()?.value
    val providers = remember(modules, sourceEntries, routePlan, offlineMode) {
        if (offlineMode) emptyList() else modules?.searchable().orEmpty()
    }
    var preferred by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = providers.firstOrNull { it.first == preferred }
    val localOnlySearch = remember(offlineMode, routePlan, svcVersion, catalogAvailable) {
        offlineMode || com.mochyy.mochymusic.modules.graph.AppRoutes.searchSources().isEmpty()
    }
    val profilePicStr by rememberPreference(ProfilePicUriKey, defaultValue = "")

    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue())
    }
    var active by rememberSaveable { mutableStateOf(false) }

    val browseListState = rememberLazyListState()
    val activeListState = rememberLazyListState()
    val glassState = remember { GlassState() }

    val collapse = rememberCollapseProgress(browseListState)

    val activeProgress = animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = com.mochyy.mochymusic.ui.utils.MochyMotion.Morph,
        label = "searchActive",
    )

    val progressProvider = remember(collapse, activeProgress) {
        { maxOf(collapse.value, activeProgress.value) }
    }

    val commit: (String) -> Unit = remember(navController, pauseSearchHistory, localOnlySearch, selected) {
        { raw ->
            val text = raw.trim()
            if (selected != null && text.isNotEmpty()) {
                focusManager.clearFocus()
                navController.navigate(searchRoute(text, selected.first))
                if (!pauseSearchHistory) coroutineScope.launch(Dispatchers.IO) {
                    database.query { insert(SearchHistory(query = text)) }
                }
            } else if (localOnlySearch && text.isNotEmpty()) {
                // local-only mode: library matches stay on screen with zero online queries
                focusManager.clearFocus()
            } else if (text.isNotEmpty()) {
                focusManager.clearFocus()
                when (val parsed = MediaUrlParser.parse(text)) {
                    is MediaUrlParser.ParsedUrl.Track -> {
                        active = false
                        playerConnection?.playQueue(YouTubeQueue.radio(parsed.id))
                    }

                    is MediaUrlParser.ParsedUrl.Artist -> {
                        active = false
                        navController.navigate("artist/${parsed.id}")
                    }

                    is MediaUrlParser.ParsedUrl.Album -> {
                        active = false
                        navController.navigate("album/${parsed.id}")
                    }

                    is MediaUrlParser.ParsedUrl.Playlist -> {
                        active = false
                        navController.navigate("online_playlist/${parsed.id}")
                    }

                    null ->
                        navController.navigate(searchRoute(text))
                }
                if (!pauseSearchHistory) {
                    coroutineScope.launch(Dispatchers.IO) {
                        database.query { insert(SearchHistory(query = text)) }
                    }
                }
            }
        }
    }

    BackHandler(enabled = active) {
        active = false
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    LaunchedEffect(active) {
        if (active) {
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }

    // two taps on the search tab ask for the field, read from this page's own entry which the tab flags so other pages opening don't recompose the search page
    val backStackEntry = androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current
        as? androidx.navigation.NavBackStackEntry
    val focusAsked = remember(backStackEntry) {
        backStackEntry?.savedStateHandle?.getStateFlow(SearchFocusKey, false)
    }?.collectAsState()
    LaunchedEffect(focusAsked?.value) {
        if (focusAsked?.value != true) return@LaunchedEffect
        backStackEntry?.savedStateHandle?.set(SearchFocusKey, false)
        if (active) {
            // already open: just bring the keyboard back
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        } else {
            active = true
        }
    }

    // only lets go of focus this page's own field holds, a page leaving after the next one opened must not close that one's keyboard
    var fieldFocused by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose { if (fieldFocused) focusManager.clearFocus() }
    }

    val showBrowse by remember { derivedStateOf { activeProgress.value < 0.995f } }
    val showActive by remember { derivedStateOf { activeProgress.value > 0.005f } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SearchColors.page(pureBlack))
    ) {

        Box(
            modifier = Modifier
                .fillMaxSize()
                // recorded while scrolling too, so the bar's blur never drops out mid-scroll
                .glassRoot(glassState, isActive = { progressProvider() > 0.01f })
        ) {
            if (showBrowse) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 1f - activeProgress.value }
                ) {
                    SearchBrowseContent(
                        listState = browseListState,
                        navController = navController,
                        activeServiceName = activeServiceName,
                    )
                }
            }
            // start suggestions on focus, before the first visible frame of the search field's move
            if (active || showActive) {
                val top = searchActiveTopPadding()
                val inset = if (providers.isEmpty()) top else top + 46.dp
                if (selected != null) {
                    val bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        alpha = activeProgress.value.coerceIn(0f, 1f)
                        translationY = (1f - alpha) * SearchTitleBlockHeight.toPx()
                    }) {
                        ProviderResults(selected.first, query.text, inset, bottom, typing = true)
                    }
                } else {
                    val suggestionViewModel: OnlineSearchSuggestionViewModel = hiltViewModel()
                    val peopleViewModel: com.mochyy.mochymusic.viewmodels.PeopleSearchViewModel = hiltViewModel()
                    LaunchedEffect(active, query.text) {
                        if (active) {
                            suggestionViewModel.query.value = query.text
                            peopleViewModel.query.value = query.text
                        }
                    }
                    DisposableEffect(peopleViewModel) {
                        onDispose { peopleViewModel.query.value = "" }
                    }
                    val suggestionState by suggestionViewModel.viewState.collectAsStateWithLifecycle()
                    val peopleState by peopleViewModel.state.collectAsStateWithLifecycle()
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val titleTravelPx = remember(density) { with(density) { SearchTitleBlockHeight.toPx() } }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = activeProgress.value.coerceIn(0f, 1f)
                                alpha = p
                                // ride locked beneath the morphing search pill as it glides up to the top
                                translationY = (1f - p) * titleTravelPx
                                scaleX = 0.94f + 0.06f * p
                                scaleY = 0.96f + 0.04f * p
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                            }
                    ) {
                        SearchActiveContent(
                            listState = activeListState,
                            topPadding = inset,
                            query = query.text,
                            state = suggestionState,
                            onFill = { text ->
                                query = TextFieldValue(text, TextRange(text.length))
                            },
                            onSubmit = commit,
                            onDeleteHistory = { entry ->
                                coroutineScope.launch(Dispatchers.IO) {
                                    database.query { delete(entry) }
                                }
                            },
                            navController = navController,
                            people = peopleState.people,
                            myId = peopleState.myId,
                            onToggleFollow = peopleViewModel::toggleFollow,
                        )
                    }
                }
            }
        }

        SearchGlassTopBar(
            glassState = glassState,
            progressProvider = progressProvider,
            pureBlack = pureBlack,
            title = stringResource(R.string.search),
            below = if (active && providers.isNotEmpty()) {
                {
                    val defaultName = if (localOnlySearch) stringResource(R.string.filter_library) else
                        activeServiceName ?: com.mochyy.mochymusic.backend.CatalogBackend.activeProviderName.value ?: stringResource(R.string.search)
                    SearchCategoryRow(
                        categories = listOf(defaultName) + providers.map { it.second },
                        selectedIndex = providers.indexOf(selected) + 1,
                        onSelect = { preferred = providers.getOrNull(it - 1)?.first },
                    )
                }
            } else null,
            trailing = {
                val menuState = LocalMenuState.current
                val (anchorMod, openPopup) = rememberProfilePopupAnchor(
                    anchorId = "search",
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
        ) {
            SearchField(
                value = query,
                onValueChange = { query = it },
                onSearch = commit,
                placeholder = if (selected != null) {
                    stringResource(R.string.search_service_placeholder, selected.second)
                } else if (activeServiceName != null) {
                    stringResource(R.string.search_service_placeholder, activeServiceName)
                } else {
                    stringResource(R.string.search_tracks_placeholder)
                },
                focused = active,
                leading = if (active) {
                    {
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
                                    active = false
                                    focusManager.clearFocus()
                                },
                        )
                    }
                } else {
                    null
                },
                trailing = if (query.text.isNotEmpty()) {
                    {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = null,
                            tint = SearchColors.Secondary,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = RemoteFocus,
                                ) { query = TextFieldValue("") },
                        )
                    }
                } else {
                    null
                },
                focusRequester = focusRequester,
                onFocusChanged = { focused ->
                    fieldFocused = focused
                    if (focused) active = true
                },
                readOnlyClick = if (!active) {
                    { active = true }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun SearchBrowseContent(
    listState: LazyListState,
    navController: NavController,
    viewModel: MoodAndGenresViewModel = hiltViewModel(),
    // tiles in a row: two upright, three in the wider pane on its side
    columns: Int = 2,
    topPadding: Dp = searchTopBarHeight(withTitle = true),
    activeServiceName: String? = null,
) {
    val sections by viewModel.moodAndGenres.collectAsState()
    val catalogAvailable by com.mochyy.mochymusic.backend.CatalogBackend.isAvailable.collectAsState()
    val bottomInset = LocalPlayerAwareWindowInsets.current
        .asPaddingValues()
        .calculateBottomPadding()

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = topPadding,
            bottom = bottomInset + 24.dp,
        ),
    ) {
        val list = sections
        if (!catalogAvailable && activeServiceName == null) {
            item(key = "byos_search_notice") {
                com.mochyy.mochymusic.ui.screens.ByosOfflineBanner(
                    onOpenModules = {
                        navController.navigate(com.mochyy.mochymusic.ui.screens.settings.modules.ModulesRoute)
                    },
                    modifier = Modifier.padding(horizontal = SearchHorizontalPadding, vertical = 16.dp),
                )
            }
        } else if (list == null) {
            item(key = "loading") {
                Box(
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    SearchLoadingDots()
                }
            }
        } else if (list.isEmpty() && activeServiceName != null) {
            item(key = "service_search_ready") {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = SearchHorizontalPadding, vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.svc_integration_search_empty, activeServiceName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SearchColors.Secondary,
                    )
                }
            }
        } else {
            list.forEachIndexed { sectionIndex, section ->
                item(key = "header_${sectionIndex}_${section.title}") {
                    SearchSectionHeader(
                        title = section.title,
                        ruleAbove = false,
                        ruleBelow = true,
                    )
                }
                val rows = section.items.chunked(columns)
                itemsIndexed(
                    items = rows,
                    key = { rowIndex, _ -> "row_${sectionIndex}_$rowIndex" },
                    contentType = { _, _ -> "moodRow" },
                ) { _, row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SearchHorizontalPadding, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEach { item ->

                            LaunchedEffect(item.endpoint.browseId, item.endpoint.params) {
                                viewModel.requestCovers(item.endpoint.browseId, item.endpoint.params)
                            }
                            MoodTile(
                                title = item.title,
                                stripeColor = item.stripeColor,
                                covers = viewModel.covers[
                                    coverKey(item.endpoint.browseId, item.endpoint.params)
                                ].orEmpty(),
                                onClick = {
                                    if (item.endpoint.browseId.startsWith(com.mochyy.mochymusic.viewmodels.SERVICE_CATEGORY_PREFIX)) {
                                        val categoryQuery = com.mochyy.mochymusic.viewmodels.parseServiceCategoryQuery(
                                            item.endpoint.browseId,
                                            item.title,
                                        )
                                        navController.navigate(searchRoute(categoryQuery))
                                    } else {
                                        navController.navigate(
                                            "genre/${item.endpoint.browseId}?params=${item.endpoint.params}"
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
                item(key = "gap_${sectionIndex}") { Spacer(modifier = Modifier.height(22.dp)) }
            }
        }
    }
}

@Composable
internal fun SearchActiveContent(
    listState: LazyListState,
    query: String,
    state: SearchSuggestionViewState,
    onFill: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onDeleteHistory: (SearchHistory) -> Unit,
    navController: NavController,
    topPadding: Dp = searchActiveTopPadding(),
    expandedTop: Dp = 0.dp,
    people: List<com.mochyy.mochymusic.social.SocialPerson> = emptyList(),
    myId: String? = null,
    onToggleFollow: ((com.mochyy.mochymusic.social.SocialPerson) -> Unit)? = null,
) {
    val playerConnection = LocalPlayerConnection.current
    val database = LocalDatabase.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val offlineMode by rememberPreference(com.mochyy.mochymusic.constants.OfflineModeKey, defaultValue = false)
    // while typing, the last letter's rows stay the few frames the phone's own matches take, so the loader doesn't flash on every key
    if (state.forQuery != query && (state.forQuery.isEmpty() || query.isEmpty())) {
        Box(Modifier.fillMaxSize().padding(top = topPadding), contentAlignment = Alignment.TopCenter) { SearchPillLoader() }
        return
    }
    val answer = remember(state) { state.withoutLibraryRepeats() }
    // offline the matches are library songs: they play from the phone, a youtube radio can't find their files and stopped at the first pause
    val playFromLibrary: (SongItem) -> Unit = { picked ->
        coroutineScope.launch {
            val ids = (state.topMatches + state.recommendedSongs + state.items.filterIsInstance<SongItem>() + picked)
                .map { it.id }.distinct()
            val found = database.getSongsByIds(ids).associateBy { it.id }
            val items = ids.mapNotNull { found[it]?.toMediaItem() }
            val start = items.indexOfFirst { it.mediaId == picked.id }
            if (start < 0) {
                com.mochyy.mochymusic.ui.component.TopToaster.error(context.getString(R.string.local_error_file_gone))
            } else {
                playerConnection?.playQueue(
                    ListQueue(title = context.getString(R.string.queue_searched_songs), items = items, startIndex = start),
                )
            }
        }
    }
    // a song from a file has no radio to start, so it's looked up first
    val openFromLibrary: (CatalogItem) -> Unit = { picked ->
        coroutineScope.launch {
            val songs = if (picked is SongItem) database.getSongsByIds(listOf(picked.id)) else emptyList()
            openLibraryItem(picked, navController, playerConnection, songs)
        }
    }
    val catalogAvailable by com.mochyy.mochymusic.backend.CatalogBackend.isAvailable.collectAsState()
    val localOnly = offlineMode || !catalogAvailable || com.mochyy.mochymusic.modules.graph.AppRoutes.searchSources().isEmpty()
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    // holding a result opens the same menu as on the results page
    val openMenu: (CatalogItem, Boolean) -> Unit = { item, inLibrary ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        // the menu sits above the keyboard, so an open one would leave it little room
        keyboard?.hide()
        coroutineScope.launch {
            // library matches get the library menus, the online menus can't handle local files and playlists
            val libraryMenu: (@Composable () -> Unit)? = if (!inLibrary) null else when (item) {
                is SongItem -> database.song(item.id).first()?.let { song ->
                    { SongMenu(originalSong = song, navController = navController, onDismiss = menuState::dismiss) }
                }
                is AlbumItem -> database.album(item.id).first()?.let { album ->
                    { AlbumMenu(originalAlbum = album, navController = navController, onDismiss = menuState::dismiss) }
                }
                is ArtistItem -> database.artist(item.id).first()?.let { found ->
                    { ArtistMenu(originalArtist = found, coroutineScope = coroutineScope, onDismiss = menuState::dismiss) }
                }
                is PlaylistItem -> database.playlist(item.id).first()?.let { playlist ->
                    { PlaylistMenu(playlist = playlist, coroutineScope = coroutineScope, onDismiss = menuState::dismiss, navController = navController) }
                }
            }
            menuState.show {
                if (libraryMenu != null) libraryMenu() else when (item) {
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
    }
    val revealSeen = rememberRevealSeenState()
    val bottomInset = LocalPlayerAwareWindowInsets.current
        .asPaddingValues()
        .calculateBottomPadding()

    // keep recommendations & live suggestions fixed to the top whenever query changes or new top sections prepend
    val handleSearch = query.trim().startsWith("@")
    LaunchedEffect(query) {
        listState.scrollToItem(0)
    }
    val topAnchorKey = remember(query, handleSearch, state, people) {
        if (query.isEmpty()) {
            state.history.firstOrNull()?.query ?: state.recommendedSongs.firstOrNull()?.id
        } else {
            (if (handleSearch) people.firstOrNull()?.id else null)
                ?: state.libraryItems.firstOrNull()?.id
                ?: state.topMatches.firstOrNull()?.id
                ?: state.suggestions.firstOrNull()
                ?: people.firstOrNull()?.id
                ?: state.items.firstOrNull()?.id
                ?: state.recommendedSongs.firstOrNull()?.id
        }
    }
    LaunchedEffect(topAnchorKey) {
        if (!listState.isScrollInProgress && listState.firstVisibleItemIndex <= 2) {
            listState.scrollToItem(0)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = topPadding + expandedTop,
            bottom = bottomInset + 24.dp,
        ),
    ) {
        if (query.isEmpty()) {
            var renderedEmptySection = false
            if (state.history.isNotEmpty()) {
                item(key = "history_header") {
                    SearchSectionHeader(
                        title = stringResource(R.string.search_history),
                        ruleAbove = false,
                    )
                }
                renderedEmptySection = true
                items(
                    items = state.history.take(5),
                    key = { "history_${it.query}" },
                    contentType = { "history" },
                ) { entry ->
                    SearchSimpleRow(
                        text = entry.query,
                        leadingIcon = R.drawable.history,
                        onClick = { onSubmit(entry.query) },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RowGlyph(R.drawable.close) { onDeleteHistory(entry) }
                                Spacer(modifier = Modifier.width(4.dp))
                                RowGlyph(R.drawable.arrow_top_left) { onFill(entry.query) }
                            }
                        },
                    )
                }
            }
            if (state.recommendedSongs.isNotEmpty()) {
                val ruleAbove = renderedEmptySection
                item(key = "empty_recs_header") {
                    if (ruleAbove) Spacer(modifier = Modifier.height(10.dp))
                    SearchSectionHeader(
                        title = stringResource(R.string.search_recommended_for_you),
                        ruleAbove = ruleAbove,
                    )
                }
                items(
                    items = state.recommendedSongs,
                    key = { "empty_rec_${it.id}" },
                    contentType = { "ytItem" },
                ) { song ->
                    SuggestionResultRow(
                        item = song,
                        onLongClick = { openMenu(song, localOnly) },
                        onClick = {
                            if (localOnly) {
                                playFromLibrary(song)
                            } else {
                                playerConnection?.playQueue(YouTubeQueue.radio(song.toMediaMetadata()))
                            }
                        },
                    )
                }
            }
        } else {
            var renderedSection = false

            fun addPeopleSection() {
                if (people.isEmpty()) return
                val ruleAbove = renderedSection
                renderedSection = true
                item(key = "mochy_users_header") {
                    ArrivingRow("mochy_users_header", revealSeen) {
                        if (ruleAbove) Spacer(modifier = Modifier.height(10.dp))
                        SearchSectionHeader(
                            title = stringResource(R.string.search_category_users),
                            ruleAbove = ruleAbove,
                        )
                    }
                }
                items(
                    items = people,
                    key = { "mochy_user_${it.id}" },
                    contentType = { "mochyUser" },
                ) { person ->
                    ArrivingRow("mochy_user_${person.id}", revealSeen) {
                        com.mochyy.mochymusic.ui.screens.social.PersonRow(
                            person = person,
                            isMe = myId != null && person.id == myId,
                            onOpen = {
                                navController.navigate(com.mochyy.mochymusic.ui.screens.social.SocialRoutes.profile(person.handle))
                            },
                            onFollow = { onToggleFollow?.invoke(person) },
                            textColor = SearchColors.Primary,
                            softColor = SearchColors.Secondary,
                        )
                    }
                }
            }

            // searching with @handle puts Mochy Users straight at the top
            if (handleSearch) addPeopleSection()

            // on top, so nothing you're about to tap moves when the source answers
            if (answer.libraryItems.isNotEmpty()) {
                val ruleAbove = renderedSection
                renderedSection = true
                item(key = "library_header") {
                    ArrivingRow("library_header", revealSeen) {
                        if (ruleAbove) Spacer(modifier = Modifier.height(10.dp))
                        SearchSectionHeader(
                            title = stringResource(R.string.from_your_library),
                            ruleAbove = ruleAbove,
                        )
                    }
                }
                items(
                    items = answer.libraryItems,
                    key = { "library_${it.id}" },
                    contentType = { "ytItem" },
                ) { item ->
                    ArrivingRow("library_${item.id}", revealSeen) {
                        SuggestionResultRow(
                            item = item,
                            onLongClick = { openMenu(item, true) },
                            onClick = { openFromLibrary(item) },
                        )
                    }
                }
            }

            val artist = answer.items.filterIsInstance<ArtistItem>().firstOrNull().takeUnless { localOnly }
            if (answer.topMatches.isNotEmpty()) {
                val ruleAbove = renderedSection
                renderedSection = true
                item(key = "top_matches_header") {
                    ArrivingRow("top_matches_header", revealSeen) {
                        if (ruleAbove) Spacer(modifier = Modifier.height(10.dp))
                        SearchSectionHeader(
                            title = stringResource(R.string.search_top_matches),
                            ruleAbove = ruleAbove,
                        )
                    }
                }
                items(
                    items = answer.topMatches,
                    key = { "top_match_${it.id}" },
                    contentType = { "topMatch" },
                ) { song ->
                    ArrivingRow("top_match_${song.id}", revealSeen) {
                        TopMatchSongPill(
                            song = song,
                            onLongClick = { openMenu(song, localOnly) },
                            onClick = {
                                if (localOnly) {
                                    playFromLibrary(song)
                                } else {
                                    playerConnection?.playQueue(YouTubeQueue.radio(song.toMediaMetadata()))
                                }
                            },
                        )
                    }
                }
            }

            if (artist != null) {
                item(key = "artist_${artist.id}") {
                    SuggestionResultRow(artist, onLongClick = { openMenu(artist, localOnly) }) { navController.navigate("artist/${artist.id}") }
                }
                renderedSection = true
            }

            if (answer.recommendedSongs.isNotEmpty()) {
                val ruleAbove = renderedSection
                renderedSection = true
                item(key = "song_recs_header") {
                    ArrivingRow("song_recs_header", revealSeen) {
                        if (ruleAbove) Spacer(modifier = Modifier.height(10.dp))
                        SearchSectionHeader(
                            title = stringResource(R.string.search_recommended_songs),
                            ruleAbove = ruleAbove,
                        )
                    }
                }
                items(
                    items = answer.recommendedSongs,
                    key = { "song_rec_${it.id}" },
                    contentType = { "ytItem" },
                ) { song ->
                    ArrivingRow("song_rec_${song.id}", revealSeen) {
                        SuggestionResultRow(
                            item = song,
                            onLongClick = { openMenu(song, localOnly) },
                            onClick = {
                                if (localOnly) {
                                    playFromLibrary(song)
                                } else {
                                    playerConnection?.playQueue(YouTubeQueue.radio(song.toMediaMetadata()))
                                }
                            },
                        )
                    }
                }
            }

            // offline there's nothing to search again, so past searches stay away
            val searched = if (localOnly) emptyList() else answer.history
            if (answer.suggestions.isNotEmpty() || searched.isNotEmpty()) {
                val ruleAbove = renderedSection
                renderedSection = true
                item(key = "suggestion_header") {
                    ArrivingRow("suggestion_header", revealSeen) {
                        if (ruleAbove) Spacer(modifier = Modifier.height(10.dp))
                        SearchSectionHeader(
                            title = stringResource(R.string.suggestions),
                            ruleAbove = ruleAbove,
                        )
                    }
                }
                items(
                    items = searched,
                    key = { "searched_${it.query}" },
                    contentType = { "suggestion" },
                ) { entry ->
                    ArrivingRow("searched_${entry.query}", revealSeen) {
                        SearchSimpleRow(
                            text = entry.query,
                            leadingIcon = R.drawable.history,
                            pill = true,
                            onClick = { onSubmit(entry.query) },
                            trailing = { RowGlyph(R.drawable.arrow_top_left) { onFill(entry.query) } },
                        )
                    }
                }
                items(
                    items = answer.suggestions.take(3),
                    key = { "suggestion_$it" },
                    contentType = { "suggestion" },
                ) { suggestion ->
                    ArrivingRow("suggestion_$suggestion", revealSeen) {
                        SearchSimpleRow(
                            text = suggestion,
                            pill = true,
                            onClick = { onSubmit(suggestion) },
                            trailing = { RowGlyph(R.drawable.arrow_top_left) { onFill(suggestion) } },
                        )
                    }
                }
            }

            if (!handleSearch) addPeopleSection()

            val remaining = answer.items.filterNot { it == artist }
            if (remaining.isNotEmpty()) {
                val ruleAbove = renderedSection
                renderedSection = true
                item(key = "top_result_header") {
                    ArrivingRow("top_result_header", revealSeen) {
                        if (ruleAbove) Spacer(modifier = Modifier.height(10.dp))
                        SearchSectionHeader(
                            title = stringResource(R.string.search_top_result),
                            ruleAbove = ruleAbove,
                        )
                    }
                }
                items(
                    items = remaining,
                    key = { "item_${it.id}" },
                    contentType = { "ytItem" },
                ) { item ->
                    ArrivingRow("item_${item.id}", revealSeen) {
                        SuggestionResultRow(
                            item = item,
                            onLongClick = { openMenu(item, localOnly) },
                            onClick = {
                                if (localOnly && item is SongItem) {
                                    playFromLibrary(item)
                                } else {
                                    openLibraryItem(item, navController, playerConnection)
                                }
                            },
                        )
                    }
                }
            }

            val nothingYet = answer.libraryItems.isEmpty() && answer.suggestions.isEmpty() && answer.items.isEmpty() &&
                answer.topMatches.isEmpty() && answer.recommendedSongs.isEmpty() && people.isEmpty()
            if (nothingYet || answer.isLoading) {
                item(key = "suggest_loading") {
                    if (localOnly) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.search_offline_no_matches),
                                color = SearchColors.Secondary,
                                fontSize = 13.sp,
                            )
                        }
                    } else {
                        SearchPillLoader()
                    }
                }
            }
        }
    }
}

// results morph smoothly out of the search pill as they arrive while typing, and items that stay slide cleanly into place
@Composable
private fun LazyItemScope.ArrivingRow(key: String, seen: RevealSeenState, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .animateItem(fadeInSpec = null, fadeOutSpec = null)
            .pillMorphIn(key, seen, cascade = true),
    ) {
        content()
    }
}

@Composable
private fun RowGlyph(icon: Int, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = SearchColors.Secondary,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun TopMatchSongPill(
    song: SongItem,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SearchHorizontalPadding, vertical = 5.dp)
            .clip(com.mochyy.mochymusic.ui.theme.RoundedCornerShape(18.dp))
            .background(SearchColors.Tile)
            .searchCardBorder(18.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchArtwork(
            url = song.thumbnail,
            size = 48.dp,
            circle = false,
            sharedElementKey = com.mochyy.mochymusic.ui.component.coverTransitionKey(song),
        )
        Spacer(modifier = Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                ),
                color = SearchColors.Primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artists.joinToString { it.name },
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = SearchColors.Secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.play),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun SuggestionResultRow(
    item: CatalogItem,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
) {
    val albumLabel = stringResource(R.string.item_kind_album)
    val artistLabel = stringResource(R.string.item_kind_artist)
    val playlistLabel = stringResource(R.string.item_kind_playlist)
    val subtitle = when (item) {
        is SongItem -> item.artists.joinToString { it.name }
        is AlbumItem -> albumLabel + (item.artists?.takeIf { it.isNotEmpty() }
            ?.let { " • " + it.joinToString { a -> a.name } } ?: "")

        is ArtistItem -> artistLabel
        is PlaylistItem -> playlistLabel + (item.author?.name?.let { " • $it" } ?: "")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = SearchHorizontalPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchArtwork(
            url = item.thumbnail,
            size = 44.dp,
            circle = item is ArtistItem,
            sharedElementKey = com.mochyy.mochymusic.ui.component.coverTransitionKey(item),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = SearchColors.Primary,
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
    }
}
