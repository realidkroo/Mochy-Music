package com.mochyy.mochymusic.crossmix

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

data class TrackAnalysis(
    val analyzedMs: Long,
    val complete: Boolean,
    val bpm: Float?,
    /** how sure the tempo is, 0..1. below ~0.35 nothing is beat-matched to it */
    val bpmConfidence: Float,
    val beatsMs: LongArray,
    /** the beats that start a bar, as indices into beatsMs */
    val barBeats: IntArray,
    /** the bars a new section starts on, as indices into barStartsMs */
    val sectionBars: IntArray,
    val key: String?,
    val keyConfidence: Float,
    val leadingSilenceEndMs: Long,
    val trailingSilenceStartMs: Long,
    val energy: FloatArray,
    val bass: FloatArray,
    val brightness: FloatArray,
    val vibe: Vibe,
    val vocal: FloatArray = FloatArray(0),
    /** 32 Hz (~31 ms bucket) high-resolution amplitude envelope (0..1) for crisp real waveform rendering in Mix It. */
    val waveform: FloatArray = FloatArray(0),
    /** how clearly each beat was heard, 0..1: a break or a fill reads low even though the beats are counted through it */
    val beatStrength: FloatArray = FloatArray(0),
    /** the crossmix pack asked to listen, and the one that really heard it; blank is the built-in listener */
    val askedOf: String = "",
    val heardBy: String = "",
) {
    val beatMs: Float? get() = bpm?.let { 60_000f / it }

    val isBeatReliable: Boolean get() = bpm != null && bpmConfidence >= MinBeatConfidence && beatsMs.size >= MinBeats

    /** Waveform amplitude (0..1) at [ms], linearly interpolated from [waveform] or falling back to per-second energy. */
    fun waveformAt(ms: Long): Float {
        if (ms < 0L) return 0f
        if (waveform.isNotEmpty()) {
            val pos = (ms / 1_000f) * WaveformRateHz
            val idx = pos.toInt()
            if (idx >= waveform.lastIndex) return waveform.last()
            val frac = pos - idx
            return waveform[idx] + (waveform[idx + 1] - waveform[idx]) * frac
        }
        if (energy.isNotEmpty()) {
            val sec = (ms / 1_000f).coerceIn(0f, energy.lastIndex.toFloat())
            val idx = sec.toInt()
            if (idx >= energy.lastIndex) return energy.last()
            val frac = sec - idx
            return energy[idx] + (energy[idx + 1] - energy[idx]) * frac
        }
        return 0f
    }

    // returns the peak and body over the strat and end so each drawn waveform bar catches every kick and snare transient without aliasing and can render a brighter inner rms core
    fun waveformSlice(startMs: Long, endMs: Long): Pair<Float, Float> {
        val out = FloatArray(2)
        waveformSliceInto(startMs, endMs, out)
        return out[0] to out[1]
    }

    // zero allocation variant of the waveform slice writing the peak and body into the out array for 120 hz canvas drawing without per bar boxing
    fun waveformSliceInto(startMs: Long, endMs: Long, out: FloatArray) {
        if (endMs <= 0L) {
            out[0] = 0f
            out[1] = 0f
            return
        }
        if (waveform.isNotEmpty()) {
            val from = ((startMs.coerceAtLeast(0L) / 1_000f) * WaveformRateHz).toInt().coerceIn(0, waveform.lastIndex)
            val to = ((endMs.coerceAtLeast(startMs) / 1_000f) * WaveformRateHz).toInt().coerceIn(from, waveform.lastIndex)
            var peak = 0f
            var sum = 0f
            val count = to - from + 1
            for (i in from..to) {
                val v = waveform[i]
                if (v > peak) peak = v
                sum += v
            }
            out[0] = peak
            out[1] = sum / count
            return
        }
        val v = waveformAt((startMs + endMs) / 2L)
        out[0] = v
        out[1] = v * 0.7f
    }

    /** the beats that start a bar, in order */
    fun barStartsMs(): LongArray = LongArray(barBeats.size) { beatsMs[barBeats[it]] }

    /** how big a phrase bar index starts (8, 4, 2 or 1 bars), counted from the section starts either side of it */
    fun phraseLevel(index: Int): Int {
        var previous = 0
        var next = -1
        for (bar in sectionBars) {
            if (bar <= index) previous = bar else { next = bar; break }
        }
        val fromPrevious = phraseLevelOf(index - previous)
        return if (next < 0) fromPrevious else max(fromPrevious, phraseLevelOf(next - index))
    }

    private fun phraseLevelOf(bars: Int): Int = when {
        bars % 8 == 0 -> 8
        bars % 4 == 0 -> 4
        bars % 2 == 0 -> 2
        else -> 1
    }

    /** the 0..1 loudness around ms, averaged over windowMs */
    fun energyAround(ms: Long, windowMs: Long = 4_000L): Float = averageOver(energy, ms, windowMs)

    fun bassAround(ms: Long, windowMs: Long = 4_000L): Float = averageOver(bass, ms, windowMs)

    /** seconds of real music between two points: a fading tail or silence costs nothing when a mix leaves it unplayed */
    fun audibleSeconds(fromMs: Long, toMs: Long): Float {
        if (toMs <= fromMs || energy.isEmpty()) return 0f
        val from = (fromMs / 1_000L).toInt().coerceIn(0, energy.size)
        val to = (toMs / 1_000L).toInt().coerceIn(from, energy.size)
        var seconds = 0
        for (s in from until to) if (energy[s] >= AudibleEnergy) seconds++
        return seconds.toFloat()
    }

    /** beat grid near ms, least squares over nearby beats: far steadier than any one detected beat, so two tracks lock without flamming; null where no beats were heard */
    fun localGrid(ms: Long, span: Int = 12): LocalGrid? {
        if (beatsMs.size < 4) return null
        val nearest = nearestBeat(ms)
        val from = (nearest - span).coerceAtLeast(0)
        val to = (nearest + span).coerceAtMost(beatsMs.lastIndex)
        if (to - from < 3) return null
        val typical = (beatsMs[to] - beatsMs[from]).toDouble() / (to - from)
        // a song only read to its middle knows nothing about its end, stretching the grid there would be a guess
        if (abs(beatsMs[nearest] - ms) > typical * MaxReachBeats) return null
        val rough = fit(from, to, null) ?: return null
        // one beat heard in the wrong place shouldn't pull the rest over
        val grid = fit(from, to, rough) ?: rough
        return grid.takeIf { it.periodMs > 200.0 && it.periodMs < 1_500.0 }
    }

    /** how clearly the beats around ms were heard, 0..1 */
    fun beatClarity(ms: Long, span: Int = 12): Float {
        if (beatStrength.size != beatsMs.size || beatsMs.isEmpty()) return bpmConfidence
        val nearest = nearestBeat(ms)
        var sum = 0f
        var count = 0
        for (i in (nearest - span).coerceAtLeast(0)..(nearest + span).coerceAtMost(beatsMs.lastIndex)) {
            sum += beatStrength[i]
            count++
        }
        return sum / count
    }

    /** the grid near ms when the beat there is clear and steady enough to lay another song on it */
    fun lockableGrid(ms: Long): LocalGrid? =
        localGrid(ms)?.takeIf { it.wobble <= MaxWobble && beatClarity(ms) >= MinClarity }

    private fun nearestBeat(ms: Long): Int {
        val at = beatsMs.binarySearch(ms)
        if (at >= 0) return at
        val after = (-at - 1).coerceAtMost(beatsMs.lastIndex)
        val before = (after - 1).coerceAtLeast(0)
        return if (ms - beatsMs[before] <= beatsMs[after] - ms) before else after
    }

    // least squares through beats from..to, leaving out the ones far off an earlier fit
    private fun fit(from: Int, to: Int, earlier: LocalGrid?): LocalGrid? {
        var n = 0
        var sx = 0.0; var sy = 0.0; var sxx = 0.0; var sxy = 0.0
        fun counts(i: Int) = earlier == null || abs(earlier.beatAt(i) - beatsMs[i]) < earlier.periodMs * 0.12
        for (i in from..to) {
            if (!counts(i)) continue
            val x = (i - from).toDouble(); val y = beatsMs[i].toDouble()
            n++; sx += x; sy += y; sxx += x * x; sxy += x * y
        }
        val spread = n * sxx - sx * sx
        if (n < 4 || spread == 0.0) return null
        val period = (n * sxy - sx * sy) / spread
        val first = (sy - period * sx) / n
        // every beat counts here, so a stretch that wanders can't look steady by leaving beats out
        var off = 0.0
        for (i in from..to) off += (first + (i - from) * period - beatsMs[i]).let { it * it }
        return LocalGrid(first, period, from, wobble = (sqrt(off / (to - from + 1)) / period).toFloat())
    }

    private fun averageOver(values: FloatArray, ms: Long, windowMs: Long): Float {
        if (values.isEmpty()) return 0.5f
        val from = ((ms - windowMs / 2) / 1_000L).toInt().coerceIn(0, values.lastIndex)
        val to = ((ms + windowMs / 2) / 1_000L).toInt().coerceIn(from, values.lastIndex)
        var sum = 0f
        for (i in from..to) sum += values[i]
        return sum / (to - from + 1)
    }
}

