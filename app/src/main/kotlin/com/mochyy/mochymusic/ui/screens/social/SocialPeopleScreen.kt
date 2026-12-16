// a profile's followers, following or mutuals; tapping someone opens their profile, the pill follows them back

package com.mochyy.mochymusic.ui.screens.social

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.social.PeopleKind
import com.mochyy.mochymusic.social.SocialPerson
import com.mochyy.mochymusic.ui.screens.audiolab.LabBackButton
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.viewmodels.SocialPeopleViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

@Composable
fun SocialPeopleScreen(navController: NavController, viewModel: SocialPeopleViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val list = rememberLazyListState()
    // the next fifty load a few rows before the end, so scrolling never stops at a spinner
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .filter { it >= list.layoutInfo.totalItemsCount - 6 }
            .collect { viewModel.loadMore() }
    }
    val title = when (viewModel.kind) {
        PeopleKind.Followers -> R.string.social_followers_title
        PeopleKind.Following -> R.string.social_following_title
        PeopleKind.Mutuals -> R.string.social_mutuals_title
    }
    val empty = when (viewModel.kind) {
        PeopleKind.Followers -> R.string.social_no_followers
        PeopleKind.Following -> R.string.social_no_following
        PeopleKind.Mutuals -> R.string.social_no_mutuals
    }
    val top = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val myId = viewModel.myId

    SocialPage {
        LazyColumn(
            state = list,
            modifier = Modifier.align(Alignment.TopCenter).fillMaxSize().widthIn(max = 640.dp),
            contentPadding = PaddingValues(top = top + 14.dp, bottom = bottom + 24.dp),
        ) {
            item(key = "head", contentType = "head") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    LabBackButton(onBack = { navController.navigateUp() })
                    Spacer(Modifier.height(24.dp))
                    SocialText(stringResource(title), 34.sp, weight = FontWeight.Bold, tracking = -0.045f)
                    Spacer(Modifier.height(14.dp))
                }
            }
            items(state.people, key = { it.id }, contentType = { "person" }) { person ->
                PersonRow(
                    person = person,
                    isMe = person.id == myId,
                    onOpen = { navController.navigate(SocialRoutes.profile(person.handle)) },
                    onFollow = { viewModel.toggleFollow(person) },
                )
            }
            item(key = "foot", contentType = "foot") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    when {
                        state.loading -> CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
                        state.unofficial -> SocialText(stringResource(R.string.socials_unofficial), 14.sp, color = SocialColors.Soft, weight = FontWeight.Medium, maxLines = 3)
                        state.closed -> SocialText(stringResource(R.string.social_private_list), 14.sp, color = SocialColors.Soft, weight = FontWeight.Medium)
                        state.offline -> SocialText(stringResource(R.string.socials_offline), 14.sp, color = SocialColors.Soft, weight = FontWeight.Medium, maxLines = 3, modifier = Modifier.clickable(onClick = viewModel::loadMore))
                        state.people.isEmpty() -> SocialText(stringResource(empty), 14.sp, color = SocialColors.Soft, weight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

/** One person with their follow pill; the search page passes its own theme colours, social pages are always dark. */
@Composable
internal fun PersonRow(
    person: SocialPerson,
    isMe: Boolean,
    onOpen: () -> Unit,
    onFollow: () -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color = Color.White,
    softColor: Color = SocialColors.Soft,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        SocialAvatar(person.avatar, 46.dp)
        Column(Modifier.weight(1f)) {
            SocialText(person.name, 16.sp, color = textColor)
            SocialText(stringResource(R.string.social_handle, person.handle), 13.sp, color = softColor, weight = FontWeight.Medium)
        }
        if (!isMe) {
            SocialPill(
                text = stringResource(if (person.following) R.string.social_following_short else R.string.social_follow_short),
                onClick = onFollow,
                icon = if (person.following) R.drawable.check else R.drawable.add,
            )
        }
    }
}
