package com.mochyy.mochymusic.ui.menu

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.annotation.StringRes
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
import com.mochyy.mochymusic.constants.SimulateForkKey
import com.mochyy.mochymusic.db.entities.ImportedPlaylist
import com.mochyy.mochymusic.di.SocialsEntryPoint
import com.mochyy.mochymusic.social.OfficialApp
import com.mochyy.mochymusic.social.SharedPlaylists
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.ui.component.Material3MenuItemData
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.utils.rememberPreference
import dagger.hilt.android.EntryPointAccessors

/** Builds a clean YouTube Music playlist URL from a browseId or imported YouTube playlist record, if available. */
internal fun youtubePlaylistUrl(
    browseId: String?,
    imported: ImportedPlaylist? = null,
): String? {
    val cleanBrowse = browseId?.trim()?.removePrefix("VL")?.takeIf { it.isNotEmpty() }
    if (cleanBrowse != null) return "https://music.youtube.com/playlist?list=$cleanBrowse"
    if (imported?.source == "youtube_music") {
        val id = imported.remoteId?.trim()?.removePrefix("VL")?.takeIf { it.isNotEmpty() }
        if (id != null) return "https://music.youtube.com/playlist?list=$id"
    }
    val url = imported?.remoteUrl?.trim()?.takeIf { it.isNotEmpty() }
    if (url != null && (url.contains("youtube.com", ignoreCase = true) || url.contains("youtu.be", ignoreCase = true))) {
        return url
    }
    return null
}

/** Builds a non-YouTube external playlist URL for playlists imported from Spotify, Tidal, Deezer, or Apple Music. */
internal fun externalPlaylistUrl(imported: ImportedPlaylist?): String? {
    if (imported == null) return null
    val url = imported.remoteUrl?.trim()?.takeIf { it.isNotEmpty() }
    if (url != null && !url.contains("youtube.com", ignoreCase = true) && !url.contains("youtu.be", ignoreCase = true)) {
        return url
    }
    val id = imported.remoteId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return when (imported.source) {
        "spotify" -> "https://open.spotify.com/playlist/$id"
        "tidal" -> "https://tidal.com/browse/playlist/$id"
        "deezer" -> "https://www.deezer.com/playlist/$id"
        "apple_music" -> id.takeIf { it.startsWith("pl.") }?.let { "https://music.apple.com/playlist/$it" }
        else -> null
    }
}

internal fun copyPlaylistLink(
    context: Context,
    label: String,
    url: String,
    @StringRes toastRes: Int,
) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, url))
    TopToaster.show(text = context.getString(toastRes), iconRes = R.drawable.link)
}

internal fun showMochyPlaylistLinkError(context: Context, code: String?) {
    val msg = when (code) {
        OfficialApp.UnofficialCode -> R.string.socials_unofficial
        "signed_out" -> R.string.playlist_join_signed_out
        "offline" -> R.string.socials_offline
        else -> R.string.playlist_share_link_failed
    }
    TopToaster.error(context.getString(msg))
}

@Composable
internal fun rememberPlaylistLinkDeps(): Pair<SharedPlaylists, Boolean> {
    val context = LocalContext.current
    val entry = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, SocialsEntryPoint::class.java)
    }
    val socials = entry.socials()
    val sharedPlaylists = entry.sharedPlaylists()
    val account by socials.account.collectAsState()
    val (simulateFork) = rememberPreference(SimulateForkKey, false)
    val canCreate = !simulateFork && OfficialApp.isAllowed(context) && account is SocialAccount.SignedIn
    return sharedPlaylists to canCreate
}

internal fun copyMochyPlaylistLinkItem(
    context: Context,
    title: String,
    existingRemoteId: String?,
    onCreateLink: (done: (url: String?, errorCode: String?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
): Material3MenuItemData = Material3MenuItemData(
    title = { Text(stringResource(R.string.copy_mochy_playlist_link)) },
    icon = { Icon(painter = painterResource(R.drawable.link), contentDescription = null) },
    onClick = {
        onDismiss()
        if (existingRemoteId != null) {
            copyPlaylistLink(context, title, SharedPlaylists.webUrl(existingRemoteId), R.string.mochy_playlist_link_copied)
        } else {
            TopToaster.show(text = context.getString(R.string.playlist_sharing_link), iconRes = R.drawable.link)
            onCreateLink { url, err ->
                if (url != null) {
                    copyPlaylistLink(context, title, url, R.string.mochy_playlist_link_copied)
                } else {
                    showMochyPlaylistLinkError(context, err)
                }
            }
        }
    },
)

internal fun copyYouTubePlaylistLinkItem(
    context: Context,
    title: String,
    ytUrl: String,
    onDismiss: () -> Unit,
): Material3MenuItemData = Material3MenuItemData(
    title = { Text(stringResource(R.string.copy_yt_playlist_link)) },
    icon = { Icon(painter = painterResource(R.drawable.link), contentDescription = null) },
    onClick = {
        copyPlaylistLink(context, title, ytUrl, R.string.yt_playlist_link_copied)
        onDismiss()
    },
)
