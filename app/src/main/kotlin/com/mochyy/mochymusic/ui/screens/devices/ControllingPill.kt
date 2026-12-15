// floating pill over the mini player: shows active listen together listener avatars, or the remote device pill when steering another device

package com.mochyy.mochymusic.ui.screens.devices

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.di.SocialsEntryPoint
import com.mochyy.mochymusic.link.phone.PhoneLinkHost
import com.mochyy.mochymusic.link.remote.RemoteTarget
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.together.RoomUi
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState
import com.mochyy.mochymusic.ui.component.RemoteFocus
import com.mochyy.mochymusic.ui.component.pressBounce
import com.mochyy.mochymusic.ui.screens.together.showRoomSheet
import com.mochyy.mochymusic.ui.theme.CircleShape
import dagger.hilt.android.EntryPointAccessors

private val PillSurface = Color(0xFF1C1C1F)
private val AvatarBlank = Color(0xFF3A3A3F)
private val AwayRed = Color(0xFFFF5C5C)

// floats over the mini player: active listen together replaces the pc pill with circular member avatars and no status dot
@Composable
fun ControllingPill(
    modifier: Modifier = Modifier,
    navController: NavController? = null,
) {
    val context = LocalContext.current
    val entry = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java)
    }
    val room by entry.together().room.collectAsState()
    val account by entry.socials().account.collectAsState()
    val sheets = LocalZoomOutOverlayState.current
    val menuState = LocalMenuState.current

    var shownRoom by remember { mutableStateOf<RoomUi?>(null) }
    LaunchedEffect(room) { room?.let { shownRoom = it } }

    // when a listen together session is active, show listener avatar circles in place of the remote device pill
    if (room != null) {
        val active = room ?: shownRoom
        val myFallback = (account as? SocialAccount.SignedIn)?.me?.avatar
        AnimatedVisibility(
            visible = !sheets.isVisible && !menuState.isVisible && active != null,
            enter = fadeIn(tween(220)) + scaleIn(spring(dampingRatio = 0.7f, stiffness = 500f), initialScale = 0.6f),
            exit = fadeOut(tween(180)) + scaleOut(tween(200), targetScale = 0.6f),
            modifier = modifier,
        ) {
            val current = active ?: return@AnimatedVisibility
            val interaction = remember { MutableInteractionSource() }
            val ordered = remember(current.members) {
                current.members.sortedWith(compareByDescending<com.mochyy.mochymusic.together.RoomMember> { it.host }.thenBy { it.away }).take(4)
            }
            val avatars: List<String?> = if (ordered.isEmpty()) {
                listOf(myFallback)
            } else {
                ordered.map { m -> m.avatar ?: if (m.id == current.memberId) myFallback else null }
            }
            val face = 22.dp
            val step = 0.56f
            val hostName = current.host?.name ?: current.me?.name ?: "?"
            val label = stringResource(R.string.together_room_title, hostName)
            Box(
                Modifier
                    .semantics { contentDescription = label }
                    .pressBounce(interaction, pressedScale = 0.92f)
                    .clip(CircleShape)
                    .background(PillSurface)
                    .clickable(interactionSource = interaction, indication = RemoteFocus) { menuState.showRoomSheet(navController) }
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.size(width = face + face * step * (avatars.size - 1).coerceAtLeast(0), height = face)) {
                    avatars.forEachIndexed { index, url ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(face)
                                .graphicsLayer { translationX = index * face.toPx() * step }
                                .clip(CircleShape)
                                .background(AvatarBlank)
                                .border(1.5.dp, PillSurface, CircleShape),
                        ) {
                            if (url != null) {
                                AsyncImage(
                                    model = url,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                )
                            } else {
                                Icon(
                                    painterResource(R.drawable.person),
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    // stay completely dormant while no device is paired so opening the app never boots phone link
    val hostLive by PhoneLinkHost.instantiated.collectAsState()
    val hasLink = remember(context, hostLive) { hostLive || PhoneLinkHost.hasPairedDevices(context) }
    if (!hasLink) return
    val link = rememberDevicesLink()
    val target by link.remote.target.collectAsState()
    val reachable by link.remote.reachable.collectAsState()
    // the icon stays put while the pill shrinks away
    var shown by remember { mutableStateOf<RemoteTarget?>(null) }
    LaunchedEffect(target) { target?.let { shown = it } }

    AnimatedVisibility(
        // steps aside while a sheet is up: it floats over the sheet, so a tap on it both closed the sheet as an outside tap and opened another, stacking them
        visible = target != null && !sheets.isVisible,
        enter = fadeIn(tween(220)) + scaleIn(spring(dampingRatio = 0.7f, stiffness = 500f), initialScale = 0.6f),
        exit = fadeOut(tween(180)) + scaleOut(tween(200), targetScale = 0.6f),
        modifier = modifier,
    ) {
        val device = target ?: shown ?: return@AnimatedVisibility
        val interaction = remember { MutableInteractionSource() }
        val label = stringResource(R.string.remote_controlling, device.name)
        Row(
            Modifier
                .semantics { contentDescription = label }
                .pressBounce(interaction, pressedScale = 0.92f)
                .clip(CircleShape)
                .background(PillSurface)
                .clickable(interactionSource = interaction, indication = RemoteFocus) { sheets.showDeviceSheet(link, device.id) }
                .padding(start = 10.dp, end = 9.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(device.kind.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(7.dp).clip(CircleShape).background(if (reachable) LiveGreen else AwayRed))
        }
    }
}
