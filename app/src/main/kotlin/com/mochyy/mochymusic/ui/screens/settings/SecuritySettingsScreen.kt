// settings > security & privacy: the passcode lock, hiding from screenshots, blocking audio recording, allowing http and unverified script modules, all off until turned on

package com.mochyy.mochymusic.ui.screens.settings

import android.os.Build
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.BlockAudioCaptureKey
import com.mochyy.mochymusic.constants.DisableScreenshotKey
import com.mochyy.mochymusic.constants.AllowHttpKey
import com.mochyy.mochymusic.constants.AllowLocalNetworkKey
import com.mochyy.mochymusic.modules.security.UnverifiedCode
import com.mochyy.mochymusic.profiles.Profiles
import com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState
import com.mochyy.mochymusic.ui.component.SettingsItem
import com.mochyy.mochymusic.ui.component.SubSettingsScaffold
import com.mochyy.mochymusic.ui.component.SubSettingsSearchBar
import com.mochyy.mochymusic.ui.screens.profiles.PasscodeChange
import com.mochyy.mochymusic.ui.screens.profiles.showBackupQuestionSheet
import com.mochyy.mochymusic.ui.screens.profiles.showPasscodeSheet
import com.mochyy.mochymusic.ui.screens.settings.modules.showAllowUnverifiedSheet
import com.mochyy.mochymusic.utils.rememberPreference

const val SecuritySettingsRoute = "security_settings"

@Composable
fun SecuritySettingsScreen(navController: NavController) {
    var query by remember { mutableStateOf("") }

    SubSettingsScaffold(
        title = stringResource(R.string.security_settings),
        onBack = { navController.navigateUp() },
        searchBar = { SubSettingsSearchBar(query = query, onQueryChange = { query = it }) },
    ) {
        SettingsSection(stringResource(R.string.security_section_lock), lockItems().matching(query))
        SettingsSection(stringResource(R.string.security_section_privacy), privacyItems().matching(query))
        SettingsSection(stringResource(R.string.security_section_network), networkItems().matching(query))
        SettingsSection(stringResource(R.string.security_section_modules), moduleItems().matching(query))
        Spacer(Modifier.height(140.dp))
    }
}

// the same passcode a profile has, so it locks mochy at start through the who's listening screen
@Composable
private fun lockItems(): List<SettingsItem> {
    val overlay = LocalZoomOutOverlayState.current
    val profiles by Profiles.profiles.collectAsState()
    val activeId by Profiles.activeId.collectAsState()
    val active = profiles.firstOrNull { it.id == activeId } ?: return emptyList()
    val locked = active.hasPasscode
    return listOf(
        switchItem(
            key = "Passcode lock",
            title = stringResource(R.string.security_passcode_lock),
            icon = painterResource(R.drawable.lock),
            checked = locked,
            // the switch only moves once the sheet has set or removed the passcode
            onCheckedChange = { on -> overlay.showPasscodeSheet(active.id, if (on) PasscodeChange.Set else PasscodeChange.Remove) },
        ),
        linkItem(
            key = "Change passcode",
            title = stringResource(R.string.profiles_change_passcode),
            icon = painterResource(R.drawable.key),
            onClick = { overlay.showPasscodeSheet(active.id, PasscodeChange.Change) },
            visible = locked,
            isSubOption = true,
        ),
        linkItem(
            key = "Backup question",
            title = stringResource(if (active.hasBackupQuestion) R.string.profiles_change_backup_question else R.string.profiles_add_backup_question),
            icon = painterResource(R.drawable.info),
            onClick = { overlay.showBackupQuestionSheet(active.id) },
            visible = locked,
            isSubOption = true,
        ),
    )
}

@Composable
private fun privacyItems(): List<SettingsItem> {
    val (hidden, setHidden) = rememberPreference(DisableScreenshotKey, defaultValue = false)
    val (blockAudio, setBlockAudio) = rememberPreference(BlockAudioCaptureKey, defaultValue = false)
    return listOf(
        switchItem(
            key = "Hide from screenshots",
            title = stringResource(R.string.disable_screenshot),
            icon = painterResource(R.drawable.screenshot),
            checked = hidden,
            onCheckedChange = setHidden,
        ),
        // other apps can only record what's playing from android 10 on, so there's nothing to block before it
        switchItem(
            key = "Block audio recording",
            title = stringResource(R.string.security_block_audio),
            icon = painterResource(R.drawable.mic),
            checked = blockAudio,
            onCheckedChange = setBlockAudio,
            visible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
        ),
    )
}

@Composable
private fun networkItems(): List<SettingsItem> {
    val (allowHttp, setAllowHttp) = rememberPreference(AllowHttpKey, defaultValue = false)
    val (allowLocalNetwork, setAllowLocalNetwork) = rememberPreference(AllowLocalNetworkKey, defaultValue = false)
    return listOf(
        switchItem(
            key = "Allow HTTP",
            title = stringResource(R.string.security_allow_http),
            icon = painterResource(R.drawable.web_link),
            checked = allowHttp,
            onCheckedChange = setAllowHttp,
        ),
        switchItem(
            key = "Local network & Tailscale",
            title = stringResource(R.string.module_local_network),
            icon = painterResource(R.drawable.network_node),
            checked = allowLocalNetwork,
            onCheckedChange = setAllowLocalNetwork,
        ),
    )
}

// script modules signed by someone else stay blocked until the person types their way through two warnings, for a week or for good
@Composable
private fun moduleItems(): List<SettingsItem> {
    val context = LocalContext.current
    val overlay = LocalZoomOutOverlayState.current
    val until by UnverifiedCode.allowedUntil(context).collectAsState()
    val allowed = until > System.currentTimeMillis()
    val endsOn = remember(until) { if (!allowed || until == UnverifiedCode.Forever) "" else DateUtils.formatDateTime(context, until, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME) }
    return listOf(
        switchItem(
            key = "Allow untrusted script modules",
            title = stringResource(R.string.security_allow_unverified),
            icon = painterResource(R.drawable.puzzle),
            checked = allowed,
            // turning it on only sticks once both warnings have their yes, turning it off needs nothing
            onCheckedChange = { on ->
                if (on) overlay.showAllowUnverifiedSheet { forAWeek -> UnverifiedCode.allow(context, forAWeek) } else UnverifiedCode.turnOff(context)
            },
            description = when {
                !allowed -> stringResource(R.string.security_allow_unverified_off)
                until == UnverifiedCode.Forever -> stringResource(R.string.security_allow_unverified_on)
                else -> stringResource(R.string.security_allow_unverified_until, endsOn)
            },
        ),
    )
}
