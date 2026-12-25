package com.mochyy.mochymusic.ui.screens.ai

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.ai.AiAction
import com.mochyy.mochymusic.ai.AiChatMessage
import com.mochyy.mochymusic.ai.AiChatRole
import com.mochyy.mochymusic.ai.AiDjCurator
import com.mochyy.mochymusic.ai.AiMode
import com.mochyy.mochymusic.ai.AiTrack
import com.mochyy.mochymusic.ai.EmotionMoodEngine
import com.mochyy.mochymusic.ai.LocalAiSettings
import com.mochyy.mochymusic.ai.LocalLlmClient
import com.mochyy.mochymusic.ai.LocalServerStatus
import com.mochyy.mochymusic.ai.MoodProfile
import com.mochyy.mochymusic.constants.AiDjIncludeOnlineKey
import com.mochyy.mochymusic.constants.AiDjLocalModelNameKey
import com.mochyy.mochymusic.constants.AiDjLocalServerUrlKey
import com.mochyy.mochymusic.constants.AiDjModeKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class AiDjUiState(
    val messages: List<AiChatMessage> = emptyList(),
    val isThinking: Boolean = false,
    val activeMood: MoodProfile? = null,
    val settings: LocalAiSettings = LocalAiSettings(),
    val serverStatus: LocalServerStatus = LocalServerStatus(),
    val statusNotice: String? = null,
)

