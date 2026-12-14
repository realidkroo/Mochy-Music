// people on mochy for the search page, only once you're signed in to socials, a moment after typing stops

package com.mochyy.mochymusic.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.social.SocialPerson
import com.mochyy.mochymusic.social.SocialReply
import com.mochyy.mochymusic.social.Socials
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(FlowPreview::class)
@HiltViewModel
class PeopleSearchViewModel @Inject constructor(
    private val socials: Socials,
) : ViewModel() {

    val query = MutableStateFlow("")
    private val _people = MutableStateFlow<List<SocialPerson>>(emptyList())
    val people: StateFlow<List<SocialPerson>> = _people.asStateFlow()

    init {
        viewModelScope.launch {
            query.debounce(350).distinctUntilChanged().collectLatest { typed ->
                val text = typed.trim()
                if (socials.session == null || text.removePrefix("@").length < 2) {
                    _people.value = emptyList()
                    return@collectLatest
                }
                val reply = socials.search(text)
                val myId = (socials.account.value as? SocialAccount.SignedIn)?.me?.id
                if (reply is SocialReply.Ok) _people.value = reply.value.filter { it.id != myId }.take(MaxShown)
            }
        }
    }

    fun toggleFollow(person: SocialPerson) {
        val on = !person.following
        swap(person.id, on)
        viewModelScope.launch {
            if (socials.follow(person.handle, on) !is SocialReply.Ok) swap(person.id, !on)
        }
    }

    private fun swap(id: String, following: Boolean) {
        _people.value = _people.value.map { if (it.id == id) it.copy(following = following) else it }
    }

    private companion object {
        const val MaxShown = 5
    }
}
