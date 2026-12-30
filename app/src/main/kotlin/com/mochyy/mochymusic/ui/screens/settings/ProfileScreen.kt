// the mochy page, a dark header holds the profile id card over a dot grid with a giant mochy column sliding up the right edge, pull the header down and it fills the screen and the card flips to a scratch off barcode that opens the month's recap, and below are listening time, version and settings

package com.mochyy.mochymusic.ui.screens.settings

import com.mochyy.mochymusic.ui.component.BarGlass
import com.mochyy.mochymusic.ui.component.BlurEffectCache
import com.mochyy.mochymusic.ui.component.rememberDeviceTilt
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.BuildConfig
import com.mochyy.mochymusic.LocalAppContentObscured
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.InnerTubeCookieKey
import com.mochyy.mochymusic.constants.ProfileCardNumberKey
import com.mochyy.mochymusic.constants.ProfileJoinedEpochDayKey
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.constants.UsernameKey
import com.mochyy.mochymusic.modules.browser.ModuleFeed
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.HomeContentInset
import com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState
import com.mochyy.mochymusic.ui.component.damageBoundary
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.screens.donate.showSupportSheet
import com.mochyy.mochymusic.ui.screens.profile.ProfileMorphHost
import com.mochyy.mochymusic.ui.screens.profile.rememberProfileMorphState
import com.mochyy.mochymusic.ui.screens.profiles.CardLook
import com.mochyy.mochymusic.ui.screens.profiles.LocalProfileSheet
import com.mochyy.mochymusic.ui.screens.profile.zoomsAwayFor
import com.mochyy.mochymusic.ui.screens.recap.DateLong
import com.mochyy.mochymusic.ui.screens.recap.Emphasized
import com.mochyy.mochymusic.ui.screens.recap.GiantTextState
import com.mochyy.mochymusic.ui.screens.recap.IdCardBack
import com.mochyy.mochymusic.ui.screens.recap.RecapAnchors
import com.mochyy.mochymusic.ui.screens.recap.RecapAvailability
import com.mochyy.mochymusic.ui.screens.recap.RecapRepository
import com.mochyy.mochymusic.ui.screens.recap.RecapStoryData
import com.mochyy.mochymusic.ui.screens.recap.RecapStoryHost
import com.mochyy.mochymusic.ui.screens.recap.ScanVerdict
import com.mochyy.mochymusic.ui.screens.recap.ScratchState
import com.mochyy.mochymusic.ui.screens.recap.StoryDark
import com.mochyy.mochymusic.ui.screens.recap.StoryDots
import com.mochyy.mochymusic.ui.screens.recap.StoryTextDark
import com.mochyy.mochymusic.ui.screens.recap.showRewarpStory
import com.mochyy.mochymusic.ui.screens.recap.easeOutCubic
import com.mochyy.mochymusic.ui.screens.recap.giantText
import com.mochyy.mochymusic.ui.screens.recap.go
import com.mochyy.mochymusic.ui.screens.recap.lerpF
import com.mochyy.mochymusic.ui.screens.recap.recapBarcodeCaption
import com.mochyy.mochymusic.ui.screens.recap.recapBarcodePayload
import com.mochyy.mochymusic.ui.screens.recap.recapDots
import com.mochyy.mochymusic.ui.screens.recap.rememberRecapTime
import com.mochyy.mochymusic.core.updater.DiscordUrl
import com.mochyy.mochymusic.ui.screens.settings.devspace.DevAvatar
import com.mochyy.mochymusic.ui.screens.settings.devspace.DevPeople
import com.mochyy.mochymusic.ui.screens.settings.devspace.DevPlaygroundRoute
import com.mochyy.mochymusic.ui.screens.settings.devspace.openDevUrl
import com.mochyy.mochymusic.ui.screens.settings.modules.ModuleBrowserRoute
import com.mochyy.mochymusic.ui.screens.setup.onboarding.IdCardAspect
import com.mochyy.mochymusic.ui.screens.setup.onboarding.ProfileIdCard
import com.mochyy.mochymusic.ui.screens.social.SocialRoutes
import com.mochyy.mochymusic.ui.screens.update.rememberUpdateState
import com.mochyy.mochymusic.ui.screens.update.showAboutSheet
import com.mochyy.mochymusic.ui.screens.update.showUpdateSheet
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.viewmodels.UserProfileViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import com.mochyy.mochymusic.ui.component.RemoteFocus
import com.mochyy.mochymusic.ui.component.rememberResourcePainter

private object MochyGreeting {
    private fun pick() = listOf(
        R.string.profile_greeting_hello_again,
        R.string.profile_greeting_hey,
        R.string.profile_greeting_welcome_back,
        R.string.profile_greeting_good_to_see_you,
    ).random()

    // a string id, so the greeting follows the app language
    private val greetingState = mutableIntStateOf(R.string.profile_greeting_hello_again)
    private var wasBackgrounded = false

    val currentRes: Int get() = greetingState.intValue

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_STOP -> wasBackgrounded = true
                    Lifecycle.Event.ON_START -> if (wasBackgrounded) {
                        greetingState.intValue = pick()
                        wasBackgrounded = false
                    }
                    else -> Unit
                }
            },
        )
    }
}

/** Where the header is in its pull-down / scratch / recap life. */
private enum class HeaderStage { Collapsed, Pulling, Expanding, Expanded, Scanning, Invalid, Story }

private val PageCard = Color(0xFF131313)
private val HeaderSurfaceDark = Color(0xFF0A0A0A)
private val HeaderSurfaceDots = Color(0xFF161616)
private val HeaderSurfaceText = Color(0xFF121212)
private val CardDateShort: DateTimeFormatter = DateTimeFormatter.ofPattern("MM/dd/yy")

