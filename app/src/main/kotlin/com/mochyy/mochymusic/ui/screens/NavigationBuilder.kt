// NavigationBuilder.kt

package com.mochyy.mochymusic.ui.screens

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.mochyy.mochymusic.db.entities.FormatEntity
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable as navigationComposable
import androidx.navigation.compose.dialog
import com.mochyy.mochymusic.ui.component.PageCloseTween
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.curved
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.motionEnter
import com.mochyy.mochymusic.ui.utils.motionExit
import androidx.navigation.navArgument
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.constants.DarkModeKey
import com.mochyy.mochymusic.ui.theme.ForceDarkTheme
import com.mochyy.mochymusic.constants.PlaylistSortType
import com.mochyy.mochymusic.constants.PureBlackKey
import com.mochyy.mochymusic.db.entities.ArtistEntity
import com.mochyy.mochymusic.db.entities.SongArtistMap
import com.mochyy.mochymusic.db.entities.SongEntity
import com.mochyy.mochymusic.ui.component.ContainerOpenDamping
import com.mochyy.mochymusic.ui.component.ContainerOpenStiffness
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.LocalNavAnimatedContentScope
import com.mochyy.mochymusic.ui.screens.together.showListenTogetherSheet
import com.mochyy.mochymusic.ui.component.NavigationTitle
import com.mochyy.mochymusic.ui.component.containerTransformTarget
import com.mochyy.mochymusic.ui.screens.artist.ArtistAlbumsScreen
import com.mochyy.mochymusic.ui.screens.artist.ArtistItemsScreen
import com.mochyy.mochymusic.ui.screens.artist.ArtistScreen
import com.mochyy.mochymusic.ui.screens.artist.ArtistSongsScreen
import com.mochyy.mochymusic.ui.screens.playlist.AutoPlaylistScreen
import com.mochyy.mochymusic.ui.screens.playlist.CachePlaylistScreen
import com.mochyy.mochymusic.ui.screens.playlist.LocalPlaylistScreen
import com.mochyy.mochymusic.ui.screens.playlist.OnlinePlaylistScreen
import com.mochyy.mochymusic.ui.screens.playlist.TopPlaylistScreen
import com.mochyy.mochymusic.ui.screens.search.GenreScreen
import com.mochyy.mochymusic.ui.screens.search.OnlineSearchResult
import com.mochyy.mochymusic.ui.screens.search.SearchScreen
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.ui.screens.settings.ProfileScreen
import com.mochyy.mochymusic.ui.screens.library.LibraryAlbumsScreen
import com.mochyy.mochymusic.ui.screens.SectionDetailScreen
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.mochyy.mochymusic.viewmodels.HomeViewModel
import com.mochyy.mochymusic.ui.screens.library.LibraryArtistsScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.util.UUID

private val CoverRoutes = listOf("album/", "local_playlist/", "online_playlist/", "auto_playlist/", "module_store/")

private fun String?.opensFromCover(): Boolean = this != null && CoverRoutes.any { startsWith(it) }

// smooth decelerating fallback when closing a detail page that has no matching card to shrink back into
private val CoverFallbackCloseEasing = androidx.compose.animation.core.CubicBezierEasing(0.22f, 0f, 0f, 1f)

private fun coverFallbackEnter(): EnterTransition =
    scaleIn(HomeRecedeSpring, initialScale = 0.72f, transformOrigin = TransformOrigin(0.5f, 0.22f))

private fun coverFallbackPopExit(): ExitTransition =
    scaleOut(
        animationSpec = MotionGroup.PAGES.tween(340, easing = CoverFallbackCloseEasing),
        targetScale = 0f,
        transformOrigin = TransformOrigin(0.5f, 0.22f),
    )

// home moves on the card's clocks, the open spring going out and the close ease coming back, the tiny threshold keeps the spring from snapping the last 1% of the scale at the end
private val HomeRecedeSpring by curved(MotionGroup.PAGES) {
    MotionGroup.PAGES.spring(
        dampingRatio = ContainerOpenDamping,
        stiffness = ContainerOpenStiffness,
        visibilityThreshold = 0.001f,
    )
}

// track the page behind each card separately during nested navigation
private object CoverRecedeDimRegistry {
    private val states = HashMap<String, androidx.compose.runtime.MutableState<Boolean>>()

    fun stateFor(entryId: String): androidx.compose.runtime.MutableState<Boolean> =
        states.getOrPut(entryId) { mutableStateOf(false) }

    fun mark(entryId: String) {
        stateFor(entryId).value = true
    }

    fun clear(entryId: String) {
        states[entryId]?.value = false
    }

    fun release(entryId: String, state: androidx.compose.runtime.MutableState<Boolean>) {
        if (states[entryId] === state) states.remove(entryId)
    }
}

// maps a cover destination entry to its shared transform key so we can skip redundant nav fades when a card morphs directly
private fun coverEntryTransformKey(entry: androidx.navigation.NavBackStackEntry): String? {
    val route = entry.destination.route ?: return null
    val args = entry.arguments ?: return null
    return when {
        route.startsWith("module_store/") -> args.getString("post")?.let { com.mochyy.mochymusic.ui.screens.settings.modules.moduleTransitionKey(it) }
        route.startsWith("album/") -> args.getString("albumId")?.let { "album-$it" }
        route.startsWith("local_playlist/") -> args.getString("playlistId")?.let { "playlist-$it" }
        route.startsWith("online_playlist/") -> args.getString("playlistId")?.let { "playlist-$it" }
        route.startsWith("auto_playlist/") -> args.getString("playlist")?.let { "playlist-$it" }
        else -> null
    }
}

private val CoverEnter: NavEnter = {
    val key = coverEntryTransformKey(targetState)
    if (com.mochyy.mochymusic.ui.component.prepareContainerTransformEnter(key, initialState.id, targetState.id)) {
        EnterTransition.None
    } else {
        coverFallbackEnter()
    }
}

private val CoverPopExit: NavExit = {
    val key = coverEntryTransformKey(initialState)
    if (com.mochyy.mochymusic.ui.component.hasContainerTransformTarget(key, targetState.id)) {
        ExitTransition.None
    } else {
        coverFallbackPopExit()
    }
}

