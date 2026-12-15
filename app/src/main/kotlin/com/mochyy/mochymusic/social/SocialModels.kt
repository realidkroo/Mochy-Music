// what mochy's server sends back about people, shaped like its json so it reads straight in

package com.mochyy.mochymusic.social

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Someone in a list: search results, followers, people you follow. */
@Serializable
data class SocialPerson(
    val id: String,
    val handle: String,
    val name: String,
    val avatar: String? = null,
    val following: Boolean = false,
    val followers: Int? = null,
)

/** A playlist, album or artist someone put on their profile; [ref] is a playlist id or a YouTube browse id. */
@Serializable
data class SocialShare(
    val kind: String = "",
    val ref: String,
    val title: String,
    val subtitle: String? = null,
    val cover: String? = null,
)

@Serializable
data class SocialShares(
    val playlists: List<SocialShare> = emptyList(),
    val albums: List<SocialShare> = emptyList(),
    val artists: List<SocialShare> = emptyList(),
)

@Serializable
data class ListeningTime(
    val allMs: Long = 0,
    val yearMs: Long = 0,
    val year: Int = 0,
    val weekMs: Long = 0,
    val monthMs: Long = 0,
    val years: Map<String, Long> = emptyMap(),
    // false when the person hid it; they still see their own
    val shown: Boolean = true,
)

/** Only ever on your own profile. */
@Serializable
data class ProfileSettings(
    val hideAvatar: Boolean = false,
    val showTime: Boolean = true,
    @SerialName("private") val isPrivate: Boolean = false,
)

@Serializable
data class SocialProfile(
    val id: String,
    val handle: String,
    val name: String,
    val avatar: String? = null,
    val self: Boolean = false,
    val following: Boolean = false,
    val followsYou: Boolean = false,
    @SerialName("private") val isPrivate: Boolean = false,
    /** a private profile seen by someone who isn't a mutual: only the name and picture come through */
    val hidden: Boolean = false,
    val banner: String? = null,
    val followers: Int = 0,
    val followingCount: Int = 0,
    val mutuals: Int = 0,
    val time: ListeningTime? = null,
    val shares: SocialShares = SocialShares(),
    val settings: ProfileSettings? = null,
) {
    val url: String get() = "${SocialServer.Official}/user/$handle"
}

@Serializable
data class SignInReply(
    /** null when the session the app sent is still good and was only refreshed */
    val session: String? = null,
    val member: Boolean = false,
    /** false for a discord login from before mochy asked to see server membership */
    val memberScope: Boolean = false,
    val me: SocialProfile,
)

@Serializable
data class PeoplePage(
    val people: List<SocialPerson> = emptyList(),
    /** pass back as before= for the next fifty, null at the end */
    val next: Long? = null,
)

/** The three lists a profile's counts open. */
enum class PeopleKind(val wire: String) { Followers("followers"), Following("following"), Mutuals("mutuals") }

@Serializable
internal data class PeopleList(val people: List<SocialPerson> = emptyList())

@Serializable
internal data class ServerError(val error: String = "server")

object SocialServer {
    /** mochy's own server; its pages live on the same address */
    const val Official = "https://mochy.fun"
    const val Base = "/l2g"
}