@Composable
fun ProfileScreen(navController: NavController) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val zoomOutState = LocalZoomOutOverlayState.current
    val updateState by rememberUpdateState()
    val obscured = LocalAppContentObscured.current
    val windowHeight = LocalWindowInfo.current.containerSize.height.toFloat()
    val statusBarTop = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()
    val topPx = with(density) { statusBarTop.toPx() }
    val cornerPx = with(density) { 26.dp.toPx() }
    val sheetCornerPx = with(density) { SheetCornerDp.toPx() }

    val (localUsername) = rememberPreference(UsernameKey, "")
    val (innerTubeCookie) = rememberPreference(InnerTubeCookieKey, "")
    val (profilePicUri) = rememberPreference(ProfilePicUriKey, "")
    val (cardNumberPref, setCardNumber) = rememberPreference(ProfileCardNumberKey, "")
    val (joinedEpochDay, setJoinedEpochDay) = rememberPreference(ProfileJoinedEpochDayKey, -1L)
    val (forceRecap) = rememberPreference(com.mochyy.mochymusic.constants.ForceMonthlyRecapKey, false)

    // the profile page that opens out of the card (ui/screens/profile)
    val profile = rememberProfileMorphState()
    val profileSheet = LocalProfileSheet.current
    val cardPress = remember { MutableInteractionSource() }
    val cardPressed by cardPress.collectIsPressedAsState()

    var liveAccountName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(innerTubeCookie) {
        if (innerTubeCookie.isBlank()) {
            liveAccountName = null
            return@LaunchedEffect
        }
        com.mochyy.mochymusic.backend.CatalogBackend.cookie = innerTubeCookie
        com.mochyy.mochymusic.backend.CatalogBackend.accountInfo().onSuccess { liveAccountName = it.name }
    }
    val accountName = localUsername.ifBlank { liveAccountName.orEmpty() }

    // the onboarding writes the card's number and join date; an install from before it gets them once, here
    LaunchedEffect(cardNumberPref, joinedEpochDay) {
        if (cardNumberPref.isBlank()) setCardNumber((10_000_000_000L + Random.nextLong(89_999_999_999L)).toString())
        if (joinedEpochDay < 0L) setJoinedEpochDay((RecapRepository.firstPlayDate(database) ?: LocalDate.now()).toEpochDay())
    }
    val cardNumber = cardNumberPref.ifBlank { "00000000000" }
    val joinedDate = if (joinedEpochDay >= 0L) LocalDate.ofEpochDay(joinedEpochDay) else LocalDate.now()
    val joinedText = stringResource(R.string.profile_joined_at, joinedDate.format(DateLong))
    val cardJoinedText = joinedDate.format(CardDateShort)
    val photo: Any? = profilePicUri.takeIf { it.isNotBlank() }?.let { if (it.contains("://")) it else "file://$it" }

    // keep the morphing card's look current if Edit Profile changes the active profile while the sheet is open
    LaunchedEffect(profileSheet.isOpen, accountName, photo, cardNumber, cardJoinedText) {
        if (profileSheet.isOpen) {
            profileSheet.updateLook(CardLook(accountName, photo, cardNumber, cardJoinedText))
        }
    }

    // ---- header state -------------------------------------------------------------------------
    var stage by remember { mutableStateOf(HeaderStage.Collapsed) }
    var expand by remember { mutableFloatStateOf(0f) }
    var expandJob by remember { mutableStateOf<Job?>(null) }
    var pullPx by remember { mutableFloatStateOf(0f) }
    var downInHeader by remember { mutableStateOf(false) }
    val flip = remember { Animatable(0f) }
    val tiltX = remember { Animatable(0f) }
    val tiltY = remember { Animatable(0f) }
    var tiltTarget by remember { mutableStateOf(Offset.Zero) }
    var headerCovered by remember { mutableStateOf(false) }
    var scratchKey by remember { mutableIntStateOf(0) }
    val scratch = remember(scratchKey) { ScratchState() }
    val scan = remember { Animatable(0f) }
    var verdict by remember { mutableStateOf<ScanVerdict?>(null) }
    var recapKey by remember { mutableIntStateOf(0) }
    var recap by remember { mutableStateOf<RecapAvailability?>(null) }
    var story by remember { mutableStateOf<Pair<RecapStoryData, RecapAnchors>?>(null) }
    var storyCovering by remember { mutableStateOf(false) }
    val tiltActive by remember {
        derivedStateOf { !headerCovered && !profile.holdsPage && !profileSheet.isOpen && !obscured.value && !storyCovering }
    }
    val deviceTilt = rememberDeviceTilt(active = tiltActive)
    var cardHidden by remember { mutableStateOf(false) }
    val contentIn = remember { Animatable(1f) }
    var rootOnScreen by remember { mutableStateOf(Offset.Zero) }

    // keep the moving header still while navigation slides the whole page through its fade layer
    val page = com.mochyy.mochymusic.ui.component.LocalNavAnimatedContentScope.current?.transition
    val time = rememberRecapTime(running = !storyCovering) {
        headerCovered || profile.holdsPage || profileSheet.isOpen || obscured.value ||
            (page != null && (page.currentState != androidx.compose.animation.EnterExitState.Visible ||
                page.targetState != androidx.compose.animation.EnterExitState.Visible))
    }
    val measurer = rememberTextMeasurer()
    val giant = remember {
        GiantTextState("MOCHY", filledRows = 0..0).apply { color = { lerp(HeaderSurfaceText, StoryTextDark, expand) } }
    }

    // whether there's a recap waiting, so the pull hint can say so now and then
    var recapWaiting by remember { mutableStateOf(false) }
    LaunchedEffect(forceRecap) {
        recapWaiting = runCatching {
            RecapRepository.recapFor(database, LocalDate.now(), force = forceRecap) is RecapAvailability.Ready
        }.getOrDefault(false)
    }
    // 0 = the chevron, 1 = "swipe down here!!"; it turns into the words every few seconds and back
    val hintWords = remember { Animatable(0f) }
    LaunchedEffect(recapWaiting, stage) {
        if (!recapWaiting || stage != HeaderStage.Collapsed) {
            hintWords.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
            return@LaunchedEffect
        }
        while (true) {
            delay(3600)
            // wait until the header is actually visible before running the blur/text morph
            snapshotFlow { !profile.isActive && !obscured.value && !headerCovered && !profileSheet.isOpen }.first { it }
            hintWords.animateTo(1f, spring(dampingRatio = 0.92f, stiffness = 280f))
            delay(2400)
            hintWords.animateTo(0f, spring(dampingRatio = 0.92f, stiffness = 280f))
        }
    }

    LaunchedEffect(recapKey) {
        if (recapKey == 0) return@LaunchedEffect
        recap = null
        recap = RecapRepository.recapFor(database, LocalDate.now(), force = forceRecap)
    }
    // the finger's tilt, eased so the card feels weighty rather than glued on
    LaunchedEffect(Unit) {
        snapshotFlow { tiltTarget }.collect { t ->
            val settle = t == Offset.Zero
            val spec = if (settle) spring<Float>(dampingRatio = 0.42f, stiffness = Spring.StiffnessLow) else spring(stiffness = Spring.StiffnessMediumLow)
            launch { tiltX.animateTo(t.y, spec) }
            launch { tiltY.animateTo(t.x, spec) }
        }
    }

    fun animateExpand(target: Float, initialVelocity: Float = 0f) {
        expandJob?.cancel()
        val from = expand
        expandJob = scope.launch {
            animate(
                initialValue = from,
                targetValue = target,
                initialVelocity = initialVelocity,
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 260f, visibilityThreshold = 0.0005f),
            ) { v, _ -> expand = v }
        }
    }

    fun collapse(initialVelocity: Float = 0f) {
        stage = HeaderStage.Collapsed
        pullPx = 0f
        animateExpand(0f, initialVelocity)
        scope.launch { flip.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = 260f, visibilityThreshold = 0.0005f)) }
        scope.launch {
            delay(500)
            scratchKey++
            scan.snapTo(0f)
            verdict = null
        }
    }

    fun expandFully(initialVelocity: Float = 0f) {
        stage = HeaderStage.Expanding
        pullPx = 0f
        tiltTarget = Offset.Zero
        recapKey++
        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        animateExpand(1f, initialVelocity)
        scope.launch {
            delay(110)
            flip.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 230f, visibilityThreshold = 0.0005f))
            stage = HeaderStage.Expanded
        }
    }

    // asked for when it's needed: a callback keeping it up to date makes compose repaint the whole window on every little sway of the card
    fun cardOnScreen(): Rect =
        profile.cardSlot?.takeIf { it.isAttached }?.let { Rect(it.positionOnScreen(), it.size.toSize()) } ?: Rect.Zero

    fun onScratched() {
        if (stage != HeaderStage.Expanded) return
        stage = HeaderStage.Scanning
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        scope.launch {
            scratch.dissolve.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
            val r = recap ?: snapshotFlow { recap }.filterNotNull().first()
            when (r) {
                is RecapAvailability.Ready -> {
                    stage = HeaderStage.Story
                    val headerTop = rootOnScreen.y
                    val top = topPx
                    val cardRect = cardOnScreen()
                    val totalListeningMs = runCatching { database.totalListeningTimeMs().first() }.getOrDefault(0L)
                    story = RecapStoryData(
                        stats = r.stats,
                        monthProgress = r.monthProgressPercent,
                        username = accountName,
                        photo = photo,
                        cardNumber = cardNumber,
                        joinedText = joinedText,
                        joinedDate = joinedDate,
                        allTimeMs = totalListeningMs,
                    ) to RecapAnchors(
                        expandedCard = cardRect,
                        headerCard = Rect(
                            offset = Offset(cardRect.left, headerTop + top + with(density) { CardTopDp.dp.toPx() }),
                            size = cardRect.size,
                        ),
                        headerHeight = headerTop + collapsedHeaderPx(top, cardRect.height, density.density),
                        topInset = headerTop + top,
                    )
                }
                is RecapAvailability.NotYet -> {
                    verdict = ScanVerdict.Invalid
                    scan.animateTo(1f, tween(1950, easing = LinearEasing))
                    haptics.performHapticFeedback(HapticFeedbackType.Reject)
                    stage = HeaderStage.Invalid
                }
            }
        }
    }

    BackHandler(enabled = stage == HeaderStage.Expanded || stage == HeaderStage.Invalid || stage == HeaderStage.Pulling) { collapse() }

    // on its side the card sits at the left and the cards at the right; the recap only plays upright
    val landscape = com.mochyy.mochymusic.ui.utils.isLandscapeLayout()
    // the recap asked for from the sideways page: the window turns upright first, then the card flips
    var recapAsked by remember { mutableStateOf(false) }
    com.mochyy.mochymusic.ui.utils.HoldOrientation(
        orientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
        active = recapAsked || stage != HeaderStage.Collapsed || story != null,
    )
    LaunchedEffect(recapAsked, landscape) {
        if (recapAsked && !landscape) {
            recapAsked = false
            expandFully()
        }
    }

    val scrollState = rememberScrollState()
    val glassState = remember { GlassState() }
    val bottomBarInset = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

    // the Mochy page, and over it the profile page when the card has been tapped
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    val p = coords.positionOnScreen()
                    if (kotlin.math.abs(p.x - rootOnScreen.x) > 0.5f || kotlin.math.abs(p.y - rootOnScreen.y) > 0.5f) {
                        rootOnScreen = p
                    }
                }
                .pointerInput(Unit) {
                    // a new touch is "in the header" only if the header itself says so (it sees it next)
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        downInHeader = false
                    }
                }
                // zooms towards you and fades as the profile page opens out of the card
                .zoomsAwayFor(profile),
        ) {
            val viewportH = constraints.maxHeight.toFloat()
            val inset = with(density) { HomeContentInset.toPx() }
            // on its side the header is the left pane with the card as big as fits between the logo and the bottom bar, and upright on a tablet the id card stops at 380dp instead of stretching across the screen
            val maxCardW = with(density) { 380.dp.toPx() }
            val paneW = if (landscape) constraints.maxWidth * LandscapePaneShare else constraints.maxWidth.toFloat()
            val landscapeTop = topPx + with(density) { LandscapeCardTop.toPx() }
            val landscapeBottom = viewportH - with(density) { (bottomBarInset + LandscapeHintRoom).toPx() }
            val cardW = if (landscape) {
                minOf(paneW - 2 * inset, (landscapeBottom - landscapeTop).coerceAtLeast(1f) * IdCardAspect)
            } else {
                minOf(constraints.maxWidth - 2 * inset, maxCardW)
            }
            val cardH = cardW / IdCardAspect
            val collapsedH = if (landscape) viewportH else collapsedHeaderPx(topPx, cardH, density.density)
            val cardTopCollapsed = if (landscape) {
                landscapeTop + ((landscapeBottom - landscapeTop - cardH) / 2f).coerceAtLeast(0f)
            } else {
                topPx + with(density) { CardTopDp.dp.toPx() }
            }
            val cardTopExpanded = viewportH * 0.49f - cardH / 2f
            val pullRange = (viewportH - collapsedH).coerceAtLeast(1f)
            val headerCoverRange = if (landscape) {
                with(density) { 120.dp.toPx() }
            } else {
                (collapsedH - topPx - with(density) { 64.dp.toPx() }).coerceAtLeast(with(density) { 120.dp.toPx() })
            }
            val collapseProgress = remember(landscape, headerCoverRange) {
                derivedStateOf {
                    if (landscape) {
                        (scrollState.value / headerCoverRange).coerceIn(0f, 1f)
                    } else {
                        ((scrollState.value - headerCoverRange * 0.42f) / (headerCoverRange * 0.58f)).coerceIn(0f, 1f)
                    }
                }
            }
            val headerFullyCovered by remember(landscape, collapsedH, sheetCornerPx) {
                derivedStateOf { !landscape && expand == 0f && scrollState.value.toFloat() > collapsedH + sheetCornerPx }
            }
            LaunchedEffect(headerFullyCovered) { headerCovered = headerFullyCovered }

            val pullConnection = remember(pullRange) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (stage != HeaderStage.Pulling || available.y >= 0f) return Offset.Zero
                        val before = pullPx
                        pullPx = (pullPx + available.y).coerceAtLeast(0f)
                        expand = (pullPx * 0.62f / pullRange).coerceIn(0f, 0.8f)
                        if (pullPx == 0f) stage = HeaderStage.Collapsed
                        return Offset(0f, pullPx - before)
                    }

                    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                        val canPull = stage == HeaderStage.Collapsed || stage == HeaderStage.Pulling
                        if (!canPull || !downInHeader || source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                        stage = HeaderStage.Pulling
                        pullPx += available.y
                        expand = (pullPx * 0.62f / pullRange).coerceIn(0f, 0.8f)
                        return Offset(0f, available.y)
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity {
                        if (stage != HeaderStage.Pulling) return Velocity.Zero
                        val vel = (available.y * 0.62f / pullRange).coerceIn(-6f, 6f)
                        if (expand > 0.16f || available.y > 1600f) expandFully(vel) else collapse(vel)
                        return available
                    }
                }
            }

            // ---- the scrolling page ---------------------------------------------------------------
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .glassRoot(glassState, isActive = { collapseProgress.value > 0f && stage == HeaderStage.Collapsed && !obscured.value }),
            ) {
                ProfilePageLayout(
                    landscape = landscape,
                    pageModifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(pullConnection),
                    scroll = Modifier.verticalScroll(scrollState, enabled = stage == HeaderStage.Collapsed || stage == HeaderStage.Pulling),
                    sheetOverlapPx = { if (landscape) 0 else (sheetCornerPx * (1f - expand)).roundToInt() },
                    sheetOnTop = !landscape && stage == HeaderStage.Collapsed,
                    header = {
                    // isolate the live tilt and giant text header so idle motion never invalidates the outer glass root
                    Box(
                        modifier = Modifier
                            .damageBoundary()
                            .then(if (landscape) Modifier.width(with(density) { paneW.toDp() }) else Modifier.fillMaxWidth())
                            .layout { measurable, constraints ->
                                val baseH = if (landscape) collapsedH else collapsedH + sheetCornerPx
                                val h = lerpF(baseH, viewportH, expand).roundToInt()
                                val p = measurable.measure(Constraints.fixed(constraints.maxWidth, h))
                                layout(constraints.maxWidth, h) { p.place(0, 0) }
                            }
                            .graphicsLayer {
                                if (!landscape) {
                                    translationY = scrollState.value.toFloat() * (1f - expand)
                                    alpha = if (headerFullyCovered) 0f else 1f
                                }
                            }
                            .pointerInput(Unit) {
                                // tilt follows the finger; nothing is consumed, so scrolling still works
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    downInHeader = true
                                    var acc = Offset.Zero
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        if (stage == HeaderStage.Collapsed || stage == HeaderStage.Pulling) {
                                            acc += change.positionChange()
                                            tiltTarget = Offset(
                                                (acc.x * 0.09f).coerceIn(-26f, 26f),
                                                (-acc.y * 0.07f).coerceIn(-18f, 18f),
                                            )
                                        }
                                    }
                                    tiltTarget = Offset.Zero
                                }
                            }
                            .pointerInput(stage) {
                                if (stage != HeaderStage.Expanded && stage != HeaderStage.Invalid) return@pointerInput
                                // expanded: a swipe up folds it away again
                                var dy = 0f
                                detectVerticalDragGestures(
                                    onDragEnd = {
                                        if (dy < -with(density) { 64.dp.toPx() }) collapse() else animateExpand(1f)
                                        dy = 0f
                                    },
                                    onDragCancel = { animateExpand(1f) },
                                ) { change, amount ->
                                    change.consume()
                                    dy += amount
                                    expand = (1f + dy.coerceAtMost(0f) / pullRange * 0.8f).coerceIn(0.4f, 1f)
                                }
                            }
                            .then(if (landscape) Modifier.clipEndRounded(cornerPx) else Modifier)
                            .drawBehind { drawRect(lerp(HeaderSurfaceDark, StoryDark, expand)) }
                            .giantText(giant, time, measurer, centerY = { windowHeight / 2f - rootOnScreen.y })
                            .recapDots(color = { lerp(HeaderSurfaceDots, StoryDots, expand) }),
                    ) {
                        // the card: tilts with the finger, drifts a little on its own, flips to the barcode
                        val showBack by remember { derivedStateOf { flip.value >= 0.5f } }
                        val coatingGone by remember(scratch) { derivedStateOf { scratch.dissolve.value >= 1f } }
                        val cardPressScaleState = animateFloatAsState(
                            targetValue = if (cardPressed && stage == HeaderStage.Collapsed && !profileSheet.isOpen && !profile.isActive) 0.965f else 1f,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
                            label = "idCardPressScale",
                        )
                        // the tap area stays still and only the card in it leans: a button on something that moves makes compose repaint the whole window on every step
                        val leaning = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                // under the profile page the card holds still so no frames are spent for nobody, and it eases back into leaning as the page closes over it again
                                val follow = profile.cardFollow.value
                                var leanX = profile.heldTiltX
                                var leanY = profile.heldTiltY
                                if (follow > 0f) {
                                    val live = stage == HeaderStage.Collapsed || stage == HeaderStage.Pulling
                                    val sway = if (live) 1f else 0f
                                    val t = time.sway
                                    // the phone's lean too; half as much on the back, so scratching stays steady
                                    val lean = if (flip.value >= 0.5f) 0.5f else 1f
                                    val liveY = flip.value * 180f + tiltY.value + deviceTilt.rotationY * lean + sway * sin(t * 0.9f) * 3f
                                    val liveX = tiltX.value + deviceTilt.rotationX * lean + sway * cos(t * 0.7f) * 2f - (if (stage == HeaderStage.Pulling) expand * 14f else 0f)
                                    leanX = lerpF(leanX, liveX, follow)
                                    leanY = lerpF(leanY, liveY, follow)
                                }
                                rotationX = leanX
                                rotationY = leanY
                                val cover = if (landscape) 0f else (scrollState.value / collapsedH.coerceAtLeast(1f)).coerceIn(0f, 1f) * (1f - expand)
                                val depthScale = 1f - cover * 0.045f
                                val pressScale = cardPressScaleState.value
                                scaleX = pressScale * depthScale
                                scaleY = pressScale * depthScale
                                // the profile page's flying copies lean the same way when they take off or land
                                profile.cardTiltX = leanX
                                profile.cardTiltY = leanY
                                cameraDistance = 14f * this.density
                                // drawn upright and leaned as one picture, on a leaning card every round corner is cut out on the cpu again each frame
                                compositingStrategy = CompositingStrategy.Offscreen
                                // while the profile sheet is up its copy of the card is the one on screen
                                alpha = if (cardHidden || profileSheet.isOpen) 0f else (1f - cover * 0.45f)
                            }
                        Box(
                            modifier = Modifier
                                .then(
                                    if (landscape) {
                                        Modifier
                                            .padding(start = with(density) { ((paneW - cardW) / 2f).toDp() })
                                            .width(with(density) { cardW.toDp() })
                                    } else {
                                        Modifier
                                            .align(Alignment.TopCenter)
                                            .widthIn(max = 380.dp + HomeContentInset * 2)
                                            .fillMaxWidth()
                                            .padding(horizontal = HomeContentInset)
                                    }
                                )
                                .aspectRatio(IdCardAspect)
                                .offset { androidx.compose.ui.unit.IntOffset(0, lerpF(cardTopCollapsed, cardTopExpanded, expand).roundToInt()) }
                                .onPlaced { profile.cardSlot = it }
                                .combinedClickable(
                                    enabled = stage == HeaderStage.Collapsed,
                                    interactionSource = cardPress,
                                    indication = RemoteFocus,
                                    // holding the card morphs it into the profile sheet, to switch or manage profiles
                                    onLongClick = {
                                        if (expand > 0f) return@combinedClickable
                                        val slot = profile.cardSlot?.takeIf { it.isAttached } ?: return@combinedClickable
                                        val from = Rect(slot.positionInRoot(), slot.size.toSize())
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        profileSheet.open(
                                            popup = zoomOutState,
                                            from = from,
                                            look = CardLook(accountName, photo, cardNumber, cardJoinedText),
                                            tiltX = profile.cardTiltX,
                                            tiltY = profile.cardTiltY,
                                            pressScale = cardPressScaleState.value,
                                            anchors = profile.card,
                                        )
                                    },
                                ) {
                                    if (expand > 0f) return@combinedClickable
                                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    profile.open()
                                },
                        ) {
                            Box(leaning) {
                                if (!showBack) {
                                    ProfileIdCard(
                                        username = accountName,
                                        photo = photo,
                                        cardNumber = cardNumber,
                                        joinedText = cardJoinedText,
                                        showIdCardOf = false,
                                        anchors = profile.card,
                                        partsAlpha = { if (profile.coversCard) 0f else 1f },
                                        marqueeRunning = { !headerFullyCovered && !profile.holdsPage && !profileSheet.isOpen && !obscured.value },
                                        showEditHint = false,
                                        pressed = { cardPressed && stage == HeaderStage.Collapsed && !profileSheet.isOpen },
                                    )
                                } else {
                                    val range = (recap as? RecapAvailability.Ready)?.stats?.range
                                    val payload = recapBarcodePayload(range)
                                    IdCardBack(
                                        username = accountName,
                                        payload = payload,
                                        caption = recapBarcodeCaption(payload, cardNumber),
                                        scratch = scratch.takeIf { !coatingGone && (stage == HeaderStage.Expanding || stage == HeaderStage.Expanded || stage == HeaderStage.Scanning) },
                                        time = time,
                                        scan = { scan.value },
                                        verdict = { verdict },
                                        onScratchProgress = { if (it >= 0.55f) onScratched() },
                                        marqueeRunning = { !profile.holdsPage && !obscured.value },
                                        modifier = Modifier.graphicsLayer { rotationY = 180f },
                                    )
                                }
                            }
                        }

                        // pull hint, a chevron that turns into words now and then when a recap is waiting, and on its side there's nothing to pull so a tap turns the phone upright and opens the recap
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .offset { androidx.compose.ui.unit.IntOffset(0, (cardTopCollapsed + cardH + 14.dp.toPx()).roundToInt()) }
                                .height(30.dp)
                                .then(
                                    if (landscape) {
                                        Modifier.clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = RemoteFocus,
                                            enabled = stage == HeaderStage.Collapsed,
                                        ) { recapAsked = true }
                                    } else Modifier
                                )
                                .graphicsLayer {
                                    val cover = if (landscape) 0f else (scrollState.value / collapsedH.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    alpha = (1f - expand * 4f).coerceIn(0f, 1f) * (1f - cover * 3f).coerceIn(0f, 1f) * contentIn.value
                                    translationY = ((sin(time.sway * 2.4f) + 1f) / 2f) * 4.dp.toPx()
                                },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.expand_more),
                                contentDescription = stringResource(R.string.profile_pull_down_cd),
                                tint = Color.White.copy(alpha = 0.35f),
                                modifier = Modifier
                                    .size(30.dp)
                                    .graphicsLayer {
                                        val w = hintWords.value
                                        alpha = 1f - w
                                        scaleX = 1f - 0.3f * w
                                        scaleY = 1f - 0.3f * w
                                        renderEffect = BlurEffectCache.element(w * 14f)
                                    },
                            )
                            if (recapWaiting) {
                                Text(
                                    text = if (landscape) stringResource(R.string.recap_tap_hint) else stringResource(R.string.profile_swipe_down_hint),
                                    style = MonoSmall.copy(color = Color.White.copy(alpha = 0.6f)),
                                    maxLines = 1,
                                    modifier = Modifier.graphicsLayer {
                                        val w = hintWords.value
                                        alpha = w
                                        scaleX = 0.85f + 0.15f * w
                                        scaleY = 0.85f + 0.15f * w
                                        renderEffect = BlurEffectCache.element((1f - w) * 14f)
                                    },
                                )
                            }
                        }

                        // under the expanded card: "scratch!", or why the code didn't scan
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset { androidx.compose.ui.unit.IntOffset(0, (cardTopExpanded + cardH + 34.dp.toPx()).roundToInt()) }
                                .padding(horizontal = 40.dp)
                                .graphicsLayer {
                                    alpha = ((expand - 0.75f) / 0.25f).coerceIn(0f, 1f)
                                    translationY = (1f - expand) * 40.dp.toPx()
                                },
                        ) {
                            val invalid = stage == HeaderStage.Invalid
                            Text(
                                text = if (invalid) stringResource(
                                            R.string.profile_come_back_later,
                                        ) else stringResource(R.string.profile_scratch_hint),
                                style = PageTitle.copy(fontSize = 20.sp, textAlign = TextAlign.Center),
                                modifier = Modifier.graphicsLayer { alpha = if (invalid) 1f else 1f - scratch.dissolve.value },
                            )
                            if (invalid) {
                                Text(
                                    text = (recap as? RecapAvailability.NotYet)?.comeBackText?.invoke(context).orEmpty(),
                                    style = PageTitle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, color = Color.White.copy(alpha = 0.6f)),
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                                Text(
                                    text = stringResource(R.string.profile_swipe_up_to_close),
                                    style = MonoSmall.copy(color = Color.White.copy(alpha = 0.35f)),
                                    modifier = Modifier.padding(top = 26.dp),
                                )
                            }
                        }
                    }

                    },
                    content = {
                    // ---- curved black sheet rising over the dot-grid header (or right pane in landscape) ----
                    val sheetModifier = if (landscape) {
                        Modifier
                            .fillMaxWidth()
                            .background(Color.Black)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = SheetCornerDp, topEnd = SheetCornerDp))
                            .background(Color.Black)
                    }
                    Column(
                        modifier = sheetModifier
                            .padding(horizontal = 20.dp)
                            .graphicsLayer {
                                alpha = contentIn.value * (1f - expand * 2f).coerceIn(0f, 1f)
                                translationY = (1f - contentIn.value) * 60.dp.toPx()
                            },
                    ) {
                        if (landscape) {
                            Spacer(Modifier.height(statusBarTop + 30.dp))
                            Text(
                                text = stringResource(R.string.profile_greeting_format, stringResource(MochyGreeting.currentRes), accountName.ifBlank { stringResource(R.string.profile_greeting_fallback) }),
                                style = PageTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.graphicsLayer { alpha = 1f - collapseProgress.value },
                            )
                            Spacer(Modifier.height(18.dp))
                        } else {
                            Spacer(Modifier.height(26.dp))
                        }

                        val openDevSpace: (Int) -> Unit = remember(zoomOutState, navController) {
                            { personIndex ->
                                zoomOutState.dismissAll()
                                navController.navigate("developer_space?person=$personIndex")
                            }
                        }
                        val hasUpdate = updateState is com.mochyy.mochymusic.core.updater.UpdateState.Available

                        SectionHeading(stringResource(R.string.profile_section_what_to_do))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            ActionTile(
                                iconRes = R.drawable.settings,
                                label = stringResource(R.string.profile_open_settings),
                                onClick = { navController.navigate("mochy_settings") },
                                modifier = Modifier.weight(1f),
                            )
                            ActionTile(
                                iconRes = R.drawable.stats,
                                label = stringResource(R.string.profile_listening_stats),
                                onClick = { navController.navigate("stats") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        MascotBannerCard(
                            mascotRes = R.drawable.mochy_box,
                            title = stringResource(R.string.profile_module_store),
                            onClick = {
                                navController.navigate(
                                    if (ModuleFeed.FeedUrl.isNotBlank()) ModuleBrowserRoute else "modules",
                                )
                            },
                        )

                        val menuState = com.mochyy.mochymusic.ui.component.LocalMenuState.current
                        val rewrapCard = com.mochyy.mochymusic.ui.component.rememberRewrapHero()

                        Spacer(Modifier.height(26.dp))
                        SectionHeading(stringResource(R.string.profile_section_mochy_stuff))
                        if (rewrapCard != null) {
                            com.mochyy.mochymusic.ui.component.RewrapPillBanner(
                                card = rewrapCard,
                                onClick = { menuState.showRewarpStory() },
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                        VersionCard(
                            hasUpdate = hasUpdate,
                            onCardClick = { zoomOutState.showUpdateSheet(updateState, onOpenDevSpace = openDevSpace) },
                        )
                        Spacer(Modifier.height(12.dp))
                        DeveloperCard(onClick = { zoomOutState.showAboutSheet(onOpenDevSpace = openDevSpace) })
                        Spacer(Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            SupportTile(
                                onClick = { zoomOutState.showSupportSheet() },
                                modifier = Modifier.weight(1f),
                            )
                            PlaygroundTile(
                                onClick = { navController.navigate(DevPlaygroundRoute) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        MascotBannerCard(
                            mascotRes = R.drawable.mochy_discord,
                            eyebrow = stringResource(R.string.profile_join_bar_eyebrow),
                            title = stringResource(R.string.profile_join_bar_title),
                            contentDescription = stringResource(R.string.profile_discord_cd),
                            onClick = { context.openDevUrl(DiscordUrl) },
                        )
                        Spacer(Modifier.height(12.dp))
                        SocialsTile(onClick = { navController.navigate(SocialRoutes.Socials) })
                        Spacer(Modifier.height(180.dp))
                    }
                    },
                )
            }

            // ---- the glass top bar, a sibling of the glassRoot box (never inside it) ------------------
            val showTopBarGlass by remember { derivedStateOf { collapseProgress.value > 0.005f && stage == HeaderStage.Collapsed } }
            if (showTopBarGlass) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(statusBarTop + 84.dp)
                        .align(Alignment.TopCenter),
                ) {
                    BarGlass(
                        state = glassState,
                        progress = { collapseProgress.value },
                        maxBlurRadius = 55f,
                        obscured = { obscured.value },
                        modifier = Modifier.fillMaxSize(),
                    )
                    val progressiveBar = com.mochyy.mochymusic.ui.component.rememberProgressiveBlur()
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithCache {
                                val fade = if (progressiveBar) {
                                    Brush.verticalGradient(
                                        listOf(Color.Black, Color.Black.copy(alpha = 0.85f), Color.Transparent),
                                    )
                                } else {
                                    androidx.compose.ui.graphics.SolidColor(Color.Black.copy(alpha = com.mochyy.mochymusic.ui.component.FlatBarScrimAlpha))
                                }
                                onDrawBehind {
                                    drawRect(brush = fade, alpha = collapseProgress.value)
                                }
                            },
                    )
                }
            }

            // ---- logo, and the greeting sliding into the bar beside it when scrolled ----
            val showTopBarLogo by remember { derivedStateOf { landscape || collapseProgress.value > 0.01f } }
            val showTopBarGreeting by remember { derivedStateOf { collapseProgress.value > 0.01f } }
            if (showTopBarLogo) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = HomeContentInset, end = HomeContentInset, top = statusBarTop + TopBarLogoTop),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mochy_mark),
                        contentDescription = stringResource(R.string.app_name),
                        tint = Color.White,
                        modifier = Modifier
                            .size(width = 31.dp, height = 34.dp)
                            .graphicsLayer {
                                val p = collapseProgress.value
                                val k = 1f - p * 0.18f
                                scaleX = k
                                scaleY = k
                                transformOrigin = TransformOrigin(0f, 0.5f)
                                alpha = if (landscape) 1f else easeOutCubic((p * 1.8f).coerceIn(0f, 1f))
                            },
                    )
                    if (showTopBarGreeting) {
                        Spacer(Modifier.width(9.dp))
                        Text(
                            text = stringResource(R.string.profile_greeting_format, stringResource(MochyGreeting.currentRes), accountName.ifBlank { stringResource(R.string.profile_greeting_fallback) }),
                            style = PageTitle.copy(
                                fontSize = 18.sp,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer {
                                    val p = ((collapseProgress.value - 0.35f) / 0.65f).coerceIn(0f, 1f)
                                    alpha = easeOutCubic(p)
                                    translationY = (1f - easeOutCubic(p)) * 12.dp.toPx()
                                },
                        )
                    }
                }
            }
        }

        ProfileMorphHost(
            state = profile,
            username = accountName,
            photo = photo,
            cardNumber = cardNumber,
            navController = navController,
        )
    }

    story?.let { (data, anchors) ->
        val payload = recapBarcodePayload(data.stats.range)
        val caption = recapBarcodeCaption(payload, cardNumber)
        val handleCovered: () -> Unit = {
            // hidden under the story: reset to the collapsed header, card and content tucked away
            storyCovering = true
            expandJob?.cancel()
            expand = 0f
            cardHidden = true
            scope.launch {
                flip.snapTo(0f)
                scan.snapTo(0f)
                contentIn.snapTo(0f)
                scrollState.scrollTo(0)
            }
            scratchKey++
            verdict = null
        }
        val handleReturned: () -> Unit = {
            cardHidden = false
            storyCovering = false
            stage = HeaderStage.Collapsed
        }
        val handleClosed: () -> Unit = {
            story = null
            scope.launch { contentIn.go(1f, 900, Emphasized) }
        }
        RecapStoryHost(
            data = data,
            anchors = anchors,
            payload = payload,
            caption = caption,
            onCovered = handleCovered,
            onReturned = handleReturned,
            onClosed = handleClosed,
        )
    }
}