// loudness above which a second counts as music: about 16 db under the song's loudest, on the 24 db scale of energy
private const val AudibleEnergy = 0.35f
const val WaveformRateHz = 32f
// a grid holds this many beats past the last one it was fitted on
private const val MaxReachBeats = 8
// how loose and how faint a beat may be before laying another song on it does more harm than good
private const val MaxWobble = 0.045f
private const val MinClarity = 0.65f
// a whole song's beat is trusted from here on; under it about half the counts were wrong
internal const val MinBeatConfidence = 0.5f
internal const val MinBeats = 16

/** a stretch of steady beats: beat n of the stretch falls at firstBeatMs + n * periodMs */
data class LocalGrid(
    val firstBeatMs: Double,
    val periodMs: Double,
    val firstIndex: Int,
    /** how far the real beats stray from this grid, as a share of a beat: a drum machine is near 0, a loose band 0.05 and up */
    val wobble: Float = 0f,
) {
    /** where the song's beat with this index falls on the grid */
    fun beatAt(index: Int): Double = firstBeatMs + (index - firstIndex) * periodMs

    /** the beat time nearest ms on this grid */
    fun snap(ms: Long): Long {
        val n = ((ms - firstBeatMs) / periodMs).roundToInt()
        return (firstBeatMs + n * periodMs).roundToLong()
    }

    private fun Double.roundToLong(): Long = kotlin.math.round(this).toLong()
}

