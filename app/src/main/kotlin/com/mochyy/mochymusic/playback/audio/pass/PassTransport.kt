// PassTransport.kt

package com.mochyy.mochymusic.playback.audio.pass

import java.nio.ByteBuffer
import kotlin.math.pow

// Carry the quieter setting across automatic changes between direct and mixer
// output. A muted phone also starts the next output muted.
internal fun usbStartDb(previous: Double?, other: Double?, phone: Double): Double {
    val floor = AudioPass.SoftVolume.minDb
    if (!phone.isFinite() || phone <= floor) return floor
    val start = previous ?: minOf(-40.0, phone)
    if (!start.isFinite() || start > 0.0 || (other != null && (!other.isFinite() || other > 0.0))) return floor
    return minOf(start, other ?: 0.0)
}

internal fun softwareGain(db: Double): Float =
    if (!db.isFinite() || db <= AudioPass.SoftVolume.minDb || db > 0.0) 0f else 10.0.pow(db / 20).toFloat()

/** one output only mochy plays to, opened at one fixed format; nothing in here mixes or resamples, and only a volume of mochy's own below full scales a sample */
internal interface PassTransport {
    val sampleRate: Int
    val channels: Int

    /** the integer container written: 16, 24 (packed) or 32 */
    val bits: Int
    val deviceName: String

    /** how much audio it holds before the dac, in frames */
    val capacityFrames: Long

    /** what each sample is multiplied by before it goes out; 1 wherever android or the dac set the volume */
    val gain: Float get() = 1f

    /** the volume this output has besides android's, null when the phone's own volume works */
    val ownVolume: AudioPass.DacVolume? get() = null

    /** sets that volume in db; false when there's none */
    fun setOwnVolume(db: Double): Boolean = false

    /** takes as much of the buffer as fits without waiting, and says how many bytes */
    fun write(buffer: ByteBuffer): Int

    fun play()

    fun pause()

    /** drops what's queued and starts the frame count over */
    fun flush()

    /** frames the dac has really played since the last flush, silence it was padded with not counted */
    fun playedFrames(): Long

    fun release()
}

/** the output can't carry on: unplugged, taken over, or it never opened; the song goes back to the normal way */
internal class VolumeFailure(cause: Throwable? = null) : PassFailure("Cannot verify USB volume", cause)

internal open class PassFailure(message: String, cause: Throwable? = null) : Exception(message, cause)
