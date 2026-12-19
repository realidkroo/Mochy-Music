package com.mochyy.mochymusic.playback

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.mochyy.mochymusic.module.SourceStream
import com.mochyy.mochymusic.playback.audio.AudioSpectrum
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow

// moves a playing song onto a better copy with no gap: found while the first copy plays, loaded on a muted second player, lined up to the same moment of music, matched in loudness, then faded in
@UnstableApi
internal class QualityUpgradeDirector(private val scope: () -> CoroutineScope, private val host: Host) {

    interface Host {
        val currentPlayer: ExoPlayer
        // nothing else owns the volume or a second player right now: a crossfade, crossmix, casting or an exclusive dac
        fun canSwap(): Boolean
        // the end of the song that belongs to crossfade or crossmix, which the swap keeps clear of
        fun tailReservedMs(): Long
        // the player volume that plays this share of the song's level, through the volume curve
        fun volumeFor(share: Float): Float
        // how long the copy gets to load, Audio Quality's provider wait
        fun waitMs(): Long
        // the better copy, asked of the providers ahead of youtube, off the main thread; null when none has it
        suspend fun find(mediaId: String): Found?
        suspend fun higher(previous: Found): Found?
        fun onMissed(mediaId: String)
        // a muted, paused second player on the same queue and song, loading the found copy
        fun createStandby(found: Found, positionMs: Long): ExoPlayer
        // the copy becomes the player everything follows, the old one plays on underneath it for the fade
        fun promote(standby: ExoPlayer, outgoing: ExoPlayer, found: Found)
        // the fade is over or called off: the new player gets its whole volume and the old one goes
        fun finish(outgoing: ExoPlayer)
        fun discard(standby: ExoPlayer)
        fun spectrumOf(player: ExoPlayer): AudioSpectrum?
        // what the player's own gains (replaygain, normalization) do to its song, in db
        fun heardGainDb(player: ExoPlayer): Float
        fun setMatch(player: ExoPlayer, linear: Float)
        // a line in the app's playback log, the only place a release build says why a swap didn't happen
        fun note(mediaId: String, message: String)
    }

    class Found(
        val mediaId: String,
        val providerId: String,
        val providerName: String,
        val stream: SourceStream,
        val fromCodec: String,
        val toCodec: String,
    )

    private data class Alignment(val offsetMs: Long, val crossfade: Boolean = true)

    private val _notice = MutableStateFlow<QualityUpgradeNotice?>(null)
    val notice: StateFlow<QualityUpgradeNotice?> = _notice.asStateFlow()

    // the second player while it loads, so its track events stay out of the badge until it's heard
    var standby: ExoPlayer? = null
        private set

    private var job: Job? = null
    private var target: String? = null

