package com.mochyy.mochymusic.utils

import coil3.intercept.Interceptor
import coil3.network.HttpException
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.request.SuccessResult
import com.mochyy.mochymusic.ui.utils.resize
import kotlinx.coroutines.delay
import timber.log.Timber
import java.io.IOException

// how long a failed cover waits before each new try
private val RetryWaitsMs = longArrayOf(1_000L, 3_000L)

// the size a download keeps its cover at
const val DownloadedCoverPx = 1200

// the sizes a cover may already be saved at: a download's own, then the one most of the app asks for
private val SavedCoverSizes = intArrayOf(DownloadedCoverPx, 544)

// a cover from the web that fails on a dropped connection, a timeout or a busy server is asked for again, instead of leaving its tile blank until the row scrolls away
object ImageRetry : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        var result = chain.proceed()
        if (!isFromWeb(chain.request.data)) return result
        if (result is ErrorResult) {
            tryYtimgFallback(chain, result.throwable)?.let { return it }
            if (worthAnotherTry(result.throwable)) {
                tryDiskCacheFallback(chain)?.let { return it }
            }
        }
        var tries = 0
        for (wait in RetryWaitsMs) {
            val error = result as? ErrorResult ?: return result
            if (!worthAnotherTry(error.throwable)) return result
            delay(wait)
            tries++
            result = chain.proceed()
        }
        // still failing after every try: says why in logcat (tag Covers), so a blank tile can be traced
        (result as? ErrorResult)?.let { Timber.tag("Covers").w(it.throwable, "Cover still failing after $tries tries") }
        return result
    }

    // older <720p YouTube videos return 404 for maxresdefault; step down to hq720 (still 16:9) then hqdefault
    private suspend fun tryYtimgFallback(chain: Interceptor.Chain, error: Throwable): SuccessResult? {
        if (error !is HttpException || error.response.code != 404) return null
        val url = chain.request.data as? String ?: return null
        if (!url.contains("i.ytimg.com") || url.contains("sqp=")) return null
        val candidates = ytimgFallbacks(url)
        for (fallback in candidates) {
            val res = chain.withRequest(chain.request.newBuilder().data(fallback).build()).proceed()
            if (res is SuccessResult) return res
        }
        return null
    }

    internal fun ytimgFallbacks(url: String): List<String> = when {
        url.contains("maxresdefault.") -> listOf(
            url.replace("maxresdefault.", "hq720."),
            url.replace("maxresdefault.", "hqdefault."),
        )
        url.contains("hq720.") -> listOf(url.replace("hq720.", "hqdefault."))
        else -> emptyList()
    }

    // offline or expired cache entries still sit on disk, read them straight without hitting the network
    private suspend fun tryDiskCacheFallback(chain: Interceptor.Chain): SuccessResult? {
        val req = chain.request
        if (!req.diskCachePolicy.readEnabled || !req.networkCachePolicy.readEnabled) return null
        val offlineReq = req.newBuilder()
            .networkCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.READ_ONLY)
            .build()
        (chain.withRequest(offlineReq).proceed() as? SuccessResult)?.let { return it }
        // lists ask for a small copy but a download saves a big one, so without this downloaded songs had blank covers offline
        val url = req.data as? String ?: return null
        for (px in SavedCoverSizes) {
            val saved = url.resize(px, px).takeIf { it != url } ?: continue
            (chain.withRequest(offlineReq.newBuilder().data(saved).build()).proceed() as? SuccessResult)?.let { return it }
        }
        return null
    }

    private fun isFromWeb(data: Any): Boolean {
        val text = data.toString()
        return text.startsWith("https://") || text.startsWith("http://")
    }

    // network trouble, coil thinking the phone was offline (a 504 from the cache), or the server asking to wait; a missing or broken picture would only fail the same way again
    private fun worthAnotherTry(error: Throwable): Boolean = when (error) {
        is IOException -> true
        is HttpException -> error.response.code.let { it == 408 || it == 429 || it >= 500 }
        else -> false
    }
}
