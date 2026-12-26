package com.mochyy.mochymusic.playback

import com.mochyy.mochymusic.module.SourceModule
import com.mochyy.mochymusic.module.SourceStream
import com.mochyy.mochymusic.module.monochrome.MonochromeModule
import com.mochyy.mochymusic.playback.audio.AudioSpectrum
import com.mochyy.mochymusic.playback.audio.Waveform
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sqrt

// what the player's note says while a song moves over to its better copy
data class QualityUpgradeNotice(
    val mediaId: String,
    val fromCodec: String,
    val toCodec: String,
    val providerName: String,
)

// one frame of a player's spectrum: the song time it's for and its bands, 0 quiet to 1 loud
typealias SpectrumFrame = Pair<Long, FloatArray>

// how two copies of a song sit against each other: the copy's music is lagMs behind the main's, and levelDb louder
class CopyMatch(val lagMs: Double, val sure: Boolean, val levelDb: Float?)

// the rules for moving a playing song onto a better copy, and the sums that line the two copies up
internal object QualityAutoUpgrade {
    // a copy this much longer or shorter is a live cut or an edit, not the same recording
    const val MaxDurationDiffMs = 5_000L
    // a found copy is reused when the song comes round again soon, and a miss isn't asked about again for a while
    const val UpgradedMemoryMs = 15 * 60_000L
    const val MissedMemoryMs = 15 * 60_000L

    // how far apart two masters of one song can start and still be lined up by ear
    private const val MaxLagMs = 400L
    private const val GridMs = 4L
    // within this the clocks already have it, so a lag that small is never chased
    private const val SameMs = 16L
    // spectrum frames are ~21 ms apart, a bigger gap is a seek or a stall
    private const val MaxFrameGapMs = 60L
    private const val MinOnsets = 40
    private const val MinPairs = 180
    private const val MinScore = 0.55f
    // a beat repeats, so a far peak has to clearly beat the one at the clocks' own line-up to be believed
    private const val ClearMargin = 0.08f
    private const val MinLevelFrames = 24
    // the waveforms are matched over up to 1.2 s; a copy from the same master scores over 0.9, another mix well under this
    private const val MaxWaveSamples = Waveform.Rate * 6 / 5
    private const val MinWaveSamples = Waveform.Rate * 3 / 5
    private const val MinWaveScore = 0.6f
    // about -60 dbfs
    private const val MinWavePower = 1e-6
    // a loop matches itself a beat away about as well, so of peaks this close the one nearest the clocks' own line-up is taken
    private const val WaveTie = 0.02f

    fun isLosslessConfigured(module: SourceModule, picks: Map<String, String>): Boolean {
        if (module.info.id == MonochromeModule.Id) return true
        val quality = module.choices.firstOrNull { it.id == "quality" } ?: return false
        val picked = quality.options.firstOrNull { it.id == picks["quality"] } ?: quality.options.firstOrNull() ?: return false
        val words = "${picked.id} ${picked.label}".lowercase()
        return LosslessWords.any { it in words }
    }

    // the codec as the badge and the note write it, guessed from the provider's own words when it didn't say
    fun codecOf(stream: SourceStream): String {
        stream.codec?.trim()?.takeIf { it.isNotEmpty() }?.let { return it.uppercase() }
        val label = stream.qualityLabel.lowercase()
        return when {
            "alac" in label -> "ALAC"
            LosslessWords.any { it in label } -> "FLAC"
            "aac" in label -> "AAC"
            "mp3" in label -> "MP3"
            else -> stream.qualityLabel.uppercase()
        }
    }

    // "OPUS" reads as Opus in a sentence, the acronyms stay as they are
    fun spoken(codec: String): String = when (codec.uppercase()) {
        "OPUS" -> "Opus"
        "VORBIS" -> "Vorbis"
        else -> codec
    }

    fun durationMatches(playingMs: Long, copyMs: Long): Boolean =
        playingMs > 0L && copyMs > 0L && abs(playingMs - copyMs) <= MaxDurationDiffMs