data class Vibe(
    val energy: Float,
    val danceability: Float,
    val brightness: Float,
    val bassWeight: Float,
    val minor: Boolean,
)

class StreamingTrackAnalyzer(private val listener: BeatNet, private val engine: CrossmixEngine? = null) : AutoCloseable {
    private val ear = engine?.listen(SampleRate)
    // the last FrameSize samples, written round and round; read oldest-first for each frame
    private val ring = FloatArray(FrameSize)
    private var writeIndex = 0
    private var sinceHop = 0
    private var totalSamples = 0L

    private val spectrum = Spectrum(FrameSize)
    private val magnitudes = FloatArray(Bins)
    private val frameChroma = FloatArray(12)
    private val previousLog = FloatArray(Bins)
    private val bandRise = FloatArray(BandWeights.size)
    private val beatBands = BeatBands(FrameSize, SampleRate)
    private val keyFinder = KeyFinder(SampleRate)
    private var frames = 0

    private val flux = GrowingFloats()
    private val rms = GrowingFloats()
    private val low = GrowingFloats()
    private val centroid = GrowingFloats()
    private val lead = GrowingFloats()
    private val leadShare = GrowingFloats()
    private val tonality = GrowingFloats()
    private val kick = GrowingFloats()
    private val snap = GrowingFloats()
    private val harmony = GrowingFloats()
    private val heardBands = GrowingFloats()

