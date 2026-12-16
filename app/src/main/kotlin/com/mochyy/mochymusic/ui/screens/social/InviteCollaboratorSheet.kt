// invite collaborator (mockup guideline-4): an hour-long link with a copy button; the playlist goes onto mochy's server first if it isn't there yet

package com.mochyy.mochymusic.ui.screens.social

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backend.ServiceLinkResolver
import com.mochyy.mochymusic.social.InviteReply
import com.mochyy.mochymusic.social.SocialReply
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.theme.CircleShape

private sealed interface InviteState {
    data object Making : InviteState
    data class Ready(val url: String) : InviteState
    data class Failed(val message: Int, val signedOut: Boolean = false) : InviteState
}

/** [makeInvite] shares the playlist if needed and asks for a link; [openSocials] is for someone who isn't signed in yet. */
fun PopupSheetState.showInviteCollaboratorSheet(makeInvite: suspend () -> SocialReply<InviteReply>, openSocials: () -> Unit) {
    val popup = this
    show(surface = SocialColors.Sheet) {
        InviteCollaboratorContent(makeInvite) {
            popup.dismiss()
            openSocials()
        }
    }
}

@Composable
private fun InviteCollaboratorContent(makeInvite: suspend () -> SocialReply<InviteReply>, openSocials: () -> Unit) {
    val context = LocalContext.current
    var state by remember { mutableStateOf<InviteState>(InviteState.Making) }
    LaunchedEffect(Unit) {
        val reply = runCatching { makeInvite() }.getOrElse { SocialReply.Refused(0, "failed") }
        state = when (reply) {
            is SocialReply.Ok -> InviteState.Ready(reply.value.url)
            is SocialReply.Refused -> when (reply.code) {
                com.mochyy.mochymusic.social.OfficialApp.UnofficialCode -> InviteState.Failed(R.string.socials_unofficial)
                "signed_out" -> InviteState.Failed(R.string.playlist_share_signed_out, signedOut = true)
                "playlist_full" -> InviteState.Failed(R.string.playlist_invite_full)
                else -> InviteState.Failed(R.string.playlist_invite_failed)
            }
            SocialReply.Offline -> InviteState.Failed(R.string.playlist_invite_failed)
        }
    }

    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 28.dp)) {
        SocialText(stringResource(R.string.playlist_invite_title), 30.sp, weight = FontWeight.Bold, tracking = -0.045f)
        Spacer(Modifier.height(18.dp))
        when (val current = state) {
            InviteState.Making -> LinkField(stringResource(R.string.playlist_invite_making), onCopy = null)
            is InviteState.Ready -> LinkField(current.url) {
                ServiceLinkResolver.copyToClipboard(context, context.getString(R.string.playlist_invite_title), current.url)
                TopToaster.show(context.getString(R.string.link_copied), iconRes = R.drawable.link)
            }
            is InviteState.Failed -> {
                SocialText(stringResource(current.message), 14.sp, color = SocialColors.Soft, weight = FontWeight.Medium, maxLines = 3)
                if (current.signedOut) {
                    Spacer(Modifier.height(12.dp))
                    SocialPill(stringResource(R.string.socials_title), openSocials, icon = R.drawable.connect_people)
                }
            }
        }
        if (state !is InviteState.Failed) {
            Spacer(Modifier.height(10.dp))
            SocialText(stringResource(R.string.playlist_invite_expires), 12.sp, color = SocialColors.Faint)
        }
    }
}

// the grey pill holding the link, with the copy button at its end
@Composable
private fun LinkField(text: String, onCopy: (() -> Unit)?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(SocialColors.Field)
            .then(if (onCopy != null) Modifier.clickable(onClick = onCopy) else Modifier)
            .padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
    ) {
        SocialText(text, 14.sp, color = if (onCopy != null) Color.White else SocialColors.Soft, weight = FontWeight.Medium, modifier = Modifier.weight(1f))
        if (onCopy != null) {
            Icon(painterResource(R.drawable.content_copy), contentDescription = stringResource(R.string.playlist_copy_invite), tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}
