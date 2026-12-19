// a social profile, yours or someone else's, responsive across phone and tablet and hosted either as a route or inside the id card morph

package com.mochyy.mochymusic.ui.screens.social

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backend.ServiceLinkResolver
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.di.SocialsEntryPoint
import com.mochyy.mochymusic.social.SharedPlaylists
import com.mochyy.mochymusic.social.SharedResult
import com.mochyy.mochymusic.social.SocialProfile
import com.mochyy.mochymusic.social.SocialShare
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.Material3MenuGroup
import com.mochyy.mochymusic.ui.component.Material3MenuItemData
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.SheetHeader
import com.mochyy.mochymusic.ui.component.SheetHeaderGap
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.screens.audiolab.LabBackButton
import com.mochyy.mochymusic.ui.screens.profile.ProfileMorphState
import com.mochyy.mochymusic.ui.screens.profile.ProfileStore
import com.mochyy.mochymusic.ui.screens.profile.landedOnly
import com.mochyy.mochymusic.ui.screens.profile.reveal
import com.mochyy.mochymusic.ui.screens.together.showRoomSheet
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.viewmodels.ProfileEvent
import com.mochyy.mochymusic.viewmodels.ProfileLoad
import com.mochyy.mochymusic.viewmodels.SocialProfileViewModel
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.map

@Composable
fun SocialProfileScreen(
    navController: NavController,
    onListenTogether: ((local: Boolean) -> Unit)? = null,
    viewModel: SocialProfileViewModel = hiltViewModel(),
) = SocialProfileContent(
    navController = navController,
    onListenTogether = onListenTogether,
    onClose = null,
    morphState = null,
    viewModel = viewModel,
)

