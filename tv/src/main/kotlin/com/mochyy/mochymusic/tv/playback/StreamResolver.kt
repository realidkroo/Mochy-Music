package com.mochyy.mochymusic.tv.playback

import com.mochyy.mochymusic.tv.data.TvAudioQuality
import com.music.innertube.YouTube
import com.music.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import com.music.innertube.models.YouTubeClient
import com.music.innertube.models.response.PlayerResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object StreamResolver {
    private val clients = listOf(
        YouTubeClient.VISIONOS,
        YouTubeClient.IPADOS,
        YouTubeClient.ANDROID_VR_1_65_10,
        YouTubeClient.ANDROID_VR_1_61_48,
        YouTubeClient.ANDROID_VR_1_43_32,
        YouTubeClient.ANDROID_VR_NO_AUTH,
        YouTubeClient.IOS,
        YouTubeClient.ANDROID_NO_SDK,
    )

    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    data class ResolvedStream(
        val url: String,
        val videoUrl: String? = null,
        val isVideo: Boolean = false,
        val userAgent: String,
        val requestHeaders: Map<String, String>,
        val durationMs: Long,
        val formatBadge: String,
        val sourceLabel: String,
    )

    suspend fun resolve(
        videoId: String,
        quality: TvAudioQuality,
        hintIsVideo: Boolean = false,
        maxVideoHeight: Int = 1080,
    ): Result<ResolvedStream> = withContext(Dispatchers.IO) {
        if (YouTube.visitorData.isNullOrBlank()) {
            YouTube.visitorData().getOrNull()?.let { YouTube.visitorData = it }
        }

        var lastError: Throwable? = null
        for (client in clients) {
            val response = YouTube.player(videoId = videoId, client = client).getOrElse {
                lastError = it
                continue
            }
            if (response.playabilityStatus.status != "OK") {
                lastError = IllegalStateException(response.playabilityStatus.reason ?: response.playabilityStatus.status)
                if (client.ownVisitorId) {
                    YouTube.visitorData().getOrNull()?.let { YouTube.visitorData = it }
                }
                continue
            }

            val videoType = response.videoDetails?.musicVideoType
            val isVideo = when {
                videoType == MUSIC_VIDEO_TYPE_ATV -> false
                !videoType.isNullOrBlank() -> true
                else -> hintIsVideo
            }
            val headers = buildStreamHeaders(client)

            if (isVideo) {
                val adaptiveVideo = pickVideoFormat(response, maxVideoHeight)
                val adaptiveAudio = pickAudioFormat(response, quality)
                val muxedVideo = if (adaptiveVideo == null || adaptiveAudio == null) {
                    pickMuxedVideoFormat(response, maxVideoHeight)
                } else null

                if (adaptiveVideo?.url != null && adaptiveAudio?.url != null &&
                    validateStreamUrl(adaptiveAudio.url!!, client.userAgent, headers) &&
                    validateStreamUrl(adaptiveVideo.url!!, client.userAgent, headers)
                ) {
                    val durationMs = adaptiveAudio.approxDurationMs?.toLongOrNull()
                        ?: adaptiveVideo.approxDurationMs?.toLongOrNull()
                        ?: response.videoDetails?.lengthSeconds?.toLongOrNull()?.times(1000L)
                        ?: 0L
                    val videoTag = adaptiveVideo.qualityLabel ?: adaptiveVideo.height?.let { "${it}p" } ?: "VIDEO"
                    return@withContext Result.success(
                        ResolvedStream(
                            url = adaptiveAudio.url!!,
                            videoUrl = adaptiveVideo.url!!,
                            isVideo = true,
                            userAgent = client.userAgent,
                            requestHeaders = headers,
                            durationMs = durationMs,
                            formatBadge = "$videoTag · ${formatBadgeFor(adaptiveAudio)}",
                            sourceLabel = "InnerTube/${client.friendlyName ?: client.clientName}",
                        ),
                    )
                } else if (muxedVideo?.url != null && validateStreamUrl(muxedVideo.url!!, client.userAgent, headers)) {
                    val durationMs = muxedVideo.approxDurationMs?.toLongOrNull()
                        ?: response.videoDetails?.lengthSeconds?.toLongOrNull()?.times(1000L)
                        ?: 0L
                    val videoTag = muxedVideo.qualityLabel ?: muxedVideo.height?.let { "${it}p" } ?: "VIDEO"
                    return@withContext Result.success(
                        ResolvedStream(
                            url = muxedVideo.url!!,
                            videoUrl = null,
                            isVideo = true,
                            userAgent = client.userAgent,
                            requestHeaders = headers,
                            durationMs = durationMs,
                            formatBadge = "$videoTag MP4",
                            sourceLabel = "InnerTube/${client.friendlyName ?: client.clientName}",
                        ),
                    )
                }
            }

            val format = pickAudioFormat(response, quality) ?: continue
            val url = format.url ?: continue

            if (!validateStreamUrl(url, client.userAgent, headers)) {
                lastError = IllegalStateException("Stream URL rejected (${client.friendlyName ?: client.clientName})")
                continue
            }

            val durationMs = format.approxDurationMs?.toLongOrNull()
                ?: response.videoDetails?.lengthSeconds?.toLongOrNull()?.times(1000L)
                ?: 0L

            return@withContext Result.success(
                ResolvedStream(
                    url = url,
                    videoUrl = null,
                    isVideo = isVideo,
                    userAgent = client.userAgent,
                    requestHeaders = headers,
                    durationMs = durationMs,
                    formatBadge = formatBadgeFor(format),
                    sourceLabel = "InnerTube/${client.friendlyName ?: client.clientName}",
                ),
            )
        }
        Result.failure(lastError ?: IllegalStateException("No playable audio stream found"))
    }

    private fun buildStreamHeaders(client: YouTubeClient): Map<String, String> {
        if (client.isNativeApp) return emptyMap()
        val origin = client.apiOrigin
        return mapOf(
            "Origin" to origin,
            "Referer" to "$origin/",
        )
    }

    private fun validateStreamUrl(url: String, userAgent: String, headers: Map<String, String>): Boolean {
        return runCatching {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Range", "bytes=0-0")
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            probeClient.newCall(reqBuilder.build()).execute().use { resp ->
                resp.code in 200..299 || resp.code == 206
            }
        }.getOrDefault(false)
    }

    private fun pickVideoFormat(
        response: PlayerResponse,
        maxHeight: Int,
    ): PlayerResponse.StreamingData.Format? {
        val candidates = response.streamingData?.adaptiveFormats
            .orEmpty()
            .filter { !it.isAudio && !it.url.isNullOrBlank() && (it.height ?: 0) > 0 }
        if (candidates.isEmpty()) return null

        // Prefer hardware-friendly H.264 (avc1 / mp4) for broad Android TV box compatibility
        val h264 = candidates.filter { it.mimeType.contains("avc1", ignoreCase = true) || it.mimeType.contains("video/mp4", ignoreCase = true) }
        val pool = h264.ifEmpty { candidates }
        val withinCap = pool.filter { (it.height ?: 0) <= maxHeight }
        return withinCap.ifEmpty { pool }
            .maxWithOrNull(compareBy<PlayerResponse.StreamingData.Format> { it.height ?: 0 }.thenBy { it.bitrate })
    }

    private fun pickMuxedVideoFormat(
        response: PlayerResponse,
        maxHeight: Int,
    ): PlayerResponse.StreamingData.Format? {
        val candidates = response.streamingData?.formats
            .orEmpty()
            .filter { !it.isAudio && !it.url.isNullOrBlank() }
        if (candidates.isEmpty()) return null
        val withinCap = candidates.filter { (it.height ?: 0) <= maxHeight }
        return withinCap.ifEmpty { candidates }
            .maxWithOrNull(compareBy<PlayerResponse.StreamingData.Format> { it.height ?: 0 }.thenBy { it.bitrate })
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

    private fun formatBadgeFor(format: PlayerResponse.StreamingData.Format): String {
        val mime = format.mimeType.lowercase()
        val codec = when {
            mime.contains("opus") || mime.contains("webm") -> "OPUS"
            mime.contains("mp4a") || mime.contains("aac") || mime.contains("mp4") -> "AAC"
            else -> "AUDIO"
        }
        val kbps = (format.bitrate / 1000).coerceAtLeast(32)
        return "$codec ${kbps}K"
    }
}
