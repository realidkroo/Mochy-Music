// "show on profile" for any menu: whether something is on your social profile, and flipping it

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

/** Null when nobody's signed in to socials or there's nothing to point at, so the menu leaves the row out. */
@Composable
fun rememberProfileShare(kind: String, ref: String?, title: String, subtitle: String? = null, cover: String? = null): ProfileShare? {
    val context = LocalContext.current
    val socials = remember { EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java).socials() }
    val account by socials.account.collectAsState()
    val me = (account as? SocialAccount.SignedIn)?.me ?: return null
    if (ref == null) return null
    val shelf = when (kind) {
        "playlist" -> me.shares.playlists
        "album" -> me.shares.albums
        else -> me.shares.artists
    }
    val on = shelf.any { it.ref == ref }
    // the request runs on socials' own scope, since the menu closes as soon as the row is tapped
    return ProfileShare(on) {
        socials.setSharedSoon(SocialShare(kind, ref, title, subtitle, cover?.takeIf { it.startsWith("https://") }), !on) { ok ->
            if (ok) TopToaster.show(context.getString(if (on) R.string.social_removed_from_profile else R.string.social_added_to_profile), iconRes = R.drawable.person)
            else TopToaster.error(context.getString(R.string.social_save_failed))
        }
    }
}

/** The menu row for it: "Show on profile", or "Remove from profile" when it's already there. */
fun profileShareItem(share: ProfileShare, onDismiss: () -> Unit) = Material3MenuItemData(
    title = { Text(stringResource(if (share.isOn) R.string.social_remove_from_profile else R.string.social_show_on_profile)) },
    icon = { Icon(painterResource(R.drawable.person), contentDescription = null) },
    onClick = {
        onDismiss()
        share.toggle()
    },
)