@Composable
internal fun SocialProfileContent(
    navController: NavController,
    onListenTogether: ((local: Boolean) -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    morphState: ProfileMorphState? = null,
    viewModel: SocialProfileViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val load by viewModel.profile.collectAsState()
    val localOverride by remember(context) {
        context.dataStore.data.map { it[ProfilePicUriKey]?.takeIf(ProfileStore::isLocalPhoto) }
    }.collectAsState(initial = null)
    val entry = remember {
        EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java)
    }
    val sharedPlaylists = entry.sharedPlaylists()
    val activeRoom by entry.together().room.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                ProfileEvent.FollowFailed -> TopToaster.error(context.getString(R.string.social_follow_failed))
                ProfileEvent.SignInToFollow -> TopToaster.show(
                    context.getString(R.string.social_sign_in_to_follow),
                    iconRes = R.drawable.person,
                    actionLabel = context.getString(R.string.socials_open_from_menu),
                    onAction = { navController.navigate(SocialRoutes.Socials) },
                )
                ProfileEvent.DeleteFailed -> TopToaster.error(context.getString(R.string.social_delete_failed))
                // standalone profile pages pop when signed out or deleted; socials swaps cleanly back to sign-in
                ProfileEvent.Deleted, ProfileEvent.SignedOut ->
                    if (morphState == null && navController.currentDestination?.route != SocialRoutes.Socials) navController.navigateUp()
            }
        }
    }

    val ready = (load as? ProfileLoad.Ready)?.profile
    val actions = ready?.let { profile ->
        ProfileActions(
            openPeople = { kind -> navController.navigate(SocialRoutes.people(profile.handle, kind)) },
            openShare = { share -> openShare(navController, context, sharedPlaylists, share) },
            hideShare = if (profile.self) {
                { share ->
                    menuState.show(surface = SocialColors.Sheet) {
                        Column {
                            SheetHeader(thumbnailUrl = share.cover, title = share.title, subtitle = share.subtitle)
                            Spacer(Modifier.height(SheetHeaderGap))
                            Material3MenuGroup(
                                items = listOf(
                                    Material3MenuItemData(
                                        icon = { Icon(painterResource(R.drawable.remove), contentDescription = null) },
                                        title = { Text(stringResource(R.string.social_hide)) },
                                        onClick = {
                                            menuState.dismiss()
                                            viewModel.hideShare(share) { ok ->
                                                if (ok) TopToaster.show(context.getString(R.string.social_removed_from_profile), iconRes = R.drawable.person)
                                                else TopToaster.error(context.getString(R.string.social_save_failed))
                                            }
                                        },
                                    ),
                                ),
                            )
                        }
                    }
                }
            } else null,
            copyLink = {
                ServiceLinkResolver.copyToClipboard(context, profile.name, profile.url)
                TopToaster.show(context.getString(R.string.link_copied), iconRes = R.drawable.link)
            },
            follow = viewModel::toggleFollow,
            edit = { menuState.showEditSocialProfileSheet() },
            signOut = viewModel::signOut,
            delete = { menuState.showDeleteProfileSheet(onConfirm = viewModel::deleteProfile) },
            listenTogether = onListenTogether,
            activeRoom = if (profile.self) activeRoom else null,
            openRoom = if (profile.self) { { menuState.showRoomSheet(navController) } } else null,
        )
    }

    val top = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val backAction: () -> Unit = onClose ?: { navController.navigateUp() }

    SocialPage(transparent = morphState != null) {
        when (val state = load) {
            ProfileLoad.Loading -> CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.align(Alignment.Center).size(30.dp))
            ProfileLoad.Missing -> Message(stringResource(R.string.social_not_found))
            ProfileLoad.Offline -> Message(stringResource(R.string.socials_offline), onClick = viewModel::load)
            ProfileLoad.Unofficial -> Message(stringResource(R.string.socials_unofficial))
            is ProfileLoad.Ready -> {
                val displayAvatar: Any? = if (state.profile.self && localOverride != null) {
                    ProfileStore.toCoilModel(localOverride)
                } else {
                    state.profile.avatar
                }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    if (maxWidth >= 680.dp) {
                        WideProfile(state.profile, displayAvatar, actions!!, maxWidth, maxHeight, top, bottom, morphState)
                    } else {
                        PhoneProfile(state.profile, displayAvatar, actions!!, maxWidth, maxHeight, bottom, morphState)
                    }
                }
            }
        }
        Row(
            (morphState?.let { Modifier.reveal(it, row = 0) } ?: Modifier)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = top + 14.dp),
        ) {
            LabBackButton(onBack = backAction)
            Spacer(Modifier.weight(1f))
            if (ready != null && actions != null) {
                MoreButton {
                    menuState.show(surface = SocialColors.Sheet) {
                        Material3MenuGroup(items = profileMenu(ready, actions) { menuState.dismiss() })
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneProfile(
    profile: SocialProfile,
    displayAvatar: Any?,
    actions: ProfileActions,
    maxWidth: Dp,
    maxHeight: Dp,
    bottom: Dp,
    morphState: ProfileMorphState? = null,
) {
    val edge = if (maxWidth >= 520.dp) 24.dp else 16.dp
    val bannerHeight = (maxHeight * 0.30f).coerceIn(204.dp, 286.dp)
    val avatarSize = if (maxWidth < 360.dp) 104.dp else 120.dp
    val statWidth = if (maxWidth < 360.dp) 140.dp else 156.dp
    val listState = rememberLazyListState()
    val bannerPx = with(LocalDensity.current) { bannerHeight.toPx().coerceAtLeast(1f) }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom + 24.dp)) {
        item(key = "header", contentType = "header") {
            BannerHeader(
                banner = profile.banner,
                avatar = displayAvatar,
                height = bannerHeight,
                avatarSize = avatarSize,
                scrollProgress = {
                    if (listState.firstVisibleItemIndex > 0) 1f
                    else (listState.firstVisibleItemScrollOffset / (bannerPx * 0.85f)).coerceIn(0f, 1f)
                },
                bannerModifier = morphState?.let { Modifier.reveal(it, row = 0) } ?: Modifier,
                avatarModifier = if (morphState != null) {
                    Modifier.onPlaced { morphState.target.photo = it }.landedOnly(morphState)
                } else Modifier,
            )
        }
        item(key = "name", contentType = "name") {
            NameRow(
                profile = profile,
                copyLink = actions.copyLink,
                size = if (maxWidth < 360.dp) 28 else 34,
                textModifier = if (morphState != null) {
                    Modifier.onPlaced { morphState.target.name = it }.landedOnly(morphState)
                } else Modifier,
                copyModifier = morphState?.let { Modifier.reveal(it, row = 1) } ?: Modifier,
                onNameLayout = if (morphState != null) { { morphState.target.nameLayout = it } } else null,
            )
        }
        item(key = "counts", contentType = "counts") {
            Counts(profile, actions.openPeople, modifier = morphState?.let { Modifier.reveal(it, row = 1) } ?: Modifier)
        }
        if (!profile.hidden) {
            item(key = "pill", contentType = "pill") {
                Box(
                    (morphState?.let { Modifier.reveal(it, row = 1, order = 1) } ?: Modifier)
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    MainPill(profile, actions)
                }
            }
        }
        profile.time?.let { time ->
            item(key = "stats", contentType = "stats") {
                Column((morphState?.let { Modifier.reveal(it, row = 2) } ?: Modifier).padding(top = 24.dp)) {
                    StatsRow(time, edge = edge, cardWidth = statWidth)
                }
            }
        }
        val liveRoom = actions.activeRoom
        val openRoom = actions.openRoom
        val listen = actions.listenTogether
        if (profile.self && (liveRoom != null || listen != null)) {
            item(key = "actions", contentType = "actions") {
                Column((morphState?.let { Modifier.reveal(it, row = 3) } ?: Modifier).padding(start = edge, end = edge, top = 22.dp)) {
                    if (liveRoom != null && openRoom != null) {
                        ActiveRoomCard(room = liveRoom, myAvatarFallback = displayAvatar, onClick = openRoom)
                    } else if (listen != null) {
                        SocialText(stringResource(R.string.social_actions), 15.sp, color = Color(0xFFDADADF))
                        Spacer(Modifier.height(10.dp))
                        ActionTiles(listen)
                    }
                }
            }
        }
        item(key = "shelves", contentType = "shelves") {
            Shelves(
                profile = profile,
                openShare = actions.openShare,
                onHideShare = actions.hideShare,
                edge = edge,
                modifier = morphState?.let { Modifier.reveal(it, row = 4) } ?: Modifier,
            )
        }
    }
}

// clean confirmation sheet instead of a popup dialog when deleting your social profile
private fun PopupSheetState.showDeleteProfileSheet(onConfirm: () -> Unit) {
    val popup = this
    show(surface = SocialColors.Sheet, tag = "social_delete_profile") {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 26.dp),
        ) {
            SocialText(stringResource(R.string.social_delete_title), 24.sp, weight = FontWeight.Bold, tracking = -0.04f, maxLines = 2)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SocialPill(
                    text = stringResource(android.R.string.cancel),
                    icon = null,
                    onClick = { popup.dismiss() },
                )
                SocialPill(
                    text = stringResource(R.string.social_delete_confirm),
                    icon = R.drawable.delete,
                    color = Color(0xFF4A2022),
                    onClick = {
                        popup.dismiss()
                        onConfirm()
                    },
                )
            }
        }
    }
}

