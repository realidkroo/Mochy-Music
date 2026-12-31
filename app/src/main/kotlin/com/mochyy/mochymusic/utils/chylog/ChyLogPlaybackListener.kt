package com.mochyy.mochymusic.utils.chylog

import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import java.io.IOException

// one player's story for the playback log: songs, states, pauses and why, formats, stalls and errors; name tells the crossmix players apart
internal class ChyLogPlaybackListener(private val name: String) : AnalyticsListener {

    private fun log(eventTime: AnalyticsListener.EventTime, text: String) {
        ChyLog.playback("[$name ${time(eventTime.eventPlaybackPositionMs)}] $text")
    }

    override fun onMediaItemTransition(eventTime: AnalyticsListener.EventTime, mediaItem: MediaItem?, reason: Int) {
        val meta = mediaItem?.mediaMetadata
        val why = when (reason) {
            Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> "next by itself"
            Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> "skipped to"
            Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> "repeat"
            else -> "queue changed"
        }
        log(eventTime, "song $why: ${meta?.title} by ${meta?.artist} (${mediaItem?.mediaId})")
    }

    override fun onPlaybackStateChanged(eventTime: AnalyticsListener.EventTime, state: Int) {
        val label = when (state) {
            Player.STATE_IDLE -> "idle"
            Player.STATE_BUFFERING -> "buffering"
            Player.STATE_READY -> "ready"
            Player.STATE_ENDED -> "ended"
            else -> state.toString()
        }
        log(eventTime, "state $label")
    }

    override fun onPlayWhenReadyChanged(eventTime: AnalyticsListener.EventTime, playWhenReady: Boolean, reason: Int) {
        val why = when (reason) {
            Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "asked"
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "audio focus lost"
            Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "headphones out"
            Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "remote"
            Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "song ended"
            Player.PLAY_WHEN_READY_CHANGE_REASON_SUPPRESSED_TOO_LONG -> "held back too long"
            else -> reason.toString()
        }
        log(eventTime, "${if (playWhenReady) "play" else "pause"} ($why)")
    }

    override fun onPlaybackSuppressionReasonChanged(eventTime: AnalyticsListener.EventTime, playbackSuppressionReason: Int) {
        val why = when (playbackSuppressionReason) {
            Player.PLAYBACK_SUPPRESSION_REASON_NONE -> return log(eventTime, "no longer held back")
            Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS -> "another app has the audio for a moment"
            Player.PLAYBACK_SUPPRESSION_REASON_UNSUITABLE_AUDIO_OUTPUT -> "no suitable audio output"
            else -> playbackSuppressionReason.toString()
        }
        log(eventTime, "held back: $why")
    }

    override fun onPositionDiscontinuity(
        eventTime: AnalyticsListener.EventTime,
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        if (reason != Player.DISCONTINUITY_REASON_SEEK && reason != Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) return
        log(eventTime, "seek ${time(oldPosition.positionMs)} to ${time(newPosition.positionMs)}")
    }

    override fun onPlaybackParametersChanged(eventTime: AnalyticsListener.EventTime, playbackParameters: PlaybackParameters) {
        log(eventTime, "speed ${playbackParameters.speed} pitch ${playbackParameters.pitch}")
    }

    override fun onAudioInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
    ) {
        val kbps = if (format.bitrate != Format.NO_VALUE) " ${format.bitrate / 1000} kbps" else ""
        log(eventTime, "format ${format.sampleMimeType} ${format.sampleRate} Hz ${format.channelCount} ch$kbps")
    }

    override fun onAudioDecoderInitialized(
        eventTime: AnalyticsListener.EventTime,
        decoderName: String,
        initializedTimestampMs: Long,
        initializationDurationMs: Long,
    ) {
        log(eventTime, "decoder $decoderName in $initializationDurationMs ms")
    }

    override fun onAudioUnderrun(eventTime: AnalyticsListener.EventTime, bufferSize: Int, bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) {
        log(eventTime, "underrun: ${bufferSizeMs} ms buffer, last fed $elapsedSinceLastFeedMs ms ago")
    }

    override fun onAudioSinkError(eventTime: AnalyticsListener.EventTime, audioSinkError: Exception) {
        log(eventTime, "audio output error ${causes(audioSinkError)}")
    }

    override fun onAudioCodecError(eventTime: AnalyticsListener.EventTime, audioCodecError: Exception) {
        log(eventTime, "decoder error ${causes(audioCodecError)}")
    }

    override fun onAudioTrackInitialized(eventTime: AnalyticsListener.EventTime, audioTrackConfig: AudioSink.AudioTrackConfig) {
        log(eventTime, "output ${audioTrackConfig.sampleRate} Hz encoding ${audioTrackConfig.encoding} buffer ${audioTrackConfig.bufferSize} offload ${audioTrackConfig.offload}")
    }

    override fun onLoadError(
        eventTime: AnalyticsListener.EventTime,
        loadEventInfo: LoadEventInfo,
        mediaLoadData: MediaLoadData,
        error: IOException,
        wasCanceled: Boolean,
    ) {
        log(eventTime, "load failed from ${loadEventInfo.uri.host}: ${causes(error)}")
    }

    override fun onPlayerError(eventTime: AnalyticsListener.EventTime, error: PlaybackException) {
        log(eventTime, "error ${error.errorCodeName}: ${causes(error)}")
    }

    // the whole chain in one line, since the useful part is usually two causes down
    private fun causes(error: Throwable): String {
        val parts = ArrayList<String>()
        var current: Throwable? = error
        while (current != null && parts.size < 6) {
            parts += "${current.javaClass.simpleName}: ${current.message}"
            current = current.cause.takeIf { it !== current }
        }
        return parts.joinToString(" <- ")
    }

    private fun time(ms: Long): String {
        if (ms < 0) return "-"
        val seconds = ms / 1000
        return "%d:%02d.%01d".format(seconds / 60, seconds % 60, (ms % 1000) / 100)
    }
}
