// edit profile: the banner link, the name and the two privacy switches, each saved as it changes

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.constants.UsernameKey
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.social.SocialReply
import com.mochyy.mochymusic.social.Socials
import com.mochyy.mochymusic.ui.screens.profile.ProfileStore
import com.mochyy.mochymusic.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

@HiltViewModel
class EditSocialProfileViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val socials: Socials,
) : ViewModel() {

    val account: StateFlow<SocialAccount> = socials.account

    // only shows a custom local picture override; synced discord urls leave this empty
    val localPhoto: StateFlow<String?> = context.dataStore.data.map { it[ProfilePicUriKey]?.takeIf(ProfileStore::isLocalPhoto) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _problems = MutableSharedFlow<Int>(extraBufferCapacity = 4)

    /** a string to show when a change didn't stick */
    val problems: SharedFlow<Int> = _problems

    fun setBanner(link: String?) = save { put("bannerUrl", link?.trim().orEmpty()) }

    fun setName(name: String) {
        val trimmed = name.trim()
        val current = (account.value as? SocialAccount.SignedIn)?.me?.name
        if (trimmed.isEmpty() || trimmed == current) return
        save { put("name", trimmed) }
    }

    fun setShowTime(show: Boolean) = save { put("showTime", show) }

    fun setPrivate(isPrivate: Boolean) = save { put("private", isPrivate) }

    // the local picture is the app's own, kept by the profile store; socials only learn whether there is one
    fun setLocalPhoto(cropped: Uri) {
        viewModelScope.launch {
            val name = context.dataStore.data.first()[UsernameKey].orEmpty()
            ProfileStore.save(context, name, cropped)
            socials.syncAvatarChoice()
        }
    }

    fun removeLocalPhoto() {
        viewModelScope.launch {
            ProfileStore.removePhoto(context)
            socials.restoreDiscordAvatar()
        }
    }

    private fun save(changes: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) {
        viewModelScope.launch {
            when (val reply = socials.edit(buildJsonObject(changes))) {
                is SocialReply.Ok -> Unit
                is SocialReply.Refused -> _problems.tryEmit(problemFor(reply.code))
                SocialReply.Offline -> _problems.tryEmit(R.string.social_save_failed)
            }
        }
    }

    @StringRes
    private fun problemFor(code: String): Int = when (code) {
        com.mochyy.mochymusic.social.OfficialApp.UnofficialCode -> R.string.socials_unofficial
        "banner_expiring_link" -> R.string.social_banner_expiring
        "banner_too_big" -> R.string.social_banner_too_big
        "banner_not_a_picture" -> R.string.social_banner_not_picture
        "banner_not_https", "banner_not_public" -> R.string.social_banner_bad_link
        "banner_unreachable" -> R.string.social_banner_unreachable
        else -> R.string.social_save_failed
    }
}
