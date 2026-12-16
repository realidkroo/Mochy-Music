// people on mochy for the search page, only once you're signed in to socials, a moment after typing stops

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.social.OfficialApp
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.social.SocialPerson
import com.mochyy.mochymusic.social.SocialProblem
import com.mochyy.mochymusic.social.SocialReply
import com.mochyy.mochymusic.social.Socials
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PeopleSearchState(
    val people: List<SocialPerson> = emptyList(),
    val loading: Boolean = false,
    val signedOut: Boolean = false,
    val unofficial: Boolean = false,
    val offline: Boolean = false,
    val tooShort: Boolean = false,
    val myId: String? = null,
)

@OptIn(FlowPreview::class)
@HiltViewModel
class PeopleSearchViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val socials: Socials,
) : ViewModel() {

    val query = MutableStateFlow("")
    val limit = MutableStateFlow(MaxShown)
    val includeSelf = MutableStateFlow(false)
    private val retryTick = MutableStateFlow(0)

    private val _people = MutableStateFlow<List<SocialPerson>>(emptyList())
    val people: StateFlow<List<SocialPerson>> = _people.asStateFlow()

    private val _state = MutableStateFlow(PeopleSearchState())
    val state: StateFlow<PeopleSearchState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                query.debounce(260).distinctUntilChanged(),
                socials.account,
                limit,
                includeSelf,
                retryTick,
            ) { typed, account, max, showSelf, _ ->
                SearchInput(typed, account, max, showSelf)
            }.collectLatest { input ->
                val text = input.typed.trim()
                val unofficial = !OfficialApp.isAllowed(context) ||
                    (input.account as? SocialAccount.Failed)?.problem == SocialProblem.Unofficial
                if (unofficial) {
                    publish(PeopleSearchState(unofficial = true))
                    return@collectLatest
                }
                val signedIn = input.account as? SocialAccount.SignedIn
                if (signedIn == null || socials.session == null) {
                    publish(PeopleSearchState(signedOut = true))
                    return@collectLatest
                }
                val myId = signedIn.me.id
                if (text.removePrefix("@").length < 2) {
                    publish(PeopleSearchState(tooShort = true, myId = myId))
                    return@collectLatest
                }
                _state.value = PeopleSearchState(loading = true, myId = myId)
                when (val reply = socials.search(text)) {
                    is SocialReply.Ok -> {
                        val list = reply.value
                            .let { rows -> if (input.showSelf) rows else rows.filter { it.id != myId } }
                            .take(input.max)
                        publish(PeopleSearchState(people = list, myId = myId))
                    }
                    is SocialReply.Refused -> when (reply.code) {
                        OfficialApp.UnofficialCode -> publish(PeopleSearchState(unofficial = true))
                        "signed_out" -> publish(PeopleSearchState(signedOut = true))
                        else -> publish(PeopleSearchState(myId = myId))
                    }
                    SocialReply.Offline -> publish(PeopleSearchState(offline = true, myId = myId))
                }
            }
        }
    }

    fun retry() {
        retryTick.value++
    }

    fun toggleFollow(person: SocialPerson) {
        val on = !person.following
        swap(person.id, on)
        viewModelScope.launch {
            if (socials.follow(person.handle, on) !is SocialReply.Ok) swap(person.id, !on)
        }
    }

    private fun publish(next: PeopleSearchState) {
        _state.value = next
        _people.value = next.people
    }

    private fun swap(id: String, following: Boolean) {
        val updated = _state.value.people.map { if (it.id == id) it.copy(following = following) else it }
        _people.value = updated
        _state.value = _state.value.copy(people = updated)
    }

    private data class SearchInput(
        val typed: String,
        val account: SocialAccount,
        val max: Int,
        val showSelf: Boolean,
    )

    private companion object {
        const val MaxShown = 5
    }
}
