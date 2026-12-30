// the socials page: signed out it offers discord and listen together; signed in it's your own social profile

package com.mochyy.mochymusic.ui.screens.social

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.Crossfade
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.SimulateForkKey
import com.mochyy.mochymusic.di.SocialsEntryPoint
import com.mochyy.mochymusic.modules.browser.StoreSignature
import com.mochyy.mochymusic.social.PeopleKind
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.social.SocialProblem
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.showPasteTokenSheet
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.screens.audiolab.LabBackButton
import com.mochyy.mochymusic.ui.screens.profile.ProfileMorphState
import com.mochyy.mochymusic.ui.screens.profile.reveal
import com.mochyy.mochymusic.ui.screens.together.TogetherColors
import com.mochyy.mochymusic.ui.screens.together.showRoomSheet
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.viewmodels.SocialsViewModel
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object SocialRoutes {
    const val Socials = "socials"
    const val Profile = "social_profile/{handle}"
    const val Edit = "social_profile_edit"
    const val People = "social_people/{handle}/{list}"
    const val PrivacyUrl = "https://mochy.fun/privacy.html"
    const val OfficialReleasesUrl = "https://github.com/realidkroo/Mochy-Music/releases"

    fun profile(handle: String) = "social_profile/${Uri.encode(handle)}"

    fun people(handle: String, kind: PeopleKind) = "social_people/${Uri.encode(handle)}/${kind.wire}"
}

@Composable
fun SocialsScreen(
    navController: NavController,
    onListenTogether: ((local: Boolean) -> Unit)? = null,
    viewModel: SocialsViewModel = hiltViewModel(),
) = SocialsContent(
    navController = navController,
    onListenTogether = onListenTogether,
    onClose = null,
    morphState = null,
    viewModel = viewModel,
)

