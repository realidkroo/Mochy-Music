// YouTubeAccountsSheet.kt

package com.mochyy.mochymusic.ui.screens.settings.importsync

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.catalog.CatalogAccount
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.RemoteFocus
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import com.mochyy.mochymusic.ui.screens.profiles.ProfileRowSurface
import com.mochyy.mochymusic.ui.screens.setup.onboarding.Onb
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.viewmodels.ImportSyncViewModel

private val RowStrip = Color(0xFF4F4F4F)

// the channels this youtube login can act as, in the profile sheet's look; a tap switches and the sheet closes
fun PopupSheetState.showYouTubeAccountsSheet(viewModel: ImportSyncViewModel) {
    viewModel.loadYouTubeAccounts()
    var handle: PopupSheetHandle? = null
    handle = showWithHandle(surface = Onb.Page) {
        YouTubeAccountsList(viewModel, onSwitched = { handle?.dismiss() })
    }
}

@Composable
private fun ColumnScope.YouTubeAccountsList(viewModel: ImportSyncViewModel, onSwitched: () -> Unit) {
    val accounts by viewModel.ytAccounts.collectAsState()
    val switching by viewModel.ytSwitchingTo.collectAsState()
    Column(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(top = sheetHandleRoom() + 8.dp, bottom = 22.dp)
            .padding(horizontal = 22.dp),
    ) {
        Text(
            stringResource(R.string.yt_accounts_title),
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 2.dp, bottom = 14.dp),
        )
        val list = accounts
        when {
            list == null -> Box(Modifier.fillMaxWidth().height(84.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
            }
            list.isEmpty() -> Text(
                stringResource(R.string.yt_accounts_none),
                color = Onb.Muted,
                fontSize = 14.sp,
                modifier = Modifier.padding(start = 2.dp, bottom = 8.dp),
            )
            else -> Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                list.forEach { account ->
                    AccountRow(
                        account = account,
                        busy = switching == account,
                        onClick = if (account.selected || switching != null) null else ({ viewModel.switchYouTubeAccount(account, onSwitched) }),
                    )
                }
            }
        }
    }
}

// one channel, built like a profile row: picture, name, its handle or email, and the card's side strip
@Composable
private fun AccountRow(account: CatalogAccount, busy: Boolean, onClick: (() -> Unit)?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(ProfileRowSurface)
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = RemoteFocus, onClick = onClick)
                } else Modifier,
            ),
    ) {
        Spacer(Modifier.width(16.dp))
        Box(contentAlignment = Alignment.Center) {
            AccountCircle(account.thumbnailUrl, account.name, 50.dp)
            if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(
                account.name,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            (account.handle ?: account.email)?.let { line ->
                Text(
                    line,
                    color = Onb.Muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (account.selected) {
            Icon(
                painterResource(R.drawable.check),
                contentDescription = stringResource(R.string.yt_accounts_current_cd),
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
        }
        Box(Modifier.width(22.dp).fillMaxHeight().background(RowStrip))
    }
}
