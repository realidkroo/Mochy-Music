// MochySettingsScreen.kt

package com.mochyy.mochymusic.ui.screens.settings

import com.mochyy.mochymusic.modules.browser.ModuleFeed
import com.mochyy.mochymusic.modules.skin.SettingsFront
import com.mochyy.mochymusic.ui.component.LookSettingsArrow
import com.mochyy.mochymusic.ui.component.LookSettingsCard
import com.mochyy.mochymusic.ui.component.LookSettingsRow
import com.mochyy.mochymusic.ui.component.SettingsItem
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.screens.settings.modules.ModuleBrowserRoute
import com.mochyy.mochymusic.ui.component.navigateToTab
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.ui.screens.devices.showDeviceIntegration
import com.mochyy.mochymusic.ui.screens.settings.integrations.IntegrationsRoute
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.constants.SettingsGridViewKey
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.SettingsHighlight
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.ui.screens.search.SearchAvatar
import com.mochyy.mochymusic.ui.screens.search.SearchField
import com.mochyy.mochymusic.ui.screens.search.SearchGlassTopBar
import com.mochyy.mochymusic.ui.screens.search.rememberCollapseProgress
import com.mochyy.mochymusic.ui.screens.search.searchTopBarHeight
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.LookControls
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import com.mochyy.mochymusic.utils.rememberPreference

// wait for an actual search before loading the catalog, then resolve the labels off the keyboard frame
@Composable
internal fun rememberSettingsSearch(query: String): List<SettingsEntry> {
    if (query.isBlank()) return emptyList()
    val context = LocalContext.current
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales.toLanguageTags()
    return androidx.compose.runtime.produceState<List<SettingsEntry>>(emptyList(), context, locale, query) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { searchSettings(context, query) }
    }.value
}

internal val BubbleColor = Color(0xFF1C1C1E)
private val SelectedBubbleColor = Color(0xFF3A3A3E)

// the header holds the mochy mark with the big "Settings" under it, taller than search's title-only header
private val SettingsTitleBlockHeight = 88.dp
private val SettingsMarkSize = 32.dp
private val LookTitleBlockHeight = 80.dp
internal val IconBgColor = Color(0xFF333338)
private val SearchResultShape by squarable { RoundedCornerShape(20.dp) }
private val CategoryBubbleShape by squarable { RoundedCornerShape(22.dp) }

