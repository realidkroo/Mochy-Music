// a look's column of places folding up into a bar at the top of the window and back out of it: how far along it is, and the bar itself (docs/wiki, your own nav bar)

package com.mochyy.mochymusic.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.mochyy.mochymusic.constants.LookSidebarOpenKey
import com.mochyy.mochymusic.modules.skin.ActiveBar
import com.mochyy.mochymusic.modules.skin.SkinSidebar
import com.mochyy.mochymusic.ui.screens.Screens
import com.mochyy.mochymusic.ui.screens.settings.modules.ModulePageRoutePattern
import com.mochyy.mochymusic.ui.utils.smoothFrames
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import com.mochyy.mochymusic.utils.rememberPreference

/** where the column is between folded away and out; [over] lays it over the page on a window too narrow to give it room of its own */
@Stable
class SidebarFold(val sidebar: SkinSidebar, val over: Boolean, opened: Boolean, private val keep: (Boolean) -> Unit) {
    var open by mutableStateOf(opened || sidebar.folded == null)
        private set

    /** 0 folded into the bar, 1 out; read while drawing */
    val out = Animatable(if (open) 1f else 0f)

    /** the page is laid out for what the column leaves it; only once it's standing still, so a page is never measured again on the way */
    var makesRoom by mutableStateOf(open && !over)
        private set

    /** the room the bar at the top takes from the page while the column isn't beside it */
    val topRoom: Dp get() = if (makesRoom) 0.dp else sidebar.folded?.let { it.room ?: DefaultTopRoom } ?: 0.dp

    /** what's really taken from the window's width once it has come to rest */
    val beside: Dp get() = if (open && !over) sidebar.width else 0.dp

    fun show(opened: Boolean) {
        if (sidebar.folded == null || opened == open) return
        open = opened
        if (!over) keep(opened)
    }

    internal suspend fun follow() {
        if (!open) makesRoom = false
        smoothFrames { out.animateTo(if (open) 1f else 0f, FoldSpring) }
        if (open && !over) makesRoom = true
    }

    /** the page slides with the column's edge while it's still laid out for the whole window */
    fun GraphicsLayerScope.slidePage() {
        if (over || makesRoom) return
        translationX = sidebar.width.toPx() * out.value
        translationY = -topRoom.toPx() * out.value
    }

    /** the mini player stays in the middle of what's left of the page on every frame, not only at both ends */
    fun GraphicsLayerScope.slideMini(playerOpen: Float) {
        if (over) return
        val from = if (open) 1f else 0f
        translationX += (out.value - from) * sidebar.width.toPx() / 2f * (1f - playerOpen / 0.2f).coerceIn(0f, 1f)
    }
}

@Composable
fun rememberSidebarFold(sidebar: SkinSidebar?, over: Boolean): SidebarFold? {
    val (opened, keep) = rememberPreference(LookSidebarOpenKey, defaultValue = true)
    val fold = remember(sidebar, over) { sidebar?.let { SidebarFold(it, over, opened && !over, keep) } } ?: return null
    LaunchedEffect(fold, fold.open) { fold.follow() }
    return fold
}

/** the column with the page that's on lit in it, following the back stack in a scope of its own */
@Composable
internal fun LookSidebar(
    active: ActiveBar,
    fold: SidebarFold,
    navController: NavHostController,
    navigationItems: List<Screens>,
    onItemClick: (Screens, Boolean) -> Unit,
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val backStack by navController.currentBackStack.collectAsState()
    val entry by navController.currentBackStackEntryAsState()
    // over the page it has done its job once something's picked
    val picked = { if (fold.over) fold.show(false) }
    ModuleSidebar(
        active = active,
        sidebar = fold.sidebar,
        navigationItems = navigationItems,
        selectedTabRoute = owningTab(backStack, navigationItems),
        openedRoute = remember(entry) { entry?.openedRoute() },
        currentPage = entry?.modulePage(),
        onItemClick = { screen, again -> picked(); onItemClick(screen, again) },
        onOpenRoute = { route -> picked(); onOpenRoute(route) },
        modifier = modifier.slidesWith(fold),
        onFold = if (fold.sidebar.folded != null) ({ fold.show(false) }) else null,
    )
}