    fun start(mediaId: String) {
        if (target == mediaId && job?.isActive == true) return
        cancel()
        target = mediaId
        job = scope().launch {
            // a player call going wrong ends this try, never the app
            try {
                run(mediaId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(Tag).w(e, "Quality upgrade for $mediaId stopped")
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        target = null
    }

    private suspend fun run(mediaId: String, previous: Found? = null) {
        val found = try {
            withContext(Dispatchers.IO) { if (previous == null) host.find(mediaId) else host.higher(previous) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (found == null) {
            if (previous == null) host.onMissed(mediaId)
            return
        }
        var why = "it stopped"
        val outgoing = host.currentPlayer
        if (outgoing.currentMediaItem?.mediaId != mediaId) return
        _notice.value = QualityUpgradeNotice(mediaId, found.fromCodec, found.toCodec, found.providerName)
        var copy: ExoPlayer? = null
        var promoted = false
        try {
            val loading = host.createStandby(found, outgoing.currentPosition + LoadLeadMs)
            copy = loading
            standby = loading
            why = "its copy didn't load"
            if (!awaitReady(loading, host.waitMs())) return
            why = "this phone can't decode its copy"
            // a copy no decoder here takes would fade the song into silence
            if (!loading.currentTracks.isTypeSupported(C.TRACK_TYPE_AUDIO, true)) return
            why = "its copy runs ${abs(loading.duration - outgoing.duration) / 1000} s off, another recording"
            if (!QualityAutoUpgrade.durationMatches(outgoing.duration, loading.duration)) return
            why = "the two copies couldn't be lined up"
            val alignment = lineUp(loading, outgoing, mediaId) ?: return
            why = "the decoded audio did not improve"
            val decoded = loading.audioFormat ?: return
            val codec = StreamFacts.codecOf(decoded.sampleMimeType) ?: return
            if (codec !in setOf("FLAC", "ALAC", "PCM")) return
            if (previous != null && decoded.sampleRate <= maxOf(48000, outgoing.audioFormat?.sampleRate ?: 0)) return
            if (host.currentPlayer !== outgoing || !host.canSwap() || !outgoing.isPlaying || !loading.isPlaying ||
                outgoing.currentMediaItem?.mediaId != mediaId || loading.currentMediaItem?.mediaId != mediaId ||
                abs(loading.currentPosition - outgoing.currentPosition - alignment.offsetMs) > 80L) return
            standby = null
            host.promote(loading, outgoing, found)
            promoted = true
            if (alignment.crossfade) fade(loading, outgoing, alignment.offsetMs)
        } finally {
            if (standby === copy) standby = null
            if (promoted) host.finish(outgoing) else copy?.let(host::discard)
            if (_notice.value?.mediaId == mediaId) _notice.value = null
            // a copy that wouldn't load or line up isn't tried again on every seek; a skip isn't a miss
            if (previous == null && !promoted && currentCoroutineContext().isActive) {
                host.onMissed(mediaId)
                host.note(mediaId, "Stayed on ${found.fromCodec}: $why")
            }
        }
        if (previous == null && found.providerId.startsWith("web.") && (host.currentPlayer.audioFormat?.sampleRate ?: 0) <= 48000) {
            delay(4500)
            val player = host.currentPlayer
            if (player === copy && player.currentMediaItem?.mediaId == mediaId && player.isPlaying && host.canSwap() &&
                player.duration - player.currentPosition > host.tailReservedMs() + 20_000L) run(mediaId, found)
        }
    }

    // starts the copy, muted, at the moment of music the main player is at: by the two clocks first, then by the music itself, and returns where it sits against the main
    private suspend fun lineUp(copy: ExoPlayer, main: ExoPlayer, mediaId: String): Alignment? {
        var startLatencyMs = FirstStartLatencyMs
        var leadMs = StartLeadMs
        var offsetMs = 0L
        var match: CopyMatch? = null
        var lastError = Long.MAX_VALUE
        repeat(MaxTries) {
            if (!awaitPlayable(copy, main, mediaId)) return null
            lastError = Long.MAX_VALUE
            var missedByMs = 0L
            val drift = startTogether(copy, main, offsetMs, startLatencyMs, leadMs) { missedByMs = it }
            if (copy.playerError != null) return null
            if (drift == null) {
                // the main got there before the copy was ready, so it gets more of a head start
                leadMs = maxOf(leadMs * 2, leadMs + missedByMs + StartLeadMs).coerceAtMost(MaxLeadMs)
                return@repeat
            }
            val error = drift - offsetMs
            if (abs(error) > ClockToleranceMs) {
                lastError = error
                // AudioTrack can settle differently after each seek, so correct only part of each measurement.
                val correction = (error / 2).coerceIn(-MaxStartCorrectionMs, MaxStartCorrectionMs)
                startLatencyMs = (startLatencyMs - correction).coerceIn(0L, StartLeadMs - WaitPollMs)
                return@repeat
            }
            if (match == null) {
                val heard = listenToBoth(copy, main) ?: return@repeat
                match = heard
                val wanted = if (heard.sure) -heard.lagMs else 0L
                if (abs(wanted - offsetMs) > MusicToleranceMs) {
                    offsetMs = wanted
                    return@repeat
                }
            }
            applyLevel(copy, main, match)
            return Alignment(offsetMs)
        }
        if (abs(lastError) <= LooseToleranceMs) {
            applyLevel(copy, main, match)
            return Alignment(offsetMs)
        }
        return seekForDirectSwitch(copy, main, mediaId, offsetMs)
    }

    // Reuse the loaded source at the current position, as a manual source switch does.
    // Keep the original player audible unless the replacement is ready to take over.
    private suspend fun seekForDirectSwitch(copy: ExoPlayer, main: ExoPlayer, mediaId: String, offsetMs: Long): Alignment? {
        if (host.currentPlayer !== main || main.currentMediaItem?.mediaId != mediaId ||
            !main.isPlaying || !host.canSwap() || copy.playerError != null ||
            main.duration <= 0L || copy.duration <= 0L ||
            !QualityAutoUpgrade.durationMatches(main.duration, copy.duration)
        ) return null

        copy.pause()
        val positionMs = main.currentPosition
        copy.seekTo((positionMs + offsetMs).coerceIn(0L, copy.duration - 1))
        if (!awaitReady(copy, DirectSwitchSeekTimeoutMs)) return null
        if (host.currentPlayer !== main || main.currentMediaItem?.mediaId != mediaId ||
            !main.isPlaying || !host.canSwap() || copy.playerError != null ||
            copy.currentMediaItem?.mediaId != mediaId ||
            abs(copy.currentPosition - main.currentPosition - offsetMs) > DirectSwitchSeekTimeoutMs
        ) return null

        copy.play()
        val position = copy.currentPosition
        withTimeoutOrNull(DirectSwitchSeekTimeoutMs) {
            while (!copy.isPlaying || copy.currentPosition <= position) {
                if (copy.playerError != null || !main.isPlaying) return@withTimeoutOrNull null
                delay(FrameMs)
            }
            true
        } ?: return null
        val drift = abs(copy.currentPosition - main.currentPosition - offsetMs)
        if (drift > 80L) return null
        return Alignment(offsetMs, crossfade = drift <= LooseToleranceMs)
    }

    // waits until the main is really playing and nothing else is using a second player, the copy held still meanwhile; false once the song or the player changed, or the song is too near its end
    private suspend fun awaitPlayable(copy: ExoPlayer, main: ExoPlayer, mediaId: String): Boolean {
        while (true) {
            if (host.currentPlayer !== main || main.currentMediaItem?.mediaId != mediaId) return false
            if (main.isPlaying && host.canSwap()) break
            if (copy.playWhenReady) copy.pause()
            delay(WaitPollMs)
        }
        val duration = main.duration
        return duration <= 0L || duration - main.currentPosition > host.tailReservedMs() + MinRoomMs
    }

    // seeks the copy just ahead of the main, starts it as the main reaches that spot and says how far apart the two clocks are; null when the main got there first
    private suspend fun startTogether(
        copy: ExoPlayer,
        main: ExoPlayer,
        offsetMs: Long,
        startLatencyMs: Long,
        leadMs: Long,
        onMissedStart: (latenessMs: Long) -> Unit,
    ): Long? {
        copy.pause()
        val mainPosition = main.currentPosition
        val preparedSpot = copy.currentPosition - offsetMs
        val spot = if (copy.playbackState == Player.STATE_READY &&
            preparedSpot in (mainPosition + leadMs)..(mainPosition + MaxLeadMs)
        ) {
            // Reuse the buffered position when it still gives both players time to start.
            preparedSpot
        } else {
            val target = mainPosition + leadMs
            copy.seekTo(target + offsetMs)
            if (!awaitReady(copy, SeekTimeoutMs)) return null
            target
        }
        val startAt = spot - startLatencyMs
        val lateness = main.currentPosition - startAt
        if (lateness > 0L) {
            onMissedStart(lateness)
            return null
        }
        while (main.isPlaying) {
            val left = startAt - main.currentPosition
            if (left <= 0L) break
            // Recheck periodically if the main player slows down, pauses or buffers.
            delay(if (left > 24L) (left - 12L).coerceAtMost(WaitPollMs) else 1L)
        }
        if (!main.isPlaying) return null
        copy.play()
        listen(copy, main)
        val started = withTimeoutOrNull(PlayTimeoutMs) {
            while (!copy.isPlaying) {
                listen(copy, main)
                delay(FrameMs)
            }
            true
        }
        if (started == null) return null
        // a seek gives the copy a new audio track, whose position is a guess until its timestamps come in about a second later
        val settleUntil = SystemClock.elapsedRealtime() + SettleMs
        while (SystemClock.elapsedRealtime() < settleUntil) {
            listen(copy, main)
            delay(FrameMs)
        }
        val drifts = ArrayList<Long>(DriftSamples)
        repeat(DriftSamples) {
            if (!copy.isPlaying || !main.isPlaying) return null
            drifts += copy.currentPosition - main.currentPosition
            listen(copy, main)
            delay(FrameMs)
        }
        drifts.sort()
        return drifts[drifts.size / 2]
    }

    // lets both play side by side long enough to compare the music, then lines the spectra up; null when either stopped meanwhile
    private suspend fun listenToBoth(copy: ExoPlayer, main: ExoPlayer): CopyMatch? {
        val until = SystemClock.elapsedRealtime() + ListenMs
        while (SystemClock.elapsedRealtime() < until) {
            if (!copy.isPlaying || !main.isPlaying) return null
            listen(copy, main)
            delay(FrameMs)
        }
        val mainAt = main.currentPosition
        val copyAt = copy.currentPosition
        val mainFrames = host.spectrumOf(main)?.frames(mainAt - LookBackMs, mainAt + LookAheadMs).orEmpty()
        val copyFrames = host.spectrumOf(copy)?.frames(copyAt - LookBackMs, copyAt + LookAheadMs).orEmpty()
        // an offloaded player hands no pcm over, so there's nothing to compare and the clocks have to do
        return withContext(Dispatchers.Default) { QualityAutoUpgrade.compare(mainFrames, copyFrames) } ?: CopyMatch(0L, sure = false, levelDb = null)
    }

    // the copy is trimmed down to what the main is heard at, so the end of the fade doesn't jump in loudness
    private fun applyLevel(copy: ExoPlayer, main: ExoPlayer, match: CopyMatch?) {
        val raw = match?.levelDb ?: return
        val trimDb = (host.heardGainDb(main) - host.heardGainDb(copy) - raw).coerceIn(-MaxTrimDb, 0f)
        if (trimDb > -MinTrimDb) return
        host.setMatch(copy, 10f.pow(trimDb / 20f))
    }

    private fun listen(copy: ExoPlayer, main: ExoPlayer) {
        host.spectrumOf(copy)?.listen()
        host.spectrumOf(main)?.listen()
    }

    // the two are the same music lined up, so their shares always add to one; an equal-power curve would swell in the middle
    private suspend fun fade(copy: ExoPlayer, outgoing: ExoPlayer, offsetMs: Long) {
        var heardMs = 0L
        var last = SystemClock.elapsedRealtime()
        while (heardMs < FadeMs) {
            delay(FrameMs)
            val now = SystemClock.elapsedRealtime()
            // a pause or a seek mid-fade ends it there, the two would come back apart
            if (!copy.playWhenReady || copy.playbackState != Player.STATE_READY) return
            if (abs(copy.currentPosition - outgoing.currentPosition - offsetMs) > BrokenAlignmentMs) return
            if (copy.isPlaying) heardMs += now - last
            last = now
            val progress = (heardMs.toFloat() / FadeMs).coerceIn(0f, 1f)
            val share = ((1.0 - cos(PI * progress)) / 2.0).toFloat()
            copy.volume = host.volumeFor(share)
            outgoing.volume = host.volumeFor(1f - share)
        }
    }

    // true once the player has enough to play, false on an error or after the wait
    private suspend fun awaitReady(player: ExoPlayer, timeoutMs: Long): Boolean = withTimeoutOrNull(timeoutMs) {
        while (player.playbackState != Player.STATE_READY) {
            if (player.playerError != null || player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                return@withTimeoutOrNull false
            }
            delay(WaitPollMs)
        }
        true
    } ?: false

    private companion object {
        const val Tag = "QualityUpgrade"
        // the copy starts loading a little ahead of the song, where it'll be picked up from
        const val LoadLeadMs = 1_500L
        const val SeekTimeoutMs = 5_000L
        const val PlayTimeoutMs = 1_500L
        const val StartLeadMs = 450L
        const val MaxLeadMs = 4_000L
        // a guess at how long a started player takes to be heard, learned on every try
        const val FirstStartLatencyMs = 60L
        const val MaxStartCorrectionMs = 80L
        const val SettleMs = 1_200L
        // about 400 ms of frames, so the position steps the player reports average out
        const val DriftSamples = 25
        const val MaxTries = 3
        const val ClockToleranceMs = 15L
        const val LooseToleranceMs = 40L
        const val DirectSwitchSeekTimeoutMs = 400L
        const val MusicToleranceMs = 10L
        const val ListenMs = 1_800L
        const val LookBackMs = 2_600L
        const val LookAheadMs = 400L
        // room left after the swap before crossfade or crossmix want the song's end
        const val MinRoomMs = 8_000L
        const val MaxTrimDb = 12f
        const val MinTrimDb = 0.4f
        const val FadeMs = 600L
        const val BrokenAlignmentMs = 150L
        const val FrameMs = 16L
        const val WaitPollMs = 50L
    }
}
