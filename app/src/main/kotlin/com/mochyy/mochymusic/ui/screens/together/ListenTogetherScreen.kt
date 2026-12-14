// listen 2gather (mockup guideline-1): your picture, the server pill, join or make a room, and how servers work

package com.mochyy.mochymusic.ui.screens.together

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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.together.TogetherServers
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.screens.audiolab.LabBackButton
import com.mochyy.mochymusic.ui.screens.social.SocialAvatar
import com.mochyy.mochymusic.ui.screens.social.SocialPill
import com.mochyy.mochymusic.ui.screens.social.SocialText
import com.mochyy.mochymusic.ui.screens.social.SocialTile
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.viewmodels.SocialsViewModel
import com.mochyy.mochymusic.viewmodels.TogetherViewModel

@Composable
fun ListenTogetherScreen(
    navController: NavController,
    local: Boolean,
    viewModel: TogetherViewModel = hiltViewModel(),
    socialsViewModel: SocialsViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val room by viewModel.room.collectAsState()
    val selected by viewModel.selected.collectAsState()
    val health by viewModel.health.collectAsState()
    val account by socialsViewModel.account.collectAsState()
    val avatar = (account as? SocialAccount.SignedIn)?.me?.avatar

    // already in a room: this page is only the way back to it
    LaunchedEffect(room != null) {
        if (room != null) navController.navigate(TogetherRoutes.Room)
    }
    LaunchedEffect(selected, local) { if (!local) viewModel.checkHealth(selected) }

    val top = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize().background(TogetherColors.Sheet)) {
        Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = top + 14.dp, bottom = bottom + 20.dp)) {
            LabBackButton(onBack = { navController.navigateUp() })
            Spacer(Modifier.height(22.dp))
            SocialAvatar(avatar, 86.dp)
            Spacer(Modifier.height(18.dp))
            SocialText(stringResource(R.string.together_title), 34.sp, weight = FontWeight.Bold, tracking = -0.045f)
            Spacer(Modifier.height(8.dp))
            if (local) {
                SocialPill(stringResource(R.string.socials_local), onClick = {}, icon = R.drawable.wifi_proxy)
            } else {
                ServerPill(selected, reachable = if (selected in health) health[selected] != null else null) {
                    menuState.show(surface = TogetherColors.Sheet) { ServerSheet(viewModel) }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SocialTile(R.drawable.connect_people, stringResource(R.string.together_join), { navController.navigate(TogetherRoutes.join(local)) }, Modifier.weight(1f), height = 70.dp, color = TogetherColors.Tile)
                SocialTile(R.drawable.connect_people, stringResource(R.string.together_make), { navController.navigate(TogetherRoutes.create(local)) }, Modifier.weight(1f), height = 70.dp, color = TogetherColors.Tile)
            }
            Spacer(Modifier.weight(1f))
            if (!local) SocialText(stringResource(R.string.together_footer), 11.sp, color = Color(0xFFB4B4BA), weight = FontWeight.SemiBold, maxLines = 8)
        }
    }
}

// the servers this phone knows; tapping one uses it, the field adds another
@Composable
private fun ServerSheet(viewModel: TogetherViewModel) {
    val context = LocalContext.current
    val servers by viewModel.serverList.collectAsState()
    val selected by viewModel.selected.collectAsState()
    val health by viewModel.health.collectAsState()
    var typed by remember { mutableStateOf("") }
    LaunchedEffect(servers) { servers.forEach { if (it !in health) viewModel.checkHealth(it) } }

    fun add() {
        if (viewModel.addServer(typed)) typed = "" else TopToaster.error(context.getString(R.string.together_server_bad))
    }

    Column(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 6.dp, bottom = 26.dp)) {
        SocialText(stringResource(R.string.together_servers), 28.sp, weight = FontWeight.Bold, tracking = -0.04f)
        Spacer(Modifier.height(14.dp))
        for (url in servers) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(com.mochyy.mochymusic.ui.theme.RoundedCornerShape(14.dp))
                    .background(if (url == selected) Color(0xFF3A3A3C) else Color.Transparent)
                    .clickable { viewModel.select(url) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                val reachable = if (url in health) health[url] != null else null
                Box(
                    Modifier.size(10.dp).background(
                        when (reachable) {
                            true -> TogetherColors.Reachable
                            false -> TogetherColors.Unreachable
                            null -> Color(0xFF8A8A90)
                        },
                        CircleShape,
                    ),
                )
                Column(Modifier.weight(1f)) {
                    SocialText(health[url]?.name?.takeIf { it.isNotBlank() } ?: TogetherServers.label(url), 15.sp)
                    if (url != TogetherServers.Official) SocialText(stringResource(R.string.socials_third_party), 11.sp, color = Color(0xFF9A9AA0), weight = FontWeight.Medium)
                }
                if (url != TogetherServers.Official) {
                    SocialText(stringResource(R.string.together_remove_server), 12.sp, color = Color(0xFFFF8A80), modifier = Modifier.clickable { viewModel.removeServer(url) })
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BasicTextField(
                value = typed,
                onValueChange = { typed = it.take(200) },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontFamily = InterFontFamily, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                decorationBox = { field ->
                    Box {
                        if (typed.isEmpty()) SocialText(stringResource(R.string.together_server_hint), 15.sp, color = Color(0xFF8A8A90))
                        field()
                    }
                },
                modifier = Modifier.weight(1f).clip(CircleShape).background(Color(0xFF4A4A4C)).padding(horizontal = 18.dp, vertical = 12.dp),
            )
            SocialPill(stringResource(R.string.together_add_server), ::add)
        }
    }
}
