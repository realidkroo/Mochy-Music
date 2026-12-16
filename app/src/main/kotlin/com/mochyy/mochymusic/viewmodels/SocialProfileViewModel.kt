// one social profile: yours from the signed-in account, anyone else's from the server, plus following them

package com.mochyy.mochymusic.viewmodels

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.social.SocialProfile
import com.mochyy.mochymusic.social.SocialReply
import com.mochyy.mochymusic.social.SocialShare
import com.mochyy.mochymusic.social.Socials
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ProfileLoad {
    data object Loading : ProfileLoad
    data class Ready(val profile: SocialProfile) : ProfileLoad
    data object Missing : ProfileLoad
    data object Offline : ProfileLoad
    data object Unofficial : ProfileLoad
}

enum class ProfileEvent { FollowFailed, SignInToFollow, Deleted, DeleteFailed, SignedOut }

@HiltViewModel
class SocialProfileViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val socials: Socials,
) : ViewModel() {

    private val handle: String = savedState.get<String>("handle") ?: MeHandle
    private val other = MutableStateFlow<ProfileLoad>(ProfileLoad.Loading)
    private val _events = MutableSharedFlow<ProfileEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<ProfileEvent> = _events

    // your own profile follows the account (so edits show at once); anyone else's comes from the server
    val profile: StateFlow<ProfileLoad> = combine(socials.account, other) { account, loaded ->
        if ((account as? SocialAccount.Failed)?.problem == com.mochyy.mochymusic.social.SocialProblem.Unofficial) {
            return@combine ProfileLoad.Unofficial
        }
        val me = (account as? SocialAccount.SignedIn)?.me
        when {
            me != null && isMine(me) -> ProfileLoad.Ready(me)
            // your own profile with nobody signed in
            handle == MeHandle && account !is SocialAccount.Connecting -> ProfileLoad.Missing
            else -> loaded
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileLoad.Loading)

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            if ((socials.account.value as? SocialAccount.Failed)?.problem == com.mochyy.mochymusic.social.SocialProblem.Unofficial) {
                other.value = ProfileLoad.Unofficial
                return@launch
            }
            val me = (socials.account.value as? SocialAccount.SignedIn)?.me
            if (handle == MeHandle || (me != null && isMine(me))) {
                socials.refreshMe()
                return@launch
            }
            other.value = when (val reply = socials.profile(handle)) {
                is SocialReply.Ok -> ProfileLoad.Ready(reply.value)
                is SocialReply.Refused -> if (reply.code == com.mochyy.mochymusic.social.OfficialApp.UnofficialCode) ProfileLoad.Unofficial else ProfileLoad.Missing
                SocialReply.Offline -> ProfileLoad.Offline
            }
        }
    }

    // flips at once and settles back if the server says no
    fun toggleFollow() {
        val current = (other.value as? ProfileLoad.Ready)?.profile ?: return
        if (socials.session == null) {
            _events.tryEmit(ProfileEvent.SignInToFollow)
            return
        }
        val on = !current.following
        other.value = ProfileLoad.Ready(current.copy(following = on, followers = (current.followers + if (on) 1 else -1).coerceAtLeast(0)))
        viewModelScope.launch {
            if (socials.follow(current.handle, on) !is SocialReply.Ok) {
                other.value = ProfileLoad.Ready(current)
                _events.tryEmit(ProfileEvent.FollowFailed)
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            socials.signOut()
            _events.tryEmit(ProfileEvent.SignedOut)
        }
    }

    fun deleteProfile() {
        viewModelScope.launch {
            _events.tryEmit(if (socials.deleteProfile()) ProfileEvent.Deleted else ProfileEvent.DeleteFailed)
        }
    }

    fun hideShare(share: SocialShare, done: (Boolean) -> Unit) {
        socials.setSharedSoon(share, on = false, done = done)
    }

    private fun isMine(me: SocialProfile) = handle == MeHandle || handle.equals(me.handle, ignoreCase = true)

    companion object {
        /** the route's handle for your own profile */
        const val MeHandle = "me"
    }
}
