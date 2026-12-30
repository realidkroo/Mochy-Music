package com.mochyy.mochymusic.module

/** A share link a pack found. [exact] is false for a provider search page. */
data class ResolvedShareLink(
    val url: String,
    val title: String? = null,
    val artist: String? = null,
    val exact: Boolean,
)

/** Implemented by packs that turn the current song into links for other streaming services. */
interface LinkResolverModule : MochyModule {
    /**
     * @param platformId the app's provider id for the destination
     * @param accessToken a short-lived provider token from the app, never a client secret
     * @return null when the pack has no link to offer
     */
    suspend fun resolveLink(platformId: String, track: TrackQuery, accessToken: String? = null): ResolvedShareLink?
}
