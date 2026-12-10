// ProfileQuickSheet.kt

package com.mochyy.mochymusic.ui.screens.profiles

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.constants.UsernameKey
import com.mochyy.mochymusic.profiles.MochyProfile
import com.mochyy.mochymusic.profiles.ProfileActions
import com.mochyy.mochymusic.profiles.Profiles
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.navigateToTab
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import com.mochyy.mochymusic.ui.player.menu.MenuRowSurface
import com.mochyy.mochymusic.ui.player.menu.MenuSurface
import com.mochyy.mochymusic.ui.screens.Screens
import com.mochyy.mochymusic.ui.screens.settings.SettingsListRoute
import com.mochyy.mochymusic.ui.screens.setup.onboarding.Onb
import com.mochyy.mochymusic.ui.screens.showEditHomeSheet
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.utils.rememberPreference
import kotlinx.coroutines.launch

/**
 * Opens the profile quick sheet on [PopupSheetState], which zooms out the current page behind a dark overlay.
 * [showEditHome] is true exclusively when triggered from the Home screen.
 */
fun PopupSheetState.showProfileQuickSheet(
    navController: NavController,
    showEditHome: Boolean,
) {
    var handle: PopupSheetHandle? = null
    handle = showWithHandle(
        fullBleed = true,
        topFade = false,
        surface = MenuSurface,
        tag = "profile_quick_sheet",
    ) {
        ProfileQuickSheetContent(
            popup = this@showProfileQuickSheet,
            handle = handle,
            navController = navController,
            showEditHome = showEditHome,
        )
    }
}

@Composable
private fun ProfileQuickSheetContent(
    popup: PopupSheetState,
    handle: PopupSheetHandle?,
    navController: NavController,
    showEditHome: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = LocalPlayerConnection.current?.service

    val profiles by Profiles.profiles.collectAsState()
    val activeId by Profiles.activeId.collectAsState()
    val activeProfile = profiles.firstOrNull { it.id == activeId } ?: Profiles.active()
    val otherProfiles = remember(profiles, activeId) { profiles.filter { it.id != activeId } }

    val (localUsername) = rememberPreference(UsernameKey, "")
    val (profilePicUri) = rememberPreference(ProfilePicUriKey, "")
    val activePhoto: Any? = remember(profilePicUri, activeProfile?.avatarPath) {
        profilePicUri.takeIf { it.isNotBlank() }?.let { if (it.contains("://")) it else "file://$it" }
            ?: activeProfile?.avatarPath?.let { "file://$it" }
    }
    val displayName = localUsername.ifBlank { activeProfile?.name.orEmpty() }
        .ifBlank { stringResource(R.string.profiles_unnamed) }

    var switchingId by remember { mutableStateOf<String?>(null) }

    fun performSwitch(profile: MochyProfile) {
        switchingId = profile.id
        handle?.setLocked(true)
        scope.launch { ProfileActions.switchTo(context, profile.id, player) }
    }

    fun requestSwitch(profile: MochyProfile) {
        if (switchingId != null) return
        if (profile.hasPasscode) {
            var unlockHandle: PopupSheetHandle? = null
            unlockHandle = popup.showWithHandle(fullBleed = true, surface = Onb.Page) {
                UnlockSheetContent(
                    profileId = profile.id,
                    onUnlocked = { unlocked ->
                        unlockHandle?.dismiss()
                        performSwitch(unlocked)
                    },
                    onCancel = { unlockHandle?.dismiss() },
                )
            }
        } else {
            performSwitch(profile)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars.exclude(WindowInsets.ime))
            .padding(top = sheetHandleRoom() + 2.dp, bottom = 18.dp)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Dotted-pattern profile hero card
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MenuRowSurface)
                .drawBehind {
                    val spacing = 18.dp.toPx()
                    val radius = 1.25.dp.toPx()
                    val dotColor = Color.White.copy(alpha = 0.08f)
                    var y = spacing * 0.65f
                    while (y < size.height) {
                        var x = spacing * 0.65f
                        while (x < size.width) {
                            drawCircle(color = dotColor, radius = radius, center = Offset(x, y))
                            x += spacing
                        }
                        y += spacing
                    }
                }
                .padding(horizontal = 20.dp, vertical = 26.dp),
        ) {
            ProfileCircle(
                profile = activeProfile,
                size = 76.dp,
                photo = activePhoto,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = displayName,
                color = Color.White,
                fontFamily = InterFontFamily,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.03).em,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(enabled = switchingId == null) {
                        popup.dismissAll()
                        navController.navigateToTab(Screens.Settings.route)
                    }
                    .padding(horizontal = 16.dp, vertical = 7.dp),
            ) {
                Text(
                    text = stringResource(R.string.profiles_mochy_page),
                    color = Color.White.copy(alpha = 0.92f),
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Home-exclusive Edit home action
        if (showEditHome) {
            QuickSheetActionRow(
                iconRes = R.drawable.edit,
                label = stringResource(R.string.profiles_edit_home),
                enabled = switchingId == null,
                onClick = { popup.showEditHomeSheet() },
            )
        }

        // Settings action
        QuickSheetActionRow(
            iconRes = R.drawable.settings,
            label = stringResource(R.string.settings),
            enabled = switchingId == null,
            onClick = {
                popup.dismissAll()
                navController.navigate(SettingsListRoute)
            },
        )

        // Local profile switcher group card
        if (otherProfiles.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MenuRowSurface),
            ) {
                otherProfiles.forEachIndexed { index, profile ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.08f),
                            thickness = 1.dp,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    SwitchProfileRow(
                        profile = profile,
                        busy = switchingId == profile.id,
                        enabled = switchingId == null,
                        onClick = { requestSwitch(profile) },
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickSheetActionRow(
    @DrawableRes iconRes: Int,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MenuRowSurface)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f)),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            color = Color.White,
            fontFamily = InterFontFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.02).em,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SwitchProfileRow(
    profile: MochyProfile,
    busy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val name = profile.name.ifBlank { stringResource(R.string.profiles_unnamed) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        ProfileCircle(profile = profile, size = 40.dp)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.profiles_switch_to),
                color = Color.White.copy(alpha = 0.55f),
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = name,
                color = Color.White,
                fontFamily = InterFontFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.02).em,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (busy) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
        } else if (profile.hasPasscode) {
            Icon(
                painter = painterResource(R.drawable.lock),
                contentDescription = stringResource(R.string.profiles_locked_cd),
                tint = Color.White.copy(alpha = 0.45f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