private fun libraryExitTo(
    entryId: String,
    route: String?,
): androidx.compose.animation.ExitTransition? =
    if (route.opensFromCover()) {
        CoverRecedeDimRegistry.mark(entryId)
        scaleOut(HomeRecedeSpring, targetScale = 0.92f)
    } else {
        CoverRecedeDimRegistry.clear(entryId)
        null
    }

// coming back from a cover page on the same clock as home without an offscreen alpha layer
private fun coverReturnFrom(
    entryId: String,
    route: String?,
): androidx.compose.animation.EnterTransition? =
    if (route.opensFromCover()) {
        CoverRecedeDimRegistry.mark(entryId)
        scaleIn(PageCloseTween, initialScale = 0.92f)
    } else {
        CoverRecedeDimRegistry.clear(entryId)
        null
    }

// a screen an album or playlist can be opened from, like the library's pages, search, an artist or home's section pages, it hands its transition scope to its covers so the page grows out of the tapped one and sinks back while the page is open like home does
private fun NavGraphBuilder.coverSourceComposable(
    route: String,
    arguments: List<androidx.navigation.NamedNavArgument> = emptyList(),
    content: @Composable androidx.compose.animation.AnimatedContentScope.(androidx.navigation.NavBackStackEntry) -> Unit,
) = composable(
    route = route,
    arguments = arguments,
    exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) },
    popEnterTransition = { coverReturnFrom(targetState.id, initialState.destination.route) },
) { entry ->
    CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
        content(entry)
    }
}

private fun resolvedSettingsGridRoute(entry: androidx.navigation.NavBackStackEntry): String? {
    val route = entry.destination.route ?: return null
    if (route == com.mochyy.mochymusic.ui.screens.settings.modules.ModulePageRoutePattern) {
        val id = entry.arguments?.getString("id") ?: return null
        val page = entry.arguments?.getString("page") ?: return null
        return com.mochyy.mochymusic.ui.screens.settings.modules.modulePageRoute(id, page)
    }
    return route
}

// a settings page that expands out of its grid card when opened from the Settings grid redesign, while keeping normal transitions from list view, search, recommendations, or nested links
private fun NavGraphBuilder.settingsGridComposable(
    route: String,
    arguments: List<androidx.navigation.NamedNavArgument> = emptyList(),
    exitTransition: NavExit? = null,
    popEnterTransition: NavEnter? = null,
    content: @Composable androidx.compose.animation.AnimatedContentScope.(androidx.navigation.NavBackStackEntry) -> Unit,
) = composable(
    route = route,
    arguments = arguments,
    enterTransition = {
        val fromGrid = initialState.destination.route == com.mochyy.mochymusic.ui.screens.settings.SettingsListRoute &&
            com.mochyy.mochymusic.ui.screens.settings.SettingsGridTransition.claimForEntry(
                targetState,
                resolvedSettingsGridRoute(targetState),
            )
        if (!fromGrid) {
            null
        } else {
            val key = com.mochyy.mochymusic.ui.screens.settings.SettingsGridTransition.keyForEntry(targetState.id)
            if (com.mochyy.mochymusic.ui.component.prepareContainerTransformEnter(key, initialState.id, targetState.id)) {
                EnterTransition.None
            } else {
                coverFallbackEnter()
            }
        }
    },
    exitTransition = exitTransition,
    popEnterTransition = popEnterTransition,
    popExitTransition = {
        val toSettingsGrid = targetState.destination.route == com.mochyy.mochymusic.ui.screens.settings.SettingsListRoute &&
            com.mochyy.mochymusic.ui.screens.settings.SettingsGridTransition.keyForEntry(initialState.id) != null
        if (toSettingsGrid) {
            val key = com.mochyy.mochymusic.ui.screens.settings.SettingsGridTransition.keyForEntry(initialState.id)
            if (com.mochyy.mochymusic.ui.component.hasContainerTransformTarget(key, targetState.id)) {
                ExitTransition.None
            } else {
                coverFallbackPopExit()
            }
        } else {
            null
        }
    },
) { entry ->
    val resolved = resolvedSettingsGridRoute(entry)
    val gridTransformKey = remember(entry.id, resolved) {
        com.mochyy.mochymusic.ui.screens.settings.SettingsGridTransition.claimForEntry(entry, resolved)
        com.mochyy.mochymusic.ui.screens.settings.SettingsGridTransition.keyForEntry(entry.id)
    }
    val customBg = com.mochyy.mochymusic.modules.skin.ActiveSkin.appBackground?.let { bg ->
        bg.background.screens.isEmpty() || route in bg.background.screens || "settings" in bg.background.screens
    } == true
    CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
        if (gridTransformKey != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .containerTransformTarget(
                        key = gridTransformKey,
                        sourceCornerRadius = com.mochyy.mochymusic.ui.screens.settings.SettingsGridCardCornerRadius,
                        requireSource = true,
                    )
                    .background(if (customBg) androidx.compose.ui.graphics.Color.Transparent else androidx.compose.ui.graphics.Color.Black),
            ) {
                content(entry)
            }
        } else {
            content(entry)
        }
    }
}

private fun libraryReturnFrom(
    entryId: String,
    route: String?,
): androidx.compose.animation.EnterTransition =
    if (route.opensFromCover()) {
        CoverRecedeDimRegistry.mark(entryId)
        scaleIn(PageCloseTween, initialScale = 0.92f)
    } else {
        CoverRecedeDimRegistry.clear(entryId)
        fadeIn(MotionGroup.PAGES.tween(150))
    }

