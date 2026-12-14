// a listen 2gather room as its server describes it, and what the room screens show

package com.mochyy.mochymusic.together

import com.mochyy.mochymusic.social.SharedTrack
import kotlinx.serialization.Serializable

@Serializable
data class RoomMember(
    val id: String,
    val name: String,
    val avatar: String? = null,
    val host: Boolean = false,
    val seat: Int? = null,
    /** dropped off for a moment; their seat waits for them */
    val away: Boolean = false,
)

/** What's playing: true at server time [at] it was [positionMs] in, moving on at [speed] while [playing]. */
@Serializable
data class RoomPlayState(
    val rev: Int = 0,
    val track: SharedTrack? = null,
    val positionMs: Long = 0,
    val at: Long = 0,
    val playing: Boolean = false,
    val speed: Float = 1f,
    /** a new song is loading on every phone */
    val waiting: Boolean = false,
)

@Serializable
data class RoomSuggestion(
    val id: String,
    val track: SharedTrack,
    val by: String = "",
    val byName: String = "",
)

@Serializable
internal data class RoomSnapshot(
    val code: String,
    val size: Int,
    val roomBased: Boolean,
    val official: Boolean = false,
    val members: List<RoomMember> = emptyList(),
    val seats: List<String?> = emptyList(),
    val state: RoomPlayState = RoomPlayState(),
    val next: SharedTrack? = null,
    val suggestions: List<RoomSuggestion> = emptyList(),
)

/** Everything the room screens draw. */
data class RoomUi(
    val server: String,
    val local: Boolean,
    val official: Boolean,
    val code: String,
    val size: Int,
    val roomBased: Boolean,
    val members: List<RoomMember> = emptyList(),
    val seats: List<String?> = emptyList(),
    val state: RoomPlayState = RoomPlayState(),
    val suggestions: List<RoomSuggestion> = emptyList(),
    val memberId: String? = null,
    val isHost: Boolean = false,
    val connected: Boolean = false,
    /** placing the sound with audio fx's 3d sims instead of the simple seat pan */
    val use3d: Boolean = false,
) {
    val me: RoomMember? get() = members.firstOrNull { it.id == memberId }
    val host: RoomMember? get() = members.firstOrNull { it.host }
    val listening: Int get() = members.count { !it.away }
}

sealed interface RoomProblem {
    data class Refused(val code: String) : RoomProblem
    data object Offline : RoomProblem
    data class Ended(val reason: String) : RoomProblem
    /** this phone has no source for the song the room is on */
    data object CantPlay : RoomProblem
}
