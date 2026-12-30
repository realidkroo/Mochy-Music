package com.mochyy.mochymusic.linkresolver

import com.mochyy.mochymusic.module.catalog.SongItem

/** Everything the resolver needs from whoever hosts it, so it has no Android or app settings code of its own. */
class ResolverEnvironment(
    val matchingAccuracy: MatchingAccuracy = MatchingAccuracy.STRICT,
    val isrcFirstMatching: Boolean = true,
    val versionDetection: Boolean = true,
    val log: (String, Throwable?) -> Unit = { _, _ -> },
    /** YouTube catalog song search; null when there is none. */
    val searchSongs: suspend (String) -> List<SongItem>? = { null },
    val savedCredentials: () -> NativeResolverCredentials = { NativeResolverCredentials() },
    val cachedTidalToken: (now: Long) -> String? = { null },
    val saveTidalToken: (token: String, expiresAt: Long) -> Unit = { _, _ -> },
)
