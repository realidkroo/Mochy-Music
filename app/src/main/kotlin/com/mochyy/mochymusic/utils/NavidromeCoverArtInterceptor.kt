package com.mochyy.mochymusic.utils

import coil3.intercept.Interceptor
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.request.SuccessResult
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.navidrome.NavidromeModule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Rewrites stored Navidrome / OpenSubsonic getCoverArt URLs to the currently signed-in server URL
 * and credentials so songs and albums saved in the local DB keep loading covers after changing
 * server address (e.g. LAN HTTP -> HTTPS), password, or auth mode.
 */
object NavidromeCoverArtInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val rawUrl = chain.request.data as? String
        if (rawUrl == null || !rawUrl.contains("/rest/getCoverArt.view")) {
            return chain.proceed()
        }

        // Wait briefly on cold start if modules haven't finished their initial registration yet
        var nav = ServiceIntegrationBackend.module(ServiceIds.NAVIDROME) as? NavidromeModule
        if (nav == null && ServiceIntegrationBackend.stateVersion.value == 0) {
            withTimeoutOrNull(3_000L) {
                ServiceIntegrationBackend.stateVersion.first { it > 0 }
            }
            nav = ServiceIntegrationBackend.module(ServiceIds.NAVIDROME) as? NavidromeModule
        }

        val freshUrl = nav?.refreshCoverArtUrl(rawUrl) ?: return chain.proceed()
        if (freshUrl == rawUrl) {
            return chain.proceed()
        }

        val builder = chain.request.newBuilder()
            .data(freshUrl)
            .diskCacheKey(null)
        val existingMemKey = chain.request.memoryCacheKey
        if (existingMemKey != null) {
            if (existingMemKey.contains(rawUrl)) {
                builder.memoryCacheKey(existingMemKey.replace(rawUrl, freshUrl))
            } else {
                builder.memoryCacheKey(null as String?)
            }
        }

        val result = chain.withRequest(builder.build()).proceed()
        if (result is SuccessResult) return result

        // If offline or unreachable, fall back to any cover previously cached on disk under the old URL
        if (result is ErrorResult && chain.request.diskCachePolicy.readEnabled) {
            val legacyCacheReq = chain.request.newBuilder()
                .networkCachePolicy(CachePolicy.DISABLED)
                .diskCachePolicy(CachePolicy.READ_ONLY)
                .build()
            val cached = chain.withRequest(legacyCacheReq).proceed()
            if (cached is SuccessResult) return cached
        }
        return result
    }
}