private const val CardTopDp = 34f
private val SheetCornerDp = 32.dp
private val CardCornerDp = 22.dp
private val ProfileCardShape by squarable { RoundedCornerShape(CardCornerDp) }

// on its side: the card's pane takes this share of the width, the card starts under the logo and keeps room under it for the hint
private const val LandscapePaneShare = 0.46f
private val LandscapeCardTop = 92.dp
private val LandscapeHintRoom = 50.dp

// upright the header stays pinned behind while the black sheet scrolls smoothly over it; on its side the header stands still at the left and the cards scroll beside it
@Composable
private fun ProfilePageLayout(
    landscape: Boolean,
    pageModifier: Modifier,
    scroll: Modifier,
    sheetOverlapPx: () -> Int,
    sheetOnTop: Boolean,
    header: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    if (landscape) {
        Row(modifier = pageModifier) {
            header()
            Column(modifier = Modifier.weight(1f).fillMaxHeight().then(scroll)) { content() }
        }
    } else {
        Column(modifier = pageModifier.then(scroll)) {
            header()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (sheetOnTop) 1f else 0f)
                    .layout { measurable, constraints ->
                        val p = measurable.measure(constraints)
                        val overlap = sheetOverlapPx().coerceIn(0, p.height)
                        layout(p.width, (p.height - overlap).coerceAtLeast(0)) {
                            p.place(0, -overlap)
                        }
                    },
            ) {
                content()
            }
        }
    }
}

