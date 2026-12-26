package com.mochyy.mochymusic.playback

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.mochyy.mochymusic.module.SourceStream
import com.mochyy.mochymusic.playback.audio.AudioSpectrum
import com.mochyy.mochymusic.playback.audio.StreamFade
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
        // leaves this much of the player's music out, from what it plays next
        fun skip(player: ExoPlayer, us: Long)
        // true until what was left out has gone by in what's heard, not just in what's loaded
        fun isSkipping(player: ExoPlayer): Boolean
        // fades the player's own sound at an exact moment of the song
        fun fadeOf(player: ExoPlayer): StreamFade?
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

    private data class Alignment(val offsetMs: Double)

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
        val startedAt = SystemClock.elapsedRealtime()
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
        val foundAt = SystemClock.elapsedRealtime()
        var why = "it stopped"
        // a good copy that only ran out of song is worth another go on a seek back or a replay
        var ranOut = false
        val outgoing = host.currentPlayer
        if (outgoing.currentMediaItem?.mediaId != mediaId) return
        _notice.value = QualityUpgradeNotice(mediaId, found.fromCodec, found.toCodec, found.providerName)
        var copy: ExoPlayer? = null
        var promoted = false
        try {
            val loading = host.createStandby(found, outgoing.currentPosition + LoadLeadMs)
            copy = loading
            standby = loading
            // never quite silent: a track at zero is heard late, and with a click, once it's turned up
            loading.volume = host.volumeFor(WhisperShare)
            why = "its copy didn't load"
            if (!awaitReady(loading, host.waitMs())) return
            host.note(mediaId, "Found a better copy in ${foundAt - startedAt} ms, ready after ${SystemClock.elapsedRealtime() - foundAt} ms more")
            why = "this phone can't decode its copy"
            // a copy no decoder here takes would fade the song into silence
            if (!loading.currentTracks.isTypeSupported(C.TRACK_TYPE_AUDIO, true)) return
            why = "its copy runs ${abs(loading.duration - outgoing.duration) / 1000} s off, another recording"
            if (!QualityAutoUpgrade.durationMatches(outgoing.duration, loading.duration)) return
            var alignment: Alignment
            var fadeAtMs: Long?
            // a fade that was called off once is done by volume the next time, so the switch can't go round in circles
            var byVolume = false
            while (true) {
                why = "the two copies couldn't be lined up in time"
                ranOut = true
                alignment = lineUp(loading, outgoing, mediaId) ?: return
                val left = outgoing.duration - outgoing.currentPosition
                if (outgoing.duration > 0L && left < host.tailReservedMs() + SwapRoomMs) return
                ranOut = false
                why = "the decoded audio did not improve"
                val decoded = loading.audioFormat ?: return
                val codec = StreamFacts.codecOf(decoded.sampleMimeType) ?: return
                if (codec !in setOf("FLAC", "ALAC", "PCM")) return
                if (previous != null && decoded.sampleRate <= maxOf(48000, outgoing.audioFormat?.sampleRate ?: 0)) return
                why = "its copy loads too slowly"
                // it kept loading while it was lined up, so this is there already on all but a slow connection
                if (!awaitLoadedAhead(loading)) return
                fadeAtMs = if (byVolume) null else planFade(loading, outgoing, alignment.offsetMs)
                if (fadeAtMs == null) break
                val calledOff = awaitFade(loading, outgoing, mediaId, fadeAtMs, alignment.offsetMs) ?: break
                callOffFade(loading, outgoing, mediaId)
                byVolume = true
                host.note(mediaId, "The fade was called off, $calledOff, lining up again")
            }
            why = "the switch was interrupted"
            ranOut = true
            val promoteDrift = abs(loading.currentPosition - outgoing.currentPosition - alignment.offsetMs)
            if (host.currentPlayer !== outgoing || !host.canSwap() || !outgoing.isPlaying || !loading.isPlaying ||
                outgoing.currentMediaItem?.mediaId != mediaId || loading.currentMediaItem?.mediaId != mediaId ||
                promoteDrift > BrokenAlignmentMs) return
            standby = null
            host.promote(loading, outgoing, found)
            promoted = true
            if (fadeAtMs != null) awaitFaded(loading, fadeAtMs + alignment.offsetMs.toLong())
            else fade(loading, outgoing)?.let { host.note(mediaId, "Faded by volume, which ended early: $it") } ?: host.note(mediaId, "Faded by volume")
        } finally {
            if (standby === copy) standby = null
            if (!promoted) copy?.let { runCatching { callOffFade(it, outgoing, mediaId) } }
            if (promoted) host.finish(outgoing) else copy?.let(host::discard)
            if (_notice.value?.mediaId == mediaId) _notice.value = null
            // a copy that wouldn't load or line up isn't tried again on every seek; a skip isn't a miss
            if (previous == null && !promoted && currentCoroutineContext().isActive) {
                if (!ranOut || copy?.playerError != null) host.onMissed(mediaId)
                host.note(mediaId, "Stayed on ${found.fromCodec}: $why")
            }
        }
    }

    // starts the copy behind the main, finds how far by the clocks and by the music itself, then leaves exactly that much out of the copy; returns where it sits against the main. A round that doesn't work out is tried again later in the song, null once there's no song left to do it in
    private suspend fun lineUp(copy: ExoPlayer, main: ExoPlayer, mediaId: String): Alignment? {
        var offsetMs = 0.0
        var match: CopyMatch? = null
        var holdBackMs = HoldBackMs
        // every reading, for the log: a phone whose clock won't settle shows here
        val readings = ArrayList<String>()
        fun read(ms: Double) = ms.also { readings += "%.1f".format(java.util.Locale.ROOT, it) }
        var start = 0
        starts@ while (true) {
            if (start == MaxStarts) {
                host.note(mediaId, "Couldn't line up yet, trying again in a bit, readings $readings")
                copy.pause()
                delay(RetryMs)
                start = 0
                holdBackMs = HoldBackMs
                readings.clear()
            }
            start++
            if (!awaitPlayable(copy, main, mediaId)) return null
            val running = startBehind(copy, main, offsetMs, holdBackMs)
            if (copy.playerError != null) return null
            if (!running) continue@starts
            for (correction in 1..MaxCorrections) {
                // what's left out is exact, but the clocks wander a few ms from one reading to the next, so several are averaged
                var sum = 0.0
                for (reading in 1..Readings) {
                    if (reading > 1 && !playOn(copy, main, BetweenReadingsMs)) continue@starts
                    // settled once is enough, waiting for it every time took up to 4 s each
                    sum += (if (reading == 1) steadyDrift(copy, main) else drift(copy, main)) ?: continue@starts
                }
                val heard = match ?: compareBoth(copy, main).also { match = it }
                if (heard.sure) offsetMs = -heard.lagMs
                val off = read(sum / Readings - offsetMs)
                // music can be left out but not put in, so a copy that's ahead starts over further back
                if (off > AheadToleranceMs) {
                    holdBackMs += off.toLong() + HoldBackMs
                    continue@starts
                }
                val leftOut = (-off).coerceAtLeast(0.0)
                if (leftOut > 0) {
                    host.skip(copy, (leftOut * 1_000).toLong())
                    if (!awaitSkipped(copy, main)) continue@starts
                }
                val left = read((steadyDrift(copy, main) ?: continue@starts) - offsetMs)
                // one reading can't judge a few ms, it only catches something having gone wrong
                if (abs(left) <= CheckMs) {
                    host.note(mediaId, "Lined up, readings $readings, ${applyLevel(copy, main, match)}")
                    return Alignment(offsetMs)
                }
            }
        }
    }

    // waits until what was left out has been heard; false when either stopped meanwhile
    private suspend fun awaitSkipped(copy: ExoPlayer, main: ExoPlayer): Boolean {
        withTimeoutOrNull(SkipTimeoutMs) {
            while (host.isSkipping(copy)) {
                if (!playOn(copy, main, WaitPollMs)) return@withTimeoutOrNull null
            }
            true
        } ?: return false
        // the player catches up with the track's position a moment later
        return playOn(copy, main, AfterSkipMs)
    }

    // waits until the main is really playing and nothing else is using a second player, the copy held still meanwhile; false once the song or the player changed, or the song is too near its end
    private suspend fun awaitPlayable(copy: ExoPlayer, main: ExoPlayer, mediaId: String): Boolean {
        while (true) {
            if (host.currentPlayer !== main || main.currentMediaItem?.mediaId != mediaId) return false
            if (main.isPlaying && host.canSwap()) break
            if (copy.playWhenReady) copy.pause()
            // can be a long pause, so it isn't checked as often
            delay(PausedPollMs)
        }
        val duration = main.duration
        return duration <= 0L || duration - main.currentPosition > host.tailReservedMs() + MinRoomMs
    }

    // seeks the copy just ahead of the main and starts it as the main reaches that spot, so it's heard behind by however long a start takes; false when either stopped meanwhile
    private suspend fun startBehind(copy: ExoPlayer, main: ExoPlayer, offsetMs: Double, holdBackMs: Long): Boolean {
        copy.pause()
        // the speed or pitch can be changed at any time
        copy.playbackParameters = main.playbackParameters
        val shiftMs = offsetMs.toLong() - holdBackMs
        val mainPosition = main.currentPosition
        val preparedSpot = copy.currentPosition - shiftMs
        val spot = if (copy.playbackState == Player.STATE_READY &&
            preparedSpot in (mainPosition + StartLeadMs)..(mainPosition + MaxLeadMs)
        ) {
            // Reuse the buffered position when it still gives both players time to start.
            preparedSpot
        } else {
            val target = mainPosition + StartLeadMs
            copy.seekTo((target + shiftMs).coerceAtLeast(0L))
            if (!awaitReady(copy, SeekTimeoutMs)) return false
            target
        }
        while (main.isPlaying) {
            val left = spot - main.currentPosition
            if (left <= 0L) break
            listen(copy, main)
            // Recheck periodically if the main player slows down, pauses or buffers.
            delay(left.coerceAtMost(WaitPollMs))
        }
        if (!main.isPlaying) return false
        copy.play()
        withTimeoutOrNull(PlayTimeoutMs) {
            while (!copy.isPlaying) {
                listen(copy, main)
                delay(FrameMs)
            }
        } ?: return false
        return playOn(copy, main, SettleMs)
    }

    // lets both play side by side for a while, listening; false when either stopped meanwhile
    private suspend fun playOn(copy: ExoPlayer, main: ExoPlayer, forMs: Long): Boolean {
        val until = SystemClock.elapsedRealtime() + forMs
        while (SystemClock.elapsedRealtime() < until) {
            if (!copy.isPlaying || !main.isPlaying) return false
            listen(copy, main)
            delay(FrameMs)
        }
        return true
    }

    // the drift once two readings in a row agree: a new track's position keeps sliding while media3 eases it over to the track's timestamps, and how long that takes differs by phone
    private suspend fun steadyDrift(copy: ExoPlayer, main: ExoPlayer): Double? {
        var last = drift(copy, main) ?: return null
        repeat(MaxDriftReadings) {
            val next = drift(copy, main) ?: return null
            if (abs(next - last) <= SteadyMs) return next
            last = next
        }
        return last
    }

    // how far ahead of the main's clock the copy's is, over enough readings that their whole-ms steps average out; null when either stopped meanwhile
    private suspend fun drift(copy: ExoPlayer, main: ExoPlayer): Double? {
        var sum = 0L
        repeat(DriftSamples) {
            if (!copy.isPlaying || !main.isPlaying) return null
            sum += copy.currentPosition - main.currentPosition
            listen(copy, main)
            delay(FrameMs)
        }
        return sum.toDouble() / DriftSamples
    }

    // lines up what both just played: by the waveforms when they're the same recording, else by where the notes start
    private suspend fun compareBoth(copy: ExoPlayer, main: ExoPlayer): CopyMatch {
        val mainAt = main.currentPosition
        val copyAt = copy.currentPosition
        val mainHeard = host.spectrumOf(main)
        val copyHeard = host.spectrumOf(copy)
        // an offloaded player hands no pcm over, so there's nothing to compare and the clocks have to do
        return withContext(Dispatchers.Default) {
            val mainWave = mainHeard?.waveform()
            val copyWave = copyHeard?.waveform()
            val waveLag = if (mainWave != null && copyWave != null) QualityAutoUpgrade.waveLagMs(mainWave, copyWave) else null
            QualityAutoUpgrade.compare(
                mainHeard?.frames(mainAt - LookBackMs, mainAt + LookAheadMs).orEmpty(),
                copyHeard?.frames(copyAt - LookBackMs, copyAt + LookAheadMs).orEmpty(),
                waveLag,
                if (mainWave != null && copyWave != null && waveLag != null) QualityAutoUpgrade.waveLevelDb(mainWave, copyWave, waveLag) else null,
            )
        } ?: CopyMatch(0.0, sure = false, levelDb = null)
    }

    // the copy is trimmed down to what the main is heard at, so the end of the fade doesn't jump in loudness
    // says what it found, for the log
    private fun applyLevel(copy: ExoPlayer, main: ExoPlayer, match: CopyMatch?): String {
        val raw = match?.levelDb ?: return "loudness unknown"
        val mainGain = host.heardGainDb(main)
        val copyGain = host.heardGainDb(copy)
        val trimDb = (mainGain - copyGain - raw).coerceIn(-MaxTrimDb, 0f)
        if (trimDb <= -MinTrimDb) host.setMatch(copy, 10f.pow(trimDb / 20f))
        return "new copy %.1f dB louder, own gains %.1f and %.1f dB, trim %.1f dB".format(java.util.Locale.ROOT, raw, mainGain, copyGain, trimDb)
    }

    private fun listen(copy: ExoPlayer, main: ExoPlayer) {
        host.spectrumOf(copy)?.listen()
        host.spectrumOf(main)?.listen()
    }

    // has both copies trade places inside their own sound, just past what their tracks already hold; returns when, on the main's clock, or null when this sound can't be faded that way or the song's end is too near
    private fun planFade(copy: ExoPlayer, main: ExoPlayer, offsetMs: Double): Long? {
        val into = host.fadeOf(copy) ?: return null
        val out = host.fadeOf(main) ?: return null
        val offsetUs = (offsetMs * 1_000).toLong()
        val atUs = maxOf(out.loadedUs ?: return null, (into.loadedUs ?: return null) - offsetUs) + FadeLeadMs * 1_000
        // the next song's start can be loaded already, and that counts from zero again
        if (atUs / 1_000 <= main.currentPosition) return null
        if (main.duration > 0L && main.duration - atUs / 1_000 < host.tailReservedMs() + FadeRoomMs) return null
        out.plan(atUs, FadeMs * 1_000, fadeIn = false)
        into.plan(atUs + offsetUs, FadeMs * 1_000, fadeIn = true)
        return atUs / 1_000
    }

    // waits for the planned fade to be heard, turning the copy up meanwhile, once only its silence is left to hear; null when it's there, else why it can't go ahead
    private suspend fun awaitFade(copy: ExoPlayer, main: ExoPlayer, mediaId: String, atMs: Long, offsetMs: Double): String? {
        val into = host.fadeOf(copy) ?: return "the new copy can't fade"
        val out = host.fadeOf(main) ?: return "the old copy can't fade"
        var apart = 0
        while (true) {
            if (host.currentPlayer !== main || main.currentMediaItem?.mediaId != mediaId) return "the song or player changed"
            if (!host.canSwap()) return "something else is fading"
            if (!main.isPlaying) return "the song paused"
            if (!copy.isPlaying) return "the new copy stopped playing"
            if (!out.planned) return "the song was moved"
            if (!into.planned) return "the new copy was moved"
            if (copy.playbackParameters != main.playbackParameters) return "the speed changed"
            // headphones coming on or a stutter can pull them apart; the clocks alone step tens of ms, as each is only set by its track every 10 s
            val apartMs = copy.currentPosition - main.currentPosition - offsetMs
            apart = if (abs(apartMs) > BrokenAlignmentMs) apart + 1 else 0
            if (apart >= ApartReadings) return "the two moved %.0f ms apart".format(java.util.Locale.ROOT, apartMs)
            if (into.fromUs?.let { copy.currentPosition >= it / 1_000 + SilentMs } == true) copy.volume = host.volumeFor(1f)
            // too far apart right at the fade is called off here too: giving up on the switch instead had it start over from the search, with a hic each time
            if (main.currentPosition >= atMs) return if (abs(apartMs) > BrokenAlignmentMs) "the two were %.0f ms apart at the fade".format(java.util.Locale.ROOT, apartMs) else null
            delay(FrameMs)
        }
    }

    // keeps the old copy until the fade has been heard; a pause or a seek leaves only the new one to follow
    private suspend fun awaitFaded(copy: ExoPlayer, atMs: Long) {
        withTimeoutOrNull(FadeMs + MaxFadeHoldMs) {
            while (copy.playWhenReady && copy.playerError == null && host.fadeOf(copy)?.planned == true &&
                copy.currentPosition < atMs + FadeMs + SilentMs) delay(FrameMs)
        }
    }

    // the main plays on as it was
    private fun callOffFade(copy: ExoPlayer, main: ExoPlayer, mediaId: String) {
        copy.volume = host.volumeFor(WhisperShare)
        host.fadeOf(copy)?.clear()
        val out = host.fadeOf(main) ?: return
        val fading = out.begun
        out.clear()
        // its track already holds the fade to silence, so that gets loaded again; a ms on, as a seek to where it is does nothing
        if (fading && host.currentPlayer === main && main.currentMediaItem?.mediaId == mediaId) main.seekTo(main.currentPosition + 1)
    }

    // for sound that can't be faded in itself: by the two volumes, which the phone may not change at quite the same time
    // null once it's done, else why it stopped short
    private suspend fun fade(copy: ExoPlayer, outgoing: ExoPlayer): String? {
        val apart = copy.currentPosition - outgoing.currentPosition
        var heardMs = 0L
        var heldMs = 0L
        var movedApart = 0
        var last = SystemClock.elapsedRealtime()
        while (heardMs < FadeMs) {
            delay(FrameMs)
            val now = SystemClock.elapsedRealtime()
            // a busy moment on the main thread makes the fade longer, never a jump
            val step = (now - last).coerceAtMost(2 * FrameMs)
            last = now
            if (!copy.playWhenReady) return "paused"
            if (copy.playerError != null) return "the new copy failed"
            // the old copy keeps the song going while the new one catches its breath
            if (!copy.isPlaying) {
                heldMs += step
                if (heldMs > MaxFadeHoldMs) return "the new copy stopped playing"
                continue
            }
            // a seek moves only the new one; a single odd reading isn't a seek
            val moved = abs(copy.currentPosition - outgoing.currentPosition - apart) > BrokenAlignmentMs
            movedApart = if (moved) movedApart + 1 else 0
            if (movedApart >= BrokenReadings) return "the two moved apart"
            heardMs += step
            val progress = (heardMs.toFloat() / FadeMs).coerceIn(0f, 1f)
            val share = ((1.0 - cos(PI * progress)) / 2.0).toFloat()
            copy.volume = host.volumeFor(share.coerceAtLeast(WhisperShare))
            outgoing.volume = host.volumeFor(1f - share)
        }
        return null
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

    // true once enough of the copy is loaded that a slow moment on the network right after the swap isn't heard
    private suspend fun awaitLoadedAhead(player: ExoPlayer): Boolean = withTimeoutOrNull(LoadAheadTimeoutMs) {
        while (player.totalBufferedDuration < LoadAheadMs) {
            // a short song can have less than that left
            if (player.duration > 0L && player.bufferedPosition >= player.duration) break
            if (player.playerError != null) return@withTimeoutOrNull false
            delay(WaitPollMs)
        }
        true
    } ?: false

    private companion object {
        const val Tag = "QualityUpgrade"
        // the copy starts loading a little ahead of the song, where it'll be picked up from
        const val LoadLeadMs = 1_500L
        const val LoadAheadMs = 5_000L
        const val LoadAheadTimeoutMs = 30_000L
        const val SeekTimeoutMs = 5_000L
        const val PlayTimeoutMs = 1_500L
        const val StartLeadMs = 300L
        const val MaxLeadMs = 4_000L
        // a new audio track's position is only right once its timestamps are in and media3 has eased over to them, which takes it a second
        const val SettleMs = 2_000L
        const val SkipTimeoutMs = 8_000L
        const val AfterSkipMs = 200L
        const val HoldBackMs = 40L
        // about 400 ms of frames, so the position steps the player reports average out
        const val DriftSamples = 25
        const val SteadyMs = 2.0
        const val MaxDriftReadings = 5
        const val MaxStarts = 4
        const val RetryMs = 10_000L
        const val MaxCorrections = 3
        const val Readings = 3
        // also gives the two enough heard to be compared by
        const val BetweenReadingsMs = 500L
        const val AheadToleranceMs = 3.0
        const val CheckMs = 12.0
        const val LookBackMs = 1_800L
        const val LookAheadMs = 400L
        // room left after the swap before crossfade or crossmix want the song's end
        const val MinRoomMs = 8_000L
        const val MaxTrimDb = 12f
        const val MinTrimDb = 0.4f
        // short, as two copies a few ms apart sound hollow for as long as both are heard
        const val FadeMs = 200L
        const val FadeLeadMs = 1_000L
        const val FadeRoomMs = 2_000L
        // what the tracks hold over bluetooth, the lead and the fade
        const val SwapRoomMs = 5_000L
        const val ApartReadings = 12
        // more than the clocks are ever off by here, and half the lead
        const val SilentMs = 500L
        const val BrokenAlignmentMs = 150L
        const val BrokenReadings = 3
        const val MaxFadeHoldMs = 1_000L
        // 60 db down, far under the song it plays beneath
        const val WhisperShare = 0.001f
        const val FrameMs = 16L
        const val WaitPollMs = 50L
        const val PausedPollMs = 250L
    }
}
