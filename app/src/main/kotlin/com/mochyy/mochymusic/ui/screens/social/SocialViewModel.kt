package com.mochyy.mochymusic.ui.screens.social

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.module.catalog.SearchFilter
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.social.SharedSongPayload
import com.mochyy.mochymusic.social.SocialFriend
import com.mochyy.mochymusic.social.SocialMessage
import com.mochyy.mochymusic.social.SocialProfile
import com.mochyy.mochymusic.social.SocialState
import com.mochyy.mochymusic.social.SocialStore
import com.mochyy.mochymusic.social.SocialSyncClient
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@Immutable
data class SocialUiExtras(
    val isBusy: Boolean = false,
    val isRefreshingChat: Boolean = false,
    val isSearchingSongs: Boolean = false,
    val librarySongs: List<SharedSongPayload> = emptyList(),
    val songSearchResults: List<SharedSongPayload> = emptyList(),
    val notice: String? = null,
)

@HiltViewModel
class SocialViewModel @Inject constructor(
    private val store: SocialStore,
    private val database: MusicDatabase,
) : ViewModel() {

    val socialState: StateFlow<SocialState> = store.state

    private val _extras = MutableStateFlow(SocialUiExtras())
    val extras: StateFlow<SocialUiExtras> = _extras.asStateFlow()

    fun updateProfile(username: String, displayName: String, bio: String) {
        viewModelScope.launch {
            _extras.update { it.copy(isBusy = true) }
            val updated = store.updateProfile(username, displayName, bio)
            val serverUrl = socialState.value.syncServerUrl
            val msg = if (socialState.value.hasSyncServer) {
                val res = SocialSyncClient.registerProfile(serverUrl, updated)
                if (res.isSuccess) {
                    store.markSyncedNow()
                    "Profile saved & synced (@${updated.username})"
                } else {
                    "Saved locally (sync failed: ${res.exceptionOrNull()?.message ?: "offline"})"
                }
            } else {
                "Profile saved (@${updated.username})"
            }
            _extras.update { it.copy(isBusy = false, notice = msg) }
        }
    }

    fun saveSyncServerUrl(rawUrl: String) {
        viewModelScope.launch {
            _extras.update { it.copy(isBusy = true) }
            val cleaned = rawUrl.trim()
            store.setSyncServerUrl(cleaned)
            val notice = if (cleaned.startsWith("https://") || cleaned.startsWith("http://")) {
                val res = SocialSyncClient.registerProfile(cleaned, socialState.value.profile)
                if (res.isSuccess) {
                    store.markSyncedNow()
                    "Connected! Your UID & @${socialState.value.profile.username} are registered."
                } else {
                    "URL saved, but registration failed: ${res.exceptionOrNull()?.message ?: "check URL"}"
                }
            } else {
                "Switched to on-device mode"
            }
            _extras.update { it.copy(isBusy = false, notice = notice) }
        }
    }

    fun addFriend(rawInput: String) {
        val text = rawInput.trim()
        if (text.isEmpty()) return

        viewModelScope.launch {
            _extras.update { it.copy(isBusy = true) }
            val current = socialState.value
            val parsedLocal = store.parseFriendShareInput(text)

            val resolved: SocialFriend? = if (current.hasSyncServer && !text.contains("dragon://friend")) {
                val lookupQuery = parsedLocal?.username?.takeIf { !text.uppercase().startsWith("DRG-") } ?: text
                SocialSyncClient.lookupFriend(current.syncServerUrl, lookupQuery).getOrNull() ?: parsedLocal
            } else {
                parsedLocal
            }

            if (resolved == null) {
                _extras.update { it.copy(isBusy = false, notice = "Enter a valid @username, DRG UID, or invite code") }
                return@launch
            }

            if (resolved.uid.equals(current.profile.uid, ignoreCase = true)) {
                _extras.update { it.copy(isBusy = false, notice = "That's your own UID!") }
                return@launch
            }

            val saved = store.addOrUpdateFriend(resolved)
            val statusText = if (current.hasSyncServer) {
                "Added @${saved.username} (${saved.uid})"
            } else {
                "Added @${saved.username} locally — connect a sync server to chat live across phones"
            }
            _extras.update { it.copy(isBusy = false, notice = statusText) }
        }
    }

    fun removeFriend(uid: String) {
        viewModelScope.launch {
            store.removeFriend(uid)
            _extras.update { it.copy(notice = "Friend removed") }
        }
    }

    fun buildFriendShareText(profile: SocialProfile = socialState.value.profile): String {
        val code = store.buildFriendShareCode(profile)
        return "Add me on Dragon Music!\nUsername: @${profile.username}\nUID: ${profile.uid}\n$code"
    }

    fun buildSongShareText(song: SharedSongPayload): String {
        val code = store.buildSongShareCode(song, socialState.value.profile)
        return "🎵 Listen to \"${song.title}\" by ${song.artist} on Dragon!\n$code"
    }

    fun sendMessage(peerUid: String, rawText: String, song: SharedSongPayload? = null) {
        val text = rawText.trim()
        if (text.isEmpty() && song == null) return

        val profile = socialState.value.profile
        val msg = SocialMessage(
            peerUid = peerUid,
            senderUid = profile.uid,
            senderName = profile.displayName,
            text = text,
            song = song,
            isLocalOnly = true,
        )

        viewModelScope.launch {
            store.addMessage(msg)
            val state = socialState.value
            if (state.hasSyncServer) {
                val res = SocialSyncClient.sendMessage(state.syncServerUrl, peerUid, msg)
                if (res.isSuccess) {
                    store.markMessageSynced(peerUid, msg.id)
                } else {
                    _extras.update { it.copy(notice = "Saved locally — couldn't reach sync server") }
                }
            }
        }
    }

    fun refreshMessages(peerUid: String) {
        val state = socialState.value
        if (!state.hasSyncServer) {
            _extras.update { it.copy(notice = "No sync server connected — tap Sync server in Friends to chat live") }
            return
        }
        viewModelScope.launch {
            _extras.update { it.copy(isRefreshingChat = true) }
            val res = SocialSyncClient.fetchMessages(state.syncServerUrl, state.profile.uid, peerUid)
            res.onSuccess { list ->
                store.mergeMessages(peerUid, list)
            }.onFailure { err ->
                _extras.update { it.copy(notice = "Refresh failed: ${err.message ?: "check connection"}") }
            }
            _extras.update { it.copy(isRefreshingChat = false) }
        }
    }

    fun importSongCodeIntoChat(peerUid: String, friendName: String, raw: String) {
        val parsed = store.parseSongShareCode(raw)
        if (parsed == null) {
            _extras.update { it.copy(notice = "No valid Dragon song code found") }
            return
        }
        val (song, fromName) = parsed
        val msg = SocialMessage(
            peerUid = peerUid,
            senderUid = peerUid,
            senderName = fromName ?: friendName,
            text = "Shared a song with you",
            song = song,
            isLocalOnly = true,
        )
        viewModelScope.launch {
            store.addMessage(msg)
            _extras.update { it.copy(notice = "Imported \"${song.title}\"") }
        }
    }

    fun loadLibrarySongsForPicker() {
        viewModelScope.launch(Dispatchers.IO) {
            val songs = runCatching { database.likedSongsByCreateDateAsc().first() }
                .getOrDefault(emptyList())
                .ifEmpty { runCatching { database.songsByPlayTimeAsc().first() }.getOrDefault(emptyList()) }
                .take(40)
                .map { s ->
                    SharedSongPayload(
                        id = s.id,
                        title = s.song.title,
                        artist = s.artists.joinToString(", ") { it.name }.ifBlank { "Unknown Artist" },
                        album = s.album?.title ?: s.song.albumName,
                        thumbnailUrl = s.song.thumbnailUrl,
                        durationSeconds = s.song.duration,
                    )
                }
            _extras.update { it.copy(librarySongs = songs) }
        }
    }

    fun searchSongsForPicker(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            _extras.update { it.copy(songSearchResults = emptyList(), isSearchingSongs = false) }
            return
        }
        viewModelScope.launch {
            _extras.update { it.copy(isSearchingSongs = true) }
            val localMatches = _extras.value.librarySongs.filter {
                it.title.contains(clean, ignoreCase = true) || it.artist.contains(clean, ignoreCase = true)
            }
            val onlineMatches = withContext(Dispatchers.IO) {
                if (!CatalogBackend.isAvailable.value) return@withContext emptyList()
                runCatching {
                    CatalogBackend.search(clean, SearchFilter.FILTER_SONG).getOrNull()
                        ?.items
                        ?.filterIsInstance<SongItem>()
                        ?.take(15)
                        ?.map { item ->
                            val meta = item.toMediaMetadata()
                            SharedSongPayload(
                                id = item.id,
                                title = item.title,
                                artist = item.artists.joinToString(", ") { it.name }.ifBlank { "Unknown Artist" },
                                album = item.album?.name,
                                thumbnailUrl = meta.thumbnailUrl ?: item.thumbnail,
                                durationSeconds = item.duration ?: -1,
                            )
                        }
                        .orEmpty()
                }.getOrDefault(emptyList())
            }
            val merged = (localMatches + onlineMatches).distinctBy { it.id }
            _extras.update { it.copy(songSearchResults = merged, isSearchingSongs = false) }
        }
    }

    fun playSong(playerConnection: PlayerConnection?, song: SharedSongPayload) {
        val connection = playerConnection ?: run {
            _extras.update { it.copy(notice = "Player is not ready yet") }
            return
        }
        connection.playQueue(
            ListQueue(
                title = song.title,
                items = listOf(song.toMediaMetadata().toMediaItem()),
                startIndex = 0,
            ),
        )
        _extras.update { it.copy(notice = "Playing \"${song.title}\"") }
    }

    fun clearNotice() {
        _extras.update { it.copy(notice = null) }
    }
}
