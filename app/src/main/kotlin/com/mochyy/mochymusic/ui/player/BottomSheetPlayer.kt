// BottomSheetPlayer.kt

package com.mochyy.mochymusic.ui.player

import androidx.compose.ui.layout.onPlaced
import com.mochyy.mochymusic.ui.screens.devices.showDeviceIntegration

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.media3.common.Player
import com.mochyy.mochymusic.constants.PlayerHorizontalPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.mochyy.mochymusic.ui.player.studio.playHoldRamp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import android.os.Build
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.joinAll
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.PlayerBackgroundStyle
import com.mochyy.mochymusic.constants.PlayerBackgroundStyleKey
import com.mochyy.mochymusic.constants.PlayerCoverStyle
import com.mochyy.mochymusic.constants.DefaultPlayerCoverStyle
import com.mochyy.mochymusic.constants.PlayerCoverStyleKey
import com.mochyy.mochymusic.constants.FullCoverMode
import com.mochyy.mochymusic.constants.FullCoverModeKey
import com.mochyy.mochymusic.constants.PlayerStyle
import com.mochyy.mochymusic.constants.ShowPlayerBottomCardKey
import com.mochyy.mochymusic.constants.PlayerBottomBarStyle
import com.mochyy.mochymusic.constants.InfiniteQueueKey
import com.mochyy.mochymusic.constants.FlagshipBackgroundStyleKey
import com.mochyy.mochymusic.constants.FlagshipBottomBarStyleKey
import com.mochyy.mochymusic.constants.FlagshipTransportLayout
import com.mochyy.mochymusic.constants.FlagshipTransportLayoutKey
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.player.flagship.FlagshipBarHeight
import com.mochyy.mochymusic.ui.player.flagship.FlagshipBottomBar
import com.mochyy.mochymusic.ui.player.flagship.FlagshipLandscape
import com.mochyy.mochymusic.ui.player.flagship.FlagshipPillLook
import com.mochyy.mochymusic.ui.player.flagship.FlagshipPillMorphSurface
import com.mochyy.mochymusic.ui.player.flagship.FlagshipTransportRow
import com.mochyy.mochymusic.ui.player.flagship.FlyingTransport
import com.mochyy.mochymusic.ui.player.flagship.TransportFlight
import com.mochyy.mochymusic.ui.player.flagship.ControlsShade
import com.mochyy.mochymusic.ui.player.flagship.CoverFrost
import com.mochyy.mochymusic.ui.player.flagship.CoverTopFrost
import com.mochyy.mochymusic.ui.player.flagship.flagshipBarFootprint
import com.mochyy.mochymusic.ui.player.flagship.rememberAmbientColors
import androidx.activity.compose.BackHandler
import com.mochyy.mochymusic.ui.component.BottomSheet
import com.mochyy.mochymusic.ui.component.BottomSheetState
import com.mochyy.mochymusic.ui.component.ExpandedSwipe
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.player.studio.EditTiles
import com.mochyy.mochymusic.ui.player.studio.StudioStage
import com.mochyy.mochymusic.ui.player.studio.studioAnchor
import com.mochyy.mochymusic.ui.player.studio.studioCaptureSource
import com.mochyy.mochymusic.ui.player.studio.studioBarLayer
import com.mochyy.mochymusic.ui.player.studio.LiftedPart
import com.mochyy.mochymusic.ui.player.studio.StudioCameraEffect
import com.mochyy.mochymusic.ui.player.studio.StudioPieces
import com.mochyy.mochymusic.ui.player.studio.studioCoverLayer
import com.mochyy.mochymusic.ui.player.studio.studioMiddleLayer
import com.mochyy.mochymusic.ui.player.studio.studioSheetLayer
import com.mochyy.mochymusic.ui.player.studio.studioTransportLayer
import com.mochyy.mochymusic.ui.player.studio.studioPiece
import com.mochyy.mochymusic.ui.player.studio.holdAnywhere
import com.mochyy.mochymusic.ui.player.menu.PlayerActionMenu
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import kotlin.math.abs
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import com.mochyy.mochymusic.ui.utils.stableStatusBars

// how far the controls are pulled up over the artwork, only for an edge to edge cover or the lift dragged the title back onto other covers
internal val ControlsDrawShift = com.mochyy.mochymusic.ui.player.customize.FullCoverLiftDp.dp

/** Small upward nudge for the seek bar and its timestamps, so they sit off the controls below. */
internal val SeekBarLift = 6.dp

/** the Turntable's controls stand this far above the card, as in its frame */
internal val TurntableControlsLift = 44.dp

/** The queue page's third button (autoplay) and the gap above it, on top of the lyrics pair. */
private val QueueButtonExtraHeight = 41.dp

/** Chevron, shuffle and autoplay: three 34dp buttons, 7dp apart. */
private val QueueButtonColumnHeight = 75.dp + QueueButtonExtraHeight


/** A swipe on the strip below the seek bar commits past this travel, or past [PageSwipeFling]. */
private val PageSwipeCommit = 40.dp

/** Fling speed (per second) that commits a swipe on its own. */
private val PageSwipeFling = 600.dp

/** What the vertical swipe being handled is doing, see the handler in [BottomSheetPlayer]. */
private enum class PlayerSwipe {
    NONE,

    /** A page following the finger up out of the card. */
    PULL,

    /** Up on the strip below the seek bar with a page open: the page the card offers. */
    OPEN_OTHER,

    /** Down on that strip: the open page following the finger back down into the card. */
    PUSH,

    /** Down on that strip over a page opened from the other one: back to that one. */
    BACK,
}

/** A flick on the mini player faster than this skips however short it was. */
private val MiniSwipeFling = 500.dp

// the strip along the top of the open player where a swipe down closes it, plus the whole cover when it's edge to edge
private val PlayerCloseStrip = 64.dp

// the sheet's content is fully faded out up to here, see BottomSheet
private const val StyleHiddenBelow = 0.25f

/** The old gap from the seek bar down to the buttons (24dp plus the bar's lift). */
internal val TransportGapAboveRow = 24.dp + SeekBarLift

/** From the top of the page column's chevron to the top of the button under it (34dp + a 7dp gap). */
private val PageButtonStep = 41.dp

// a page's own buttons open out from behind the chevron once it has nearly arrived, they strat this far into the page's progress
private const val PageButtonsFrom = 0.3f

/** Eases out, so the buttons spring out from behind the chevron and settle softly. */
private fun pageButtonsOut(pageProgress: Float): Float {
    val t = ((pageProgress - PageButtonsFrom) / (1f - PageButtonsFrom)).coerceIn(0f, 1f)
    return 1f - (1f - t) * (1f - t) * (1f - t)
}

// a slot whose height and gap are read at measure time with its content pinned to the bottom, without recomposing every frame the height animates
private fun Modifier.bottomAnchoredSlot(
    height: () -> androidx.compose.ui.unit.Dp,
    bottomGap: () -> androidx.compose.ui.unit.Dp = { 0.dp },
): Modifier = layout { measurable, constraints ->
    val slot = height().roundToPx().coerceAtLeast(0)
    val gap = bottomGap().roundToPx().coerceAtLeast(0)
    val placeable = measurable.measure(
        constraints.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)
    )
    val total = (slot + gap).coerceIn(constraints.minHeight, constraints.maxHeight)
    layout(placeable.width, total) {
        placeable.place(0, slot - placeable.height)
    }
}

@Composable
fun BottomSheetPlayer(
    state: BottomSheetState,
    navController: NavController,
    modifier: Modifier = Modifier,
    pureBlack: Boolean,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    // one row of songs for every part of the player so they all slide together whichever style is showing
    val songCarousel = rememberSongCarousel(playerConnection)
    androidx.compose.runtime.CompositionLocalProvider(LocalSongCarousel provides songCarousel) {
        PlayerSheet(state = state, navController = navController, modifier = modifier, pureBlack = pureBlack)
    }
}

// holds player anchor rects off snapshot state so layout callbacks during morphs never trigger recomposition
@androidx.compose.runtime.Stable
private class PlayerRectSlots {
    var songInfo: androidx.compose.ui.geometry.Rect? = null
    var sideButton: androidx.compose.ui.geometry.Rect? = null
    var chevronButton: androidx.compose.ui.geometry.Rect? = null
    var lyricsChevron: androidx.compose.ui.geometry.Rect? = null
}

