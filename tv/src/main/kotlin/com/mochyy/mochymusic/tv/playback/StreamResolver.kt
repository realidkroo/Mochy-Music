package com.mochyy.mochymusic.tv.playback

import com.mochyy.mochymusic.tv.data.TvAudioQuality
import com.music.innertube.YouTube
import com.music.innertube.models.YouTubeClient
import com.music.innertube.models.response.PlayerResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object StreamResolver {
    private val clients = listOf(
        YouTubeClient.ANDROID_VR_1_61_48,
        YouTubeClient.ANDROID_VR_1_43_32,
        YouTubeClient.ANDROID_VR_NO_AUTH,
        YouTubeClient.IOS,
        YouTubeClient.ANDROID_NO_SDK,
    )

    data class ResolvedStream(
        val url: String,
        val userAgent: String,
        val durationMs: Long,
    )

    suspend fun resolve(videoId: String, quality: TvAudioQuality): Result<ResolvedStream> = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        for (client in clients) {
            val response = YouTube.player(videoId = videoId, client = client).getOrElse {
                lastError = it
                continue
            }
            if (response.playabilityStatus.status != "OK") {
                lastError = IllegalStateException(response.playabilityStatus.reason ?: response.playabilityStatus.status)
                continue
            }
            val format = pickAudioFormat(response, quality) ?: continue
            val url = format.url ?: continue
            val durationMs = format.approxDurationMs?.toLongOrNull()
                ?: response.videoDetails?.lengthSeconds?.toLongOrNull()?.times(1000L)
                ?: 0L
            return@withContext Result.success(ResolvedStream(url = url, userAgent = client.userAgent, durationMs = durationMs))
        }
        Result.failure(lastError ?: IllegalStateException("No playable audio stream found"))
    }

    private fun pickAudioFormat(response: PlayerResponse, quality: TvAudioQuality): PlayerResponse.StreamingData.Format? {
        val candidates = response.streamingData?.adaptiveFormats
            .orEmpty()
            .filter { it.isAudio && !it.url.isNullOrBlank() }
        if (candidates.isEmpty()) return null

        val originals = candidates.filter { it.isOriginal }.ifEmpty { candidates }
        val withinCap = originals.filter { it.bitrate <= quality.maxBitrate }
        val pool = withinCap.ifEmpty { originals }
        return pool.maxByOrNull { it.bitrate }
    }
}
