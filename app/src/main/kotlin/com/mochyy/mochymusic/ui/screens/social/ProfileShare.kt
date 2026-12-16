// show in my profile and hide from profile for any playlist, album, or artist menu when connected

package com.mochyy.mochymusic.ui.screens.social

import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.di.SocialsEntryPoint
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.social.SocialShare
import com.mochyy.mochymusic.ui.component.Material3MenuItemData
import com.mochyy.mochymusic.ui.component.TopToaster
import dagger.hilt.android.EntryPointAccessors

class ProfileShare(val isOn: Boolean, val toggle: () -> Unit)

val YouTubePlaylistRef = Regex("^(VL|PL|OLAK5uy_|RDCLAK)[A-Za-z0-9_-]{8,}$")

// null when signed out or when there is no public ref to link, so menus omit the row completely
@Composable
fun rememberProfileShare(kind: String, ref: String?, title: String, subtitle: String? = null, cover: String? = null): ProfileShare? {
    val context = LocalContext.current
    val socials = remember { EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java).socials() }
    val account by socials.account.collectAsState()
    val (simulateFork) = com.mochyy.mochymusic.utils.rememberPreference(com.mochyy.mochymusic.constants.SimulateForkKey, false)
    if (simulateFork || !com.mochyy.mochymusic.modules.browser.StoreSignature.isOfficial(context)) return null
    val me = (account as? SocialAccount.SignedIn)?.me ?: return null
    if (ref == null) return null
    val shelf = when (kind) {
        "playlist" -> me.shares.playlists
        "album" -> me.shares.albums
        else -> me.shares.artists
    }
    val on = shelf.any { it.ref == ref }
    val safeCover = cover?.takeIf { it.startsWith("https://") }
    // runs on socials' own scope since the menu sheet closes right when the row is tapped
    return ProfileShare(on) {
        socials.setSharedSoon(SocialShare(kind, ref, title, subtitle, safeCover), !on) { ok ->
            if (ok) TopToaster.show(context.getString(if (on) R.string.social_removed_from_profile else R.string.social_added_to_profile), iconRes = R.drawable.person)
            else TopToaster.error(context.getString(R.string.social_save_failed))
        }
    }
}

// works for any local or saved playlist when signed in, uploading unshared playlists automatically on tap
@Composable
fun rememberLocalPlaylistProfileShare(
    playlistId: String,
    browseId: String?,
    remoteId: String?,
    title: String,
    cover: String? = null,
): ProfileShare? {
    if (playlistId.isBlank() || playlistId == "liked") return null
    val context = LocalContext.current
    val entry = remember { EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java) }
    val socials = entry.socials()
    val sharedPlaylists = entry.sharedPlaylists()
    val account by socials.account.collectAsState()
    val (simulateFork) = com.mochyy.mochymusic.utils.rememberPreference(com.mochyy.mochymusic.constants.SimulateForkKey, false)
    if (simulateFork || !com.mochyy.mochymusic.modules.browser.StoreSignature.isOfficial(context)) return null
    val me = (account as? SocialAccount.SignedIn)?.me ?: return null
    val existingRef = remoteId ?: browseId?.takeIf { YouTubePlaylistRef.matches(it) }
    val on = existingRef != null && me.shares.playlists.any { it.ref == existingRef }
    val safeCover = cover?.takeIf { it.startsWith("https://") }
    return ProfileShare(on) {
        val finish: (Boolean) -> Unit = { ok ->
            if (ok) TopToaster.show(context.getString(if (on) R.string.social_removed_from_profile else R.string.social_added_to_profile), iconRes = R.drawable.person)
            else TopToaster.error(context.getString(R.string.social_save_failed))
        }
        when {
            existingRef != null -> socials.setSharedSoon(SocialShare("playlist", existingRef, title, null, safeCover), !on, finish)
            else -> sharedPlaylists.shareAndPinSoon(playlistId, title, safeCover, finish)
        }
    }
}

// clean menu row with no description text: show in my profile, or hide from profile when already shown
fun profileShareItem(share: ProfileShare, onDismiss: () -> Unit) = Material3MenuItemData(
    title = { Text(stringResource(if (share.isOn) R.string.social_remove_from_profile else R.string.social_show_on_profile)) },
    icon = { Icon(painterResource(if (share.isOn) R.drawable.remove else R.drawable.person), contentDescription = null) },
    onClick = {
        onDismiss()
        share.toggle()
    },
)