@Composable
fun MochySettingsScreen(navController: NavController, pane: SettingsPane? = null) {
    val focusManager = LocalFocusManager.current
    val sheets = com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState.current
    val devices = com.mochyy.mochymusic.ui.screens.devices.rememberDevicesLink()
    // on a wide screen the list stays put and its pages open beside it; device integration is a sheet over either
    val open: (String) -> Unit = remember(navController, pane, sheets, devices) {
        { route ->
            SettingsGridTransition.clearPending()
            when {
                route == com.mochyy.mochymusic.ui.screens.devices.DeviceIntegrationRoute -> sheets.showDeviceIntegration(devices)
                pane != null -> navController.openSettingsPage(route)
                else -> navController.navigate(route)
            }
        }
    }
    val openFromGridCard: (String) -> Unit = remember(navController, pane, sheets, devices) {
        { route ->
            when {
                route == com.mochyy.mochymusic.ui.screens.devices.DeviceIntegrationRoute -> {
                    SettingsGridTransition.clearPending()
                    sheets.showDeviceIntegration(devices)
                }
                pane != null -> {
                    SettingsGridTransition.clearPending()
                    navController.openSettingsPage(route)
                }
                else -> {
                    SettingsGridTransition.arm(route)
                    navController.navigate(route)
                }
            }
        }
    }
    val selected = pane?.selectedRoute
    val listState = rememberLazyListState()
    val glassState = remember { GlassState() }
    val obscured = com.mochyy.mochymusic.LocalAppContentObscured.current

    val (profilePicUri) = rememberPreference(ProfilePicUriKey, "")
    val (gridPicked, setGridView) = rememberPreference(SettingsGridViewKey, true)
    // a look can settle on one of the two, and the switch at the foot of the page goes away
    val front = LookControls.settings?.front ?: SettingsFront.Keep
    val isGridView = if (front == SettingsFront.Keep) gridPicked else front == SettingsFront.Grid

    var query by remember { mutableStateOf(TextFieldValue()) }
    var isSearchFocused by remember { mutableStateOf(false) }

    val isSearching = isSearchFocused || query.text.isNotBlank()

    BackHandler(enabled = isSearching) {
        query = TextFieldValue()
        isSearchFocused = false
        focusManager.clearFocus()
    }

    val context = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(context) { refreshPlaybackBatteryStatus(context) }
    // keep phone link dormant when nothing is paired so opening settings never spins up its server
    val linkLive by com.mochyy.mochymusic.link.phone.PhoneLinkHost.instantiated.collectAsState()
    val linkActive = remember(context, linkLive) {
        linkLive || com.mochyy.mochymusic.link.phone.PhoneLinkHost.hasPairedDevices(context)
    }
    val steeredDevice by remember(linkActive, devices) {
        if (linkActive) devices.remote.target else kotlinx.coroutines.flow.MutableStateFlow(null)
    }.collectAsState()
    val steeredSections = steeredDevice?.let { com.mochyy.mochymusic.ui.screens.devices.rememberSteeredSections(it) } ?: emptyList()
    // picked off the main thread so opening settings never stalls on system ipc
    val recommendations = rememberRecommendations(context)
    val results = if (steeredDevice == null) rememberSettingsSearch(query.text) else emptyList()
    val steeredResults = remember(query.text, steeredSections, steeredDevice) {
        val q = query.text.trim()
        if (steeredDevice == null || q.isEmpty()) emptyList()
        else steeredSections.flatMap { section ->
            section.items
                .filter { it.title.contains(q, ignoreCase = true) || section.title.contains(q, ignoreCase = true) }
                .map { section to it }
        }
    }

    // hold the state handle so collapsing the header never recomposes the settings list
    val collapseProgress = rememberCollapseProgress(listState)

    // keep the fade handle deferred to graphics layers so tapping search skips full page recomposition
    val contentAlpha = animateFloatAsState(
        targetValue = if (isSearching) 0f else 1f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "contentAlpha"
    )
    // flips only at the ends of the fade, so the page isn't recomposed on every frame of it
    val showContent by remember { derivedStateOf { contentAlpha.value > 0.001f } }

    val customBg = ActiveSkin.appBackground?.let { bg ->
        bg.background.screens.isEmpty() || "mochy_settings" in bg.background.screens || "settings" in bg.background.screens
    } == true

    // a look can omit the mark, keeping room for the fork label above the title
    val look = LookControls.settings
    val titleBlockHeight = if (look == null) SettingsTitleBlockHeight else LookTitleBlockHeight
    val topSpacerHeight = searchTopBarHeight(titleBlockHeight = titleBlockHeight)
    val bottomInset = com.mochyy.mochymusic.LocalPlayerAwareWindowInsets.current.asPaddingValues()
    val bottomPadding = bottomInset.calculateBottomPadding()
    val bottomSpacerHeight = if (isSearching) {
        maxOf(340.dp, bottomPadding + 160.dp)
    } else {
        bottomPadding + 128.dp
    }

    val sharedScope = com.mochyy.mochymusic.ui.component.LocalSharedTransitionScope.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (customBg) Color.Transparent else Color.Black),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassRoot(glassState, isActive = { collapseProgress.value > 0f && !obscured.value && sharedScope?.isTransitionActive != true }),
        ) {
            val contentItemModifier = Modifier.graphicsLayer { alpha = contentAlpha.value }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "top_spacer") {
                    Spacer(modifier = Modifier.height(topSpacerHeight))
                }

                if (query.text.isNotBlank()) {
                    if (steeredDevice != null) {
                        if (steeredResults.isEmpty()) {
                            item(key = "steered_empty") {
                                Text(
                                    text = stringResource(R.string.settings_nothing_matches, query.text),
                                    fontFamily = InterFontFamily,
                                    fontSize = 15.sp,
                                    color = Color.White.copy(alpha = 0.6f),
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                                )
                            }
                        } else {
                            items(
                                items = steeredResults,
                                key = { (section, item) -> "steered_${section.id}_${item.key}" },
                            ) { (section, item) ->
                                Box(
                                    modifier = Modifier
                                        .animateItem(
                                            fadeInSpec = tween(160, easing = FastOutSlowInEasing),
                                            fadeOutSpec = tween(120, easing = FastOutSlowInEasing),
                                        )
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 5.dp)
                                        .clip(SearchResultShape)
                                        .background(BubbleColor)
                                        .clickable {
                                            SettingsHighlight.pending = item.key
                                            open(com.mochyy.mochymusic.ui.screens.devices.steeredSettingsRoute(section.id))
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(IconBgColor),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                painter = painterResource(section.iconRes),
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(11.dp))
                                        Column {
                                            Text(
                                                text = item.title,
                                                fontFamily = InterFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 16.sp,
                                                color = Color.White
                                            )
                                            Text(
                                                text = section.title,
                                                fontFamily = InterFontFamily,
                                                fontSize = 12.sp,
                                                color = Color.White.copy(alpha = 0.55f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (results.isEmpty()) {
                        item(key = "search_empty") {
                            Text(
                                text = stringResource(R.string.settings_nothing_matches, query.text),
                                fontFamily = InterFontFamily,
                                fontSize = 15.sp,
                                color = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                            )
                        }
                    } else {
                        items(
                            items = results,
                            key = { entry -> "res_${entry.route}_${entry.highlightKey}_${entry.title}" },
                        ) { entry ->
                            Box(
                                modifier = Modifier
                                    .animateItem(
                                        fadeInSpec = tween(160, easing = FastOutSlowInEasing),
                                        fadeOutSpec = tween(120, easing = FastOutSlowInEasing),
                                    )
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 5.dp)
                                    .clip(SearchResultShape)
                                    .background(BubbleColor)
                                    .clickable {
                                        SettingsHighlight.pending = entry.highlightKey
                                        open(entry.route)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(IconBgColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.settings),
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(11.dp))
                                    Column {
                                        Text(
                                            text = (entry.titleRes ?: LocalizedSettingsTitles[entry.title])?.let { stringResource(it) } ?: entry.title,
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 16.sp,
                                            color = Color.White
                                        )
                                        Text(
                                            text = (entry.pageRes ?: LocalizedSettingsPages[entry.page])?.let { stringResource(it) } ?: entry.page,
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.sp,
                                            color = Color.White.copy(alpha = 0.55f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (showContent) {
                    val steered = steeredDevice
                    if (steered != null) {
                        item(key = "steered_categories") {
                            Column(modifier = contentItemModifier.fillMaxWidth()) {
                                SteeringNote(devices)
                                com.mochyy.mochymusic.ui.screens.devices.SteeredSettingsCategories(
                                    sections = steeredSections,
                                    selected = selected,
                                    open = open,
                                    onStop = devices.remote::stop,
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                )
                            }
                        }
                    } else if (isGridView) {
                        settingsGridItems(
                            recommendations = recommendations,
                            selected = selected,
                            enableExpandTransform = pane == null,
                            open = open,
                            openFromGridCard = openFromGridCard,
                            itemModifier = contentItemModifier,
                        )
                    } else if (look != null) {
                        item(key = "look_front") { LookSettingsFront(look, open, contentItemModifier) }
                    } else {
                        item(key = "list_header") {
                            Column(modifier = contentItemModifier.fillMaxWidth()) {
                                RecommendedCard(recommendations = recommendations, open = open)

                                if (ModuleFeed.FeedUrl.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(14.dp))
                                    ModuleStoreCard(
                                        onClick = { open(ModuleBrowserRoute) },
                                        modifier = Modifier.padding(horizontal = 20.dp),
                                    )
                                }

                                Spacer(modifier = Modifier.height(18.dp))

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp)
                                        .height(0.8.dp)
                                        .background(Color.White.copy(alpha = 0.1f))
                                )

                                Spacer(modifier = Modifier.height(18.dp))
                            }
                        }

                        item(key = "list_categories") {
                            Column(
                                modifier = contentItemModifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CategoryBubble(
                                    title = stringResource(R.string.settings_audio_lab_category),
                                    iconRes = R.drawable.equalizer,
                                    selected = selected == "audio_lab",
                                    onClick = { open("audio_lab") }
                                )
                                CategoryBubble(
                                    title = stringResource(R.string.lab_audio_quality),
                                    iconRes = R.drawable.graphic_eq,
                                    selected = selected == "audio_quality",
                                    onClick = { open("audio_quality") }
                                )
                                CategoryBubble(
                                    title = stringResource(R.string.settings_playback_category),
                                    iconRes = R.drawable.play,
                                    selected = selected == PlaybackSettingsRoute,
                                    onClick = { open(PlaybackSettingsRoute) }
                                )
                                CategoryBubble(
                                    title = stringResource(R.string.settings_now_playing),
                                    iconRes = R.drawable.lyrics,
                                    selected = selected == NowPlayingSettingsRoute,
                                    onClick = { open(NowPlayingSettingsRoute) }
                                )
                                CategoryBubble(
                                    title = stringResource(R.string.settings_app_behaviour),
                                    iconRes = R.drawable.settings,
                                    selected = selected == "general_settings",
                                    onClick = { open("general_settings") }
                                )
                                CategoryBubble(
                                    title = stringResource(R.string.settings_customisation_category),
                                    iconRes = R.drawable.palette,
                                    selected = selected == "customisation_settings",
                                    onClick = { open("customisation_settings") }
                                )
                                CategoryBubble(
                                    title = stringResource(R.string.storage),
                                    iconRes = R.drawable.storage,
                                    selected = selected == "storage_settings",
                                    onClick = { open("storage_settings") }
                                )
                                CategoryBubble(
                                    title = stringResource(R.string.security_settings),
                                    iconRes = R.drawable.security,
                                    selected = selected == SecuritySettingsRoute,
                                    onClick = { open(SecuritySettingsRoute) }
                                )
                                CategoryBubble(
                                    title = stringResource(R.string.integrations),
                                    iconRes = R.drawable.integration,
                                    selected = selected == IntegrationsRoute,
                                    onClick = { open(IntegrationsRoute) }
                                )
                                CategoryBubble(
                                    title = stringResource(R.string.devices_title),
                                    iconRes = R.drawable.cast_connected,
                                    selected = false,
                                    onClick = { open(com.mochyy.mochymusic.ui.screens.devices.DeviceIntegrationRoute) }
                                )
                                CategoryBubble(
                                    title = stringResource(R.string.settings_modules_category),
                                    iconRes = R.drawable.library_add,
                                    selected = selected == "modules",
                                    onClick = { open("modules") }
                                )
                                CategoryBubble(
                                    title = stringResource(R.string.app_manager),
                                    iconRes = R.drawable.network_node,
                                    selected = false,
                                    onClick = { open(com.mochyy.mochymusic.ui.screens.settings.appmanager.AppManagerRoute) }
                                )
                                com.mochyy.mochymusic.ui.screens.settings.modules.ModuleSettingsPages(open = open, selected = selected)
                            }
                        }
                    }

                    if (steered == null && front == SettingsFront.Keep) {
                        item(key = "view_switcher") {
                            SettingsViewSwitcher(
                                isGridView = isGridView,
                                onSelectGrid = setGridView,
                                modifier = contentItemModifier,
                            )
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(bottomSpacerHeight))
                }
            }
        }

        // top bar, the mochy mark and settings title slide away on scroll with a progressive glass blur behind the gradient like library and search while the search field glides up to sit beside the profile avatar
        SearchGlassTopBar(
            glassState = glassState,
            progressProvider = { collapseProgress.value },
            pureBlack = true,
            title = stringResource(R.string.settings),
            titleBlockHeight = titleBlockHeight,
            titleContent = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (look == null) Icon(
                            painter = painterResource(R.drawable.ic_mochy_mark),
                            contentDescription = stringResource(R.string.app_name),
                            tint = Color.White,
                            modifier = Modifier.size(SettingsMarkSize),
                        )
                        Text(
                            text = stringResource(R.string.fork_brand_tag),
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            letterSpacing = (-0.2).sp,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.14f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 34.sp,
                        lineHeight = 40.sp,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            },
            trailing = {
                // at rest it sits beside the mark like the design, and drops to the search field's middle as the header folds
                SearchAvatar(
                    modifier = Modifier.graphicsLayer {
                        val lift = if (look == null) (SettingsTitleBlockHeight / 2 - SettingsMarkSize / 2).toPx() else 0f
                        translationY = -(1f - collapseProgress.value) * lift
                    },
                    imageUrl = profilePicUri.ifBlank { null },
                    onClick = {
                        // back to the profile page these were opened from, not a second copy of it on top
                        if (!navController.popBackStack("settings", inclusive = false)) navController.navigateToTab("settings")
                    },
                )
            },
        ) {
            SearchField(
                value = query,
                onValueChange = { query = it },
                onSearch = {},
                placeholder = stringResource(R.string.settings_search_placeholder),
                focused = isSearchFocused,
                onFocusChanged = { isSearchFocused = it },
                trailing = if (query.text.isNotEmpty()) {
                    {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = stringResource(R.string.settings_clear_search),
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .clickable { query = TextFieldValue() },
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
internal fun CategoryBubble(
    title: String,
    iconRes: Int,
    onClick: () -> Unit,
    // lit while its page is open beside the list on a wide screen
    selected: Boolean = false,
) {
    LookControls.settings?.let { look ->
        LookSettingsCard(look) {
            val item = SettingsItem(icon = painterResource(iconRes), title = { Text(title) }, onClick = onClick, trailingContent = { LookSettingsArrow(look) })
            LookSettingsRow(look, item, line = false, place = iconRes)
        }
        return
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(CategoryBubbleShape)
            .background(if (selected) SelectedBubbleColor else BubbleColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(IconBgColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                color = Color.White,
            )
        }
    }
}

// while this phone steers a device, the settings here win there too, so a line up top says so
@Composable
private fun SteeringNote(link: com.mochyy.mochymusic.ui.screens.devices.DevicesLink) {
    val context = LocalContext.current
    val linkLive by com.mochyy.mochymusic.link.phone.PhoneLinkHost.instantiated.collectAsState()
    val linkActive = remember(context, linkLive) {
        linkLive || com.mochyy.mochymusic.link.phone.PhoneLinkHost.hasPairedDevices(context)
    }
    if (!linkActive) return
    val target by link.remote.target.collectAsState()
    val steered = target ?: return
    Text(
        stringResource(R.string.remote_settings_follow, steered.name),
        fontFamily = InterFontFamily,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = Color.White.copy(alpha = 0.6f),
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 14.dp),
    )
}