// the header pane on its side: rounded on the side that faces the cards
private fun Modifier.clipEndRounded(radius: Float): Modifier = graphicsLayer {
    clip = true
    shape = OverhangRoundedShape(radius, overhangStart = true)
}

// a whole rounded rect hanging past the edge that stays square: the gpu clips that directly, where a path clip got rasterised on the cpu every frame the giant words moved
private data class OverhangRoundedShape(val radius: Float, val overhangStart: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        if (overhangStart) Outline.Rounded(RoundRect(-radius, 0f, size.width, size.height, CornerRadius(radius)))
        else Outline.Rounded(RoundRect(0f, -radius, size.width, size.height, CornerRadius(radius)))
}

/** The logo's top below the status bar: Settings and Library centre a 32dp mark in a 62dp block 18dp down. */
private val TopBarLogoTop = 32.dp

/** The collapsed header: inset, card, and room for the pull chevron. */
private fun collapsedHeaderPx(top: Float, cardH: Float, density: Float): Float = top + CardTopDp * density + cardH + 58f * density

private val PageTitleCache = com.mochyy.mochymusic.ui.theme.headingTextStyle(
    TextStyle(fontWeight = FontWeight.Bold, fontSize = 23.sp, letterSpacing = (-0.6).sp, color = Color.White),
)
private val PageTitle: TextStyle get() = PageTitleCache.current()