@Composable
private fun PlayerSheet(
    state: BottomSheetState,
    navController: NavController,
    modifier: Modifier,
    pureBlack: Boolean,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    // hold flow states without delegating at root so track or playback updates never recompose the whole sheet
    val trackInfoState = playerConnection.uiState.trackInfo.collectAsState()
    val transportStateHolder = playerConnection.uiState.transportState.collectAsState()

    val morphingGlassState = remember { GlassState() }
    // The like animation: hearts fly home to the like button on whichever page is showing.
    val likeBurst = remember { LikeBurstState() }
    // the lyrics and queue pages share the header morph and the slot above the seek bar, only one is open and it grows out of the bottom card
    val transition = rememberPlayerPageTransition()
    val deck = remember { PlayerDeckState() }
    val morph = remember { CardMorphState() }
    val showLyricsState = remember { derivedStateOf { transition.page == PlayerPage.LYRICS } }
    val showQueueState = remember { derivedStateOf { transition.page == PlayerPage.QUEUE } }
    // a wide window on its side: the flagships lay the cover beside the controls (FlagshipLandscape)
    val landscapeWindow = com.mochyy.mochymusic.ui.utils.isLandscapeWindow()
    likeBurst.slotProvider = {
        when {
            // the landscape player has one like button, beside the cover, whatever page is open
            landscapeWindow -> LikeSlot.PLAYER
            showQueueState.value -> LikeSlot.QUEUE
            showLyricsState.value -> LikeSlot.LYRICS
            else -> LikeSlot.PLAYER
        }
    }
    val (infiniteQueue) = rememberPreference(InfiniteQueueKey, defaultValue = true)
    val (showPlayerBottomCard) = rememberPreference(ShowPlayerBottomCardKey, defaultValue = true)

    // the player studio, the selector the player shrinks into and the flagship's in place editor, with the looks that are on first in each column
    val onTv = com.mochyy.mochymusic.ui.utils.isTvLayout()
    val moduleStyles = if (onTv) emptyList() else com.mochyy.mochymusic.modules.skin.ActiveSkin.styles
    val hasModuleStyle = moduleStyles.isNotEmpty()
    // mochy's own styles keep their places and the module ones follow, one card each
    val ownStyles = remember { PlayerStyle.entries.filter { it != PlayerStyle.MODULE } }
    val firstModuleStyle = ownStyles.size
    // the selector's columns, as indexes into playerStyles: the flagship with its older layouts under it
    val selectorColumns = remember(moduleStyles, onTv) {
        val own = PlayerStyle.selectorColumns.map { column -> column.map { it.ordinal } }
        // a tv only offers the looks made for it
        val shown = if (onTv) PlayerStyle.selectorColumns.map { column -> column.filter { it.availableOnTv }.map { it.ordinal } }.filter { it.isNotEmpty() } else own
        val modules = moduleStyles.withIndex().groupBy({ it.value.group }, { firstModuleStyle + it.index }).values.toList()
        modules + shown
    }
    val studio = com.mochyy.mochymusic.ui.player.studio.rememberPlayerStudioState(selectorColumns)
    val studioAnchors = remember { com.mochyy.mochymusic.ui.player.studio.StudioAnchors() }
    val studioParts = com.mochyy.mochymusic.ui.player.studio.rememberStudioParts(studio, studioAnchors)
    val menuLayout = com.mochyy.mochymusic.ui.player.studio.rememberPlayerMenuLayout()
    val studioFrame = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val studioCapture = remember(studioFrame) { com.mochyy.mochymusic.ui.player.studio.StudioCapture(studioFrame) }
    // the pieces the editor lifts off the player while a part is edited, so it moves the player's own drawing of each
    val studioPieces = com.mochyy.mochymusic.ui.player.studio.rememberStudioPieces()
    // where the editor's hold put the controls (and so how big the cover is) and how tall the card is
    val layoutTweaks = rememberPlayerLayoutTweaks()
    // the full cover's shape right now, and how far its top was pulled down
    val fullCoverMode by rememberEnumPreference(FullCoverModeKey, FullCoverMode.ALWAYS_FULL)
    val adaptiveCover = fullCoverMode == FullCoverMode.ADAPTIVE
    val coverStage = remember { CoverStage(startFull = !adaptiveCover) }
    val coverDrop = rememberCoverDrop()
    androidx.compose.runtime.SideEffect {
        studioParts.pieces = studioPieces
        studioParts.tweaks = layoutTweaks
        studioParts.coverStage = coverStage
        studioParts.coverDrop = coverDrop
    }
    var showPlaybackSpeed by remember { mutableStateOf(false) }
    var showDeviceOutput by remember { mutableStateOf(false) }
    var showLyricsSource by remember { mutableStateOf(false) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var showLyricsOffset by remember { mutableStateOf(false) }
    var showLyricsTranslation by remember { mutableStateOf(false) }
    var showLyricsEditor by remember { mutableStateOf(false) }
    var showSongEdit by remember { mutableStateOf(false) }
    var showVideoQuality by remember { mutableStateOf(false) }
    var showCanvasQuality by remember { mutableStateOf(false) }
    var showVideoPicker by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }

    var showExpandMenu by remember { mutableStateOf(false) }
    var seeVideo by remember { mutableStateOf(false) }
    val devicesLink = com.mochyy.mochymusic.ui.screens.devices.rememberDevicesLink()
    // clear stale cover coordinates whenever the active module player skin changes
    val activeSkinStyleId = com.mochyy.mochymusic.modules.skin.ActiveSkin.style?.key
    LaunchedEffect(activeSkinStyleId) {
        com.mochyy.mochymusic.ui.player.styles.ModuleCoverSlot.clear()
    }
    // if a controlling phone or computer toggles "see video", mirror it on this phone or tv too
    LaunchedEffect(Unit) {
        com.mochyy.mochymusic.link.LinkPlayer.remoteVideo.collect { on ->
            if (on != null) seeVideo = on
        }
    }
    // a youtube video is playing on the cover, so the chevron offers the full video mode
    var videoShowing by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    // The title and artist's sheet: the artists, the album, about the song
    var showSongDetails by remember { mutableStateOf(false) }
    var showStreamInfo by remember { mutableStateOf(false) }

    var showActionMenu by remember { mutableStateOf(false) }
    // which surface opened the menu, the lyrics tools only show when it came from the lyrics page
    var menuFromLyrics by remember { mutableStateOf(false) }

    val menuReveal = remember { mutableFloatStateOf(0f) }
    val menuRevealShape = remember { AnimatedCornerShape() }

    var coverStyle by rememberEnumPreference(PlayerCoverStyleKey, DefaultPlayerCoverStyle)
    val (savedPlayerStyle, savePlayerStyle) = rememberEnumPreference(
        com.mochyy.mochymusic.constants.PlayerStyleKey,
        com.mochyy.mochymusic.constants.PlayerStyle.FLAGSHIP,
    )
    // a style picked in the studio shows at once, waiting for the saved one landed mid spring and made the player stutter as it grew back out
    var pickedPlayerStyle by remember { mutableStateOf<PlayerStyle?>(null) }
    // the module style draws the look that's on; with none on, the flagship stands in
    val playerStyle = (pickedPlayerStyle ?: savedPlayerStyle)
        .let { if (it == PlayerStyle.MODULE && !hasModuleStyle) PlayerStyle.FLAGSHIP else it }
        // a phone's ipod or turntable picked before the tv had its own list lands on the flagship there
        .let { if (onTv && !it.availableOnTv) PlayerStyle.FLAGSHIP else it }
    // on a tv the lyrics are the player: they open with it, and the remote opens and closes them
    if (onTv) {
        val currentStyle by androidx.compose.runtime.rememberUpdatedState(playerStyle)
        LaunchedEffect(transition, state) {
            snapshotFlow { state.isExpandedOrExpanding }
                .collect { open -> if (open && currentStyle != PlayerStyle.VIDEO && transition.page == PlayerPage.NONE) transition.open(PlayerPage.LYRICS) }
        }
        LaunchedEffect(transition) {
            TvPlayerRemote.commands.collect { command ->
                when (command) {
                    // full video keeps its own lyrics pane and song sheet, it answers those itself
                    TvPlayerCommand.Lyrics -> if (currentStyle != PlayerStyle.VIDEO) {
                        if (transition.page == PlayerPage.LYRICS) transition.close() else transition.open(PlayerPage.LYRICS)
                    }
                    TvPlayerCommand.ClosePage -> if (transition.page != PlayerPage.NONE) transition.close()
                }
            }
        }
    }
    LaunchedEffect(savedPlayerStyle) {
        if (savedPlayerStyle == pickedPlayerStyle) pickedPlayerStyle = null
    }
    val (videoModeReturn, saveVideoModeReturn) = rememberPreference(com.mochyy.mochymusic.constants.VideoModeReturnStyleKey, "")
    val onPlayerStyleChange: (PlayerStyle) -> Unit = { style ->
        // the style the full video mode goes back to when it's left
        if (style == PlayerStyle.VIDEO && playerStyle != PlayerStyle.VIDEO) saveVideoModeReturn(playerStyle.name)
        pickedPlayerStyle = style
        savePlayerStyle(style)
    }
    // the Turntable is the flagship around a record player, whatever cover the flagship is set to
    val isTurntable = playerStyle == com.mochyy.mochymusic.constants.PlayerStyle.TURNTABLE
    val shownCoverStyle = if (isTurntable) PlayerCoverStyle.TURNTABLE else coverStyle
    // nothing animates the cover on the player's sideways layout, so an adaptive one is always the square there
    val sidewaysCoverStyle = if (adaptiveCover && shownCoverStyle == PlayerCoverStyle.EDGE_TO_EDGE) PlayerCoverStyle.SQUARED else shownCoverStyle
    val controlsDrawShift = if (shownCoverStyle == PlayerCoverStyle.EDGE_TO_EDGE) ControlsDrawShift else 0.dp
    // the flagship: its own buttons and bottom bar, the cover frosting into moving colours
    val isFlagship = playerStyle == PlayerStyle.FLAGSHIP
    // the flagship family's landscape layout draws the whole open player itself, the way the other styles do
    val landscapeFlagship = playerStyle.flagshipFamily && landscapeWindow
    // the flagship keeps its moving-colour background while the turntable uses the shared player background
    var turntableBackground by rememberEnumPreference(PlayerBackgroundStyleKey, PlayerBackgroundStyle.COVER_GRADIENT)
    var flagshipBackground by rememberEnumPreference(FlagshipBackgroundStyleKey, PlayerBackgroundStyle.AMBIENT)
    val backgroundStyle = if (isFlagship) flagshipBackground else turntableBackground
    var transportLayout by rememberEnumPreference(FlagshipTransportLayoutKey, FlagshipTransportLayout.THREE)
    // the colours the flagship's backdrop and cover fade drift between
    val ambient = rememberAmbientColors()
    // what sits under the play buttons: the card deck or the volume bar
    val (barStyle, onBarStyle) = rememberEnumPreference(FlagshipBottomBarStyleKey, PlayerBottomBarStyle.STACK)
    val cardLook = FlagshipCardLook
    StudioCameraEffect(studio, studioCapture, studioPieces, barStyle)
    val barLiftedState = remember { derivedStateOf { studioPieces.liftedPart == LiftedPart.BAR } }
    val showDeck = showPlayerBottomCard && barStyle == PlayerBottomBarStyle.STACK
    val showVolumeBar = barStyle == PlayerBottomBarStyle.VOLUME
    val pillMorph = showVolumeBar
    val pageLook = if (pillMorph) FlagshipPillLook else cardLook

    // migrate any legacy stored player style once without subscribing twice to the same preference key
    val styleMigrationContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    LaunchedEffect(Unit) {
        val raw = com.mochyy.mochymusic.utils.PreferencesCache.current(styleMigrationContext.dataStore)[com.mochyy.mochymusic.constants.PlayerStyleKey].orEmpty()
        com.mochyy.mochymusic.constants.PlayerStyle.fromStored(raw)?.let { savePlayerStyle(it) }
    }

    // plain fields, not state: they are written every frame of the slide but only read when a swipe starts
    val rects = remember { PlayerRects() }

    val studioEngaged by remember { derivedStateOf { studio.engaged } }
    LaunchedEffect(studioEngaged) {
        if (studioEngaged) transition.close()
    }
    // the module style is last among the entries, so leaving it out keeps every other style's index; each module style is one more card after them
    val playerStyles = remember(ownStyles, moduleStyles.size) { ownStyles + List(moduleStyles.size) { PlayerStyle.MODULE } }
    val currentPlayerStyleForStudio by androidx.compose.runtime.rememberUpdatedState(playerStyle)
    val currentModuleStyles by androidx.compose.runtime.rememberUpdatedState(moduleStyles)
    // where a style's card is: a module style's is the one picked among them
    val styleIndex: (PlayerStyle) -> Int = { style ->
        if (style == PlayerStyle.MODULE) {
            firstModuleStyle + currentModuleStyles.indexOf(com.mochyy.mochymusic.modules.skin.ActiveSkin.style).coerceAtLeast(0)
        } else {
            ownStyles.indexOf(style).coerceAtLeast(0)
        }
    }
    val openStudio: () -> Unit = remember(studio) {
        {
            showActionMenu = false
            showExpandMenu = false
            studio.open(styleIndex(currentPlayerStyleForStudio))
        }
    }
    // a module player without an editor page of its own edits through its customise sheet, over the player
    var moduleCustomiseOpen by remember { mutableStateOf(false) }
    var lockModuleCustomise by remember { mutableStateOf<com.mochyy.mochymusic.modules.skin.ModuleStyle?>(null) }
    var lockEditTarget by remember { mutableStateOf<Pair<com.mochyy.mochymusic.constants.LockScreenStyle, com.mochyy.mochymusic.modules.skin.ModuleStyle?>?>(null) }
    // the flagship's editor on a module player: its parts as tiles, a panel for the open one
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val moduleRegistry = remember(appContext) {
        dagger.hilt.android.EntryPointAccessors.fromApplication(appContext, com.mochyy.mochymusic.di.ModulesEntryPoint::class.java).moduleRegistry()
    }
    val moduleEditor = remember(studio, moduleRegistry) {
        com.mochyy.mochymusic.ui.player.styles.ModuleEditorState(
            progress = { studio.edit.value },
            active = { studio.editing && currentPlayerStyleForStudio == PlayerStyle.MODULE },
            rangeOf = { module, key -> moduleRegistry.entries.value.firstOrNull { it.id == module }?.ranges?.get(key) },
            commit = moduleRegistry::setField,
        )
    }
    // a hold opens it with a buzz rising from soft to strong, the selector arriving on the peak
    val studioContext = androidx.compose.ui.platform.LocalContext.current
    val studioScope = androidx.compose.runtime.rememberCoroutineScope()
    val holdToStudio: () -> Unit = remember(openStudio, studioContext, studioScope) {
        var pending: kotlinx.coroutines.Job? = null
        {
            if (!studio.engaged && pending?.isActive != true) {
                studioContext.playHoldRamp()
                pending = studioScope.launch {
                    kotlinx.coroutines.delay(com.mochyy.mochymusic.ui.player.studio.HoldRampMs)
                    openStudio()
                }
            }
        }
    }
    // collect studio requests inside an effect so settings triggers skip root recomposition
    val handledStudioRequest = remember { androidx.compose.runtime.mutableLongStateOf(playerConnection.studioRequests.value) }
    val currentSheetState by androidx.compose.runtime.rememberUpdatedState(state)
    LaunchedEffect(playerConnection) {
        playerConnection.studioRequests.collect { studioRequest ->
            if (studioRequest == handledStudioRequest.longValue) return@collect
            handledStudioRequest.longValue = studioRequest
            currentSheetState.expandSoft()
            androidx.compose.runtime.snapshotFlow { currentSheetState.isExpanded }.first { it }
            kotlinx.coroutines.delay(180)
            openStudio()
        }
    }
    // the equalizer page, from the options sheet or a round button: the player steps down so it's in view
    val openEqualizer: () -> Unit = {
        showActionMenu = false
        showExpandMenu = false
        navController.navigate("equalizer")
        state.collapseSoft()
    }
    // the full video mode, from the options sheet or the chevron while a youtube video plays
    val enterVideoMode: () -> Unit = {
        showActionMenu = false
        showExpandMenu = false
        onPlayerStyleChange(PlayerStyle.VIDEO)
    }
    val exitVideoMode = androidx.compose.runtime.rememberUpdatedState {
        val back = PlayerStyle.entries.firstOrNull { it.name == videoModeReturn && it != PlayerStyle.VIDEO }
            ?: PlayerStyle.fromStored(videoModeReturn)
        onPlayerStyleChange(back ?: PlayerStyle.FLAGSHIP)
    }
    // the song's whole lyrics, opened over an alternate style from its ••• menu
    var styleLyricsOpen by remember { mutableStateOf(false) }
    // the queue, opened over the poster from its chevron menu
    var styleQueueOpen by remember { mutableStateOf(false) }
    // either page fully up: the style under it stops drawing, and its clocks stop with it
    var styleCovered by remember { mutableStateOf(false) }
    var styleQueueCovered by remember { mutableStateOf(false) }
    val stylePages = remember { com.mochyy.mochymusic.ui.player.styles.PlayerPages() }
    val styleCoveredNow = remember { { styleCovered || styleQueueCovered } }
    // the rotate button on the styles' menus, each style remembering its own; never on a tv, which doesn't turn
    val styleCanTurn = playerStyle.turnable && !onTv
    val (styleTurnedSaved, setStyleTurned) = rememberPreference(
        com.mochyy.mochymusic.constants.playerStyleRotatedKey(playerStyle),
        defaultValue = playerStyle.startsSideways,
    )
    val styleTurned = styleCanTurn && styleTurnedSaved
    val styleTurnedNow by androidx.compose.runtime.rememberUpdatedState(styleTurned)
    val setStyleTurnedNow by androidx.compose.runtime.rememberUpdatedState(setStyleTurned)
    val styleTurn = remember {
        com.mochyy.mochymusic.ui.player.styles.StyleTurn(isTurned = { styleTurnedNow }, toggle = { setStyleTurnedNow(!styleTurnedNow) })
    }
    PlayerOrientationLock(state = state, styleTurned = styleTurned)

    val styleOverlaySheets = com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState.current
    val styleActions = remember(openStudio) {
        com.mochyy.mochymusic.ui.player.styles.StyleActions(
            onOtherMenu = {
                // the styles that perform the lyrics get the lyrics tools too: provider, translation
                menuFromLyrics = currentPlayerStyleForStudio == PlayerStyle.POSTER ||
                    currentPlayerStyleForStudio == PlayerStyle.LYRICS
                showActionMenu = true
            },
            onEditPlayer = openStudio,
            onLyrics = { styleQueueOpen = false; styleLyricsOpen = true },
            onExitVideoMode = { exitVideoMode.value() },
            onOpenArtist = { artistId ->
                navController.navigate("artist/$artistId")
                state.collapseSoft()
            },
            onOpenAlbum = { albumId ->
                navController.navigate("album/$albumId")
                state.collapseSoft()
            },
            onOpenRoute = { route ->
                navController.navigate(route)
                state.collapseSoft()
            },
            onClose = { state.collapseSoft() },
            onQueue = { styleLyricsOpen = false; styleQueueOpen = true },
            turn = if (onTv) null else styleTurn,
            onFullVideo = { enterVideoMode() },
            onEqualizer = { openEqualizer() },
            onOpenSheet = { kind ->
                when (kind) {
                    com.mochyy.mochymusic.modules.skin.SheetKind.PlayerMenu -> {
                        menuFromLyrics = false
                        showActionMenu = true
                    }
                    com.mochyy.mochymusic.modules.skin.SheetKind.SleepTimer -> showSleepTimer = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.Output -> showDeviceOutput = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.Speed -> showPlaybackSpeed = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.SongDetails -> showSongDetails = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.StreamInfo -> showStreamInfo = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.Share ->
                        playerConnection?.mediaMetadata?.value?.let { com.mochyy.mochymusic.ui.player.share.song.SongShare.open(it) }
                    com.mochyy.mochymusic.modules.skin.SheetKind.AddToPlaylist -> showAddToPlaylist = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.CreatePlaylist -> showCreatePlaylist = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.LyricsProvider -> showLyricsSource = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.LyricsOffset -> showLyricsOffset = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.LyricsTranslation -> showLyricsTranslation = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.LyricsEditor -> showLyricsEditor = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.Customise -> moduleCustomiseOpen = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.SongEdit -> showSongEdit = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.VideoQuality -> showVideoQuality = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.CanvasQuality -> showCanvasQuality = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.VideoPicker -> showVideoPicker = true
                    com.mochyy.mochymusic.modules.skin.SheetKind.Devices -> styleOverlaySheets.showDeviceIntegration(devicesLink)
                    com.mochyy.mochymusic.modules.skin.SheetKind.EditPlayer -> openStudio()
                    com.mochyy.mochymusic.modules.skin.SheetKind.SongMenu -> {
                        menuFromLyrics = false
                        showActionMenu = true
                    }
                    else -> Unit
                }
            },
        )
    }

    // a look's mini player can have these buttons itself, the player comes up on the page it asked for
    val miniActions = remember(styleActions, state) {
        fun opens(page: () -> Unit): () -> Unit = {
            if (currentPlayerStyleForStudio == PlayerStyle.MODULE) page()
            state.expandSoft()
        }
        com.mochyy.mochymusic.ui.player.styles.StyleActions(
            onOtherMenu = styleActions.onOtherMenu,
            onEditPlayer = {},
            onLyrics = opens { styleQueueOpen = false; styleLyricsOpen = true },
            onQueue = opens { styleLyricsOpen = false; styleQueueOpen = true },
            onOpenArtist = styleActions.onOpenArtist,
            onOpenAlbum = styleActions.onOpenAlbum,
            onOpenRoute = styleActions.onOpenRoute,
            onOpenSheet = styleActions.onOpenSheet,
        )
    }

    // keyed on where the sheet is headed, not on it sitting at the top, becuase a height change under the player shut the chevron's menu as it opened
    OnSheetHeadingDown(state) {
        studio.reset()

        showActionMenu = false
        menuReveal.floatValue = 0f
        showExpandMenu = false
        likeBurst.clear()
        showSleepTimer = false
        showSongDetails = false
        showStreamInfo = false
    }

    // a page open when the player closes stays open for next time, closing it as the sheet collapsed ran its shrink on top of the sheet's and made closing heavy
    LaunchedEffect(state.isDismissed) {
        if (state.isDismissed) transition.reset()
    }

    // keep sheet visibility as a state object so frame 1 of opening skips recomposing the player root
    val sheetShowingState = remember(state) { derivedStateOf { state.progress > 0f } }

    com.mochyy.mochymusic.ui.utils.HighRefreshWhile { sheetShowingState.value && transportStateHolder.value.isPlaying }

    // Settings > Customise > Gesture: a swipe down anywhere on the open player closes it (#121)
    val (swipeDownAnywhere) = rememberPreference(
        com.mochyy.mochymusic.constants.PlayerSwipeDownAnywhereKey,
        defaultValue = false,
    )
    val currentSwipeDownAnywhere by androidx.compose.runtime.rememberUpdatedState(swipeDownAnywhere)

    val rectSlots = remember { PlayerRectSlots() }
    val statusBarTopInset = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val density = LocalDensity.current

    // the bar at the top of the open player is bright while touched and faint when left alone, the sheet tells it about every touch
    val handleState = rememberPlayerHandleState()

    // distance from the top of the seek bar to the bottom of the screen, so the lyrics lsit ends at the bar and no line draws behind it
    var lyricsBottomInset by remember { mutableStateOf(120.dp) }

    // where the seek bar's top is on screen, held in a plain array because it's only read when a swipe begins
    val seekBarTop = remember { floatArrayOf(Float.NaN) }

    var lyricsImmersive by remember { mutableStateOf(false) }
    // the queue hides the controls the same way when scrolled, each page with its own flag so one never hides the other's controls
    var queueImmersive by remember { mutableStateOf(false) }
    // driven from a flow so opening lyrics or queue never reads page flags in the root player scope
    val controlsHiddenAnim = remember { androidx.compose.animation.core.Animatable(0f) }
    val controlsHiddenState = controlsHiddenAnim.asState()
    LaunchedEffect(transition) {
        snapshotFlow {
            val page = transition.page
            (lyricsImmersive && page == PlayerPage.LYRICS) || (queueImmersive && page == PlayerPage.QUEUE)
        }.collect { hide ->
            controlsHiddenAnim.animateTo(if (hide) 1f else 0f, com.mochyy.mochymusic.ui.utils.MochyMotion.Morph)
        }
    }

    // hold page transition states as state objects so lyrics and queue slides never recompose player sheet
    val lyricsProgressState = remember { derivedStateOf { transition.headerProgress.coerceIn(0f, 1f) } }

    fun flyingChevronCenter(): Offset? {
        val from = rectSlots.chevronButton ?: return null
        val to = rectSlots.lyricsChevron ?: return null
        val k = 1f - lyricsProgressState.value
        return Offset(to.center.x + (from.center.x - to.center.x) * k, to.center.y + (from.center.y - to.center.y) * k)
    }

    fun androidx.compose.ui.graphics.GraphicsLayerScope.openOutFromChevron(pageProgress: Float, below: Float) {
        val out = pageButtonsOut(pageProgress)
        val from = rectSlots.chevronButton
        val to = rectSlots.lyricsChevron
        val k = 1f - lyricsProgressState.value
        val flightX = if (from != null && to != null) (from.center.x - to.center.x) * k else 0f
        val flightY = if (from != null && to != null) (from.center.y - to.center.y) * k else 0f
        translationX = flightX * (1f - out)
        translationY = (flightY - below) * (1f - out)
        val scale = 0.7f + 0.3f * out
        scaleX = scale
        scaleY = scale
        alpha = (out * 4f).coerceIn(0f, 1f)
        // faded draw by draw, a buffer for each little button costs more than it shows
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }

    fun likeMovesToLyrics(): Boolean =
        menuLayout.side == com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.LIKE &&
            transition.isCardMorph(PlayerPage.LYRICS)

    val lyricsPageProgressState = remember { derivedStateOf { transition.lyricsProgress.coerceIn(0f, 1f) } }
    val queuePageProgressState = remember { derivedStateOf { transition.queueProgress.coerceIn(0f, 1f) } }
    val turntablePageProgressState = remember { derivedStateOf { maxOf(lyricsPageProgressState.value, queuePageProgressState.value) } }
    val lyricsPageMountedState = remember {
        derivedStateOf { lyricsPageProgressState.value > 0.001f || transition.preparing == PlayerPage.LYRICS }
    }
    val queuePageMountedState = remember {
        derivedStateOf { queuePageProgressState.value > 0.001f || transition.preparing == PlayerPage.QUEUE }
    }

    val lyricsMountedState = remember { derivedStateOf { lyricsProgressState.value > 0.001f } }

    val lyricsMorphingState = remember {
        derivedStateOf {
            val lp = lyricsProgressState.value
            (lp > 0.001f && lp < 0.999f) || transition.preparing == PlayerPage.LYRICS
        }
    }
    val deckMountedState = remember {
        derivedStateOf { controlsHiddenState.value < 0.99f || transition.preparingClose || transition.page == PlayerPage.NONE }
    }
    androidx.compose.runtime.SideEffect {
        transition.closeNeedsPreparing = { (showDeck || showVolumeBar) && controlsHiddenState.value >= 0.99f }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenWidth = maxWidth
        val screenHeight = maxHeight
        val studioStatusTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
        androidx.compose.runtime.SideEffect {
            studioParts.width = with(density) { screenWidth.toPx() }
            studioParts.height = with(density) { screenHeight.toPx() }
            studioParts.statusTop = with(density) { studioStatusTop.toPx() }
            studioParts.density = density
            studioParts.fullCover = (if (landscapeFlagship) sidewaysCoverStyle else shownCoverStyle) == PlayerCoverStyle.EDGE_TO_EDGE
            studioParts.barStyle = barStyle
            // set for every style, so the full cover beside another one in the editor shows its pull too
            val heightPx = studioParts.height
            coverDrop.setLimits(studioParts.width) { com.mochyy.mochymusic.ui.player.customize.coverRegion(heightPx, layoutTweaks.controlsOffset()) }
        }
        val progressProvider = remember(state) { { state.progress.coerceIn(0f, 1f) } }
        // a module can ask for the mini player to turn into its player piece by piece
        val moduleMorphs = playerStyle == PlayerStyle.MODULE && com.mochyy.mochymusic.modules.skin.ActiveSkin.style?.player?.morphs == true
        val miniMorph = remember(moduleMorphs, progressProvider) {
            if (moduleMorphs) com.mochyy.mochymusic.ui.player.styles.PlayerMorph(progressProvider) else null
        }
        // the flagship's play and skips travel out of the mini player; on its side it lays itself out too late for them to have somewhere to go
        val buttonFlight = remember(isFlagship, landscapeFlagship, progressProvider) {
            if (isFlagship && !landscapeFlagship) TransportFlight(progressProvider) else null
        }
        val horizontalOffsetProvider = remember(state) { { state.horizontalOffset } }

        // vertical swipes on the expanded player come here before the sheet, up around the controls pulls the card's page, down from the seek bar pushes it back, and only the top strip or flat cover closes the player
        val screenHeightPx = with(density) { screenHeight.toPx() }
        val currentPlayerStyle by androidx.compose.runtime.rememberUpdatedState(playerStyle)
        val currentLandscapeFlagship by androidx.compose.runtime.rememberUpdatedState(landscapeFlagship)
        val currentCardShown by androidx.compose.runtime.rememberUpdatedState(showDeck)
        val currentCoverStyle by androidx.compose.runtime.rememberUpdatedState(shownCoverStyle)
        val closeStripBottom = with(density) { (statusBarTopInset + PlayerCloseStrip).toPx() }
        val currentCloseStripBottom by androidx.compose.runtime.rememberUpdatedState(closeStripBottom)
        val swipe = remember(transition, deck, morph, screenHeightPx, density) {
            val commitPx = with(density) { PageSwipeCommit.toPx() }
            val flingPx = with(density) { PageSwipeFling.toPx() }
            val bottomBarGuardPx = with(density) { 12.dp.toPx() }
            object : ExpandedSwipe {
                // summed per gesture because one move is too small to tell a vertical swipe from a horizontal one
                private var sumStart = Offset.Unspecified
                private var sum = Offset.Zero
                private var mode = PlayerSwipe.NONE
                private var travelled = 0f

                private fun distance() = (morph.cardRect?.top ?: (screenHeightPx * 0.85f)).coerceAtLeast(1f)

                /** The alternate styles and the editor draw and handle their own screen. */
                private fun owned() = currentPlayerStyle.flagshipFamily && !currentLandscapeFlagship && !studio.engaged

                /** [start] (root) is on or below the seek bar, with the controls actually showing. */
                private fun inControlStrip(start: Offset): Boolean {
                    val top = seekBarTop[0]
                    return !top.isNaN() && controlsHiddenState.value < 0.5f && start.y >= top
                }

                // true when the start is around the controls, from the title row down to the card, never on the cover itself
                private fun aroundControls(start: Offset): Boolean {
                    if (controlsHiddenState.value >= 0.5f) return false
                    val controlsTop = rects.controls?.top ?: return false
                    val coverBottom = if (currentCoverStyle == PlayerCoverStyle.EDGE_TO_EDGE) null else rects.cover?.bottom
                    return start.y >= minOf(controlsTop, coverBottom ?: controlsTop)
                }

                override fun onStart(start: Offset, drag: Offset): Boolean {
                    if (!owned()) return false
                    if (start != sumStart) {
                        sumStart = start
                        sum = Offset.Zero
                    }
                    sum += drag
                    if (abs(sum.y) <= abs(sum.x)) return false

                    val up = sum.y < 0f
                    mode = when {
                        transition.page == PlayerPage.NONE ->
                            if (
                                up && aroundControls(start) &&
                                transition.beginDrag(if (currentCardShown) deck.focusedPage else PlayerPage.LYRICS)
                            ) {
                                PlayerSwipe.PULL
                            } else {
                                PlayerSwipe.NONE
                            }
                        inControlStrip(start) -> when {
                            up -> PlayerSwipe.OPEN_OTHER
                            transition.beginCloseDrag() -> PlayerSwipe.PUSH
                            else -> PlayerSwipe.BACK
                        }
                        else -> PlayerSwipe.NONE
                    }
                    if (mode == PlayerSwipe.NONE) return false
                    // What was summed before this move; the move itself arrives through onDrag.
                    travelled = sum.y - drag.y
                    return true
                }

                override fun onDrag(dy: Float) {
                    when (mode) {
                        PlayerSwipe.PULL, PlayerSwipe.PUSH -> transition.dragBy(-dy / distance())
                        else -> travelled += dy
                    }
                }

                override fun onEnd(velocityY: Float) {
                    val finished = mode
                    mode = PlayerSwipe.NONE
                    sumStart = Offset.Unspecified
                    sum = Offset.Zero
                    when (finished) {
                        PlayerSwipe.PULL, PlayerSwipe.PUSH -> transition.release(-velocityY / distance())
                        // 0 is a cancelled gesture: nothing to commit.
                        PlayerSwipe.OPEN_OTHER ->
                            if (velocityY != 0f && (travelled < -commitPx || velocityY < -flingPx)) {
                                transition.open(
                                    if (transition.page == PlayerPage.LYRICS) PlayerPage.QUEUE else PlayerPage.LYRICS
                                )
                            }
                        PlayerSwipe.BACK ->
                            if (velocityY != 0f && (travelled > commitPx || velocityY > flingPx)) transition.back()
                        PlayerSwipe.NONE -> Unit
                    }
                }

                override fun canCollapseFrom(start: Offset): Boolean {
                    // Never collapse the player from a touch starting on the bottom lyrics/queue pill or bottom card deck (protects taps on sensitive/high-DPI touchscreens)
                    if (rects.bottomBar?.inflate(bottomBarGuardPx)?.contains(start) == true) return false
                    if (!owned()) return true
                    val pageOpen = transition.page != PlayerPage.NONE
                    // down to the cover's top when there's room above it, with a page open the cover is the header thumbnail inside the strip anyway
                    val coverTop = if (pageOpen) null else rects.cover?.top
                    val stripBottom = maxOf(currentCloseStripBottom, coverTop ?: 0f)
                    if (start.y < stripBottom) return true
                    if (pageOpen) return false
                    // chosen in settings gesture, the whole player closes like before the top only close, swipes up still open the card's page
                    if (currentSwipeDownAnywhere) return true
                    // the squared cover is a card you can pull down too, sideways on it still swipes songs
                    if (currentCoverStyle == PlayerCoverStyle.SQUARED) return rects.cover?.contains(start) == true
                    if (currentCoverStyle != PlayerCoverStyle.EDGE_TO_EDGE) return false
                    // the edge-to-edge cover is the player's top: all of it, down to the title
                    val controlsTop = rects.controls?.top ?: return false
                    return start.y < controlsTop
                }
            }
        }

        // a sideways swipe on the mini player slides the row of songs with it, the same as a swipe on the open player's cover
        val songCarousel = LocalSongCarousel.current
        val miniSwipe = remember(songCarousel, density) {
            val flingPx = with(density) { MiniSwipeFling.toPx() }
            songCarousel?.let { row ->
                object : com.mochyy.mochymusic.ui.component.CollapsedSwipe {
                    private var hasPrevious = false
                    private var hasNext = false

                    override fun onStart() {
                        hasPrevious = playerConnection.player.hasPreviousMediaItem()
                        hasNext = playerConnection.player.hasNextMediaItem()
                        row.startDrag()
                    }

                    override fun onDrag(travelledPx: Float, widthPx: Float) =
                        row.dragTo(travelledPx, widthPx, hasPrevious, hasNext)

                    override fun onEnd(travelledPx: Float, velocityPx: Float, widthPx: Float, cancelled: Boolean) {
                        if (cancelled) row.cancelDrag()
                        else row.release(travelledPx, velocityPx, widthPx, flingPx, playerConnection.player)
                    }
                }
            }
        }

        // what the round buttons do, the side button by the chevron and the chevron's menu, each set to one of these in the editor
        val menuExtras = com.mochyy.mochymusic.ui.player.studio.rememberPlayerMenuExtras(
            playerConnection = playerConnection,
            openLyrics = { if (transition.page != PlayerPage.LYRICS) transition.open(PlayerPage.LYRICS) },
        )
        fun menuActionActive(action: com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction): Boolean = when (action) {
            com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.LIKE -> trackInfoState.value.liked
            com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.SLEEP_TIMER -> playerConnection.service.sleepTimer.isActive
            com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.SEE_VIDEO -> seeVideo
            com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.REPEAT -> transportStateHolder.value.repeatMode != Player.REPEAT_MODE_OFF
            com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.SHUFFLE -> transportStateHolder.value.shuffleModeEnabled
            com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.ROTATE -> styleTurned
            else -> menuExtras.isActive(action)
        }
        val playerHaptics = com.mochyy.mochymusic.ui.component.LocalMochyHaptics.current
        val onMenuAction: (com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction) -> Unit = { action ->
            when (action) {
                com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.LIKE -> {
                    val liked = trackInfoState.value.liked
                    playerHaptics.play(if (liked) com.mochyy.mochymusic.ui.component.HapticCue.UNLIKE else com.mochyy.mochymusic.ui.component.HapticCue.LIKE)
                    likeBurst.likeFromButton(LikeSlot.PLAYER, liked, playerConnection::toggleLike)
                }
                com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.OTHER_MENU -> {
                    menuFromLyrics = showLyricsState.value
                    showActionMenu = true
                }
                com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.SLEEP_TIMER -> showSleepTimer = true
                com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.SEE_VIDEO -> {
                    val next = !seeVideo
                    playerHaptics.play(if (next) com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_ON else com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_OFF)
                    seeVideo = next
                    if (com.mochyy.mochymusic.link.phone.PhoneLinkHost.instantiated.value ||
                        com.mochyy.mochymusic.link.phone.PhoneLinkHost.hasPairedDevices(playerConnection.service)
                    ) {
                        val remote = devicesLink.remote
                        if (remote.target.value != null) remote.setVideo(next)
                    }
                }
                com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.REPEAT -> {
                    playerHaptics.play(if (transportStateHolder.value.repeatMode == Player.REPEAT_MODE_ONE) com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_OFF else com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_ON)
                    playerConnection.toggleRepeat()
                }
                com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.SHUFFLE -> {
                    playerHaptics.play(if (transportStateHolder.value.shuffleModeEnabled) com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_OFF else com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_ON)
                    playerConnection.toggleShuffle()
                }
                com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.LYRICS -> transition.open(PlayerPage.LYRICS)
                com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.QUEUE -> transition.open(PlayerPage.QUEUE)
                com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.SPEED -> showPlaybackSpeed = true
                com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.EQUALIZER -> openEqualizer()
                com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.OUTPUT -> showDeviceOutput = true
                com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.FULL_VIDEO -> enterVideoMode()
                com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.ROTATE -> styleTurn.toggle()
                else -> menuExtras.run(action)
            }
        }

        Spacer(
            modifier = Modifier
                .fillMaxSize()
                // behind the player while it's shrunk into a card or a box, skipping draw when idle
                .drawBehind {
                    val alpha = if (studio.engaged) 1f else menuReveal.floatValue
                    if (alpha > 0.001f) drawRect(Color.Black, alpha = alpha)
                }
        )

        BottomSheet(
            state = state,

            modifier = modifier
                .graphicsLayer {

                    val r = menuReveal.floatValue
                    if (r > 0.001f) {
                        val scale = 1f - 0.08f * r
                        scaleX = scale
                        scaleY = scale
                        menuRevealShape.radius = 28.dp * r
                        shape = menuRevealShape
                        clip = true
                    }
                }
                .then(Modifier.studioSheetLayer(studio))
                .then(Modifier.studioCaptureSource(studioCapture)),
            // holding anywhere on the open flagship opens the studio, only attached while open or its full screen handler took every touch meant for the app under the mini player
            expandedModifier = Modifier.holdAnywhere(
                enabled = {
                    state.isExpanded && currentPlayerStyle.flagshipFamily && !studio.engaged &&
                        transition.page == PlayerPage.NONE && !showExpandMenu && !showActionMenu
                },
                onHold = holdToStudio,
            ),

            isExpandable = !studioEngaged,
            isPillTransition = true,
            expandedSwipe = swipe,
            collapsedSwipe = miniSwipe,
            // the full video mode closes, opens its pane and scrolls by itself; the sheet read its swipes upright and fought its lists for them
            dragsWhenOpen = { currentPlayerStyle != PlayerStyle.VIDEO },
            onTouchActivity = handleState::onTouchActivity,
            pureBlack = pureBlack,
            sharedContent = {
                // read track and transport inside this leaf scope so song changes only update morphing cover
                val trackInfo = trackInfoState.value
                val transport = transportStateHolder.value
                androidx.compose.runtime.CompositionLocalProvider(
                    com.mochyy.mochymusic.ui.player.styles.LocalPlayerMorph provides miniMorph,
                    com.mochyy.mochymusic.ui.player.styles.LocalMiniActions provides miniActions,
                ) {
                MorphingCover(
                    progressProvider = progressProvider,
                    horizontalOffsetProvider = horizontalOffsetProvider,
                    trackInfo = trackInfo,
                    isPlaying = transport.isPlaying,
                    playbackState = transport.playbackState,
                    maxWidth = screenWidth,
                    maxHeight = screenHeight,
                    collapsedBound = state.collapsedBound,
                    pureBlack = pureBlack,
                    glassState = morphingGlassState,
                    lyricsProgressProvider = { lyricsProgressState.value },
                    forceVideoBackground = seeVideo,
                    modifier = Modifier.fillMaxSize(),
                    coverStyle = shownCoverStyle,
                    backgroundStyle = backgroundStyle,
                    editMode = studioEngaged,
                    glassActiveInEdit = { studio.stage >= StudioStage.EDIT && studio.selector.value < 0.01f },
                    alternateStyle = !playerStyle.flagshipFamily || landscapeFlagship,
                    moduleCover = playerStyle == PlayerStyle.MODULE && !landscapeFlagship,
                    morph = miniMorph,
                    buttonFlight = buttonFlight,
                    miniVideo = playerStyle == PlayerStyle.VIDEO,
                    coverOffsetProvider = layoutTweaks::controlsOffset,
                    onLongPressCover = holdToStudio,
                    studioArtModifier = if (playerStyle.flagshipFamily) {
                        Modifier
                            .then(Modifier.studioAnchor(studioAnchors) { it.cover })
                            .then(Modifier.studioCoverLayer(studioParts))
                    } else Modifier,
                    onDoubleTapCover = { position ->
                        if (!studioEngaged) {
                            likeBurst.likeFromDoubleTap(position, trackInfoState.value.liked, playerConnection::toggleLike)
                        }
                    },
                    onTapCover = if (playerStyle.flagshipFamily && !isTurntable && !landscapeFlagship) {
                        { if (!studioEngaged) showSongDetails = true }
                    } else null,
                    onArtBoundsChanged = { rects.cover = it },
                    onVideoShowingChange = { videoShowing = it },
                    ambient = if (isFlagship || backgroundStyle == PlayerBackgroundStyle.AMBIENT) ambient else null,
                    frostedCover = isFlagship,
                    coverStage = coverStage,
                    adaptiveCover = adaptiveCover,
                    coverDrop = coverDrop,
                    isDismissedProvider = remember(state) { { state.isDismissed } },
                )
                }
            },
            onDismiss = {
                playerConnection.service.clearAutomix()
                playerConnection.player.stop()
                playerConnection.player.clearMediaItems()
            },
            collapsedContent = {},
            // module players ride up immediately while flagship keeps its exact 0.25 to 0.85 reveal curve
            contentRevealFrom = if (playerStyle == PlayerStyle.MODULE) 0f else 0.25f,
            contentRevealOver = if (miniMorph != null) com.mochyy.mochymusic.ui.player.styles.PlayerMorph.MorphFrom else if (playerStyle == PlayerStyle.MODULE) 0.05f else 0.60f,
            contentFadesInPieces = playerStyle.flagshipFamily && !landscapeFlagship,
            travellingContent = if (buttonFlight == null) null else {
                { FlyingTransport(buttonFlight, shown = { 1f - controlsHiddenState.value }) }
            },
        ) {

            // alternate styles replace the player outright, so none of the default blur, morphing cover or controls runs while one is active
            if (!playerStyle.flagshipFamily) {
                // alternate styles draw full screen and swallowed the player's gestures, so every style gets them here, but only on the open player and through the open spring's last stretch
                val styleOpen by remember(state) {
                    derivedStateOf { state.isExpanded || (state.isExpandedOrExpanding && state.progress > 0.9f) }
                }
                val styleThreshold = if (miniMorph != null) com.mochyy.mochymusic.ui.player.styles.PlayerMorph.MorphFrom / 2f else if (playerStyle == PlayerStyle.MODULE) 0.01f else StyleHiddenBelow
                val stylePlaced = remember(state, styleThreshold) { derivedStateOf { state.progress > styleThreshold } }
                // what the style's own gestures ask when a touch lands, so a close beginning recomposes none of it
                val styleInteractive = remember(state) { { styleOpen } }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (miniMorph != null) Modifier.onPlaced { miniMorph.root = it } else Modifier)
                        // derived boolean avoids running placement on every frame of the sheet spring
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                if (stylePlaced.value) placeable.place(0, 0)
                            }
                        }
                        // the full video mode is turned sideways with its own pull to close, so a sideways swipe on it mustn't close the player and the bedside closes itself
                        .pointerInput(styleOpen, playerStyle) {
                            if (!styleOpen || playerStyle == PlayerStyle.VIDEO || playerStyle.isBedside) return@pointerInput
                            val closePx = 8.dp.toPx()
                            var pulled = 0f
                            var closing = false
                            detectVerticalDragGestures(
                                onDragStart = {
                                    pulled = 0f
                                    closing = false
                                },
                                onVerticalDrag = { _, amount ->
                                    // a swipe down anywhere on a style closes the player like the flagship, summed because a fast screen splits a steady swipe into moves too small to pass the bar
                                    pulled += amount
                                    if (!closing && (amount > 6f || pulled > closePx)) {
                                        closing = true
                                        state.collapseSoft()
                                    }
                                },
                            )
                        }
                        .pointerInput(styleOpen) {
                            if (!styleOpen) return@pointerInput
                            detectTapGestures(
                                onLongPress = { holdToStudio() },
                            )
                        },
                ) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.mochyy.mochymusic.ui.player.styles.LocalStyleInteractive provides styleInteractive,
                        com.mochyy.mochymusic.ui.player.styles.LocalStyleCovered provides styleCoveredNow,
                        com.mochyy.mochymusic.ui.player.styles.LocalModuleEditor provides moduleEditor,
                        com.mochyy.mochymusic.ui.player.styles.LocalPlayerMorph provides miniMorph,
                        com.mochyy.mochymusic.ui.player.styles.LocalPlayerPages provides stylePages.takeIf { com.mochyy.mochymusic.modules.skin.ActiveSkin.style?.player?.coverToPages == true },
                    ) {
                        com.mochyy.mochymusic.ui.player.styles.AlternatePlayerStyle(
                            style = playerStyle,
                            actions = styleActions,
                            // under a lyrics page that fills the screen it needn't be drawn
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = if (styleCovered || styleQueueCovered) 0f else 1f },
                        )
                    }
                }
                // closed with the player, so it isn't still up the next time it opens
                LaunchedEffect(styleOpen) {
                    if (!styleOpen) {
                        styleLyricsOpen = false
                        styleQueueOpen = false
                    }
                }
                androidx.compose.runtime.DisposableEffect(state, styleLyricsOpen, styleQueueOpen) {
                    state.backInterceptor = {
                        when {
                            styleLyricsOpen -> { styleLyricsOpen = false; true }
                            styleQueueOpen -> { styleQueueOpen = false; true }
                            else -> false
                        }
                    }
                    onDispose { state.backInterceptor = null }
                }
                // a module player can bring its own lyrics and queue pages; every other style gets mochy's
                com.mochyy.mochymusic.ui.player.styles.StyleOrModuleLyricsPage(
                    open = styleLyricsOpen && styleOpen,
                    onClose = { styleLyricsOpen = false },
                    screenHeight = screenHeight,
                    playerStyle = playerStyle,
                    actions = styleActions,
                    onCoveredChange = { styleCovered = it },
                    onSwitchSource = { showLyricsSource = true },
                    pages = stylePages,
                )
                com.mochyy.mochymusic.ui.player.styles.StyleOrModuleQueuePage(
                    open = styleQueueOpen && styleOpen,
                    onClose = { styleQueueOpen = false },
                    playerStyle = playerStyle,
                    actions = styleActions,
                    onCoveredChange = { styleQueueCovered = it },
                    pages = stylePages,
                )
                com.mochyy.mochymusic.ui.player.styles.ModuleSheetHost(styleActions, playerOpen = styleInteractive)
                // the ipod, the full video mode and the bedside each have their own close, a bar over them would just be in the way; a module player can take it away too
                if (!onTv && playerStyle != PlayerStyle.IPOD && playerStyle != PlayerStyle.VIDEO && !playerStyle.isBedside &&
                    !com.mochyy.mochymusic.ui.player.styles.moduleHidesHandle(playerStyle)
                ) PlayerHandle(
                    state = handleState,
                    sheet = state,
                    statusBarTop = statusBarTopInset,
                    enabled = { !studio.engaged },
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                return@BottomSheet
            }

            if (landscapeFlagship) {
                val landscapeOpen by remember(state) {
                    derivedStateOf { state.isExpanded || (state.isExpandedOrExpanding && state.progress > 0.9f) }
                }
                val landscapeInteractive = remember(state) { { landscapeOpen } }
                // root reference for the player studio so edit tiles and camera moves work in landscape too
                Spacer(
                    modifier = Modifier
                        .matchParentSize()
                        .onGloballyPositioned { studioAnchors.root = it },
                )
                FlagshipLandscape(
                    pages = transition,
                    turntable = isTurntable,
                    coverStyle = sidewaysCoverStyle,
                    backgroundStyle = backgroundStyle,
                    ambient = if (isFlagship || backgroundStyle == PlayerBackgroundStyle.AMBIENT) ambient else null,
                    pureBlack = pureBlack,
                    editMode = studioEngaged,
                    sheetShowing = sheetShowingState.value,
                    interactive = remember(state) { { landscapeOpen && !studio.engaged } },
                    expanded = remember(state) { { state.isExpanded } },
                    likeBurst = likeBurst,
                    onChevron = { showExpandMenu = !showExpandMenu },
                    onChevronPlaced = { rectSlots.chevronButton = it },
                    onSongInfo = { if (!studioEngaged) showSongDetails = true },
                    onSwitchLyricsSource = { showLyricsSource = true },
                    onDoubleTapCover = { position ->
                        if (!studioEngaged) {
                            likeBurst.likeFromDoubleTap(position, trackInfoState.value.liked, playerConnection::toggleLike)
                        }
                    },
                    studioParts = if (playerStyle.hasFullEditor) studioParts else null,
                    studioAnchors = if (playerStyle.hasFullEditor) studioAnchors else null,
                    studioPieces = if (playerStyle.hasFullEditor) studioPieces else null,
                    transport = { transportModifier ->
                        if (isFlagship) {
                            FlagshipTransportRow(
                                layout = transportLayout,
                                queueOpen = showQueueState.value,
                                onQueue = { if (showQueueState.value) transition.close() else transition.open(PlayerPage.QUEUE) },
                                modifier = transportModifier,
                            )
                        } else {
                            PlayerTransportRow(modifier = transportModifier, flagshipGlyph = isTurntable)
                        }
                    },
                    compactTransport = { transportModifier ->
                        if (isFlagship) {
                            FlagshipTransportRow(
                                layout = transportLayout,
                                queueOpen = showQueueState.value,
                                onQueue = { if (showQueueState.value) transition.close() else transition.open(PlayerPage.QUEUE) },
                                compact = true,
                                modifier = transportModifier,
                            )
                        } else {
                            PlayerTransportRow(modifier = transportModifier, flagshipGlyph = isTurntable)
                        }
                    },
                    bottomFlush = showDeck,
                    bottom = { barModifier ->
                        when {
                            showVolumeBar -> FlagshipBottomBar(
                                progressProvider = progressProvider,
                                isActive = ::menuActionActive,
                                onAction = onMenuAction,
                                pages = transition,
                                modifier = barModifier
                                    .studioAnchor(studioAnchors) { it.volumeBar }
                                    .studioBarLayer(studioParts) { it.volumeBar }
                                    .studioPiece(studioPieces, com.mochyy.mochymusic.ui.player.studio.StudioPieces.VOLUME_BAR),
                            )
                            showDeck -> PlayerBottomCardStack(
                                progressProvider = progressProvider,
                                deck = deck,
                                transition = transition,
                                morph = morph,
                                onOpen = { transition.open(it) },
                                onLongPress = holdToStudio,
                                look = cardLook,
                                modifier = barModifier
                                    .padding(horizontal = 18.dp)
                                    .studioAnchor(studioAnchors) { it.card }
                                    .studioBarLayer(studioParts) { it.card }
                                    .studioPiece(studioPieces, com.mochyy.mochymusic.ui.player.studio.StudioPieces.CARD_STACK),
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        // derived boolean avoids running placement on every frame of the sheet spring
                        .run {
                            val landscapePlaced = remember(state) { derivedStateOf { state.progress > StyleHiddenBelow } }
                            layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                layout(placeable.width, placeable.height) {
                                    if (landscapePlaced.value) placeable.place(0, 0)
                                }
                            }
                        },
                )
                if (playerStyle.hasFullEditor) EditTiles(studioParts)
                com.mochyy.mochymusic.ui.player.styles.ModuleSheetHost(styleActions, playerOpen = landscapeInteractive)
                // a tv closes its player with the back button, it has no handle to drag
                if (!onTv) PlayerHandle(
                    state = handleState,
                    sheet = state,
                    statusBarTop = 0.dp,
                    enabled = { !studio.engaged },
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                return@BottomSheet
            }

            // what the studio measures the flagship's parts against, the sheet itself, so it shrinking into a selector card doesn't move them
            Spacer(
                modifier = Modifier
                    .matchParentSize()
                    .onGloballyPositioned { studioAnchors.root = it },
            )

            if (isFlagship && shownCoverStyle == PlayerCoverStyle.EDGE_TO_EDGE) {
                // a page takes them away, and a square card has none of them
                val coverEdges = remember(coverStage, songCarousel) {
                    { (1f - lyricsProgressState.value) * coverStage.edges(coverStage.fullness(songCarousel)) }
                }
                val coverFoot = remember(coverStage, songCarousel) {
                    { (1f - lyricsProgressState.value) * coverStage.foot(coverStage.fullness(songCarousel)) }
                }
                val topFrostShown = animateFloatAsState(if (coverDrop.covered) 0f else 1f, tween(450), label = "topFrost")
                CoverTopFrost(
                    glassState = morphingGlassState,
                    progressProvider = progressProvider,
                    dropProvider = coverDrop::now,
                    fadeProvider = { coverEdges() * topFrostShown.value },
                )
                CoverFrost(
                    glassState = morphingGlassState,
                    progressProvider = progressProvider,
                    maxHeight = screenHeight,
                    fadeProvider = coverFoot,
                    offsetProvider = layoutTweaks::controlsOffset,
                )
                ControlsShade(
                    progressProvider = progressProvider,
                    maxHeight = screenHeight,
                    fadeProvider = coverEdges,
                    offsetProvider = layoutTweaks::controlsOffset,
                )
            }

            if (pillMorph) FlagshipPillMorphSurface(transition = transition, morph = morph)
            else ExpandingCardSurface(transition = transition, morph = morph, look = cardLook)

            com.mochyy.mochymusic.ui.utils.OwnScope {
            if (lyricsPageMountedState.value && sheetShowingState.value) {
                LyricsScreen(
                    onClose = { transition.close() },
                    screenHeight = screenHeight,

                    contentBottomInset = lyricsBottomInset,
                    onImmersiveChange = { lyricsImmersive = it },
                    isSheetDraggingProvider = remember(state) { { !state.isExpanded && !state.isCollapsed && !state.isDismissed } },
                    isMorphing = lyricsMorphingState.value,
                    enterProgressProvider = { transition.cardMorphProgress(PlayerPage.LYRICS) },
                    morph = morph,
                    onSwitchSource = { showLyricsSource = true },
                    onCoverBackdrop = backgroundStyle.takesSoftLight,
                    modifier = Modifier
                        .fillMaxSize()
                        .pageTransitionLayer(PlayerPage.LYRICS, transition, morph, pageLook, modulateAlpha = true) { lyricsPageProgressState.value },
                )
            }
            }

            com.mochyy.mochymusic.ui.utils.OwnScope {
            if (queuePageMountedState.value && sheetShowingState.value) {
                QueueScreen(
                    onClose = { transition.close() },
                    contentBottomInset = lyricsBottomInset,
                    controlsClearance = QueueButtonColumnHeight + 12.dp - SeekBarLift,
                    likeBurst = likeBurst,
                    onImmersiveChange = { queueImmersive = it },
                    enterProgressProvider = { transition.cardMorphProgress(PlayerPage.QUEUE) },
                    morph = morph,
                    modifier = Modifier
                        .fillMaxSize()
                        .pageTransitionLayer(PlayerPage.QUEUE, transition, morph, pageLook) { queuePageProgressState.value },
                )
            }
            }

            // isolate morphing header title reads so song changes only recompose the header text
            com.mochyy.mochymusic.ui.utils.OwnScope {
                MorphingSongInfo(
                    trackInfo = trackInfoState.value,
                    lyricsProgressProvider = { lyricsProgressState.value },
                    sourceRectProvider = { rectSlots.songInfo },
                    sheetProgressProvider = progressProvider,

                    targetY = statusBarTopInset + 38.dp,
                    screenWidth = screenWidth,
                    handOff = !isTurntable,
                    endRoom = { queuePageProgressState.value },
                )
            }
            com.mochyy.mochymusic.ui.utils.OwnScope {
            val upgrade = playerConnection.qualityUpgrade.collectAsState().value
            LikedLabel(
                likeCount = likeBurst.likeCount,
                mixing = playerConnection.isCrossmixing.collectAsState().value,
                upgradeNote = upgrade?.let { stringResource(R.string.aq_upgrading_note, it.fromCodec, it.toCodec, it.providerName) },
                sourceRectProvider = { rectSlots.songInfo },
                headerTitleX = LyricsHeaderArtX + LyricsHeaderArtSize + 18.dp,
                headerTitleY = statusBarTopInset + 38.dp,
                lyricsProgressProvider = { lyricsProgressState.value },
                sheetProgressProvider = progressProvider,
            )
            }

            com.mochyy.mochymusic.ui.utils.OwnScope {
            if ((showDeck || (barLiftedState.value && showPlayerBottomCard)) && deckMountedState.value) {
                PlayerBottomCardStack(
                    progressProvider = progressProvider,
                    deck = deck,
                    transition = transition,
                    morph = morph,
                    onOpen = { transition.open(it) },
                    onLongPress = holdToStudio,
                    // in the bar's editor the card comes up whole, its body closed off at the bottom
                    closedProvider = { if (studioPieces.liftedPart == LiftedPart.BAR) studio.bar.value else 0f },
                    growthProvider = layoutTweaks::cardGrowth,
                    look = cardLook,

                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 26.dp)
                        .onGloballyPositioned { if (state.isExpanded) rects.bottomBar = it.boundsInRoot() }
                        .then(Modifier.studioAnchor(studioAnchors) { it.card })
                        .then(Modifier.studioBarLayer(studioParts) { it.card })
                        .then(Modifier.studioPiece(studioPieces, StudioPieces.CARD_STACK))

                        .graphicsLayer {
                            val hidden = controlsHiddenState.value
                            alpha = 1f - hidden
                            translationY = hidden * size.height * 0.75f
                            letTouchesThroughWhenHidden()
                        }
                )
            }
            }

            com.mochyy.mochymusic.ui.utils.OwnScope {
            if ((showVolumeBar || barLiftedState.value) && deckMountedState.value) {
                val volumeBarModifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 600.dp)
                    .padding(bottom = flagshipBarFootprint() - FlagshipBarHeight)
                    .padding(horizontal = 26.dp)
                    .onGloballyPositioned { if (state.isExpanded) rects.bottomBar = it.boundsInRoot() }
                    .studioAnchor(studioAnchors) { it.volumeBar }
                    .studioBarLayer(studioParts) { it.volumeBar }
                    .studioPiece(studioPieces, StudioPieces.VOLUME_BAR)
                    .graphicsLayer {
                        val hidden = controlsHiddenState.value
                        alpha = 1f - hidden
                        translationY = hidden * size.height * 0.75f
                        letTouchesThroughWhenHidden()
                    }
                FlagshipBottomBar(
                    progressProvider = progressProvider,
                    isActive = ::menuActionActive,
                    onAction = onMenuAction,
                    // the page grows out of the button that was tapped, not out of a card that isn't there
                    onPageFrom = { morph.cardRect = it },
                    pages = transition,
                    modifier = volumeBarModifier,
                )
            }
            }

            // the transport row sits centred betwen the seek bar and the card, measured against where the bar is drawn and reading the nav bar only when there's no card, or it recomposed the whole player through the bar's hide animation
            val belowControls = when {
                showVolumeBar -> flagshipBarFootprint()
                showPlayerBottomCard -> PlayerDeckHeight
                else -> WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 8.dp
            }
            val transportGap = (screenHeight * 0.19f - 37.dp - belowControls + TransportGapAboveRow + controlsDrawShift) / 2f
            // What's left of the gap above once the bar's own lift and the draw shift are counted.
            val transportSpacer = (transportGap - SeekBarLift - controlsDrawShift).coerceAtLeast(0.dp)
            // the buttons sit halfway between the seek bar and the bottom part: once the spacer above runs out they'd sit low, so they're lifted by half the difference
            val gapAboveButtons = transportSpacer + SeekBarLift + controlsDrawShift
            val gapBelowButtons = transportGap.coerceAtLeast(0.dp)
            val buttonsLift = (gapAboveButtons - gapBelowButtons) / 2f
            // how far the editor's hold may move the controls, and pull the card taller
            androidx.compose.runtime.SideEffect {
                layoutTweaks.setLimits(
                    roomAboveBar = (gapAboveButtons + gapBelowButtons) / 2f,
                    screenHeightPx = with(density) { screenHeight.toPx() },
                    density = density,
                    controlsMovable = !isTurntable,
                    cardGrowable = showDeck && !isTurntable,
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .padding(bottom = belowControls + transportGap.coerceAtLeast(0.dp))
                    // where the editor's hold put them; only placed, so a drag never recomposes
                    .offset { androidx.compose.ui.unit.IntOffset(0, layoutTweaks.controlsOffset().roundToInt()) }
                    .graphicsLayer {
                        val hidden = controlsHiddenState.value
                        alpha = (1f - hidden) * (if (isTurntable) turntablePageProgressState.value else 1f)

                        translationY = hidden * size.height * 0.55f
                        // hidden over the lyrics or behind the turntable's controls they let touches through, a layer that ate every touch used to block the lyrics, record and swipes
                        letTouchesThroughWhenHidden()
                    }

                    .onGloballyPositioned { coords ->
                        if (coords.parentLayoutCoordinates == null) return@onGloballyPositioned

                        val bounds = coords.boundsInRoot()
                        rects.controls = androidx.compose.ui.geometry.Rect(
                            left = bounds.left,
                            top = bounds.top - with(density) { controlsDrawShift.toPx() },
                            right = bounds.right,
                            bottom = bounds.bottom,
                        )
                    }
            ) {
                Column(modifier = Modifier.offset(y = -controlsDrawShift)) {
                    Spacer(modifier = Modifier.height(20.dp))

                    Box(
                        modifier = Modifier
                            .studioAnchor(studioAnchors) { it.songInfo }
                            .studioMiddleLayer(studioParts) { it.songInfo }
                            .graphicsLayer {
                                alpha = if (lyricsProgressState.value >= 0.999f) 0f else 1f
                                letTouchesThroughWhenHidden()
                            }
                    ) {
                        // isolate side active state so liking or toggling shuffle only recomposes song info row
                        com.mochyy.mochymusic.ui.utils.OwnScope {
                        SongInfoRow(
                            onTitlePositioned = { if (state.isExpanded && !isTurntable) rectSlots.songInfo = it },
                            onChevronPositioned = { if (state.isExpanded && !isTurntable) rectSlots.chevronButton = it },
                            isExpandMenuOpen = { showExpandMenu },
                            hideChevron = { lyricsMountedState.value },
                            onToggleExpandMenu = { showExpandMenu = !showExpandMenu },
                            likeBurst = likeBurst,
                            sideAction = menuLayout.side,
                            sideActive = menuActionActive(menuLayout.side),
                            onSideAction = onMenuAction,
                            onSidePlaced = { if (!studio.editing) studioAnchors.capture(studioAnchors.sideButton, it) },
                            onChevronPlaced = { if (!studio.editing) studioAnchors.capture(studioAnchors.chevron, it) },
                            sideModifier = Modifier.studioPiece(studioPieces, com.mochyy.mochymusic.ui.player.studio.StudioPieces.SIDE),
                            chevronModifier = Modifier.studioPiece(studioPieces, com.mochyy.mochymusic.ui.player.studio.StudioPieces.CHEVRON),
                            onSongInfoClick = { if (!studioEngaged) showSongDetails = true },
                            onStreamInfoClick = { if (!studioEngaged) showStreamInfo = true },
                            infoAlpha = {
                                val lp = lyricsProgressState.value
                                when {
                                    lp <= 0f -> 1f
                                    rectSlots.songInfo != null -> 0f
                                    else -> 1f - lp
                                }
                            },
                            badgeTuck = { smoothstepF(lyricsProgressState.value / 0.5f) },
                            onSidePositioned = { if (state.isExpanded && lyricsProgressState.value <= 0f) rectSlots.sideButton = it },
                            sideLayer = {
                                val lp = lyricsProgressState.value
                                if (lp <= 0f) return@SongInfoRow
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                                if (likeMovesToLyrics()) {
                                    alpha = 0f
                                    return@SongInfoRow
                                }
                                val t = smoothstepF(lp / 0.5f)
                                val side = rectSlots.sideButton
                                val chevron = flyingChevronCenter()
                                if (side != null && chevron != null) {
                                    translationX = (chevron.x - side.center.x) * t
                                    translationY = (chevron.y - side.center.y) * t
                                }
                                val scale = 1f - 0.3f * t
                                scaleX = scale
                                scaleY = scale
                                alpha = 1f - t
                            },
                        )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    com.mochyy.mochymusic.ui.utils.OwnScope {
                    if (lyricsMountedState.value) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PlayerHorizontalPadding)
                                .bottomAnchoredSlot(
                                    height = { (75.dp + QueueButtonExtraHeight * queuePageProgressState.value) * lyricsProgressState.value },
                                    bottomGap = { 12.dp * lyricsProgressState.value },
                                ),
                            horizontalAlignment = Alignment.End,
                        ) {
                            PressScaleActionButton(
                                icon = R.drawable.expand_less,
                                tint = Color.White.copy(alpha = 0.90f),
                                containerColor = ButtonFill,
                                onClick = { showExpandMenu = !showExpandMenu },
                                hasShadow = false,
                                modifier = Modifier
                                    .zIndex(1f)
                                    .onGloballyPositioned { coords ->
                                        if (state.isExpanded) {
                                            rectSlots.lyricsChevron = coords.boundsInRoot()
                                        }
                                    }
                                    .graphicsLayer {
                                        val lp = lyricsProgressState.value
                                        val from = rectSlots.chevronButton
                                        val to = rectSlots.lyricsChevron
                                        if (from != null && to != null) {
                                            val k = 1f - lp
                                            translationX = (from.center.x - to.center.x) * k
                                            translationY = (from.center.y - to.center.y) * k
                                        } else {
                                            alpha = lp
                                            compositingStrategy = CompositingStrategy.ModulateAlpha
                                        }
                                        if (showExpandMenu) alpha = 0f
                                    }
                            )
                            Spacer(modifier = Modifier.height(7.dp))
                            Box {
                                if (lyricsPageMountedState.value) {
                                    val lyricsSideAction = menuLayout.side
                                    val lyricsSideActive = menuActionActive(lyricsSideAction)
                                    val lyricsSideIsLike = lyricsSideAction ==
                                        com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction.LIKE
                                    val liked = trackInfoState.value.liked
                                    PressScaleActionButton(
                                        icon = if (lyricsSideIsLike) {
                                            if (liked) R.drawable.ic_untitled_heart else R.drawable.ic_untitled_heart_unfill
                                        } else {
                                            lyricsSideAction.icon
                                        },
                                        tint = if (lyricsSideActive) Color.White else Color.White.copy(alpha = 0.85f),
                                        containerColor = if (lyricsSideActive) ButtonLit else ButtonFill,
                                        onClick = {
                                            if (lyricsSideIsLike) {
                                                val currentLiked = trackInfoState.value.liked
                                                playerHaptics.play(if (currentLiked) com.mochyy.mochymusic.ui.component.HapticCue.UNLIKE else com.mochyy.mochymusic.ui.component.HapticCue.LIKE)
                                                likeBurst.likeFromButton(LikeSlot.LYRICS, currentLiked, playerConnection::toggleLike)
                                            } else {
                                                onMenuAction(lyricsSideAction)
                                            }
                                        },
                                        hasShadow = false,
                                        modifier = Modifier
                                            .then(
                                                if (lyricsSideIsLike) Modifier.likeButtonTarget(likeBurst, LikeSlot.LYRICS)
                                                else Modifier,
                                            )
                                            .graphicsLayer {
                                                if (lyricsSideIsLike && likeMovesToLyrics()) {
                                                    val side = rectSlots.sideButton
                                                    val chevron = rectSlots.lyricsChevron
                                                    if (side != null && chevron != null) {
                                                        val k = 1f - lyricsProgressState.value
                                                        translationX = (side.center.x - chevron.center.x) * k
                                                        translationY = (side.center.y - (chevron.center.y + PageButtonStep.toPx())) * k
                                                    } else {
                                                        alpha = lyricsPageProgressState.value
                                                        compositingStrategy = CompositingStrategy.ModulateAlpha
                                                    }
                                                } else {
                                                    openOutFromChevron(lyricsPageProgressState.value, PageButtonStep.toPx())
                                                }
                                            },
                                    )
                                }
                                if (queuePageMountedState.value) {
                                    val shuffleOn = transportStateHolder.value.shuffleModeEnabled
                                    com.mochyy.mochymusic.ui.component.ShuffleHoldMenu(
                                    PressScaleActionButton(
                                        icon = R.drawable.shuffle,
                                        tint = if (shuffleOn) Color.White else Color.White.copy(alpha = 0.85f),
                                        containerColor = if (shuffleOn) ButtonLit else ButtonFill,
                                        onClick = {
                                            playerHaptics.play(if (shuffleOn) com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_OFF else com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_ON)
                                            playerConnection.toggleShuffle()
                                        },
                                        hasShadow = false,
                                        modifier = Modifier.graphicsLayer {
                                            openOutFromChevron(queuePageProgressState.value, PageButtonStep.toPx())
                                        },
                                    ) {
                                        PressScaleActionButton(
                                            icon = R.drawable.shuffle,
                                            tint = if (shuffleOn) Color.White else Color.White.copy(alpha = 0.85f),
                                            containerColor = if (shuffleOn) Color.White.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.15f),
                                            onClick = {
                                                playerHaptics.play(if (shuffleOn) com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_OFF else com.mochyy.mochymusic.ui.component.HapticCue.TOGGLE_ON)
                                                playerConnection.toggleShuffle()
                                            },
                                            hasShadow = false,
                                        )
                                    }
                                }
                            }
                            if (queuePageMountedState.value) {
                                Box(
                                    contentAlignment = Alignment.BottomEnd,
                                    modifier = Modifier.bottomAnchoredSlot(
                                        height = { QueueButtonExtraHeight * queuePageProgressState.value },
                                    ),
                                ) {
                                    PressScaleActionButton(
                                        icon = R.drawable.all_inclusive,
                                        tint = if (infiniteQueue) Color.White else Color.White.copy(alpha = 0.85f),
                                        containerColor = if (infiniteQueue) ButtonLit else ButtonFill,
                                        onClick = { playerConnection.setInfiniteQueueEnabled(!infiniteQueue) },
                                        hasShadow = false,
                                        modifier = Modifier.graphicsLayer {
                                            val qp = queuePageProgressState.value
                                            openOutFromChevron(
                                                qp,
                                                (PageButtonStep + QueueButtonExtraHeight * qp).toPx(),
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                    }

                    Column(
                        modifier = Modifier
                            .offset(y = -SeekBarLift)
                            .onGloballyPositioned { coords ->
                                if (!state.isExpanded || controlsHiddenState.value > 0.001f) return@onGloballyPositioned
                                val rootHeight = coords.findRootCoordinates().size.height
                                val topY = coords.positionInRoot().y
                                seekBarTop[0] = topY
                                val insetPx = (rootHeight - topY).coerceAtLeast(0f)
                                val inset = with(density) { insetPx.toDp() }
                                if ((inset - lyricsBottomInset).value.absoluteValue > 0.5f) {
                                    lyricsBottomInset = inset
                                }
                            }
                            .studioAnchor(studioAnchors) { it.slider }
                            .studioMiddleLayer(studioParts) { it.slider }
                    ) {
                        com.mochyy.mochymusic.ui.utils.OwnScope {
                        PlayerProgressSlider(
                            active = sheetShowingState.value,
                            onSeekBarPlaced = { if (!studio.editing) studioAnchors.capture(studioAnchors.seekBar, it) },
                            onEndTimePlaced = { if (!studio.editing) studioAnchors.capture(studioAnchors.endTime, it) },
                            seekBarModifier = Modifier.studioPiece(studioPieces, com.mochyy.mochymusic.ui.player.studio.StudioPieces.SEEK_BAR),
                            endTimeModifier = Modifier.studioPiece(studioPieces, com.mochyy.mochymusic.ui.player.studio.StudioPieces.END_TIME),
                        )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(transportSpacer))

                val transportModifier = Modifier
                    // the editor moves the seek bar; the buttons follow it halfway, and meet a taller card halfway, so they stay in the middle
                    .offset {
                        val follow = (layoutTweaks.controlsOffset() + layoutTweaks.cardGrowth()) / 2f
                        androidx.compose.ui.unit.IntOffset(0, (-buttonsLift.toPx() - follow).roundToInt())
                    }
                    .studioAnchor(studioAnchors) { it.transport }
                    .studioTransportLayer(studioParts)
                    .studioPiece(studioPieces, StudioPieces.TRANSPORT)
                if (isFlagship) {
                    // the queue flag flips as its page opens; read here it recomposes the row alone
                    com.mochyy.mochymusic.ui.utils.OwnScope {
                    FlagshipTransportRow(
                        layout = transportLayout,
                        queueOpen = showQueueState.value,
                        onQueue = { if (showQueueState.value) transition.close() else transition.open(PlayerPage.QUEUE) },
                        modifier = transportModifier,
                        flight = buttonFlight,
                    )
                    }
                } else {
                    PlayerTransportRow(modifier = transportModifier, flagshipGlyph = isTurntable)
                }
            }

            // the turntable's own controls as its frame lays them out above the card, they give way to the flagship's while a page is up
            if (isTurntable) {
                TurntableControls(
                    isExpandMenuOpen = { showExpandMenu },
                    onToggleExpandMenu = { showExpandMenu = !showExpandMenu },
                    hideChevron = { lyricsMountedState.value },
                    onTitlePositioned = { if (state.isExpanded) rectSlots.songInfo = it },
                    onChevronPositioned = { if (state.isExpanded) rectSlots.chevronButton = it },
                    likeBurst = likeBurst,
                    onSongInfoClick = { if (!studioEngaged) showSongDetails = true },
                    onStreamInfoClick = { if (!studioEngaged) showStreamInfo = true },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = 600.dp)
                        .padding(bottom = belowControls + TurntableControlsLift)
                        .graphicsLayer {
                            val hidden = controlsHiddenState.value
                            alpha = (1f - hidden) * (1f - turntablePageProgressState.value)
                            translationY = hidden * size.height * 0.55f
                            // gone with a page up, so the flagship's controls under them answer
                            letTouchesThroughWhenHidden()
                        },
                )
            }

            // the editor's tiles: inside the sheet, so they shrink and grow with it
            EditTiles(studioParts)

            // a module's own sheet, asked for from the other menu, opens over the flagship too
            com.mochyy.mochymusic.ui.player.styles.ModuleSheetHost(styleActions, playerOpen = { state.isExpanded })

            // over everything on the player, pages included; a tv closes it with the back button instead
            if (!onTv) PlayerHandle(
                state = handleState,
                sheet = state,
                statusBarTop = statusBarTopInset,
                enabled = { !studio.engaged },
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        // Above the player and its controls, so a heart can fly over everything on its way home.
        LikeBurstOverlay(state = likeBurst)

        ExpandMenuOverlay(
            visible = { showExpandMenu },
            onDismiss = { showExpandMenu = false },
            menuLayout = menuLayout,
            isTurntable = isTurntable,
            styleCanTurn = styleCanTurn,
            videoShowing = { videoShowing },
            isActive = ::menuActionActive,
            onAction = onMenuAction,
            transportState = transportStateHolder,
            getChevronRect = { if (!landscapeFlagship && transition.page != PlayerPage.NONE) rectSlots.lyricsChevron ?: rectSlots.chevronButton else rectSlots.chevronButton },
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            controlsDrawShift = controlsDrawShift,
        )

        // kept in a flow so opening lyrics or queue never recomposes the root player sheet
        LaunchedEffect(state, transition, playerStyle) {
            try {
                snapshotFlow { transition.page }.collect { page ->
                    state.collapseOnNestedOverscroll = page == PlayerPage.NONE && playerStyle != PlayerStyle.VIDEO
                }
            } finally {
                state.collapseOnNestedOverscroll = true
            }
        }

        // reads page dynamically inside the callback so back interception never triggers root recomposition
        androidx.compose.runtime.DisposableEffect(state, transition) {
            state.backInterceptor = {
                if (transition.page != PlayerPage.NONE) {
                    transition.close()
                    true
                } else {
                    false
                }
            }
            onDispose { state.backInterceptor = null }
        }
        PageBackHandler(state, pageOpen = { transition.page != PlayerPage.NONE }) { transition.close() }

        // the sheets' flags read in a scope of their own, so opening one doesn't recompose the whole player under it
        com.mochyy.mochymusic.ui.utils.OwnScope {
        if (showSleepTimer) {
            com.mochyy.mochymusic.ui.player.menu.SleepTimerSheet(
                onDismiss = { showSleepTimer = false }
            )
        }

        if (showSongDetails) {
            // opening an artist or the album leaves the player, it closes on its way to the page like the song menus' view artist
            com.mochyy.mochymusic.ui.player.menu.SongDetailsSheet(
                onDismiss = { showSongDetails = false },
                onOpenArtist = { artistId ->
                    showSongDetails = false
                    navController.navigate("artist/$artistId")
                    state.collapseSoft()
                },
                onOpenAlbum = { albumId ->
                    showSongDetails = false
                    navController.navigate("album/$albumId")
                    state.collapseSoft()
                },
            )
        }

        if (showStreamInfo) {
            com.mochyy.mochymusic.ui.player.info.StreamInfoSheet(onDismiss = { showStreamInfo = false })
        }

        if (showActionMenu) {
            PlayerActionMenu(
                fromLyrics = menuFromLyrics,
                onFullVideo = enterVideoMode,
                onEqualizer = openEqualizer,
                onSongDetails = { showSongDetails = true },
                onOpenRoute = { route ->
                    navController.navigate(route)
                    state.collapseSoft()
                },
                onDismiss = {
                    showActionMenu = false
                    menuReveal.floatValue = 0f
                },
                onEditPlayer = {
                    // same destination as a long press, the selector, since jumping straight into the editor skipped the choice of style
                    openStudio()
                },
                onReveal = { menuReveal.floatValue = it },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (showPlaybackSpeed) {
            com.mochyy.mochymusic.ui.player.menu.PlaybackSpeedSheet(onDismiss = { showPlaybackSpeed = false })
        }
        if (showDeviceOutput) {
            com.mochyy.mochymusic.ui.player.menu.DeviceOutputSheet(onDismiss = { showDeviceOutput = false })
        }
        // opened by "Switch" at the end of the lyrics page
        if (showLyricsSource) {
            com.mochyy.mochymusic.ui.player.menu.LyricsProviderSheet(onDismiss = { showLyricsSource = false })
        }
        if (showLyricsOffset) {
            com.mochyy.mochymusic.ui.player.menu.LyricsOffsetSheet(onDismiss = { showLyricsOffset = false })
        }
        if (showLyricsTranslation) {
            com.mochyy.mochymusic.ui.player.menu.LyricsTranslationSheet(onDismiss = { showLyricsTranslation = false })
        }
        if (showLyricsEditor) {
            com.mochyy.mochymusic.ui.player.menu.LyricsEditorSheet(onDismiss = { showLyricsEditor = false })
        }
        if (showAddToPlaylist) {
            val metadata = playerConnection?.mediaMetadata?.value
            val database = com.mochyy.mochymusic.LocalDatabase.current
            if (metadata != null) {
                com.mochyy.mochymusic.ui.menu.AddToPlaylistDialog(
                    isVisible = true,
                    onGetSong = {
                        database.transaction { insert(metadata) }
                        listOf(metadata.id)
                    },
                    onDismiss = { showAddToPlaylist = false },
                    topSongId = metadata.id,
                    topSongArtworkUrl = metadata.thumbnailUrl,
                )
            } else {
                showAddToPlaylist = false
            }
        }
        if (showCreatePlaylist) {
            com.mochyy.mochymusic.ui.component.CreatePlaylistDialog(
                onDismiss = { showCreatePlaylist = false },
            )
        }
        if (showSongEdit) {
            val metadata = playerConnection?.mediaMetadata?.value
            if (metadata != null) {
                com.mochyy.mochymusic.ui.menu.songedit.SongEditSheet(metadata = metadata, onDismiss = { showSongEdit = false })
            } else {
                showSongEdit = false
            }
        }
        if (showVideoQuality) {
            com.mochyy.mochymusic.ui.player.video.VideoQualitySheet(
                session = com.mochyy.mochymusic.ui.player.video.YouTubeVideoSessions.showing,
                onDismiss = { showVideoQuality = false },
            )
        }
        if (showCanvasQuality) {
            com.mochyy.mochymusic.ui.player.menu.CanvasQualitySheet(onDismiss = { showCanvasQuality = false })
        }
        if (showVideoPicker) {
            val metadata = playerConnection?.mediaMetadata?.value
            if (metadata != null) {
                com.mochyy.mochymusic.ui.menu.songedit.VideoPickerSheet(
                    songId = metadata.id,
                    title = metadata.title,
                    artist = metadata.artists.joinToString { it.name },
                    onDismiss = { showVideoPicker = false },
                )
            } else {
                showVideoPicker = false
            }
        }
        }

        PlayerStudioOverlays(
            studio = studio,
            studioParts = studioParts,
            studioCapture = studioCapture,
            morphingGlassState = morphingGlassState,
            playerStyle = playerStyle,
            playerStyles = playerStyles,
            moduleStyles = moduleStyles,
            firstModuleStyle = firstModuleStyle,
            styleIndex = styleIndex,
            onPlayerStyleChange = onPlayerStyleChange,
            styleActions = styleActions,
            moduleEditor = moduleEditor,
            isFlagship = isFlagship,
            coverStyle = coverStyle,
            shownCoverStyle = shownCoverStyle,
            onCoverStyle = { coverStyle = it },
            backgroundStyle = backgroundStyle,
            onBackgroundStyle = { if (isFlagship) flagshipBackground = it else turntableBackground = it },
            menuLayout = menuLayout,
            barStyle = barStyle,
            onBarStyle = onBarStyle,
            transportLayout = transportLayout,
            onTransportLayout = { transportLayout = it },
            isMenuActionActive = ::menuActionActive,
            moduleCustomiseOpen = moduleCustomiseOpen,
            onModuleCustomiseOpenChange = { moduleCustomiseOpen = it },
            lockEditTarget = lockEditTarget,
            onLockEditTargetChange = { lockEditTarget = it },
            lockModuleCustomise = lockModuleCustomise,
            onLockModuleCustomiseChange = { lockModuleCustomise = it },
        )
    }
}

// holds orientation lock in its own scope so landing at full expansion never recomposes player sheet
@Composable
private fun PlayerOrientationLock(
    state: BottomSheetState,
    styleTurned: Boolean,
) {
    var playerFullyOpen by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        snapshotFlow { state.isExpanded to (state.isCollapsed || state.isDismissed) }.collect { (open, closed) ->
            if (open) playerFullyOpen = true else if (closed) playerFullyOpen = false
        }
    }
    com.mochyy.mochymusic.ui.utils.HoldOrientation(
        orientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE,
        active = styleTurned && playerFullyOpen,
    )
}

private class PlayerRects {
    var cover: androidx.compose.ui.geometry.Rect? = null
    var controls: androidx.compose.ui.geometry.Rect? = null
    var bottomBar: androidx.compose.ui.geometry.Rect? = null
}

@Composable
private fun OnSheetHeadingDown(state: BottomSheetState, onHeadingDown: () -> Unit) {
    val currentOnHeadingDown by androidx.compose.runtime.rememberUpdatedState(onHeadingDown)
    LaunchedEffect(state.isExpandedOrExpanding) {
        if (!state.isExpandedOrExpanding) currentOnHeadingDown()
    }
}

@Composable
private fun PageBackHandler(state: BottomSheetState, pageOpen: () -> Boolean, onBack: () -> Unit) {
    if (pageOpen() && state.isExpandedOrExpanding) BackHandler(onBack = onBack)
}