    /** samples are mono at SampleRate */
    fun feed(samples: FloatArray, count: Int) {
        ear?.hear(samples, count)
        for (i in 0 until count) {
            ring[writeIndex] = samples[i]
            keyFinder.feed(samples[i])
            writeIndex = (writeIndex + 1) and (FrameSize - 1)
            totalSamples++
            if (totalSamples >= FrameSize && ++sinceHop >= HopSize) {
                sinceHop = 0
                analyzeFrame()
            }
        }
    }

    val analyzedMs: Long get() = totalSamples * 1_000L / SampleRate

    /** the wave decoded so far, quiet past it up to [totalMs], so the editor can draw it filling in; no beats or key yet */
    fun preview(totalMs: Long): TrackAnalysis? {
        if (rms.size < FramesPerSecondF) return null
        val sofar = waveformEnvelope(rms.toArray())
        val buckets = maxOf(sofar.size, (totalMs / 1_000f * WaveformRateHz).toInt())
        return TrackAnalysis(
            analyzedMs = analyzedMs,
            complete = false,
            bpm = null,
            bpmConfidence = 0f,
            beatsMs = LongArray(0),
            barBeats = IntArray(0),
            sectionBars = IntArray(0),
            key = null,
            keyConfidence = 0f,
            leadingSilenceEndMs = 0L,
            trailingSilenceStartMs = maxOf(totalMs, analyzedMs),
            energy = FloatArray(0),
            bass = FloatArray(0),
            brightness = FloatArray(0),
            vibe = Vibe(energy = 0f, danceability = 0f, brightness = 0f, bassWeight = 0f, minor = false),
            waveform = sofar.copyOf(buckets),
        )
    }

    fun finish(complete: Boolean): TrackAnalysis? {
        val frames = flux.size
        if (frames < FramesPerSecondF * 8) return null

        val onset = onsetEnvelope(flux.toArray())
        val lowArray = low.toArray()
        val rmsArray = rms.toArray()
        val centroidArray = centroid.toArray()
        val song = askPack() ?: askNetwork()
        val found = BeatTracker.find(song.heard, song.framesPerSecond)
        val beats = LongArray(found.frames.size) { song.msAt(found.frames[it]) }
        val bars = CrossmixBars.find(
            beatFrames = IntArray(beats.size) { msToFrame(beats[it]) },
            heard = found.ones,
            frames = CrossmixBars.Frames(onset, kick.toArray(), snap.toArray(), harmony.toArray(), rmsArray, lowArray, centroidArray),
        )
        val bpm = tempoOf(beats)
        val confidence = if (bpm == null) 0f else found.confidence
        val key = keyFinder.find()
        val silence = silenceBounds(rmsArray)
        val perSecond = perSecondCurves(rmsArray, lowArray, centroidArray)
        val vocal = song.voice ?: vocalCurve(lead.toArray(), leadShare.toArray(), tonality.toArray(), rmsArray)
        val waveform = waveformEnvelope(rmsArray)

        val vibe = Vibe(
            energy = overallEnergy(rmsArray, onset),
            danceability = (confidence * 0.7f + pulseStrength(beats, onset) * 0.3f).coerceIn(0f, 1f),
            brightness = perSecond.third.averageOfLoud(perSecond.first),
            bassWeight = perSecond.second.averageOfLoud(perSecond.first),
            minor = key.first?.endsWith("minor") == true,
        )

        return TrackAnalysis(
            analyzedMs = analyzedMs,
            complete = complete,
            bpm = bpm,
            bpmConfidence = confidence,
            beatsMs = beats,
            barBeats = bars.bars,
            sectionBars = bars.sections,
            key = key.first,
            keyConfidence = key.second,
            leadingSilenceEndMs = silence.first,
            trailingSilenceStartMs = silence.second,
            energy = perSecond.first,
            bass = perSecond.second,
            brightness = perSecond.third,
            vibe = vibe,
            vocal = vocal,
            waveform = waveform,
            beatStrength = found.strength,
            askedOf = engine?.key.orEmpty(),
            heardBy = song.heardBy,
        )
    }

