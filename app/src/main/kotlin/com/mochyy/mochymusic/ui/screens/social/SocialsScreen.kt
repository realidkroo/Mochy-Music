// the socials page: signed out it offers discord and the listen together ways in; signed in it's your own profile

package com.mochyy.mochymusic.ui.screens.social

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.mochyy.mochymusic.social.PeopleKind
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.social.SocialProblem
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.screens.audiolab.LabBackButton
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.viewmodels.SocialsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object SocialRoutes {
    const val Socials = "socials"
    const val Profile = "social_profile/{handle}"
    const val Edit = "social_profile_edit"
    const val People = "social_people/{handle}/{list}"
    const val PrivacyUrl = "https://mochy.fun/privacy.html"

    fun profile(handle: String) = "social_profile/${Uri.encode(handle)}"

    fun people(handle: String, kind: PeopleKind) = "social_people/${Uri.encode(handle)}/${kind.wire}"
}

/** [onListenTogether] opens listen 2gather, on the same wi-fi when its flag is true; null hides the way in. */
@Composable
fun SocialsScreen(
    navController: NavController,
    onListenTogether: ((local: Boolean) -> Unit)? = null,
    viewModel: SocialsViewModel = hiltViewModel(),
) {
    val account by viewModel.account.collectAsState()
    Crossfade(targetState = account is SocialAccount.SignedIn, animationSpec = tween(260), label = "socials") { signedIn ->
        if (signedIn) {
            SocialProfileScreen(navController = navController, onListenTogether = onListenTogether)
        } else {
            SocialsLanding(account, navController, viewModel, onListenTogether)
        }
    }
}

@Composable
private fun SocialsLanding(
    account: SocialAccount,
    navController: NavController,
    viewModel: SocialsViewModel,
    onListenTogether: ((Boolean) -> Unit)?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val problem = (account as? SocialAccount.Failed)?.problem
    LaunchedEffect(problem) {
        if (problem != null) TopToaster.error(context.getString(problemText(problem)))
    }
    // back from the browser without an answer: give the redirect a moment to land before the card goes back to its button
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
    SocialPage(dots = false) {
        Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = top + 14.dp)) {
            LabBackButton(onBack = { navController.navigateUp() })
            Spacer(Modifier.height(30.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SocialText(stringResource(R.string.socials_title), 34.sp, weight = FontWeight.Bold, tracking = -0.04f, modifier = Modifier.weight(1f))
                SocialPill(
                    text = stringResource(R.string.socials_privacy),
                    icon = null,
                    onClick = { openLink(context, SocialRoutes.PrivacyUrl) },
                )
            }
            Spacer(Modifier.height(22.dp))
            DiscordCard(connecting = account is SocialAccount.Connecting, onClick = ::signIn)
            if (onListenTogether != null) {
                Spacer(Modifier.height(16.dp))
                SocialText(stringResource(R.string.socials_or_listen), 12.sp, modifier = Modifier.padding(bottom = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SocialTile(R.drawable.connect_people, stringResource(R.string.socials_third_party), { onListenTogether(false) }, Modifier.weight(1f), height = 70.dp)
                    SocialTile(R.drawable.connect_people, stringResource(R.string.socials_local), { onListenTogether(true) }, Modifier.weight(1f), height = 70.dp)
                }
            }
        }
    }
}

@Composable
private fun DiscordCard(connecting: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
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

internal fun problemText(problem: SocialProblem): Int = when (problem) {
    SocialProblem.Offline -> R.string.socials_offline
    SocialProblem.Discord -> R.string.socials_discord_failed
    SocialProblem.Server -> R.string.socials_server_failed
}

internal fun openLink(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