private val MonoSmall = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp)

/** A big figure's size in dp: it follows the card's width, not the font-size setting, so it never overflows. */
@Composable
internal fun figureSp(dp: Float): TextUnit = with(LocalDensity.current) { dp.dp.toSp() }

/** How much the cards' figures grow or shrink from the design's 360dp-wide phone, by the width they actually get. */
private fun widthScale(cardWidthDp: Float): Float = (cardWidthDp / 320f).coerceIn(0.72f, 1.2f)

/** Lightweight draw-phase tactile press scale so every card responds crisply without relayout or recomposition churn. */
@Composable
private fun Modifier.tactilePressScale(interactionSource: MutableInteractionSource): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (pressed) 0.972f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 620f),
        label = "cardPressScale",
    )
    return graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        style = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            letterSpacing = (-0.5).sp,
            color = Color(0xFFD6D6D6),
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 2.dp, bottom = 14.dp),
    )
}

@Composable
private fun ActionTile(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .height(114.dp)
            .tactilePressScale(interaction)
            .clip(ProfileCardShape)
            .background(PageCard)
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 18.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = Color(0xFFD8D8D8),
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = label,
            style = TextStyle(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                letterSpacing = (-0.3).sp,
                color = Color(0xFFEAEAEA),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MascotBannerCard(
    mascotRes: Int,
    title: String,
    onClick: () -> Unit,
    eyebrow: String? = null,
    contentDescription: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(94.dp)
            .tactilePressScale(interaction)
            .clip(ProfileCardShape)
            .background(PageCard)
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onClick)
            .padding(start = 16.dp, end = 20.dp),
    ) {
        Image(
            painter = rememberResourcePainter(mascotRes),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.Bottom)
                .padding(top = 8.dp)
                .fillMaxHeight()
                .width(86.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (eyebrow != null) {
                Text(
                    text = eyebrow,
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        letterSpacing = (-0.2).sp,
                        color = Color(0xFF8E8E8E),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
            }
            Text(
                text = title,
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    lineHeight = 25.sp,
                    letterSpacing = (-0.6).sp,
                    color = Color.White,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class VersionDisplay(
    val major: String,
    val headline: String,
    val semver: String,
)

private fun parseVersionDisplay(raw: String): VersionDisplay {
    val token = raw.substringBefore(' ').trim().ifEmpty { "10.0.0" }
    val numeric = token.substringBefore('-')
    // Front label uses only the single major integer (10, 11, 12...) plus release channel (Beta while in beta)
    val major = numeric.substringBefore('.').ifBlank { token }
    val channelRaw = token.substringAfter('-', "").trim().ifEmpty {
        when {
            raw.contains("alpha", ignoreCase = true) -> "Alpha"
            raw.contains("rc", ignoreCase = true) -> "RC"
            else -> "Beta"
        }
    }
    val channel = channelRaw.replaceFirstChar { it.uppercase() }
    return VersionDisplay(major = major, headline = "$major $channel", semver = numeric)
}

@Composable
private fun VersionCard(
    hasUpdate: Boolean,
    onCardClick: () -> Unit,
) {
    val version = remember { parseVersionDisplay(BuildConfig.VERSION_NAME) }
    val interaction = remember { MutableInteractionSource() }
    val watermarkMeasurer = rememberTextMeasurer()
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .tactilePressScale(interaction)
            .clip(ProfileCardShape)
            .background(PageCard)
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onCardClick)
            .clipToBounds(),
    ) {
        val k = widthScale(maxWidth.value)
        val watermarkSizeSp = figureSp(186f * k)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithCache {
                    // Unbounded giant major-version watermark sliced cleanly by the right & bottom card edges
                    val layout = watermarkMeasurer.measure(
                        text = version.major,
                        style = TextStyle(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = watermarkSizeSp,
                            letterSpacing = (-10f * k).sp,
                            color = Color.White.copy(alpha = 0.055f),
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        softWrap = false,
                        maxLines = 1,
                    )
                    // Start the first digit just past "/x.y.z" so the trailing digit is cut off cleanly on the right
                    val x = size.width * 0.56f
                    // Place cap top just beneath the "version" row so the bottom clips cleanly past the card floor
                    val y = size.height * 0.22f - layout.size.height * 0.15f
                    onDrawBehind {
                        drawText(layout, topLeft = Offset(x, y))
                    }
                }
                .padding(horizontal = 22.dp, vertical = 20.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mochy_mark),
                        contentDescription = null,
                        tint = Color(0xFFA0A0A0),
                        modifier = Modifier.size(width = 16.dp, height = 17.5.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.profile_version_label),
                        style = TextStyle(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            letterSpacing = (-0.2).sp,
                            color = Color(0xFFA0A0A0),
                        ),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = version.headline,
                        style = TextStyle(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = figureSp(44f * k),
                            lineHeight = figureSp(44f * k),
                            letterSpacing = (-1.9).sp,
                            color = Color.White,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "/${version.semver}",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Normal,
                            fontSize = figureSp(12.5f * k),
                            letterSpacing = 0.4.sp,
                            color = Color(0xFFB0B0B0),
                        ),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
            }
            AnimatedVisibility(
                visible = hasUpdate,
                enter = scaleIn(
                    animationSpec = spring(dampingRatio = 0.45f, stiffness = 420f),
                    initialScale = 0.35f,
                ) + fadeIn(tween(durationMillis = 160)),
                exit = scaleOut(
                    animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                    targetScale = 0.35f,
                ) + fadeOut(tween(durationMillis = 120)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 3.dp),
            ) {
                UpdatePill(onClick = onCardClick)
            }
        }
    }
}

@Composable
private fun UpdatePill(onClick: () -> Unit) {
    val pillBg = Color(0xFF1F4D2A)
    val pillFg = Color(0xFF6EF087)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(pillBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.arrow_downward),
            contentDescription = null,
            tint = pillFg,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = stringResource(R.string.profile_capsule_update),
            style = TextStyle(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.5.sp,
                color = pillFg,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun DeveloperCard(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val spreadState = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "devCardSpread",
    )
    val face = 30.dp
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .tactilePressScale(interaction)
            .clip(ProfileCardShape)
            .background(PageCard)
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        // room for every face at rest, 42% of a face apart; pressed they fan out smoothly
        Box(Modifier.size(width = face + face * 0.42f * (DevPeople.size - 1), height = face)) {
            DevPeople.forEachIndexed { i, person ->
                DevAvatar(
                    person,
                    Modifier
                        .size(face)
                        .graphicsLayer { translationX = i * face.toPx() * (0.42f + 0.32f * spreadState.value) }
                        .border(1.5.dp, PageCard, CircleShape),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = stringResource(R.string.profile_app_info_contributors),
            style = TextStyle(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                letterSpacing = (-0.4).sp,
                color = Color.White,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SocialsTile(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(94.dp)
            .tactilePressScale(interaction)
            .clip(ProfileCardShape)
            .background(PageCard)
            .drawWithCache {
                val topStar = buildRoundedStarPath(
                    center = Offset(size.width * 0.67f, size.height * 0.14f),
                    outerRadius = size.height * 0.56f,
                    innerRadius = size.height * 0.27f,
                    rotationDeg = -18f,
                )
                val bottomStar = buildRoundedStarPath(
                    center = Offset(size.width * 0.90f, size.height * 0.88f),
                    outerRadius = size.height * 0.62f,
                    innerRadius = size.height * 0.30f,
                    rotationDeg = 18f,
                )
                onDrawBehind {
                    drawPath(topStar, color = Color(0xFF3A3522))
                    drawPath(bottomStar, color = Color(0xFF3A3522))
                }
            }
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 18.dp),
    ) {
        Column(modifier = Modifier.align(Alignment.CenterStart)) {
            Text(
                text = stringResource(R.string.profile_socials_eyebrow),
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    letterSpacing = (-0.2).sp,
                    color = Color(0xFF9A9A9A),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.profile_socials_title),
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    lineHeight = 27.sp,
                    letterSpacing = (-0.6).sp,
                    color = Color.White,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SupportTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(112.dp)
            .tactilePressScale(interaction)
            .clip(ProfileCardShape)
            .background(PageCard)
            .drawWithCache {
                val star = buildRoundedStarPath(
                    center = Offset(size.width * 0.94f, size.height * 0.50f),
                    outerRadius = size.height * 0.62f,
                    innerRadius = size.height * 0.30f,
                    rotationDeg = 12f,
                )
                onDrawBehind {
                    drawPath(star, color = Color(0xFF3A3522))
                }
            }
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.profile_support_project),
            style = TextStyle(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                lineHeight = 19.sp,
                letterSpacing = (-0.3).sp,
                color = Color(0xFFEAEAEA),
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

@Composable
private fun PlaygroundTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(112.dp)
            .tactilePressScale(interaction)
            .clip(ProfileCardShape)
            .background(PageCard)
            .drawWithCache {
                val tri = buildRoundedPolygonPath(
                    center = Offset(size.width * 0.88f, size.height * 0.24f),
                    radius = size.height * 0.56f,
                    sides = 3,
                    rotationDeg = -22f,
                    cornerRatio = 0.28f,
                )
                onDrawBehind {
                    drawPath(tri, color = Color(0xFF282F37))
                }
            }
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Text(
            text = stringResource(R.string.profile_developer_playground),
            style = TextStyle(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                lineHeight = 19.sp,
                letterSpacing = (-0.3).sp,
                color = Color(0xFFEAEAEA),
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

private fun buildRoundedStarPath(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    points: Int = 5,
    rotationDeg: Float = 0f,
    cornerRatio: Float = 0.26f,
): Path {
    val total = points * 2
    val baseRad = rotationDeg * (PI / 180.0)
    val verts = Array(total) { i ->
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val angle = baseRad - PI / 2.0 + i * (PI / points)
        Offset(center.x + (cos(angle) * r).toFloat(), center.y + (sin(angle) * r).toFloat())
    }
    return buildRoundedVertexPath(verts, cornerRatio)
}

private fun buildRoundedPolygonPath(
    center: Offset,
    radius: Float,
    sides: Int,
    rotationDeg: Float = 0f,
    cornerRatio: Float = 0.28f,
): Path {
    val baseRad = rotationDeg * (PI / 180.0)
    val verts = Array(sides) { i ->
        val angle = baseRad - PI / 2.0 + i * (2.0 * PI / sides)
        Offset(center.x + (cos(angle) * radius).toFloat(), center.y + (sin(angle) * radius).toFloat())
    }
    return buildRoundedVertexPath(verts, cornerRatio)
}

private fun buildRoundedVertexPath(verts: Array<Offset>, cornerRatio: Float): Path = Path().apply {
    val n = verts.size
    for (i in 0 until n) {
        val prev = verts[(i - 1 + n) % n]
        val curr = verts[i]
        val next = verts[(i + 1) % n]
        val pIn = Offset(curr.x + (prev.x - curr.x) * cornerRatio, curr.y + (prev.y - curr.y) * cornerRatio)
        val pOut = Offset(curr.x + (next.x - curr.x) * cornerRatio, curr.y + (next.y - curr.y) * cornerRatio)
        if (i == 0) moveTo(pIn.x, pIn.y) else lineTo(pIn.x, pIn.y)
        quadraticTo(curr.x, curr.y, pOut.x, pOut.y)
    }
    close()
}
