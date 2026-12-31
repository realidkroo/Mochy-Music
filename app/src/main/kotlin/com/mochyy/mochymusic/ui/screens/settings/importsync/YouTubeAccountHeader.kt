// YouTubeAccountHeader.kt

package com.mochyy.mochymusic.ui.screens.settings.importsync

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.RemoteFocus
import com.mochyy.mochymusic.ui.screens.profiles.ProfileLook
import com.mochyy.mochymusic.ui.theme.CircleShape

private val HeaderButton = Color(0xFF2C2C2E)

// the signed-in account across the top of the youtube page: picture, name and plan, the switch chevron, then when it last synced and the sync button
@Composable
internal fun YouTubeAccountHeader(
    name: String,
    isPremium: Boolean,
    avatarUrl: String?,
    lastSyncedText: String?,
    pendingCount: Int,
    syncing: Boolean,
    onSyncNow: () -> Unit,
    onSwitchAccount: () -> Unit,
    onCopyChannel: (() -> Unit)?,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (onCopyChannel != null) {
                            Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onCopyChannel)
                        } else Modifier,
                    ),
            ) {
                AccountCircle(avatarUrl, name, 64.dp)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(
                        text = name.ifBlank { stringResource(R.string.yt_sync_signed_in) },
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(if (isPremium) R.string.yt_account_premium else R.string.yt_account_free),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(HeaderButton)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = RemoteFocus, onClick = onSwitchAccount),
            ) {
                Icon(
                    painter = painterResource(R.drawable.expand_more),
                    contentDescription = stringResource(R.string.yt_accounts_switch_cd),
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            val synced = lastSyncedText?.let { stringResource(R.string.yt_integration_synced_ago, it) }
                ?: stringResource(R.string.yt_integration_never_synced)
            Text(
                text = if (pendingCount > 0) "$synced · ${stringResource(R.string.yt_integration_pending_badge, pendingCount)}" else synced,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            SyncPill(syncing = syncing, onClick = onSyncNow)
        }
    }
}

@Composable
private fun SyncPill(syncing: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(HeaderButton)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = RemoteFocus,
                enabled = !syncing,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        if (syncing) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
        Text(
            text = stringResource(R.string.yt_sync_now_title),
            color = Color.White.copy(alpha = if (syncing) 0.6f else 1f),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

// a channel's picture, or the first letter of its name while there's none, in the profile sheet's grey circle
@Composable
internal fun AccountCircle(url: String?, name: String, size: Dp, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(ProfileLook.Circle),
    ) {
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(
                text = name.trim().take(1).uppercase(),
                color = ProfileLook.CircleInk,
                fontSize = (size.value * 0.38f).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
