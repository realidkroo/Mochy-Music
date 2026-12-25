package com.mochyy.mochymusic.social

import androidx.compose.runtime.Immutable
import com.mochyy.mochymusic.models.MediaMetadata
import java.util.UUID

@Immutable
data class SocialProfile(
    val uid: String,
    val username: String,
    val displayName: String,
    val bio: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Immutable
data class SocialFriend(
    val uid: String,
    val username: String,
    val displayName: String,
    val addedAt: Long = System.currentTimeMillis(),
    val note: String = "",
)

@Immutable
data class SharedSongPayload(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val thumbnailUrl: String? = null,
    val durationSeconds: Int = -1,
) {
    fun toMediaMetadata(): MediaMetadata = MediaMetadata(
        id = id,
        title = title,
        artists = artist.split(",").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("Unknown Artist") }
            .map { MediaMetadata.Artist(id = null, name = it) },
        duration = durationSeconds,
        thumbnailUrl = thumbnailUrl,
        album = album?.takeIf { it.isNotBlank() }?.let { MediaMetadata.Album(id = "", title = it) },
    )
}

@Immutable
data class SocialMessage(
    val id: String = UUID.randomUUID().toString(),
    val peerUid: String,
    val senderUid: String,
    val senderName: String,
    val text: String = "",
    val song: SharedSongPayload? = null,
    val timestamp: Long = System.currentTimeMillis(),
    /** true when saved only locally (no sync server yet or offline send queued). */
    val isLocalOnly: Boolean = true,
)

@Immutable
data class SocialState(
    val profile: SocialProfile,
    val friends: List<SocialFriend> = emptyList(),
    val messagesByPeer: Map<String, List<SocialMessage>> = emptyMap(),
    val syncServerUrl: String = "",
    val lastSyncedAt: Long = 0L,
) {
    val hasSyncServer: Boolean
        get() = syncServerUrl.startsWith("https://") || syncServerUrl.startsWith("http://")
}
