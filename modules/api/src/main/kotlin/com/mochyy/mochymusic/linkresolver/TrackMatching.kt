// TrackMatching.kt

package com.mochyy.mochymusic.linkresolver

/** What Mochy already knows about the song being shared, so the resolver doesn't have to re-read it from a URL. */
data class SourceHint(val title: String, val artists: List<String>, val durationMs: Long?)

enum class MatchingAccuracy { STRICT, BALANCED }