    /** lets go of the pack's copy of the song; needed when a read is dropped halfway */
    override fun close() {
        ear?.close()
    }

    // what one listener made of the song, on its own frame clock
    private class HeardSong(val heardBy: String, val heard: BeatNet.Heard, val framesPerSecond: Float, val firstMs: Float, val voice: FloatArray?) {
        fun msAt(frame: Float): Long = (firstMs + frame * 1_000f / framesPerSecond).roundToLong()
    }

    // null when there's no pack or it made nothing of the song, and then the built-in network answers from the same read
    private fun askPack(): HeardSong? {
        val hearing = ear?.finish() ?: return null
        return HeardSong(engine?.key.orEmpty(), BeatNet.Heard(hearing.beat, hearing.bar), hearing.framesPerSecond, 0f, hearing.voice.takeIf { it.isNotEmpty() })
    }

    private fun askNetwork(): HeardSong {
        val heard = listener.listen(heardBands.toArray(), heardBands.size / BeatNet.Bands)
        return HeardSong("", heard, FramesPerSecondF / ListenEvery, FirstFrameMs, voice = null)
    }

    // the middle half of the gaps, averaged: one long or short beat can't move it, and it isn't rounded to a whole millisecond
    private fun tempoOf(beats: LongArray): Float? {
        if (beats.size < 8) return null
        val gaps = LongArray(beats.size - 1) { beats[it + 1] - beats[it] }.sorted()
        val middle = gaps.subList(gaps.size / 4, gaps.size - gaps.size / 4)
        return (60_000.0 / middle.average()).toFloat()
    }

    /** 32 Hz high-contrast peak envelope (0..1) preserving sharp drum transients, vocal phrases, and drops. */
    private fun waveformEnvelope(rms: FloatArray): FloatArray {
        if (rms.isEmpty()) return FloatArray(0)
        val buckets = ((rms.size / FramesPerSecondF) * WaveformRateHz).toInt().coerceAtLeast(1)
        val framesPerBucket = FramesPerSecondF / WaveformRateHz
        val raw = FloatArray(buckets)
        var maxVal = 0f
        for (b in 0 until buckets) {
            val from = (b * framesPerBucket).toInt().coerceIn(0, rms.lastIndex)
            val to = ((b + 1) * framesPerBucket).toInt().coerceIn(from + 1, rms.size)
            var peak = 0f
            var sumSq = 0.0
            for (f in from until to) {
                val v = rms[f]
                if (v > peak) peak = v
                sumSq += v * v
            }
            val avg = sqrt(sumSq / max(1, to - from)).toFloat()
            // Favor local peak (85%) so kick/snare transients stand out crisply like a studio DAW wave
            val blended = peak * 0.85f + avg * 0.15f
            raw[b] = blended
            if (blended > maxVal) maxVal = blended
        }
        if (maxVal <= 1e-6f) return FloatArray(buckets)
        val sorted = raw.sortedArray()
        val floor = sorted[(sorted.size * 0.05f).toInt().coerceAtMost(sorted.lastIndex)]
        val ceiling = sorted[(sorted.size * 0.985f).toInt().coerceAtMost(sorted.lastIndex)].coerceAtLeast(maxVal * 0.4f)
        val span = (ceiling - floor).coerceAtLeast(1e-6f)
        return FloatArray(buckets) { i ->
            val norm = ((raw[i] - floor) / span).coerceIn(0f, 1f)
            // Keep strong dynamic contrast (near-linear) instead of flattening with sqrt
            if (norm < 0.015f) 0f else Math.pow(norm.toDouble(), 0.85).toFloat().coerceIn(0f, 1f)
        }
    }