// keep page content in one slot while the background blurs and dims on the same clock as its scale
@Composable
private fun CoverRecedeDimBox(
    entryId: String,
    scope: androidx.compose.animation.AnimatedContentScope,
    content: @Composable () -> Unit,
) {
    val activeState = remember(entryId) { CoverRecedeDimRegistry.stateFor(entryId) }
    DisposableEffect(entryId, activeState) {
        onDispose { CoverRecedeDimRegistry.release(entryId, activeState) }
    }
    val progress = if (activeState.value) {
        scope.transition.animateFloat(
            transitionSpec = {
                if (targetState == EnterExitState.PostExit) HomeRecedeSpring else PageCloseTween
            },
            label = "coverRecede",
        ) { state -> if (state == EnterExitState.Visible) 0f else 1f }
    } else null
    Box(Modifier.fillMaxSize()) {
        val moving = progress != null && scope.transition.currentState != scope.transition.targetState
        com.mochyy.mochymusic.ui.component.RecedingPage(if (moving) progress else null, content)
        if (progress != null) {
            val dimTint = com.mochyy.mochymusic.ui.theme.LookTheme.background ?: Color.Black
            Box(Modifier.fillMaxSize().drawBehind {
                val a = progress.value.coerceIn(0f, 1f) * 0.55f
                if (a > 0.001f) drawRect(dimTint.copy(alpha = a))
            })
        }
    }
}

private typealias NavEnter =
    androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> androidx.compose.animation.EnterTransition?
private typealias NavExit =
    androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> androidx.compose.animation.ExitTransition?

// every page of this graph goes through here instead of straight to the composable so its own transitions answer settings appearance animation, off means the page swaps in place, with the same defaults as navigation's
private fun NavGraphBuilder.composable(
    route: String,
    arguments: List<androidx.navigation.NamedNavArgument> = emptyList(),
    enterTransition: NavEnter? = null,
    exitTransition: NavExit? = null,
    popEnterTransition: NavEnter? = enterTransition,
    popExitTransition: NavExit? = exitTransition,
    content: @Composable androidx.compose.animation.AnimatedContentScope.(androidx.navigation.NavBackStackEntry) -> Unit,
) = navigationComposable(
    route = route,
    arguments = arguments,
    enterTransition = { motionEnter { enterTransition?.invoke(this) } },
    exitTransition = { motionExit { exitTransition?.invoke(this) } },
    // the page behind a cover page has to be there from the first frame of a swipe, so with nothing of its own it comes forward like home does
    popEnterTransition = {
        motionEnter { popEnterTransition?.invoke(this) ?: coverReturnFrom(targetState.id, initialState.destination.route) }
    },
    popExitTransition = { motionExit { popExitTransition?.invoke(this) } },
    // a module's page can stand in for any page here, every route at once (ModuleTakeover)
    content = { entry ->
        val scope = this
        com.mochyy.mochymusic.ui.component.PageBackScope(carried = route.opensFromCover()) {
            com.mochyy.mochymusic.ui.theme.DetailAccentHost(entry, scope) {
                // a module's page standing in here skips the route's own content, so it gets the page's animation scope from here and its covers can grow into pages
                CompositionLocalProvider(com.mochyy.mochymusic.ui.component.LocalNavAnimatedContentScope provides scope) {
                    CoverRecedeDimBox(entry.id, scope) {
                        com.mochyy.mochymusic.ui.screens.settings.modules.ModuleTakeover(route, entry) { scope.content(entry) }
                    }
                }
            }
        }
    },
)

