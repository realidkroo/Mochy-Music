// a shared playlist as mochy's server sends it: its songs in order, who's in it, and the edits since a version

package com.mochyy.mochymusic.social

import kotlinx.serialization.Serializable

/** One song as it travels between phones: enough to find it again on any source. */
@Serializable
data class SharedTrack(
    val yt: String? = null,
    val title: String,
    val artists: List<String> = emptyList(),
    val album: String? = null,
    val durationMs: Long? = null,
    val isrc: String? = null,
    val thumb: String? = null,
)

@Serializable
data class SharedMember(
    val id: String,
    val handle: String,
    val name: String,
    val avatar: String? = null,
    val role: String = "editor",
)

@Serializable
data class SharedEntry(
    val entryId: String,
    val pos: String,
    val addedBy: String = "",
    val addedAt: Long = 0,
    val track: SharedTrack,
)

@Serializable
data class SharedPlaylist(
    val id: String,
    val name: String,
    val description: String? = null,
    val cover: String? = null,
    val visibility: String = "unlisted",
    val version: Int,
    /** owner, editor, or null for someone who only has the link */
    val role: String? = null,
    val url: String,
    val members: List<SharedMember> = emptyList(),
    val tracks: List<SharedEntry> = emptyList(),
)

/** One step of the edit log: add, remove, move, a fresh set of positions, or new details. */
@Serializable
data class PlaylistChange(
    val version: Int = 0,
    val op: String,
    val entryId: String? = null,
    val pos: String? = null,
    val track: SharedTrack? = null,
    val addedBy: String? = null,
    val entries: List<List<String>>? = null,
    val name: String? = null,
    val description: String? = null,
    val cover: String? = null,
    val visibility: String? = null,
)

/** What changed since a version; a phone too far behind gets [reset] and the whole [playlist] instead. */
@Serializable
data class ChangesReply(
    val version: Int,
    val changes: List<PlaylistChange> = emptyList(),
    val reset: Boolean = false,
    val playlist: SharedPlaylist? = null,
)

@Serializable
data class InviteReply(
    val code: String,
    val expiresAt: Long,
    val url: String,
)

@Serializable
data class SharedPlaylistSummary(
    val id: String,
    val name: String,
    val version: Int,
    val updated: Long = 0,
    val visibility: String = "unlisted",
    val role: String = "editor",
)

@Serializable
internal data class MyPlaylistsReply(
    val playlists: List<SharedPlaylistSummary> = emptyList(),
)

data class ChangesCheck(
    val reply: ChangesReply? = null,
    val etag: String? = null,
    val notModified: Boolean = false,
)