    private fun vocalCurve(lead: FloatArray, share: FloatArray, tonal: FloatArray, rms: FloatArray): FloatArray {
        val seconds = (lead.size / FramesPerSecondF).toInt().coerceAtLeast(1)
        val leadDb = FloatArray(seconds)
        val shareMean = FloatArray(seconds)
        val tonalMean = FloatArray(seconds)
        val quiet = FloatArray(seconds)
        val peakRms = (rms.maxOrNull() ?: 0f).coerceAtLeast(1e-6f)
        for (s in 0 until seconds) {
            val from = (s * FramesPerSecondF).toInt().coerceAtMost(lead.size)
            val to = min(lead.size, ((s + 1) * FramesPerSecondF).toInt())
            var power = 0.0; var shareSum = 0f; var tonalSum = 0f; var level = 0f
            for (f in from until to) { power += lead[f]; shareSum += share[f]; tonalSum += tonal[f]; level = max(level, rms[f]) }
            val count = max(1, to - from)
            leadDb[s] = (10.0 * log10(power / count + 1e-12)).toFloat()
            shareMean[s] = shareSum / count
            tonalMean[s] = tonalSum / count
            quiet[s] = if (level < peakRms * 0.03f) 0f else 1f
        }
        val leadN = normalised(leadDb)
        val shareN = normalised(shareMean)
        val tonalN = normalised(tonalMean)
        val raw = FloatArray(seconds) { (0.45f * leadN[it] + 0.35f * shareN[it] + 0.2f * tonalN[it]) * quiet[it] }
        // a voice holds for phrases, not single seconds: smooth over three
        return FloatArray(seconds) { s ->
            val a = raw[max(0, s - 1)]; val b = raw[s]; val c = raw[min(seconds - 1, s + 1)]
            ((a + 2f * b + c) / 4f).coerceIn(0f, 1f)
        }
    }

    /** each value placed between this song's 20th and 95th percentile: 0 its low, 1 its high */
    private fun normalised(values: FloatArray): FloatArray {
        if (values.isEmpty()) return values
        val sorted = values.sortedArray()
        val low = sorted[(sorted.size * 0.2f).toInt().coerceAtMost(sorted.size - 1)]
        val high = sorted[(sorted.size * 0.95f).toInt().coerceAtMost(sorted.size - 1)]
        val span = (high - low).takeIf { it > 1e-6f } ?: return FloatArray(values.size)
        return FloatArray(values.size) { ((values[it] - low) / span).coerceIn(0f, 1f) }
    }

    private fun analyzeFrame() {
        var energy = 0.0
        for (v in ring) energy += v * v
        spectrum.read(ring, writeIndex, magnitudes)

        bandRise.fill(0f)
        frameChroma.fill(0f)
        var lowEnergy = 0f
        var totalEnergy = 0f
        var weighted = 0f
        var voiceEnergy = 0f
        var voiceLogSum = 0f
        var voiceBins = 0
        for (bin in 1 until Bins) {
            val magnitude = magnitudes[bin]
            // log-compressed flux: a quiet hi-hat still registers next to a loud pad
            val compressed = ln(1f + 1_000f * magnitude)
            val rise = compressed - previousLog[bin]
            if (rise > 0f) bandRise[BandOf[bin]] += rise
            previousLog[bin] = compressed
            val power = magnitude * magnitude
            totalEnergy += power
            weighted += power * bin
            if (bin <= LowBins) lowEnergy += power
            if (bin in VoiceFromBin..VoiceToBin) {
                voiceEnergy += power
                voiceLogSum += ln(power + 1e-10f)
                voiceBins++
            }
            if (bin >= HarmonyFromBin) PitchClassOf[bin].let { if (it >= 0) frameChroma[it] += magnitude }
        }
        // the network listens to every other frame, that's as fine as beats need
        if (frames++ % ListenEvery == 0) heardBands.addAll(beatBands, magnitudes)

        var onset = 0f
        for (band in BandWeights.indices) onset += BandWeights[band] * bandRise[band] / BandBins[band]
        flux.add(onset)
        // the kick's attack, and the snare, clap and hat attack, kept apart for finding the bar
        kick.add(bandRise[0] / BandBins[0])
        snap.add(0.5f * (bandRise[2] / BandBins[2] + bandRise[3] / BandBins[3]))
        for (value in frameChroma) harmony.add(value)
        rms.add(sqrt(energy / FrameSize).toFloat())
        low.add(if (totalEnergy > 0f) lowEnergy / totalEnergy else 0f)
        centroid.add(if (totalEnergy > 0f) (weighted / totalEnergy) * SampleRate / FrameSize else 0f)
        lead.add(voiceEnergy)
        leadShare.add(if (totalEnergy > 0f) voiceEnergy / totalEnergy else 0f)
        // spectral flatness of the voice band: near 1 for noise (hats, breath), low for sung notes
        val flatness = if (voiceBins > 0 && voiceEnergy > 0f) {
            (exp(voiceLogSum / voiceBins) / (voiceEnergy / voiceBins)).coerceIn(0f, 1f)
        } else {
            1f
        }
        tonality.add(1f - flatness)
    }

