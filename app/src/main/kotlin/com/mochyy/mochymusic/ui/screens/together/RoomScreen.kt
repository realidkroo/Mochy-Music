// the room (mockup open-1), or first the seat picker (guideline-5) when the host turned on room based and you haven't sat down

package com.mochyy.mochymusic.ui.screens.together

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.together.RoomUi
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.screens.audiolab.LabBackButton
import com.mochyy.mochymusic.ui.screens.social.SocialAvatar
import com.mochyy.mochymusic.ui.screens.social.SocialPill
import com.mochyy.mochymusic.ui.screens.social.SocialText
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.viewmodels.TogetherViewModel

@Composable
fun RoomScreen(navController: NavController, viewModel: TogetherViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val room by viewModel.room.collectAsState()
    LaunchedEffect(viewModel) {
        viewModel.problems.collect { TopToaster.error(context.getString(problemText(it))) }
    }
    // the room ended or you left: back to where you came from
    LaunchedEffect(room == null) {
        if (room == null) navController.navigateUp()
    }
    val current = room ?: return
    val picking = current.roomBased && current.connected && current.me?.seat == null
    AnimatedContent(targetState = picking, transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) }, label = "room") { seatPicker ->
        if (seatPicker) SeatPicker(current, navController, viewModel) else RoomView(current, navController, viewModel)
    }
}

@Composable
private fun SeatPicker(room: RoomUi, navController: NavController, viewModel: TogetherViewModel) {
    TogetherPage(navController) {
        SocialText(stringResource(R.string.together_seat_title, room.code), 34.sp, weight = FontWeight.Bold, tracking = -0.045f)
        SocialText("${room.listening}/${room.size}", 64.sp, weight = FontWeight.Bold, tracking = -0.05f)
        Spacer(Modifier.height(6.dp))
        SocialText(stringResource(R.string.together_seat_welcome, room.host?.name ?: "?"), 13.sp, color = Color(0xFFB4B4BA), maxLines = 4)
        Spacer(Modifier.height(28.dp))
        SeatsCard(room.size, room.seats, room.members, room.memberId, color = TogetherColors.SeatsPlain, height = 210.dp, onPick = viewModel::pickSeat)
    }
}

@Composable
private fun RoomView(room: RoomUi, navController: NavController, viewModel: TogetherViewModel) {
    val top = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val track = room.state.track
    Box(Modifier.fillMaxSize().background(TogetherColors.Room)) {
        // the song's cover behind the top of the page, soft and fading into the room's colour
        if (track?.thumb != null) {
            AsyncImage(
                model = track.thumb,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
                    .then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(18.dp) else Modifier)
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.25f), 1f to TogetherColors.Room))
                    },
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = top + 14.dp, bottom = bottom + 24.dp),
        ) {
            LabBackButton(onBack = { navController.navigateUp() })
            Spacer(Modifier.height(18.dp))
            SocialAvatar(room.host?.avatar, 66.dp)
            Spacer(Modifier.height(10.dp))
            SocialText(stringResource(R.string.together_room_title, room.host?.name ?: "?"), 20.sp, weight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SocialAvatar(room.host?.avatar, 16.dp)
                SocialText(stringResource(R.string.together_host_tag, room.host?.name ?: ""), 12.sp, color = Color(0xFFCFCFD4), weight = FontWeight.Medium)
                if (!room.connected) SocialText("· " + stringResource(R.string.together_reconnecting), 12.sp, color = Color(0xFFFFB74D), weight = FontWeight.Medium)
            }
            Spacer(Modifier.height(20.dp))
            NowPlayingCard(room)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 14.dp)) {
                SocialText(room.listening.toString(), 58.sp, weight = FontWeight.Bold, tracking = -0.05f)
                Column {
                    SocialText(pluralStringResource(R.plurals.together_listeners, room.listening), 14.sp, color = Color(0xFFCFCFD4))
                    SocialText(stringResource(R.string.together_listening_to), 14.sp, color = Color(0xFFCFCFD4))
                }
            }
            if (room.roomBased) {
                SeatsCard(room.size, room.seats, room.members, room.memberId, onPick = viewModel::pickSeat)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF1C2526)).clickable { viewModel.setUse3d(!room.use3d) }.padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    SocialText(stringResource(R.string.together_use_3d), 14.sp, modifier = Modifier.weight(1f))
                    AppSwitch(checked = room.use3d, onCheckedChange = viewModel::setUse3d)
                }
            } else {
                // without seats everyone just sits together
                SeatsCard(room.members.size.coerceAtLeast(1), room.members.map { it.id }, room.members, room.memberId)
            }
            Spacer(Modifier.height(22.dp))
            SocialText(stringResource(R.string.together_room_code), 14.sp, color = Color(0xFFCFCFD4))
            SocialText("${room.code.take(3)} - ${room.code.drop(3)}", 56.sp, weight = FontWeight.ExtraBold, tracking = -0.04f)
            Spacer(Modifier.height(28.dp))
            SocialPill(
                stringResource(if (room.isHost) R.string.together_end else R.string.together_leave),
                onClick = viewModel::leave,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun NowPlayingCard(room: RoomUi) {
    val track = room.state.track
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.12f)).padding(16.dp),
    ) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF3F4A4C))) {
            if (track?.thumb != null) AsyncImage(track.thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)) {
            SocialText(track?.title ?: stringResource(R.string.together_nothing), 16.sp)
            SocialText(track?.artists?.joinToString(", ")?.takeIf { it.isNotBlank() } ?: stringResource(R.string.together_nothing_sub), 13.sp, color = Color(0xFFCFCFD4), weight = FontWeight.Medium)
        }
    }
}