    // how far the copy's music is behind the main's by the waveforms themselves, to a fraction of a ms; null when they aren't the same recording or too little was heard
    fun waveLagMs(main: Waveform, copy: Waveform): Double? {
        val reach = (MaxLagMs * Waveform.Rate / 1_000L).toInt()
        val end = min(copy.start + copy.samples.size, main.start + main.samples.size - reach)
        val start = max(max(copy.start + 1, main.start + reach + 1), end - MaxWaveSamples)
        val n = (end - start).toInt()
        if (n < MinWaveSamples) return null
        // the steps between samples, so the bass doesn't smear the peak
        fun steps(wave: Waveform, from: Long, count: Int): FloatArray {
            val at = (from - wave.start).toInt()
            return FloatArray(count) { wave.samples[at + it] - wave.samples[at + it - 1] }
        }
        val x = steps(copy, start, n)
        val y = steps(main, start - reach, n + 2 * reach)
        var xx = 0.0
        for (v in x) xx += v * v
        var yy = 0.0
        for (i in 0 until n) yy += y[i] * y[i]
        val scores = FloatArray(2 * reach + 1)
        for (lag in scores.indices) {
            var xy = 0f
            for (i in 0 until n) xy += x[i] * y[lag + i]
            val spread = sqrt(xx * yy)
            scores[lag] = if (spread > 1e-6) (xy / spread).toFloat() else 0f
            if (lag < scores.size - 1) yy = max(0.0, yy - y[lag] * y[lag] + y[lag + n] * y[lag + n])
        }
        val best = scores.max()
        if (best < MinWaveScore) return null
        val peak = (1 until scores.size - 1)
            .filter { scores[it] >= best - WaveTie && scores[it] >= scores[it - 1] && scores[it] >= scores[it + 1] }
            .minByOrNull { abs(it - reach) } ?: return null
        // the top of the curve through the peak and its neighbours
        val before = scores[peak - 1]
        val after = scores[peak + 1]
        val bend = before - 2 * scores[peak] + after
        val part = if (bend < 0f) 0.5 * (before - after) / bend else 0.0
        return (peak - reach + part) * 1_000.0 / Waveform.Rate
    }

    // how much louder the copy is in db, by the power of the same music in both; null when there's too little of it or it's near silent
    fun waveLevelDb(main: Waveform, copy: Waveform, lagMs: Double): Float? {
        val lag = (lagMs * Waveform.Rate / 1_000.0).roundToLong()
        val start = max(copy.start, main.start - lag)
        val end = min(copy.start + copy.samples.size, main.start + main.samples.size - lag)
        if (end - start < MinWaveSamples) return null
        var xx = 0.0
        var yy = 0.0
        for (t in start until end) {
            val x = copy.samples[(t - copy.start).toInt()]
            val y = main.samples[(t + lag - main.start).toInt()]
            xx += x * x
            yy += y * y
        }
        val quiet = MinWavePower * (end - start)
        return if (xx > quiet && yy > quiet) (10 * log10(xx / yy)).toFloat() else null
    }

    // lines the copy up against the main by where the notes start, which two masters share even when their tone doesn't, then says how much louder the copy is
    fun compare(main: List<SpectrumFrame>, copy: List<SpectrumFrame>, waveLagMs: Double? = null, waveLevelDb: Float? = null): CopyMatch? {
        if (waveLagMs != null) return CopyMatch(waveLagMs, sure = true, levelDb = waveLevelDb ?: levelDiff(main, copy, waveLagMs.roundToLong()))
        val mainOnsets = onsets(main)
        val copyOnsets = onsets(copy)
        if (mainOnsets.size < MinOnsets || copyOnsets.size < MinOnsets) return null
        var best = 0L
        var bestScore = -1f
        var nearScore = -1f
        var lag = -MaxLagMs
        while (lag <= MaxLagMs) {
            val score = score(mainOnsets, copyOnsets, lag)
            if (score != null) {
                if (score > bestScore) {
                    bestScore = score
                    best = lag
                }
                if (abs(lag) <= SameMs) nearScore = max(nearScore, score)
            }
            lag += GridMs
        }
        if (bestScore < 0f) return null
        val sure = bestScore >= MinScore && (abs(best) <= SameMs || bestScore - nearScore >= ClearMargin)
        val usedLag = if (sure) best else 0L
        return CopyMatch(lagMs = usedLag.toDouble(), sure = sure, levelDb = levelDiff(main, copy, usedLag))
    }