    /** spectral flux with its local average taken away, so only the jumps remain */
    private fun onsetEnvelope(raw: FloatArray): FloatArray {
        val half = (FramesPerSecondF / 2).roundToInt()
        val prefix = DoubleArray(raw.size + 1)
        for (i in raw.indices) prefix[i + 1] = prefix[i] + raw[i]
        val out = FloatArray(raw.size)
        var peak = 0f
        for (i in raw.indices) {
            val from = (i - half).coerceAtLeast(0)
            val to = (i + half).coerceAtMost(raw.size)
            val mean = ((prefix[to] - prefix[from]) / (to - from)).toFloat()
            val value = max(0f, raw[i] - mean)
            out[i] = value
            if (value > peak) peak = value
        }
        if (peak > 0f) for (i in out.indices) out[i] /= peak
        return out
    }

    private fun pulseStrength(beats: LongArray, onset: FloatArray): Float {
        if (beats.isEmpty()) return 0f
        var sum = 0f
        for (beat in beats) sum += onset[msToFrame(beat).coerceIn(0, onset.lastIndex)]
        val onBeat = sum / beats.size
        val overall = onset.average().toFloat().coerceAtLeast(1e-4f)
        return ((onBeat / overall - 1f) / 3f).coerceIn(0f, 1f)
    }

    /** where sound starts and stops: 45 db under the loudest frame */
    private fun silenceBounds(rms: FloatArray): Pair<Long, Long> {
        val threshold = (rms.maxOrNull() ?: 0f) * 0.0056f
        val first = rms.indexOfFirst { it > threshold }.coerceAtLeast(0)
        val last = rms.indexOfLast { it > threshold }.coerceAtLeast(first)
        return frameToMs(first.toFloat()) to min(frameToMs(last + 1f), analyzedMs)
    }

    /** per second: loudness relative to the track's peak (0..1), bass share, brightness */
    private fun perSecondCurves(rms: FloatArray, lowShare: FloatArray, centroidHz: FloatArray): Triple<FloatArray, FloatArray, FloatArray> {
        val seconds = (rms.size / FramesPerSecondF).toInt().coerceAtLeast(1)
        val db = FloatArray(seconds)
        val bass = FloatArray(seconds)
        val bright = FloatArray(seconds)
        for (s in 0 until seconds) {
            var energy = 0.0; var lowSum = 0f; var centroidSum = 0f
            val from = (s * FramesPerSecondF).toInt().coerceAtMost(rms.size)
            val to = min(rms.size, ((s + 1) * FramesPerSecondF).toInt())
            for (f in from until to) { energy += rms[f] * rms[f]; lowSum += lowShare[f]; centroidSum += centroidHz[f] }
            val count = max(1, to - from)
            db[s] = (10.0 * log10(energy / count + 1e-12)).toFloat()
            bass[s] = (lowSum / count * 2.5f).coerceIn(0f, 1f)
            bright[s] = ((centroidSum / count - 600f) / 3_400f).coerceIn(0f, 1f)
        }
        val peak = db.maxOrNull() ?: 0f
        val loudness = FloatArray(seconds) { ((db[it] - (peak - 24f)) / 24f).coerceIn(0f, 1f) }
        return Triple(loudness, bass, bright)
    }

