// pieces the listen 2gather pages share: the seat card with its L and R, the server pill and its dot, and what each problem says

package com.mochyy.mochymusic.ui.screens.together

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.together.RoomMember
import com.mochyy.mochymusic.together.RoomProblem
import com.mochyy.mochymusic.together.TogetherServers
import com.mochyy.mochymusic.ui.screens.social.SocialAvatar
import com.mochyy.mochymusic.ui.screens.social.SocialText
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape

object TogetherRoutes {
    const val Hub = "together?local={local}"
    const val Create = "together_create?local={local}"
    const val Join = "together_join?local={local}"
    const val Room = "together_room"

    fun hub(local: Boolean) = "together?local=$local"

    fun create(local: Boolean) = "together_create?local=$local"

    fun join(local: Boolean) = "together_join?local=$local"
}

internal object TogetherColors {
    val Sheet = Color(0xFF1E1E1E)
    val Tile = Color(0xFF444446)
    val Seats = Color(0xFF283233)
    val SeatsPlain = Color(0xFF262628)
    val Room = Color(0xFF0B1214)
    val FreeSeat = Color(0xFFD9D9D9)
    val Taken = Color(0xFF59646A)
    val Reachable = Color(0xFF4CD964)
    val Unreachable = Color(0xFFFF5A52)
}

/**
 * The seats in a row from left to right, like the room's mockups. [onPick] makes free seats tappable;
 * a seated member shows their picture, yours gets a ring, and a seat springs in when someone sits.
 */
@Composable
internal fun SeatsCard(
    size: Int,
    seats: List<String?>,
    members: List<RoomMember>,
    myId: String?,
    modifier: Modifier = Modifier,
    color: Color = TogetherColors.Seats,
    height: Dp = 190.dp,
    onPick: ((Int) -> Unit)? = null,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(18.dp))
            .background(color),
    ) {
        SideTag("L", Modifier.align(Alignment.TopStart).padding(14.dp))
        SideTag("R", Modifier.align(Alignment.TopEnd).padding(14.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 18.dp, start = 12.dp, end = 12.dp),
        ) {
            repeat(size) { index ->
                val member = seats.getOrNull(index)?.let { id -> members.firstOrNull { it.id == id } }
                Seat(member, mine = member != null && member.id == myId, onPick = onPick?.takeIf { member == null }?.let { pick -> { pick(index) } })
            }
        }
    }
}

@Composable
private fun Seat(member: RoomMember?, mine: Boolean, onPick: (() -> Unit)?) {
    // read in the layer, so the spring never recomposes the row
    val scale by animateFloatAsState(if (member != null) 1f else 0.9f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow), label = "seat")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(56.dp)) {
        Box(
            Modifier
                .size(50.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .then(if (mine) Modifier.border(2.dp, Color.White, CircleShape) else Modifier)
                .clip(CircleShape)
                .background(if (member == null) TogetherColors.FreeSeat else TogetherColors.Taken)
                .then(if (onPick != null) Modifier.clickable(onClick = onPick) else Modifier),
        ) {
            if (member != null) SocialAvatar(member.avatar, 50.dp)
        }
        Spacer(Modifier.height(6.dp))
        SocialText(member?.name ?: "", 10.sp, color = Color(0xFFCFCFD4), weight = FontWeight.Medium)
    }
}

@Composable
private fun SideTag(text: String, modifier: Modifier) {
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(24.dp).background(Color(0xFF1C2223), CircleShape)) {
        SocialText(text, 10.sp, weight = FontWeight.Bold)
    }
}

/** The server pill: its address and a dot, green when it answered with the same protocol, red when it didn't. */
@Composable
internal fun ServerPill(url: String, reachable: Boolean?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xFF3A3A3C))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Box(
            Modifier
                .size(10.dp)
                .background(
                    when (reachable) {
                        true -> TogetherColors.Reachable
                        false -> TogetherColors.Unreachable
                        null -> Color(0xFF8A8A90)
                    },
                    CircleShape,
                ),
        )
        SocialText(TogetherServers.label(url), 12.sp, color = Color(0xFFDADADF))
    }
}

/** The words for a problem with a room; null for one the page shows another way. */
internal fun problemText(problem: RoomProblem): Int = when (problem) {
    RoomProblem.Offline -> R.string.together_offline
    RoomProblem.CantPlay -> R.string.together_cant_play
    is RoomProblem.Ended -> when (problem.reason) {
        "host_left" -> R.string.together_host_left
        "kicked" -> R.string.together_kicked
        "lost" -> R.string.together_lost
        else -> R.string.together_ended
    }
    is RoomProblem.Refused -> when (problem.code) {
        "not_member", "member_stale" -> R.string.together_not_member
        "signed_out" -> R.string.together_signed_out
        "no_such_room", "no_room" -> R.string.together_no_room
        "room_full" -> R.string.together_room_full
        "bad_password" -> R.string.together_bad_password
        "too_many_rooms" -> R.string.together_too_many
        "seat_taken" -> R.string.together_seat_taken
        else -> R.string.together_offline
    }
}