/** everything the column needs in front of the page: the bar it folds into, and the column itself where it comes out over the page */
@Composable
internal fun BoxScope.LookTopBar(
    active: ActiveBar,
    fold: SidebarFold,
    navController: NavHostController,
    navigationItems: List<Screens>,
    onItemClick: (Screens, Boolean) -> Unit,
    onOpenRoute: (String) -> Unit,
    onSearchDoubleTap: (() -> Unit)?,
    pureBlack: Boolean,
    obscured: () -> Boolean,
    playerOpen: () -> Float,
    modifier: Modifier = Modifier,
) {
    if (fold.sidebar.folded == null) return
    val backStack by navController.currentBackStack.collectAsState()
    val entry by navController.currentBackStackEntryAsState()
    FoldedSidebar(
        active = active,
        fold = fold,
        navigationItems = navigationItems,
        selectedTabRoute = owningTab(backStack, navigationItems),
        currentRoute = entry?.destination?.route,
        currentPage = entry?.modulePage(),
        onItemClick = onItemClick,
        onOpenRoute = onOpenRoute,
        onBack = { navController.navigateUp() },
        onSearchDoubleTap = onSearchDoubleTap,
        pureBlack = pureBlack,
        obscured = obscured,
        playerOpen = playerOpen,
        modifier = modifier,
    )
    if (fold.over) {
        BackHandler(enabled = fold.open) { fold.show(false) }
        SidebarScrim(fold)
        LookSidebar(active, fold, navController, navigationItems, onItemClick, onOpenRoute, Modifier.align(Alignment.CenterStart))
    }
}

// "module/page" while one of a module's pages is on
private fun NavBackStackEntry.modulePage(): String? =
    takeIf { it.destination.route == ModulePageRoutePattern }?.arguments?.let { "${it.getString("id")}/${it.getString("page")}" }

/** the bar the column folds up into; it starts at the column's own button and comes to rest in the middle of the window */
@Composable
internal fun FoldedSidebar(
    active: ActiveBar,
    fold: SidebarFold,
    navigationItems: List<Screens>,
    selectedTabRoute: String,
    currentRoute: String?,
    currentPage: String?,
    onItemClick: (Screens, Boolean) -> Unit,
    onOpenRoute: (String) -> Unit,
    onBack: () -> Unit,
    onSearchDoubleTap: (() -> Unit)?,
    pureBlack: Boolean,
    obscured: () -> Boolean,
    /** how far the player is open, the bar is gone well before it's up */
    playerOpen: () -> Float,
    modifier: Modifier = Modifier,
) {
    val bar = fold.sidebar.folded ?: return
    val top = remember(active, bar) { ActiveBar(active.skin, bar, active.values, active.program) }
    val room = rememberChromeRoom()
    val side = bar.sideIn(room.width)
    val status = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()
    val taken = bar.room ?: DefaultTopRoom
    val shows = remember(fold) { derivedStateOf { fold.out.value < 0.97f && playerOpen() < 0.5f } }
    // its first tab is the column's button, so that's the spot the whole bar grows from
    val buttonAt = room.start + side + bar.rowPadding + (room.width - side * 2 - bar.rowPadding * 2) / (bar.tabs.size.coerceAtLeast(1) * 2)
    val cameFrom = room.start + fold.sidebar.width - SideButtonEnd - SideButtonSize / 2
    val lower = SideButtonTop + SideButtonSize / 2 - taken / 2
    ModuleNavBar(
        active = top,
        navigationItems = navigationItems,
        selectedTabRoute = selectedTabRoute,
        currentRoute = currentRoute,
        currentPage = currentPage,
        onItemClick = onItemClick,
        onOpenRoute = onOpenRoute,
        onBack = onBack,
        onSearchDoubleTap = onSearchDoubleTap,
        pureBlack = pureBlack,
        obscured = { obscured() || !shows.value },
        onSidebar = { fold.show(true) },
        modifier = modifier
            .padding(top = status)
            .fillMaxWidth()
            .height(taken)
            .placedWhile(shows)
            .graphicsLayer {
                val e = fold.out.value.coerceIn(0f, 1f)
                val gone = (playerOpen() / 0.4f).coerceIn(0f, 1f)
                translationX = (cameFrom - buttonAt).toPx() * e
                translationY = lower.toPx() * e - size.height * 0.5f * gone
                val s = 1f - 0.35f * e
                scaleX = s
                scaleY = s
                alpha = (1f - e * 1.15f).coerceIn(0f, 1f) * (1f - gone)
                transformOrigin = TransformOrigin(if (size.width > 0f) buttonAt.toPx() / size.width else 0f, 0.5f)
            },
    )
}

/** what's behind a column that came out over the page: it dims, and a tap on it folds the column away again */
@Composable
internal fun SidebarScrim(fold: SidebarFold, modifier: Modifier = Modifier) {
    val shows = remember(fold) { derivedStateOf { fold.out.value > 0.01f } }
    if (!shows.value) return
    Box(
        modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fold.out.value.coerceIn(0f, 1f) }
            .background(Color.Black.copy(alpha = 0.4f))
            .pointerInput(fold) { detectTapGestures { fold.show(false) } },
    )
}

/** the column itself on its way in and out, off the window's edge while folded */
@Composable
internal fun Modifier.slidesWith(fold: SidebarFold): Modifier {
    val shows = remember(fold) { derivedStateOf { fold.out.value > 0.003f } }
    return placedWhile(shows).graphicsLayer { translationX = -size.width * (1f - fold.out.value) }
}

// settles without a bounce, nothing threw it
private val FoldSpring = spring<Float>(dampingRatio = 1f, stiffness = 320f, visibilityThreshold = 0.0005f)
private val DefaultTopRoom = 60.dp
