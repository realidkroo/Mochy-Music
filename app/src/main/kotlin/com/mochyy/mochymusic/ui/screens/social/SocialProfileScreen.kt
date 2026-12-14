// a social profile, yours or someone else's (mockups open-2, open-3 and the follow screenshot)

package com.mochyy.mochymusic.ui.screens.social

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backend.ServiceLinkResolver
import com.mochyy.mochymusic.social.SocialProfile
import com.mochyy.mochymusic.social.SocialShare
import com.mochyy.mochymusic.ui.component.DefaultDialog
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.Material3MenuGroup
import com.mochyy.mochymusic.ui.component.Material3MenuItemData
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.screens.audiolab.LabBackButton
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.viewmodels.ProfileEvent
import com.mochyy.mochymusic.viewmodels.ProfileLoad
import com.mochyy.mochymusic.viewmodels.SocialProfileViewModel

@Composable
fun SocialProfileScreen(
    navController: NavController,
    onListenTogether: ((local: Boolean) -> Unit)? = null,
    viewModel: SocialProfileViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val load by viewModel.profile.collectAsState()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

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
                // the socials page turns back into its sign-in by itself; a profile opened on its own just closes
                ProfileEvent.Deleted, ProfileEvent.SignedOut ->
                    if (navController.currentDestination?.route != SocialRoutes.Socials) navController.navigateUp()
            }
        }
    }

    val ready = (load as? ProfileLoad.Ready)?.profile
    val actions = ready?.let { profile ->
        ProfileActions(
            openPeople = { kind -> navController.navigate(SocialRoutes.people(profile.handle, kind)) },
            openShare = { share -> openShare(navController, context, share) },
            copyLink = {
                ServiceLinkResolver.copyToClipboard(context, profile.name, profile.url)
                TopToaster.show(context.getString(R.string.link_copied), iconRes = R.drawable.link)
            },
            follow = viewModel::toggleFollow,
            edit = { navController.navigate(SocialRoutes.Edit) },
            signOut = viewModel::signOut,
            delete = { confirmDelete = true },
            listenTogether = onListenTogether,
        )
    }

    val top = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    SocialPage {
        when (val state = load) {
            ProfileLoad.Loading -> CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.align(Alignment.Center).size(30.dp))
            ProfileLoad.Missing -> Message(stringResource(R.string.social_not_found))
            ProfileLoad.Offline -> Message(stringResource(R.string.socials_offline), onClick = viewModel::load)
            is ProfileLoad.Ready -> BoxWithConstraints(Modifier.fillMaxSize()) {
                if (maxWidth >= 840.dp) WideProfile(state.profile, actions!!, top, bottom)
                else PhoneProfile(state.profile, actions!!, bottom)
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = top + 14.dp)) {
            LabBackButton(onBack = { navController.navigateUp() })
            Spacer(Modifier.weight(1f))
            if (ready != null && actions != null) {
                MoreButton {
                    menuState.show {
                        Material3MenuGroup(items = profileMenu(ready, actions) { menuState.dismiss() })
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        DefaultDialog(
            onDismiss = { confirmDelete = false },
            title = { Text(stringResource(R.string.social_delete_title)) },
            buttons = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(android.R.string.cancel)) }
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.deleteProfile()
                }) { Text(stringResource(R.string.social_delete_confirm), color = Color(0xFFFF6B6B)) }
            },
        ) {
            Text(stringResource(R.string.social_delete_body))
        }
    }
}

@Composable
private fun PhoneProfile(profile: SocialProfile, actions: ProfileActions, bottom: androidx.compose.ui.unit.Dp) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom + 24.dp)) {
        item(key = "header", contentType = "header") { BannerHeader(profile.banner, profile.avatar) }
        item(key = "name", contentType = "name") { NameRow(profile, actions.copyLink) }
        item(key = "counts", contentType = "counts") { Counts(profile, actions.openPeople) }
        if (!profile.hidden) {
            item(key = "pill", contentType = "pill") {
                Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) { MainPill(profile, actions) }
            }
        }
        profile.time?.let { time ->
            item(key = "stats", contentType = "stats") {
                Column(Modifier.padding(top = 26.dp)) { StatsRow(time) }
            }
        }
        val listen = actions.listenTogether
        if (profile.self && listen != null) {
            item(key = "actions", contentType = "actions") {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp)) {
                    SocialText(stringResource(R.string.social_actions), 15.sp, color = Color(0xFFDADADF))
                    Spacer(Modifier.height(10.dp))
                    ActionTiles(listen)
                }
            }
        }
        item(key = "shelves", contentType = "shelves") { Shelves(profile, actions.openShare) }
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
            .background(Color(0xFF5E5E62).copy(alpha = 0.85f), CircleShape)
            .clickable(onClick = onClick),
    ) {
        Icon(painterResource(R.drawable.more_horiz), contentDescription = stringResource(R.string.social_more), tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Message(text: String, onClick: (() -> Unit)? = null) {
    SocialText(
        text, 15.sp, color = SocialColors.Soft, weight = FontWeight.Medium, maxLines = 3,
        modifier = Modifier.align(Alignment.Center).padding(32.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    )
}

// shared playlists open their mochy.fun page, albums and artists open in the app like any other
private fun openShare(navController: NavController, context: android.content.Context, share: SocialShare) {
    when (share.kind) {
        "album" -> navController.navigate("album/${share.ref}")
        "artist" -> navController.navigate("artist/${share.ref}")
        else -> openLink(context, "${com.mochyy.mochymusic.social.SocialServer.Official}/playlist/${share.ref}")
    }
}
