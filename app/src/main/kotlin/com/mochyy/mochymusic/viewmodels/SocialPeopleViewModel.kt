// a profile's followers, following or mutuals, fifty at a time, with a follow button on each row

package com.mochyy.mochymusic.viewmodels

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.social.PeopleKind
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.social.SocialPerson
import com.mochyy.mochymusic.social.SocialReply
import com.mochyy.mochymusic.social.Socials
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PeopleState(
    val people: List<SocialPerson> = emptyList(),
    val loading: Boolean = true,
    /** the profile is private and this isn't a mutual */
    val closed: Boolean = false,
    val offline: Boolean = false,
    val unofficial: Boolean = false,
    val end: Boolean = false,
)

@HiltViewModel
class SocialPeopleViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val socials: Socials,
) : ViewModel() {

    val handle: String = savedState.get<String>("handle").orEmpty()
    val kind: PeopleKind = PeopleKind.entries.firstOrNull { it.wire == savedState.get<String>("list") } ?: PeopleKind.Followers
    val myId: String? get() = (socials.account.value as? SocialAccount.SignedIn)?.me?.id

    private val _state = MutableStateFlow(PeopleState())
    val state: StateFlow<PeopleState> = _state.asStateFlow()
    private var next: Long? = null

    init {
        loadMore()
    }

    fun loadMore() {
        val current = _state.value
        if (current.end || (current.loading && current.people.isNotEmpty())) return
        if ((socials.account.value as? SocialAccount.Failed)?.problem == com.mochyy.mochymusic.social.SocialProblem.Unofficial) {
            _state.value = current.copy(people = emptyList(), loading = false, unofficial = true, end = true)
            return
        }
        _state.value = current.copy(loading = true, offline = false, unofficial = false)
        viewModelScope.launch {
            _state.value = when (val reply = socials.follows(handle, kind, next)) {
                is SocialReply.Ok -> {
                    next = reply.value.next
                    _state.value.copy(people = (_state.value.people + reply.value.people).distinctBy { it.id }, loading = false, end = next == null)
                }
                is SocialReply.Refused -> _state.value.copy(
                    loading = false,
                    closed = reply.code == "private_profile",
                    unofficial = reply.code == com.mochyy.mochymusic.social.OfficialApp.UnofficialCode,
                    end = true,
                )
                SocialReply.Offline -> _state.value.copy(loading = false, offline = true)
            }
        }
    }

    fun toggleFollow(person: SocialPerson) {
        val on = !person.following
        swap(person.id) { it.copy(following = on) }
        viewModelScope.launch {
            if (socials.follow(person.handle, on) !is SocialReply.Ok) swap(person.id) { it.copy(following = !on) }
        }
    }

    private fun swap(id: String, change: (SocialPerson) -> SocialPerson) {
        _state.value = _state.value.copy(people = _state.value.people.map { if (it.id == id) change(it) else it })
    }
}