@HiltViewModel
class AiDjViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AiDjUiState())
    val uiState: StateFlow<AiDjUiState> = _uiState.asStateFlow()

    private var lastTracks: List<AiTrack> = emptyList()
    private var lastMood: MoodProfile? = null
    private var lastPlaylistTitle: String = "AI Mood Mix"

    init {
        viewModelScope.launch {
            context.dataStore.data.collect { prefs ->
                val settings = LocalAiSettings(
                    mode = AiMode.fromKey(prefs[AiDjModeKey]),
                    localServerUrl = prefs[AiDjLocalServerUrlKey] ?: LocalAiSettings.DEFAULT_LOCAL_SERVER_URL,
                    localModelName = prefs[AiDjLocalModelNameKey].orEmpty(),
                    includeOnlineResults = prefs[AiDjIncludeOnlineKey] ?: true,
                )
                _uiState.update { it.copy(settings = settings) }
            }
        }
    }

    fun sendMessage(rawText: String, playerConnection: PlayerConnection?) {
        val text = rawText.trim()
        if (text.isEmpty() || _uiState.value.isThinking) return

        val userMessage = AiChatMessage(role = AiChatRole.USER, text = text)
        val snapshotHistory = _uiState.value.messages
        val settings = _uiState.value.settings

        _uiState.update {
            it.copy(
                messages = it.messages + userMessage,
                isThinking = true,
                statusNotice = null,
            )
        }

        viewModelScope.launch {
            val analysis = when (settings.mode) {
                AiMode.BUILT_IN -> {
                    EmotionMoodEngine.analyze(
                        userMessage = text,
                        previousMood = lastMood,
                        hasPreviousTracks = lastTracks.isNotEmpty(),
                        recentConversation = snapshotHistory,
                    )
                }
                AiMode.AUTO, AiMode.LOCAL_LLM -> {
                    val llmClient = LocalLlmClient(settings.localServerUrl, settings.localModelName)
                    val llmResult = if (LocalLlmClient.isLoopbackUrl(settings.localServerUrl)) {
                        runCatching {
                            llmClient.analyze(
                                userMessage = text,
                                previousMood = lastMood,
                                hasPreviousTracks = lastTracks.isNotEmpty(),
                                recentConversation = snapshotHistory,
                            )
                        }.getOrNull()
                    } else {
                        null
                    }
                    llmResult ?: EmotionMoodEngine.analyze(
                        userMessage = text,
                        previousMood = lastMood,
                        hasPreviousTracks = lastTracks.isNotEmpty(),
                        recentConversation = snapshotHistory,
                    ).let { fallback ->
                        if (settings.mode == AiMode.LOCAL_LLM) {
                            fallback.copy(engineUsed = "Built-in Mood AI (local server offline)")
                        } else {
                            fallback
                        }
                    }
                }
            }

            val tracks = if (analysis.usesPreviousTracks && lastTracks.isNotEmpty()) {
                lastTracks
            } else {
                val previousIds = if (analysis.primaryMood.id == lastMood?.id) {
                    lastTracks.map { it.id }.toSet()
                } else {
                    emptySet()
                }
                val fresh = AiDjCurator.curateTracks(
                    database = database,
                    analysis = analysis,
                    includeOnline = settings.includeOnlineResults,
                    excludeIds = previousIds,
                )
                // If excluding previous IDs drained the pool, allow repeats gracefully
                fresh.ifEmpty {
                    AiDjCurator.curateTracks(
                        database = database,
                        analysis = analysis,
                        includeOnline = settings.includeOnlineResults,
                        excludeIds = emptySet(),
                    )
                }
            }

            val playlistTitle = analysis.requestedPlaylistName
                ?: analysis.suggestedPlaylistTitle.ifBlank { lastPlaylistTitle }

            var playingNow = false
            var queued = false
            var receipt = null as com.mochyy.mochymusic.ai.AiPlaylistReceipt?
            var replyText = analysis.empathyLine

            when (analysis.action) {
                AiAction.PLAY_NOW -> {
                    if (tracks.isNotEmpty()) {
                        playingNow = AiDjCurator.playTracks(playerConnection, tracks, playlistTitle)
                        if (!playingNow) {
                            replyText += "\n(Player isn't ready yet — tap Play all below.)"
                        }
                    }
                }
                AiAction.QUEUE -> {
                    if (tracks.isNotEmpty()) {
                        queued = AiDjCurator.queueTracks(playerConnection, tracks, playNext = false)
                        if (!queued) {
                            replyText += "\n(Player isn't ready yet — tap Queue below.)"
                        }
                    }
                }
                AiAction.CREATE_PLAYLIST -> {
                    if (tracks.isNotEmpty()) {
                        receipt = runCatching {
                            AiDjCurator.createPlaylist(
                                database = database,
                                title = playlistTitle,
                                description = "Created by on-device AI DJ · ${analysis.primaryMood.label}",
                                tracks = tracks,
                            )
                        }.getOrNull()
                        if (receipt == null) {
                            replyText += "\n(Couldn't save the playlist automatically — tap Make playlist below.)"
                        }
                    }
                }
                AiAction.SUGGEST -> Unit
            }

            if (tracks.isEmpty()) {
                replyText = "I felt that ${analysis.primaryMood.emoji} ${analysis.primaryMood.label.lowercase()} vibe, " +
                    "but I couldn't find matching songs yet. Try adding songs to your library or enabling an online catalog module."
            } else {
                lastTracks = tracks
                lastMood = analysis.primaryMood
                lastPlaylistTitle = playlistTitle
            }

            val assistantMessage = AiChatMessage(
                role = AiChatRole.ASSISTANT,
                text = replyText,
                engineUsed = buildString {
                    append(analysis.engineUsed)
                    if (analysis.reasonLine.isNotBlank()) {
                        append("  ·  ")
                        append(analysis.reasonLine)
                    }
                },
                mood = analysis.primaryMood,
                secondaryMood = analysis.secondaryMood,
                action = analysis.action,
                tracks = tracks,
                playlistReceipt = receipt,
                isPlayingNow = playingNow,
                isQueued = queued,
            )

            _uiState.update {
                it.copy(
                    messages = it.messages + assistantMessage,
                    isThinking = false,
                    activeMood = analysis.primaryMood,
                )
            }
        }
    }

    fun playAll(messageId: String, tracks: List<AiTrack>, title: String, playerConnection: PlayerConnection?, startIndex: Int = 0) {
        viewModelScope.launch {
            val ok = AiDjCurator.playTracks(playerConnection, tracks, title, startIndex)
            if (ok) {
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.map {
                            if (it.id == messageId) it.copy(isPlayingNow = true) else it
                        },
                        statusNotice = "Playing \"${tracks.getOrNull(startIndex)?.title ?: title}\"",
                    )
                }
            }
        }
    }

    fun queueAll(messageId: String, tracks: List<AiTrack>, playerConnection: PlayerConnection?) {
        viewModelScope.launch {
            val ok = AiDjCurator.queueTracks(playerConnection, tracks, playNext = false)
            if (ok) {
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.map {
                            if (it.id == messageId) it.copy(isQueued = true) else it
                        },
                        statusNotice = "Added ${tracks.size} songs to queue",
                    )
                }
            }
        }
    }

    fun createPlaylistFromMessage(messageId: String, title: String, moodLabel: String?, tracks: List<AiTrack>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            val receipt = runCatching {
                AiDjCurator.createPlaylist(
                    database = database,
                    title = title,
                    description = "Created by on-device AI DJ" + (moodLabel?.let { " · $it" } ?: ""),
                    tracks = tracks,
                )
            }.getOrNull()

            if (receipt != null) {
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages.map {
                            if (it.id == messageId) it.copy(playlistReceipt = receipt) else it
                        },
                        statusNotice = "Saved playlist \"${receipt.name}\" (${receipt.trackCount} songs)",
                    )
                }
            } else {
                _uiState.update { it.copy(statusNotice = "Could not create playlist") }
            }
        }
    }

    fun updateSettings(
        mode: AiMode,
        localServerUrl: String,
        localModelName: String,
        includeOnlineResults: Boolean,
    ) {
        viewModelScope.launch {
            context.dataStore.edit { prefs ->
                prefs[AiDjModeKey] = mode.key
                prefs[AiDjLocalServerUrlKey] = localServerUrl.trim().ifBlank { LocalAiSettings.DEFAULT_LOCAL_SERVER_URL }
                prefs[AiDjLocalModelNameKey] = localModelName.trim()
                prefs[AiDjIncludeOnlineKey] = includeOnlineResults
            }
        }
    }

    fun checkLocalServer(url: String) {
        _uiState.update { it.copy(serverStatus = LocalServerStatus(isChecking = true, message = "Checking on-device server…")) }
        viewModelScope.launch {
            val status = LocalLlmClient.checkServer(url)
            _uiState.update { state ->
                val autoPickedModel = if (state.settings.localModelName.isBlank() && status.availableModels.isNotEmpty()) {
                    status.availableModels.first()
                } else {
                    state.settings.localModelName
                }
                if (autoPickedModel != state.settings.localModelName) {
                    viewModelScope.launch {
                        context.dataStore.edit { prefs ->
                            prefs[AiDjLocalModelNameKey] = autoPickedModel
                        }
                    }
                }
                state.copy(
                    serverStatus = status,
                    settings = state.settings.copy(localModelName = autoPickedModel),
                )
            }
        }
    }

    fun clearChat() {
        lastTracks = emptyList()
        lastMood = null
        _uiState.update {
            it.copy(
                messages = emptyList(),
                activeMood = null,
                statusNotice = null,
            )
        }
    }

    fun clearNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }
}
