// shared colors, routes, server pill and error text for listen 2gather

package com.mochyy.mochymusic.ui.screens.together

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.together.RoomProblem
import com.mochyy.mochymusic.together.ServerCheck
import com.mochyy.mochymusic.together.TogetherServers
import com.mochyy.mochymusic.ui.screens.social.SocialText
import com.mochyy.mochymusic.ui.theme.CircleShape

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
    val Warning = Color(0xFFFFB340)
}

// shows a warning sign instead of green or red whenever an unofficial build is blocked by mochy's server
@Composable
internal fun ServerStatusMark(check: ServerCheck?) {
    if (check is ServerCheck.Blocked) {
        Icon(
            painter = painterResource(R.drawable.warning),
            contentDescription = null,
            tint = TogetherColors.Warning,
            modifier = Modifier.size(14.dp),
        )
    } else {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(
                    when (check) {
                        is ServerCheck.Ready -> TogetherColors.Reachable
                        ServerCheck.Unreachable -> TogetherColors.Unreachable
                        null -> Color(0xFF8A8A90)
                    },
                ),
        )
    }
}

// server status pill with reachability dot, or a warning sign when blocked on an unofficial build
@Composable
internal fun ServerPill(url: String, check: ServerCheck?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xFF3A3A3C))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        ServerStatusMark(check)
        SocialText(TogetherServers.label(url), 12.sp, color = Color(0xFFDADADF))
    }
}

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
        "unofficial_build" -> R.string.together_unofficial_app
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