@Composable
internal fun SocialsContent(
    navController: NavController,
    onListenTogether: ((local: Boolean) -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    morphState: ProfileMorphState? = null,
    viewModel: SocialsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val account by viewModel.account.collectAsState()
    val (simulateFork) = rememberPreference(SimulateForkKey, false)
    val officialBuild = remember(context) { StoreSignature.isOfficial(context) }
    val blocked = !officialBuild || simulateFork || (account as? SocialAccount.Failed)?.problem == SocialProblem.Unofficial
    Crossfade(targetState = !blocked && account is SocialAccount.SignedIn, animationSpec = tween(260), label = "socials") { signedIn ->
        if (signedIn) {
            SocialProfileContent(
                navController = navController,
                onListenTogether = onListenTogether,
                onClose = onClose,
                morphState = morphState,
            )
        } else {
            SocialsLanding(account, blocked, navController, viewModel, onListenTogether, onClose, morphState)
        }
    }
}

@Composable
private fun SocialsLanding(
    account: SocialAccount,
    blocked: Boolean,
    navController: NavController,
    viewModel: SocialsViewModel,
    onListenTogether: ((Boolean) -> Unit)?,
    onClose: (() -> Unit)?,
    morphState: ProfileMorphState?,
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val scope = rememberCoroutineScope()
    val activeRoom by remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java).together()
    }.room.collectAsState()
    val problem = (account as? SocialAccount.Failed)?.problem
    LaunchedEffect(problem, blocked) {
        if (problem != null && !(blocked && problem == SocialProblem.Unofficial)) {
            TopToaster.error(context.getString(problemText(problem)))
        }
    }
    // back from the browser without an answer: give the redirect a moment to land before resetting the button
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch {
            delay(1_500)
            viewModel.cancelWaiting()
        }
    }

    fun signIn() {
        scope.launch {
            val uri = viewModel.signIn() ?: return@launch
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: ActivityNotFoundException) {
                viewModel.cancelWaiting()
                Toast.makeText(context, context.getString(R.string.discord_no_browser_toast), Toast.LENGTH_LONG).show()
            }
        }
    }

    val top = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val backAction: () -> Unit = onClose ?: { navController.navigateUp() }
    SocialPage(dots = false, transparent = morphState != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .padding(start = 16.dp, end = 16.dp, top = top + 14.dp),
            ) {
                Box(morphState?.let { Modifier.reveal(it, row = 0) } ?: Modifier) {
                    LabBackButton(onBack = backAction)
                }
                Spacer(Modifier.height(30.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = morphState?.let { Modifier.reveal(it, row = 1) } ?: Modifier,
                ) {
                    SocialText(stringResource(R.string.socials_title), 34.sp, weight = FontWeight.Bold, tracking = -0.04f, modifier = Modifier.weight(1f))
                    SocialPill(
                        text = stringResource(R.string.socials_privacy),
                        icon = null,
                        onClick = { openLink(context, SocialRoutes.PrivacyUrl) },
                    )
                }
                Spacer(Modifier.height(22.dp))
                val (localUsername) = rememberPreference(com.mochyy.mochymusic.constants.UsernameKey, "")
                val activeAccount = com.mochyy.mochymusic.utils.NavidromeAccount.rememberCurrent(
                    localUsername = localUsername,
                    guestLabel = stringResource(R.string.ui_account_guest),
                )
                if (blocked) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = (morphState?.let { Modifier.reveal(it, row = 2) } ?: Modifier)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF232325))
                            .clickable {
                                onClose?.invoke()
                                navController.navigate("integration/${com.mochyy.mochymusic.module.ServiceIds.NAVIDROME}")
                            }
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.provider_navidrome),
                            contentDescription = null,
                            tint = if (activeAccount.signedInNavidrome) Color(0xFF0084FF) else Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(32.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            SocialText(
                                text = activeAccount.displayName,
                                size = 18.sp,
                                weight = FontWeight.Bold,
                            )
                            SocialText(
                                text = if (activeAccount.signedInNavidrome) {
                                    "${activeAccount.subtitle} • Tap to manage"
                                } else {
                                    "Offline Guest account • Tap to connect Navidrome"
                                },
                                size = 12.sp,
                                color = Color(0xFF9A9AA0),
                                weight = FontWeight.Medium,
                            )
                        }
                    }
                } else {
                    Column(morphState?.let { Modifier.reveal(it, row = 2) } ?: Modifier) {
                        DiscordCard(
                            connecting = account is SocialAccount.Connecting,
                            onClick = ::signIn,
                        )
                        // for a phone that didn't come back from discord's page, the code it shows goes in here
                        if (account !is SocialAccount.Connecting) {
                            Spacer(Modifier.height(10.dp))
                            SocialPill(
                                text = stringResource(R.string.paste_token_title),
                                icon = null,
                                onClick = { menuState.showPasteTokenSheet { code -> viewModel.pasteCode(code) } },
                            )
                        }
                    }
                }
                val liveRoom = activeRoom
                if (liveRoom != null || onListenTogether != null) {
                    Spacer(Modifier.height(16.dp))
                    Column(morphState?.let { Modifier.reveal(it, row = 3) } ?: Modifier) {
                        if (liveRoom != null) {
                            ActiveRoomCard(room = liveRoom, myAvatarFallback = null, onClick = { menuState.showRoomSheet(navController) })
                        } else if (onListenTogether != null) {
                            SocialText(stringResource(R.string.socials_or_listen), 12.sp, modifier = Modifier.padding(bottom = 8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SocialTile(R.drawable.connect_people, stringResource(R.string.socials_third_party), { onListenTogether(false) }, Modifier.weight(1f), height = 70.dp)
                                SocialTile(R.drawable.connect_people, stringResource(R.string.socials_local), { onListenTogether(true) }, Modifier.weight(1f), height = 70.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscordCard(connecting: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(78.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF232325))
            .clickable(enabled = !connecting, onClick = onClick)
            .padding(horizontal = 26.dp),
    ) {
        if (connecting) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
        } else {
            Icon(painterResource(R.drawable.discord), contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
        }
        SocialText(stringResource(if (connecting) R.string.socials_connecting else R.string.socials_login_discord), 15.sp)
    }
}

@Composable
private fun SocialForkCard(onGetOfficial: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF232325))
            .padding(20.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.warning),
                contentDescription = null,
                tint = TogetherColors.Warning,
                modifier = Modifier.size(28.dp),
            )
            SocialText(stringResource(R.string.socials_fork_title), 18.sp, weight = FontWeight.Bold)
        }
        SocialText(stringResource(R.string.socials_unofficial), 13.sp, color = Color(0xFFB4B4BA), weight = FontWeight.Medium, maxLines = 3)
        SocialPill(
            text = stringResource(R.string.module_store_fork_get),
            onClick = onGetOfficial,
            icon = null,
            color = Color.White,
            ink = Color.Black,
        )
    }
}

internal fun problemText(problem: SocialProblem): Int = when (problem) {
    SocialProblem.Offline -> R.string.socials_offline
    SocialProblem.Discord -> R.string.socials_discord_failed
    SocialProblem.Server -> R.string.socials_server_failed
    SocialProblem.Unofficial -> R.string.socials_unofficial
}

internal fun openLink(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