    private fun overallEnergy(rms: FloatArray, onset: FloatArray): Float {
        val sorted = rms.sortedArray()
        val loud = sorted.copyOfRange((sorted.size * 0.4f).toInt(), sorted.size)
        val meanSquare = loud.fold(0.0) { acc, v -> acc + v * v } / max(1, loud.size)
        val db = 10.0 * log10(meanSquare + 1e-12)
        val loudness = ((db + 30.0) / 22.0).toFloat().coerceIn(0f, 1f)
        val density = (onset.count { it > 0.3f } / (onset.size / FramesPerSecondF) / 6f).coerceIn(0f, 1f)
        return (loudness * 0.65f + density * 0.35f).coerceIn(0f, 1f)
    }

    private fun FloatArray.averageOfLoud(loudness: FloatArray): Float {
        var sum = 0f; var count = 0
        for (i in indices) if (loudness.getOrElse(i) { 0f } > 0.5f) { sum += this[i]; count++ }
        return if (count == 0) (if (isEmpty()) 0.5f else average().toFloat()) else sum / count
    }

    // flux peaks when a hit is about 3/4 along the analysis window, not at its centre (measured on clean kicks)
    private val onsetLagSamples = FrameSize * 0.27f

    private fun frameToMs(frame: Float): Long = ((frame * HopSize + FrameSize / 2f + onsetLagSamples) * 1_000f / SampleRate).toLong()

    private fun msToFrame(ms: Long): Int = ((ms * SampleRate / 1_000f - FrameSize / 2f - onsetLagSamples) / HopSize).roundToInt()

    private class GrowingFloats {
        private var values = FloatArray(4_096)
        var size = 0
            private set

        fun add(value: Float) {
            if (size == values.size) values = values.copyOf(size * 2)
            values[size++] = value
        }

        fun addAll(bands: BeatBands, magnitudes: FloatArray) {
            if (size + BeatNet.Bands > values.size) values = values.copyOf(values.size * 2)
            bands.write(magnitudes, values, size)
            size += BeatNet.Bands
        }

        fun toArray(): FloatArray = values.copyOf(size)
    }

    companion object {
        const val SampleRate = 22_050
        private const val FrameSize = 1_024
        private const val HopSize = 256
        private const val ListenEvery = 2
        private const val Bins = FrameSize / 2 + 1
        private const val FramesPerSecondF = 22_050f / 256f
        // the middle of the first frame the network hears, which ends one hop short of a whole window
        private const val FirstFrameMs = (HopSize - 1 + FrameSize / 2f) * 1_000f / SampleRate
        // bins up to ~150 hz: the kick and the bass line
        private val LowBins = (150f * FrameSize / SampleRate).roundToInt()
        /** where a singing voice's formants and consonants sit */
        private val VoiceFromBin = (1_000f * FrameSize / SampleRate).roundToInt()
        private val VoiceToBin = (4_000f * FrameSize / SampleRate).roundToInt()
        // the pitch class of each bin up to 5 khz (-1 outside), worked out once instead of a log per bin per frame
        private val PitchClassOf = IntArray(Bins) { bin ->
            val frequency = bin * SampleRate.toFloat() / FrameSize
            if (bin == 0 || frequency > 5_000f) -1 else Math.floorMod((69 + 12 * (ln(frequency / 440f) / ln(2f))).roundToInt(), 12)
        }
        // under ~300 hz the bins are wider than a semitone, so chord changes are only read from above it
        private val HarmonyFromBin = (300f * FrameSize / SampleRate).roundToInt()
        // onset bands: kick and bass, low mids, mids (snare body, vocals), highs (hats, air)
        private val BandEdgesHz = floatArrayOf(160f, 600f, 3_000f)
        private val BandWeights = floatArrayOf(1f, 0.8f, 0.55f, 0.2f)
        private val BandOf = IntArray(Bins) { bin ->
            val hz = bin * SampleRate.toFloat() / FrameSize
            BandEdgesHz.indexOfFirst { hz < it }.let { if (it < 0) BandEdgesHz.size else it }
        }
        private val BandBins = FloatArray(BandWeights.size) { band -> (1 until Bins).count { BandOf[it] == band }.coerceAtLeast(1).toFloat() }
    }
}
