package com.mochyy.mochymusic.playback.audio

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.mochyy.mochymusic.eq.AudioFxService
import com.mochyy.mochymusic.eq.audio.ReplayGainTags
import com.mochyy.mochymusic.eq.audio.TrackLevel
import com.mochyy.mochymusic.eq.audio.VolumeCurve
import java.nio.ByteBuffer

// tells the crossmix renderer where in its song each buffer sits, media3 1.7 gives audio processors no timestamps but every buffer passes through here with one along with the stream offset that turns it into a position, and the processor runs inside the buffer handler so its timestamp is always for the audio it's about to see
@UnstableApi
class CrossmixClockSink(
    delegate: AudioSink,
    private val processor: CrossmixTransitionAudioProcessor,
    private val audioFx: AudioFxService? = null,
    /** this player's song's ReplayGain, applied as part of its volume */
    private val replayGain: ReplayGainTags? = null,
    /** this player's song's "even out songs" level, its own so a mix's two songs never swap levels */
    private val trackLevel: TrackLevel? = null,
    /** the visualizer's ear: every buffer, with its time, before the processors touch it */
    private val spectrum: AudioSpectrum? = null,
    /** music a quality swap leaves out of its copy to catch up with the song */
    private val skip: StreamSkip? = null,
    /** a quality swap's fade between its two copies */
    private val fade: StreamFade? = null,
) : ForwardingAudioSink(delegate) {

    private var lastTimestampUs = Long.MIN_VALUE
    private var sinkTimeUs = 0L
    private var streamOffsetUs = 0L
    // the faded copy of the buffer being handled, when there is one
    private var faded: ByteBuffer? = null

    // Audio FX's volume curve shapes every volume the player is given (the slider, ducking, fades)
    private var requestedVolume = 1f
    private var appliedCurve: VolumeCurve? = null
    private var appliedReplayGain = 1f
    private var appliedTrackNormalization = 1f
    private var appliedMatch = 1f

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        // a buffer the sink couldn't take yet comes back with the same timestamp part consumed, and stamping it again would pull the clock back by whatever was already processed
        if (presentationTimeUs != lastTimestampUs) {
            lastTimestampUs = presentationTimeUs
            processor.onInputTimestamp(presentationTimeUs)
            spectrum?.onBuffer(buffer, presentationTimeUs)
            val held = buffer.remaining()
            sinkTimeUs = skip?.take(buffer, presentationTimeUs) ?: presentationTimeUs
            // left out whole; only asked of a new buffer, as the precision sink empties one it's still holding sound from
            if (held > 0 && !buffer.hasRemaining()) return true
            faded = fade?.apply(buffer, presentationTimeUs - streamOffsetUs + (skip?.lengthUs(held - buffer.remaining()) ?: 0L))?.takeIf { it !== buffer }
        }
        // the curve or the song's normalization changed and the player won't send its unchanged volume again
        if (audioFx != null && (
                audioFx.volumeCurve !== appliedCurve ||
                    replayGainFactor() != appliedReplayGain ||
                    trackNormalizationFactor() != appliedTrackNormalization ||
                    matchFactor() != appliedMatch
                )
        ) applyVolume()
        val copy = faded ?: return super.handleBuffer(buffer, sinkTimeUs, encodedAccessUnitCount)
        val done = super.handleBuffer(copy, sinkTimeUs, encodedAccessUnitCount)
        if (done) buffer.position(buffer.limit())
        return done
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val positionUs = super.getCurrentPositionUs(sourceEnded)
        return if (positionUs == AudioSink.CURRENT_POSITION_NOT_SET) positionUs else skip?.positionOf(positionUs) ?: positionUs
    }

    override fun setVolume(volume: Float) {
        requestedVolume = volume
        applyVolume()
    }

    private fun applyVolume() {
        val curve = audioFx?.volumeCurve
        appliedCurve = curve
        appliedReplayGain = replayGainFactor()
        appliedTrackNormalization = trackNormalizationFactor()
        appliedMatch = matchFactor()
        super.setVolume((curve?.gain(requestedVolume) ?: requestedVolume) * appliedReplayGain * appliedTrackNormalization * appliedMatch)
    }

    private fun replayGainFactor(): Float {
        val fx = audioFx ?: return 1f
        return replayGain?.linear(fx.replayGain, fx.normalize) ?: 1f
    }

    // applies with normalization on or off, it only matches the copy to what was just heard
    private fun matchFactor(): Float = trackLevel?.match?.coerceIn(0.05f, 1f) ?: 1f

    private fun trackNormalizationFactor(): Float {
        val fx = audioFx ?: return 1f
        if (!fx.normalize) return 1f
        // a file with its own ReplayGain tags uses those instead of YouTube's loudness metadata
        if (replayGain?.present == true) return 1f
        return trackLevel?.linear?.coerceIn(0.03f, 1f) ?: 1f
    }

    override fun configure(inputFormat: androidx.media3.common.Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        spectrum?.configure(inputFormat)
        skip?.configure(inputFormat)
        fade?.configure(inputFormat)
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
    }

    override fun flush() {
        lastTimestampUs = Long.MIN_VALUE
        spectrum?.flush()
        skip?.flush()
        fade?.flush()
        faded = null
        super.flush()
    }

    override fun reset() {
        skip?.flush()
        fade?.flush()
        faded = null
        super.reset()
    }

    override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) {
        processor.onStreamOffset(outputStreamOffsetUs)
        // the next song has a clock of its own
        if (outputStreamOffsetUs != streamOffsetUs) fade?.flush()
        streamOffsetUs = outputStreamOffsetUs
        spectrum?.onStreamOffset(outputStreamOffsetUs)
        super.setOutputStreamOffsetUs(outputStreamOffsetUs)
    }
}