@OptIn(ExperimentalMaterial3Api::class)
fun NavGraphBuilder.navigationBuilder(
    navController: NavHostController,
    scrollBehavior: TopAppBarScrollBehavior,
    activity: Activity,
    snackbarHostState: SnackbarHostState
) {
    composable(
        route = Screens.Home.route,
        // opening a cover, home sinks back and dims while the card grows toward you then comes forward again on the way back in step with the card so a back swipe scrubs both
        exitTransition = {
            if (targetState.destination.route.opensFromCover()) {
                CoverRecedeDimRegistry.mark(initialState.id)
                scaleOut(HomeRecedeSpring, targetScale = 0.92f)
            } else {
                CoverRecedeDimRegistry.clear(initialState.id)
                null
            }
        },
        popEnterTransition = {
            if (initialState.destination.route.opensFromCover()) {
                CoverRecedeDimRegistry.mark(targetState.id)
                scaleIn(PageCloseTween, initialScale = 0.92f)
            } else {
                CoverRecedeDimRegistry.clear(targetState.id)
                fadeIn(MotionGroup.PAGES.tween(150))
            }
        },
    ) {

        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            HomeScreen(navController = navController, snackbarHostState = snackbarHostState)
        }
    }

    coverSourceComposable(
        route = "section_detail/{sectionId}",
        arguments = listOf(
            navArgument("sectionId") {
                type = NavType.StringType
            },
        ),
    ) { backStackEntry ->
        val sectionId = backStackEntry.arguments?.getString("sectionId") ?: return@coverSourceComposable

        val homeEntry = remember(backStackEntry) {
            runCatching { navController.getBackStackEntry(Screens.Home.route) }.getOrNull()
        }
        val homeViewModel: HomeViewModel = if (homeEntry != null) hiltViewModel(homeEntry) else hiltViewModel()
        SectionDetailScreen(
            navController = navController,
            sectionId = sectionId,
            homeViewModel = homeViewModel
        )
    }

    coverSourceComposable("history") {
        HistoryScreen(navController = navController)
    }

    composable(
        route = "coming_soon/{sectionTitle}",
        arguments = listOf(
            navArgument("sectionTitle") {
                type = NavType.StringType
            },
        ),
    ) { backStackEntry ->
        val sectionTitle = backStackEntry.arguments?.getString("sectionTitle") ?: return@composable
        ComingSoonScreen(navController = navController, sectionTitle = sectionTitle)
    }

    coverSourceComposable(Screens.Search.route) {
        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = false)
        val useDarkTheme = ForceDarkTheme
        val pureBlack = remember(pureBlackEnabled, useDarkTheme) {
            pureBlackEnabled && useDarkTheme
        }
        SearchScreen(
            navController = navController,
            pureBlack = pureBlack
        )
    }

    composable(
        route = "library",
        // a playlist opening from its cover: the Library sinks back while it grows, as Home does
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) },
        popEnterTransition = { libraryReturnFrom(targetState.id, initialState.destination.route) },
    ) {
        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = false)
        val useDarkTheme = ForceDarkTheme
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            com.mochyy.mochymusic.ui.screens.library.LibraryHomeScreen(
                navController = navController,
                pureBlack = remember(pureBlackEnabled, useDarkTheme) { pureBlackEnabled && useDarkTheme },
            )
        }
    }

    coverSourceComposable("library/songs") {
        com.mochyy.mochymusic.ui.screens.library.LibrarySongsScreen(navController = navController)
    }

    composable(
        route = "library/playlists",
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) },
        popEnterTransition = { libraryReturnFrom(targetState.id, initialState.destination.route) },
    ) {
        // the scope a playlist's cover needs to grow into its page, as on Home
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            com.mochyy.mochymusic.ui.screens.library.LibraryPlaylistsScreen(navController = navController)
        }
    }

    coverSourceComposable("library/added") {
        com.mochyy.mochymusic.ui.screens.library.LibraryRecentlyAddedScreen(navController = navController)
    }

    // one genre from the Library's Genres tab: the songs on the phone tagged with it
    coverSourceComposable(
        route = "local_genre/{name}",
        arguments = listOf(navArgument("name") { type = NavType.StringType }),
    ) {
        com.mochyy.mochymusic.ui.screens.library.LibraryGenreScreen(navController = navController)
    }

    // native Navidrome / OpenSubsonic detail pages
    composable(
        route = "navidrome/album/{id}",
        arguments = listOf(navArgument("id") { type = NavType.StringType }),
    ) { backStackEntry ->
        val id = backStackEntry.arguments?.getString("id").orEmpty()
        com.mochyy.mochymusic.ui.screens.navidrome.NavidromeAlbumScreen(albumId = id, navController = navController)
    }
    composable(
        route = "navidrome/artist/{id}",
        arguments = listOf(navArgument("id") { type = NavType.StringType }),
    ) { backStackEntry ->
        val id = backStackEntry.arguments?.getString("id").orEmpty()
        com.mochyy.mochymusic.ui.screens.navidrome.NavidromeArtistScreen(artistId = id, navController = navController)
    }
    composable(
        route = "navidrome/playlist/{id}",
        arguments = listOf(navArgument("id") { type = NavType.StringType }),
    ) { backStackEntry ->
        val id = backStackEntry.arguments?.getString("id").orEmpty()
        com.mochyy.mochymusic.ui.screens.navidrome.NavidromePlaylistScreen(playlistId = id, navController = navController)
    }
    composable(
        route = "navidrome/genre/{name}",
        arguments = listOf(navArgument("name") { type = NavType.StringType }),
    ) { backStackEntry ->
        val name = backStackEntry.arguments?.getString("name").orEmpty()
        com.mochyy.mochymusic.ui.screens.navidrome.NavidromeGenreScreen(genre = name, navController = navController)
    }

    // the library's local and cached tabs open these, the same pages again counting only that tab's songs
    com.mochyy.mochymusic.viewmodels.LibraryShelfKind.entries.forEach { shelf ->
        coverSourceComposable("library/${shelf.key}/added") {
            com.mochyy.mochymusic.ui.screens.library.LibraryRecentlyAddedScreen(navController = navController, shelf = shelf)
        }

        coverSourceComposable("library/${shelf.key}/albums") {
            com.mochyy.mochymusic.ui.screens.library.LibraryAlbumsScreen(navController = navController, shelf = shelf)
        }

        coverSourceComposable("library/${shelf.key}/artists") {
            com.mochyy.mochymusic.ui.screens.library.LibraryArtistsScreen(navController = navController, shelf = shelf)
        }

        composable(
            route = "library/${shelf.key}/playlists",
            exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) },
            popEnterTransition = { libraryReturnFrom(targetState.id, initialState.destination.route) },
        ) {
            CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
                com.mochyy.mochymusic.ui.screens.library.LibraryPlaylistsScreen(navController = navController, shelf = shelf)
            }
        }
    }

    // one folder of the local tab, the path rides as a query so the folder of files with no known place opens too
    coverSourceComposable(
        route = com.mochyy.mochymusic.ui.screens.library.LocalFolderRoutePattern,
        arguments = listOf(
            navArgument("path") {
                type = NavType.StringType
                defaultValue = ""
            },
        ),
    ) {
        com.mochyy.mochymusic.ui.screens.library.LocalFolderScreen(navController = navController)
    }

    // manage folders on the local tab, built from the settings rows
    settingsGridComposable(com.mochyy.mochymusic.ui.screens.library.MusicFoldersRoute) {
        com.mochyy.mochymusic.ui.screens.library.MusicFoldersScreen(navController = navController)
    }

    // Everything one service brought in, whatever playlist it went into: Imported from Spotify.
    coverSourceComposable(
        route = "library/imported/{source}",
        arguments = listOf(navArgument("source") { type = NavType.StringType }),
    ) {
        com.mochyy.mochymusic.ui.screens.library.LibraryImportedScreen(navController = navController)
    }

    // The Imported tab's Playlists cards: the playlists one service brought in.
    composable(
        route = "library/imported/{source}/playlists",
        arguments = listOf(navArgument("source") { type = NavType.StringType }),
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) },
        popEnterTransition = { libraryReturnFrom(targetState.id, initialState.destination.route) },
    ) { entry ->
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            com.mochyy.mochymusic.ui.screens.library.LibraryPlaylistsScreen(
                navController = navController,
                source = com.mochyy.mochymusic.importer.ImportSource.fromKey(entry.arguments?.getString("source")),
            )
        }
    }

    // the Imported tab's Albums cards: the albums one service's songs come from
    coverSourceComposable(
        route = "library/imported/{source}/albums",
        arguments = listOf(navArgument("source") { type = NavType.StringType }),
    ) {
        com.mochyy.mochymusic.ui.screens.library.LibraryAlbumsScreen(
            navController = navController,
            source = com.mochyy.mochymusic.importer.ImportSource.fromKey(it.arguments?.getString("source")),
        )
    }

    composable(Screens.Settings.route) {
        ProfileScreen(navController = navController)
    }

    composable("stats") {
        com.mochyy.mochymusic.ui.screens.recap.StatsScreen(navController = navController)
    }

    composable("cipher_settings") {
        com.mochyy.mochymusic.ui.screens.settings.CipherSettingsScreen(navController = navController)
    }

    composable("playback_diagnostics") {
        com.mochyy.mochymusic.ui.screens.settings.PlaybackDiagnosticsScreen(navController = navController)
    }

    composable(
        route = com.mochyy.mochymusic.ui.screens.settings.SettingsListRoute,
        // in Grid view, opening a category card sinks settings back and dims it just like Home when opening an album/playlist; list view keeps normal navigation
        exitTransition = {
            if (com.mochyy.mochymusic.ui.screens.settings.SettingsGridTransition.claimForEntry(targetState, resolvedSettingsGridRoute(targetState))) {
                CoverRecedeDimRegistry.mark(initialState.id)
                scaleOut(HomeRecedeSpring, targetScale = 0.92f)
            } else {
                CoverRecedeDimRegistry.clear(initialState.id)
                null
            }
        },
        popEnterTransition = {
            if (com.mochyy.mochymusic.ui.screens.settings.SettingsGridTransition.keyForEntry(initialState.id) != null) {
                CoverRecedeDimRegistry.mark(targetState.id)
                scaleIn(PageCloseTween, initialScale = 0.92f)
            } else {
                CoverRecedeDimRegistry.clear(targetState.id)
                null
            }
        },
    ) {
        // on a wide screen the list itself stays at the left (MainActivity), so this side waits for a pick
        if (com.mochyy.mochymusic.ui.utils.isWideLayout()) {
            com.mochyy.mochymusic.ui.screens.settings.SettingsPanePlaceholder()
        } else {
            CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
                com.mochyy.mochymusic.ui.screens.settings.MochySettingsScreen(navController = navController)
            }
        }
    }

    // app behaviour kept general's route, so old links and search results still land on it
    settingsGridComposable("general_settings") {
        com.mochyy.mochymusic.ui.screens.settings.AppBehaviourSettingsScreen(navController = navController)
    }

    settingsGridComposable(com.mochyy.mochymusic.ui.screens.settings.SecuritySettingsRoute) {
        com.mochyy.mochymusic.ui.screens.settings.SecuritySettingsScreen(navController = navController)
    }

    settingsGridComposable(com.mochyy.mochymusic.ui.screens.settings.PlaybackSettingsRoute) {
        com.mochyy.mochymusic.ui.screens.settings.PlaybackSettingsScreen(navController = navController)
    }

    settingsGridComposable(com.mochyy.mochymusic.ui.screens.settings.NowPlayingSettingsRoute) {
        com.mochyy.mochymusic.ui.screens.settings.NowPlayingSettingsScreen(navController = navController)
    }

    composable(
        route = com.mochyy.mochymusic.ui.screens.devices.SteeredSettingsRoute,
        arguments = listOf(navArgument("section") { type = NavType.StringType }),
    ) { entry ->
        val section = entry.arguments?.getString("section").orEmpty()
        com.mochyy.mochymusic.ui.screens.devices.SteeredSettingsCategoryScreen(
            navController = navController,
            sectionId = section,
        )
    }

    settingsGridComposable(com.mochyy.mochymusic.ui.screens.settings.integrations.IntegrationsRoute) {
        com.mochyy.mochymusic.ui.screens.settings.integrations.IntegrationsScreen(navController = navController)
    }



    // one service's manage page, for every integration module
    composable(
        route = com.mochyy.mochymusic.ui.screens.settings.integrations.IntegrationManageRoutePattern,
        arguments = listOf(navArgument("id") { type = NavType.StringType }),
    ) { entry ->
        com.mochyy.mochymusic.ui.screens.settings.integrations.IntegrationManageScreen(
            navController = navController,
            serviceId = entry.arguments?.getString("id").orEmpty(),
        )
    }

    composable(com.mochyy.mochymusic.ui.screens.settings.integrations.discord.DiscordRoute) {
        com.mochyy.mochymusic.ui.screens.settings.integrations.discord.DiscordScreen(navController = navController)
    }

    composable(com.mochyy.mochymusic.ui.screens.social.SocialRoutes.Socials) {
        val menuState = LocalMenuState.current
        com.mochyy.mochymusic.ui.screens.social.SocialsScreen(
            navController = navController,
            onListenTogether = { local -> menuState.showListenTogetherSheet(local, navController) },
        )
    }

    composable(
        com.mochyy.mochymusic.ui.screens.together.TogetherRoutes.Hub,
        arguments = listOf(navArgument("local") { type = NavType.BoolType; defaultValue = false }),
    ) { entry ->
        com.mochyy.mochymusic.ui.screens.together.ListenTogetherScreen(navController = navController, local = entry.arguments?.getBoolean("local") == true)
    }

    composable(
        com.mochyy.mochymusic.ui.screens.together.TogetherRoutes.Create,
        arguments = listOf(navArgument("local") { type = NavType.BoolType; defaultValue = false }),
    ) { entry ->
        com.mochyy.mochymusic.ui.screens.together.CreateRoomScreen(navController = navController, local = entry.arguments?.getBoolean("local") == true)
    }

    composable(
        com.mochyy.mochymusic.ui.screens.together.TogetherRoutes.Join,
        arguments = listOf(navArgument("local") { type = NavType.BoolType; defaultValue = false }),
    ) { entry ->
        com.mochyy.mochymusic.ui.screens.together.JoinRoomScreen(navController = navController, local = entry.arguments?.getBoolean("local") == true)
    }

    composable(com.mochyy.mochymusic.ui.screens.together.TogetherRoutes.Room) {
        com.mochyy.mochymusic.ui.screens.together.RoomScreen(navController = navController)
    }

    composable(
        com.mochyy.mochymusic.ui.screens.social.SocialRoutes.Profile,
        arguments = listOf(navArgument("handle") { type = NavType.StringType }),
    ) {
        val menuState = LocalMenuState.current
        com.mochyy.mochymusic.ui.screens.social.SocialProfileScreen(
            navController = navController,
            onListenTogether = { local -> menuState.showListenTogetherSheet(local, navController) },
        )
    }

    composable(com.mochyy.mochymusic.ui.screens.social.SocialRoutes.Edit) {
        com.mochyy.mochymusic.ui.screens.social.EditSocialProfileScreen(navController = navController)
    }

    composable(
        com.mochyy.mochymusic.ui.screens.social.SocialRoutes.People,
        arguments = listOf(navArgument("handle") { type = NavType.StringType }, navArgument("list") { type = NavType.StringType }),
    ) {
        com.mochyy.mochymusic.ui.screens.social.SocialPeopleScreen(navController = navController)
    }

    composable(com.mochyy.mochymusic.ui.screens.settings.integrations.backup.BackupRoute) {
        com.mochyy.mochymusic.ui.screens.settings.integrations.backup.BackupScreen(navController = navController)
    }

    composable(
        route = com.mochyy.mochymusic.ui.screens.settings.integrations.ScrobbleServiceRoute,
        arguments = listOf(navArgument("site") { type = NavType.StringType }),
    ) { entry ->
        val site = com.mochyy.mochymusic.scrobble.ScrobbleSite.entries
            .find { it.name == entry.arguments?.getString("site") }
            ?: com.mochyy.mochymusic.scrobble.ScrobbleSite.LASTFM
        com.mochyy.mochymusic.ui.screens.settings.integrations.ScrobbleServiceScreen(navController = navController, site = site)
    }

    composable(com.mochyy.mochymusic.ui.screens.settings.ProxySettingsRoute) {
        com.mochyy.mochymusic.ui.screens.settings.ProxySettingsScreen(navController = navController)
    }

    composable("crossmix_settings") {
        com.mochyy.mochymusic.ui.screens.settings.CrossmixSettingsScreen(navController = navController)
    }

    composable(
        route = "developer_space?person={person}",
        arguments = listOf(navArgument("person") { type = NavType.IntType; defaultValue = 0 }),
    ) { entry ->
        val person = entry.arguments?.getInt("person") ?: 0
        com.mochyy.mochymusic.ui.screens.settings.devspace.DeveloperSpaceScreen(
            navController = navController,
            initialPage = person,
        )
    }

    composable(com.mochyy.mochymusic.ui.screens.settings.devspace.DevPlaygroundRoute) {
        com.mochyy.mochymusic.ui.screens.settings.devspace.DevPlaygroundScreen(navController = navController)
    }

    settingsGridComposable(com.mochyy.mochymusic.ui.screens.settings.storage.StorageRoute) {
        com.mochyy.mochymusic.ui.screens.settings.storage.StorageScreen(navController = navController)
    }

    composable("experimental_settings") {
        com.mochyy.mochymusic.ui.screens.settings.ExperimentalSettingsScreen(navController = navController)
    }

    composable(com.mochyy.mochymusic.ui.screens.settings.importsync.ImportSyncRoute) {
        com.mochyy.mochymusic.ui.screens.settings.importsync.ImportSyncScreen(navController = navController)
    }

    composable(com.mochyy.mochymusic.ui.screens.settings.importsync.ImportProvidersRoute) {
        com.mochyy.mochymusic.ui.screens.settings.importsync.ImportProvidersScreen(navController = navController)
    }

    composable(com.mochyy.mochymusic.ui.screens.settings.importsync.ImportTuneMyMusicRoute) {
        com.mochyy.mochymusic.ui.screens.settings.importsync.TuneMyMusicImportScreen(navController = navController)
    }

    composable(com.mochyy.mochymusic.ui.screens.settings.importsync.ImportProgressRoute) {
        com.mochyy.mochymusic.ui.screens.settings.importsync.ImportProgressScreen(navController = navController)
    }

    composable(com.mochyy.mochymusic.ui.screens.settings.importsync.YouTubeSyncRoute) {
        com.mochyy.mochymusic.ui.screens.settings.importsync.YouTubeSyncScreen(navController = navController)
    }

    composable(
        route = com.mochyy.mochymusic.ui.screens.settings.importsync.AccountImportRoutePattern,
        arguments = listOf(
            navArgument("service") { type = NavType.StringType },
            // what a Re-sync opened the page for, and the services Re-sync all goes on to
            navArgument("resync") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
            navArgument("then") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
        ),
    ) {
        com.mochyy.mochymusic.ui.screens.settings.importsync.AccountImportScreen(navController = navController)
    }


    composable("equalizer") {
        com.mochyy.mochymusic.ui.screens.equalizer.EqualizerScreen(navController = navController)
    }

    composable("gesture_settings") {
        com.mochyy.mochymusic.ui.screens.gesture.GestureScreen(navController = navController)
    }

    settingsGridComposable("customisation_settings") {
        com.mochyy.mochymusic.ui.screens.gesture.CustomisationScreen(navController = navController)
    }

    composable(com.mochyy.mochymusic.ui.screens.gesture.MotionCurvesRoute) {
        com.mochyy.mochymusic.ui.screens.gesture.MotionCurvesScreen(navController = navController)
    }

    settingsGridComposable("audio_lab") {
        com.mochyy.mochymusic.ui.screens.audiolab.AudioLabScreen(navController = navController)
    }

    composable("audio_fx") {
        com.mochyy.mochymusic.ui.screens.audiolab.AudioFxScreen(navController = navController)
    }

    composable("audio_stage") {
        com.mochyy.mochymusic.ui.screens.audiolab.stage.StageScreen(navController = navController)
    }

    composable("audio_mixer") {
        com.mochyy.mochymusic.ui.screens.audiolab.mixer.MixerScreen(navController = navController)
    }

    composable("audio_mixer_bus/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
        com.mochyy.mochymusic.ui.screens.audiolab.mixer.BusScreen(navController = navController, busId = entry.arguments?.getInt("id") ?: 0)
    }

    composable("audio_liveprog/{uid}", arguments = listOf(navArgument("uid") { type = NavType.LongType })) { entry ->
        com.mochyy.mochymusic.ui.screens.audiolab.mixer.LiveprogEditorScreen(navController = navController, uid = entry.arguments?.getLong("uid") ?: 0L)
    }

    settingsGridComposable("audio_quality") {
        com.mochyy.mochymusic.ui.screens.audiolab.AudioQualityScreen(navController = navController)
    }

    composable("audio_pass") {
        com.mochyy.mochymusic.ui.screens.audiolab.AudioPassScreen(navController = navController)
    }

    settingsGridComposable(com.mochyy.mochymusic.ui.screens.settings.modules.ModulesRoute) {
        com.mochyy.mochymusic.ui.screens.settings.modules.ModulesScreen(navController = navController)
    }
    // one shelf of the module manager
    composable(
        route = com.mochyy.mochymusic.ui.screens.settings.modules.ModuleCategoryRoutePattern,
        arguments = listOf(navArgument("id") { type = NavType.StringType }),
    ) { entry ->
        com.mochyy.mochymusic.ui.screens.settings.modules.ModuleCategoryScreen(
            navController = navController,
            category = com.mochyy.mochymusic.modules.ModuleCategory.fromWire(entry.arguments?.getString("id")) ?: com.mochyy.mochymusic.modules.ModuleCategory.Sources,
        )
    }
    // the node editor, opened on one slot's node when a setting sent us here
    settingsGridComposable(
        route = com.mochyy.mochymusic.ui.screens.settings.appmanager.AppManagerRoutePattern,
        arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { entry ->
        com.mochyy.mochymusic.ui.screens.settings.appmanager.AppManagerScreen(
            navController = navController,
            focus = com.mochyy.mochymusic.modules.graph.Slot.fromWire(entry.arguments?.getString("focus")),
        )
    }
    // expands from the Module store card in Settings grid, and also acts as a cover source when a module opens its store page
    settingsGridComposable(
        route = com.mochyy.mochymusic.ui.screens.settings.modules.ModuleBrowserRoute,
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) },
        popEnterTransition = { coverReturnFrom(targetState.id, initialState.destination.route) },
    ) {
        com.mochyy.mochymusic.ui.screens.settings.modules.ModuleBrowserScreen(navController = navController)
    }
    // one of the store's charts on its own page, on the store's own list so it never asks the feed again
    coverSourceComposable(
        route = com.mochyy.mochymusic.ui.screens.settings.modules.ModuleChartRoutePattern,
        arguments = listOf(
            navArgument("chart") { type = NavType.StringType },
            navArgument("kind") { type = NavType.StringType; nullable = true; defaultValue = null },
        ),
    ) { entry ->
        val browser = remember(entry) { navController.getBackStackEntry(com.mochyy.mochymusic.ui.screens.settings.modules.ModuleBrowserRoute) }
        com.mochyy.mochymusic.ui.screens.settings.modules.ModuleChartScreen(
            navController = navController,
            chart = com.mochyy.mochymusic.modules.browser.StoreChart.fromWire(entry.arguments?.getString("chart"))
                ?: com.mochyy.mochymusic.modules.browser.StoreChart.Popular,
            viewModel = hiltViewModel(browser),
            kind = com.mochyy.mochymusic.modules.browser.FeedKind.entries.firstOrNull { it.name == entry.arguments?.getString("kind") },
        )
    }
    // a ranking's page: its leader, then each type's top three, each with its own ranked list
    coverSourceComposable(
        route = com.mochyy.mochymusic.ui.screens.settings.modules.ModuleRankingRoutePattern,
        arguments = listOf(navArgument("chart") { type = NavType.StringType }),
    ) { entry ->
        val browser = remember(entry) { navController.getBackStackEntry(com.mochyy.mochymusic.ui.screens.settings.modules.ModuleBrowserRoute) }
        com.mochyy.mochymusic.ui.screens.settings.modules.ModuleRankingScreen(
            navController = navController,
            chart = com.mochyy.mochymusic.modules.browser.StoreChart.fromWire(entry.arguments?.getString("chart"))
                ?: com.mochyy.mochymusic.modules.browser.StoreChart.Trending,
            viewModel = hiltViewModel(browser),
        )
    }
    composable(
        route = com.mochyy.mochymusic.ui.screens.settings.modules.ModuleStoreRoutePattern,
        arguments = listOf(navArgument("post") { type = NavType.StringType }),
        enterTransition = CoverEnter,
        popExitTransition = CoverPopExit,
    ) { entry ->
        // the store page borrows the browser's list, so opening a module never waits on the feed again
        val browser = remember(entry) { navController.getBackStackEntry(com.mochyy.mochymusic.ui.screens.settings.modules.ModuleBrowserRoute) }
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            com.mochyy.mochymusic.ui.screens.settings.modules.ModuleStoreScreen(
                navController = navController,
                post = entry.arguments?.getString("post").orEmpty(),
                viewModel = hiltViewModel(browser),
            )
        }
    }

    composable(
        route = com.mochyy.mochymusic.ui.screens.settings.modules.ModuleRoutePattern,
        arguments = listOf(navArgument("id") { type = NavType.StringType }),
    ) { entry ->
        com.mochyy.mochymusic.ui.screens.settings.modules.ModuleScreen(
            navController = navController,
            id = entry.arguments?.getString("id").orEmpty(),
        )
    }

    settingsGridComposable(
        route = com.mochyy.mochymusic.ui.screens.settings.modules.ModulePageRoutePattern,
        arguments = listOf(navArgument("id") { type = NavType.StringType }, navArgument("page") { type = NavType.StringType }),
    ) { entry ->
        com.mochyy.mochymusic.ui.screens.settings.modules.ModulePageScreen(
            navController = navController,
            id = entry.arguments?.getString("id").orEmpty(),
            pageId = entry.arguments?.getString("page").orEmpty(),
        )
    }

    composable(
        route = "browse/{browseId}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
            }
        )
    ) {
        BrowseScreen(
            navController,
            scrollBehavior,
            it.arguments?.getString("browseId")
        )
    }

    composable(
        route = "search/{query}?provider={provider}",
        arguments = listOf(
            navArgument("provider") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            },
            navArgument("query") {
                type = NavType.StringType
            },
        ),
        enterTransition = {
            fadeIn(MotionGroup.PAGES.tween(250))
        },
        exitTransition = {
            when {
                targetState.destination.route.opensFromCover() -> libraryExitTo(initialState.id, targetState.destination.route)
                targetState.destination.route?.startsWith("search/") == true -> fadeOut(MotionGroup.PAGES.tween(200))
                else -> fadeOut(MotionGroup.PAGES.tween(200)) + slideOutHorizontally { -it / 2 }
            }
        },
        popEnterTransition = {
            when {
                initialState.destination.route.opensFromCover() -> coverReturnFrom(targetState.id, initialState.destination.route)
                initialState.destination.route?.startsWith("search/") == true -> fadeIn(MotionGroup.PAGES.tween(250))
                else -> fadeIn(MotionGroup.PAGES.tween(250)) + slideInHorizontally { -it / 2 }
            }
        },
        popExitTransition = {
            fadeOut(MotionGroup.PAGES.tween(200))
        },
    ) {
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            OnlineSearchResult(navController)
        }
    }

    composable(
        route = "album/{albumId}",
        arguments = listOf(
            navArgument("albumId") {
                type = NavType.StringType
            },
        ),

        enterTransition = CoverEnter,
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) ?: fadeOut(MotionGroup.PAGES.tween(200)) },
        popEnterTransition = { coverReturnFrom(targetState.id, initialState.destination.route) ?: fadeIn(MotionGroup.PAGES.tween(300)) },

        popExitTransition = CoverPopExit,
    ) { backStackEntry ->
        val rawAlbumId = backStackEntry.arguments?.getString("albumId").orEmpty()
        val navAlbumId = rawAlbumId.removePrefix("svc:navidrome:alb:").takeIf { rawAlbumId.startsWith("svc:navidrome:alb:") }
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            if (navAlbumId != null) {
                com.mochyy.mochymusic.ui.screens.navidrome.NavidromeAlbumScreen(albumId = navAlbumId, navController = navController)
            } else {
                AlbumScreen(navController, scrollBehavior)
            }
        }
    }

    coverSourceComposable(
        route = "artist/{artistId}",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
    ) { backStackEntry ->
        val rawArtistId = backStackEntry.arguments?.getString("artistId").orEmpty()
        val navArtistId = rawArtistId.removePrefix("svc:navidrome:art:").takeIf { rawArtistId.startsWith("svc:navidrome:art:") }
        if (navArtistId != null) {
            com.mochyy.mochymusic.ui.screens.navidrome.NavidromeArtistScreen(artistId = navArtistId, navController = navController)
        } else {
            ArtistScreen(navController, scrollBehavior)
        }
    }

    coverSourceComposable(
        route = "artist/{artistId}/songs",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
    ) {
        ArtistSongsScreen(navController, scrollBehavior)
    }

    coverSourceComposable(
        route = "artist/{artistId}/albums",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            }
        )
    ) {
        ArtistAlbumsScreen(navController, scrollBehavior)
    }

    // "similar to <artist>": the artists, playlists and songs around one artist, from its page
    coverSourceComposable(
        route = "artist/{artistId}/similar",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
    ) {
        com.mochyy.mochymusic.ui.screens.artist.ArtistSimilarScreen(navController)
    }

    coverSourceComposable(
        route = "artist/{artistId}/items?browseId={browseId}?params={params}",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
            navArgument("browseId") {
                type = NavType.StringType
                nullable = true
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        ArtistItemsScreen(navController, scrollBehavior)
    }

    composable(
        route = "online_playlist/{playlistId}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
        ),
        enterTransition = CoverEnter,
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) ?: fadeOut(MotionGroup.PAGES.tween(200)) },
        popEnterTransition = { coverReturnFrom(targetState.id, initialState.destination.route) ?: fadeIn(MotionGroup.PAGES.tween(300)) },

        popExitTransition = CoverPopExit,
    ) { backStackEntry ->
        val rawPlaylistId = backStackEntry.arguments?.getString("playlistId").orEmpty()
        val navPlaylistId = rawPlaylistId.removePrefix("svc:navidrome:pl:").takeIf { rawPlaylistId.startsWith("svc:navidrome:pl:") }
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            if (navPlaylistId != null) {
                com.mochyy.mochymusic.ui.screens.navidrome.NavidromePlaylistScreen(playlistId = navPlaylistId, navController = navController)
            } else {
                OnlinePlaylistScreen(navController, scrollBehavior)
            }
        }
    }

    composable(
        route = "local_playlist/{playlistId}?mixIt={mixIt}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
            navArgument("mixIt") {
                type = NavType.BoolType
                defaultValue = false
            },
        ),
        enterTransition = CoverEnter,
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) ?: fadeOut(MotionGroup.PAGES.tween(200)) },
        popEnterTransition = { coverReturnFrom(targetState.id, initialState.destination.route) ?: fadeIn(MotionGroup.PAGES.tween(300)) },

        popExitTransition = CoverPopExit,
    ) {
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            LocalPlaylistScreen(navController, scrollBehavior)
        }
    }

    composable(
        route = "auto_playlist/{playlist}",
        arguments = listOf(
            navArgument("playlist") {
                type = NavType.StringType
            },
        ),
        enterTransition = CoverEnter,
        exitTransition = { libraryExitTo(initialState.id, targetState.destination.route) ?: fadeOut(MotionGroup.PAGES.tween(200)) },
        popEnterTransition = { coverReturnFrom(targetState.id, initialState.destination.route) ?: fadeIn(MotionGroup.PAGES.tween(300)) },

        popExitTransition = CoverPopExit,
    ) {
        CompositionLocalProvider(LocalNavAnimatedContentScope provides this) {
            AutoPlaylistScreen(navController, scrollBehavior)
        }
    }

    composable(
        route = "cache_playlist/{playlist}",
        arguments = listOf(
            navArgument("playlist") {
                type = NavType.StringType
            },
        ),
    ) {
        CachePlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "top_playlist/{top}",
        arguments = listOf(
            navArgument("top") {
                type = NavType.StringType
            },
        ),
    ) {
        TopPlaylistScreen(navController, scrollBehavior)
    }

    coverSourceComposable(
        route = "genre/{browseId}?params={params}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = false)
        val useDarkTheme = ForceDarkTheme
        GenreScreen(
            navController = navController,
            pureBlack = remember(pureBlackEnabled, useDarkTheme) {
                pureBlackEnabled && useDarkTheme
            },
        )
    }

    composable(
        route = "youtube_browse/{browseId}?params={params}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
                nullable = true
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        YouTubeBrowseScreen(navController)
    }

    coverSourceComposable("library/albums") {
        com.mochyy.mochymusic.ui.screens.library.LibraryAlbumsScreen(navController = navController)
    }

    coverSourceComposable("library/artists") {
        com.mochyy.mochymusic.ui.screens.library.LibraryArtistsScreen(navController = navController)
    }
}