private fun profileMenu(profile: SocialProfile, actions: ProfileActions, dismiss: () -> Unit): List<Material3MenuItemData> {
    fun row(icon: Int, title: Int, run: () -> Unit) = Material3MenuItemData(
        icon = { Icon(painterResource(icon), contentDescription = null) },
        title = { Text(stringResource(title)) },
        onClick = {
            dismiss()
            run()
        },
    )
    return buildList {
        add(row(R.drawable.link, R.string.social_copy_profile_link, actions.copyLink))
        if (profile.self) {
            add(row(R.drawable.edit, R.string.social_edit_profile, actions.edit))
            add(row(R.drawable.logout, R.string.social_logout, actions.signOut))
            add(row(R.drawable.delete, R.string.social_delete_profile, actions.delete))
        }
    }
}

@Composable
private fun MoreButton(onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color(0xFF5E5E62).copy(alpha = 0.85f))
            .clickable(onClick = onClick),
    ) {
        Icon(painterResource(R.drawable.more_horiz), contentDescription = stringResource(R.string.social_more), tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun BoxScope.Message(text: String, onClick: (() -> Unit)? = null) {
    SocialText(
        text, 15.sp, color = SocialColors.Soft, weight = FontWeight.Medium, maxLines = 3,
        modifier = Modifier.align(Alignment.Center).padding(32.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    )
}

// opens albums, artists, youtube playlists and mochy shared playlists directly inside the app
private fun openShare(
    navController: NavController,
    context: android.content.Context,
    sharedPlaylists: SharedPlaylists,
    share: SocialShare,
) {
    when (share.kind) {
        "album" -> navController.navigate("album/${share.ref}")
        "artist" -> navController.navigate("artist/${share.ref}")
        else -> if (YouTubePlaylistRef.matches(share.ref)) {
            navController.navigate("online_playlist/${share.ref}")
        } else {
            TopToaster.show(context.getString(R.string.playlist_opening), iconRes = R.drawable.queue_music)
            sharedPlaylists.openSoon(share.ref) { result ->
                when (result) {
                    is SharedResult.Ready -> navController.navigate("local_playlist/${result.playlistId}")
                    is SharedResult.Refused -> TopToaster.error(
                        context.getString(
                            if (result.code == com.mochyy.mochymusic.social.OfficialApp.UnofficialCode) R.string.socials_unofficial
                            else R.string.playlist_open_failed,
                        ),
                    )
                    SharedResult.Offline -> TopToaster.error(context.getString(R.string.socials_offline))
                }
            }
        }
    }
}
