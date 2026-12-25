package com.mochyy.mochymusic.ai

import androidx.compose.runtime.Immutable
import com.mochyy.mochymusic.models.MediaMetadata
import java.util.UUID

/**
 * Which on-device AI brain handles mood understanding and chat replies.
 * All modes stay strictly on the user's device (no cloud servers or API keys).
 */
enum class AiMode(val key: String, val label: String) {
    AUTO("auto", "Smart Combine (Auto)"),
    BUILT_IN("built_in", "Built-in Offline Mood AI"),
    LOCAL_LLM("local_llm", "Local Model Server (127.0.0.1)");

    companion object {
        fun fromKey(key: String?): AiMode = entries.firstOrNull { it.key == key } ?: AUTO
    }
}

enum class AiAction {
    SUGGEST,
    PLAY_NOW,
    QUEUE,
    CREATE_PLAYLIST,
}

enum class AiTrackSource {
    LIBRARY,
    ONLINE,
}

@Immutable
data class MoodProfile(
    val id: String,
    val label: String,
    val emoji: String,
    /** -1.0 (very heavy/sad) to +1.0 (very bright/joyful). */
    val valence: Float,
    /** 0.0 (calm/sleepy) to 1.0 (intense/high energy). */
    val energy: Float,
    val accentHex: Long,
    val description: String,
    val defaultPlaylistTitles: List<String>,
    val searchQueries: List<String>,
    val libraryKeywords: List<String>,
)

@Immutable
data class EmotionAnalysis(
    val primaryMood: MoodProfile,
    val secondaryMood: MoodProfile? = null,
    val action: AiAction = AiAction.SUGGEST,
    val requestedCount: Int = 12,
    val requestedPlaylistName: String? = null,
    val languageHints: List<String> = emptyList(),
    val genreHints: List<String> = emptyList(),
    val artistOrTopicHints: List<String> = emptyList(),
    val negatedMoodIds: Set<String> = emptySet(),
    /** True if the user is referring to the previous list of tracks (e.g. "play those", "save them"). */
    val usesPreviousTracks: Boolean = false,
    /** Relative energy tweak requested in follow-up messages (-1..+1). */
    val energyShift: Float = 0f,
    val confidence: Float = 0.5f,
    val searchQueries: List<String> = emptyList(),
    val empathyLine: String = "",
    val reasonLine: String = "",
    val suggestedPlaylistTitle: String = "",
    val engineUsed: String = "Built-in Mood AI",
    /** Optional natural language reply from an on-device LLM. */
    val customReply: String? = null,
)

@Immutable
data class AiTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val thumbnailUrl: String? = null,
    val durationSeconds: Int = -1,
    val source: AiTrackSource,
    val isLiked: Boolean = false,
    val matchReason: String = "",
    val mediaMetadata: MediaMetadata,
)

@Immutable
data class AiPlaylistReceipt(
    val playlistId: String,
    val name: String,
    val trackCount: Int,
)

enum class AiChatRole {
    USER,
    ASSISTANT,
}

@Immutable
data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: AiChatRole,
    val text: String,
    val engineUsed: String? = null,
    val mood: MoodProfile? = null,
    val secondaryMood: MoodProfile? = null,
    val action: AiAction = AiAction.SUGGEST,
    val tracks: List<AiTrack> = emptyList(),
    val playlistReceipt: AiPlaylistReceipt? = null,
    val isPlayingNow: Boolean = false,
    val isQueued: Boolean = false,
    val isLoading: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
)

@Immutable
data class LocalAiSettings(
    val mode: AiMode = AiMode.AUTO,
    val localServerUrl: String = DEFAULT_LOCAL_SERVER_URL,
    val localModelName: String = "",
    val includeOnlineResults: Boolean = true,
) {
    companion object {
        const val DEFAULT_LOCAL_SERVER_URL = "http://127.0.0.1:11434"
    }
}

@Immutable
data class LocalServerStatus(
    val isChecking: Boolean = false,
    val isReachable: Boolean = false,
    val availableModels: List<String> = emptyList(),
    val message: String = "Not checked yet",
)

/**
 * Common boundary for any on-device AI engine (built-in emotion model,
 * loopback llama.cpp/Ollama server, or a future bundled GGUF/LiteRT runtime).
 */
interface LocalAiEngine {
    val name: String

    suspend fun analyze(
        userMessage: String,
        previousMood: MoodProfile?,
        hasPreviousTracks: Boolean,
        recentConversation: List<AiChatMessage>,
    ): EmotionAnalysis?
}