    // how much louder each frame got than the one before, summed over the bands
    private fun onsets(frames: List<SpectrumFrame>): List<Pair<Long, Float>> {
        val out = ArrayList<Pair<Long, Float>>(frames.size)
        for (i in 1 until frames.size) {
            val (before, a) = frames[i - 1]
            val (time, b) = frames[i]
            if (time - before > MaxFrameGapMs) continue
            var rise = 0f
            for (k in b.indices) rise += max(0f, b[k] - a[k])
            out += time to rise
        }
        return out
    }

    // pearson's r of the copy's onsets against the main's shifted by lag, on an even grid
    private fun score(main: List<Pair<Long, Float>>, copy: List<Pair<Long, Float>>, lag: Long): Float? {
        var n = 0
        var sx = 0.0
        var sy = 0.0
        var sxx = 0.0
        var syy = 0.0
        var sxy = 0.0
        var t = copy.first().first
        val end = copy.last().first
        while (t <= end) {
            val x = valueAt(copy, t)
            val y = valueAt(main, t + lag)
            if (x != null && y != null) {
                n++
                sx += x
                sy += y
                sxx += x * x
                syy += y * y
                sxy += x * y
            }
            t += GridMs
        }
        if (n < MinPairs) return null
        val cov = sxy - sx * sy / n
        val spread = sqrt((sxx - sx * sx / n) * (syy - sy * sy / n))
        return if (spread > 1e-9) (cov / spread).toFloat() else null
    }

    // the onset at song time t, between the two samples either side, null outside them
    private fun valueAt(samples: List<Pair<Long, Float>>, t: Long): Float? {
        var lo = 0
        var hi = samples.size - 1
        if (t < samples[lo].first || t > samples[hi].first) return null
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (samples[mid].first <= t) lo = mid else hi = mid
        }
        val (t0, v0) = samples[lo]
        val (t1, v1) = samples[hi]
        if (t1 - t0 > MaxFrameGapMs) return null
        if (t1 == t0) return v0
        return v0 + (v1 - v0) * (t - t0) / (t1 - t0)
    }

    // the copy's bands against the main's at the same moment of music, middle of the range only so clipped bands don't pull it
    private fun levelDiff(main: List<SpectrumFrame>, copy: List<SpectrumFrame>, lag: Long): Float? {
        if (main.isEmpty()) return null
        val diffs = ArrayList<Float>(copy.size)
        for ((time, bands) in copy) {
            val other = nearest(main, time + lag) ?: continue
            var sum = 0f
            var count = 0
            for (k in bands.indices) {
                val a = bands[k]
                val b = other[k]
                if (a in 0.04f..0.96f && b in 0.04f..0.96f) {
                    sum += a - b
                    count++
                }
            }
            if (count >= bands.size / 3) diffs += sum / count
        }
        if (diffs.size < MinLevelFrames) return null
        diffs.sort()
        return diffs[diffs.size / 2] * AudioSpectrum.BandRangeDb
    }

    private fun nearest(frames: List<SpectrumFrame>, t: Long): FloatArray? {
        val found = frames.minByOrNull { abs(it.first - t) } ?: return null
        return found.second.takeIf { abs(found.first - t) <= MaxFrameGapMs / 3 }
    }

    private val LosslessWords = listOf("lossless", "hi_res", "hires", "hi-res", "flac", "alac", "original", "24-bit", "24bit")
}
