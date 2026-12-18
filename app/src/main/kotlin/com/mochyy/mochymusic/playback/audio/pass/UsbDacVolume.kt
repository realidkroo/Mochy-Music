// UsbDacVolume.kt

package com.mochyy.mochymusic.playback.audio.pass

import kotlin.math.floor

/** a request on the dac's control pipe: type, request, value, index and the bytes, answering how many moved or a negative error */
internal fun interface UsbTransfer {
    fun transfer(type: Int, request: Int, value: Int, index: Int, data: ByteArray): Int
}

/** the dac's own attenuator, set in 1/256 dB steps: how the direct driver has a volume without scaling a single sample */
internal class UsbDacVolume private constructor(
    private val unit: UsbAudioDescriptors.VolumeUnit,
    private val ranges: List<IntRange>,
    private val steps: List<Int>,
    private val original: List<Int>,
    val minDb: Double,
    val maxDb: Double,
) {
    @Volatile var currentDb: Double = minDb
        private set

    /** the quietest channel as we found it, so a remembered level never comes back louder than the dac's knob allows */
    val originalDb: Double get() = original.min() / 256.0
    val muted: Boolean get() = currentDb <= minDb || currentDb <= AudioPass.SoftVolume.minDb

    /** sets every channel to db (never above 0) and returns what the dac really settled on */
    fun set(transfer: UsbTransfer, db: Double): Double {
        require(db.isFinite() && db >= minDb && db <= maxDb)
        val requested = floor(db * 256.0).toInt()
        val target = requested - (requested - ranges.first().first) % steps.first()
        val index = (unit.unitId shl 8) or unit.controlInterface
        for (channel in unit.channels) {
            val bytes = byteArrayOf(target.toByte(), (target shr 8).toByte())
            check(transfer.transfer(0x21, SetCur, (VolumeControl shl 8) or channel, index, bytes) == bytes.size) {
                "Short DAC volume write on channel $channel"
            }
        }
        // Read all channels after the last write. Some devices link their controls.
        for (channel in unit.channels) {
            check(read(transfer, unit, if (unit.uac2) Uac2Cur else Uac1GetCur, channel) == target) {
                "Unverified DAC volume on channel $channel"
            }
        }
        currentDb = target / 256.0
        return currentDb
    }

    companion object {
        private const val VolumeControl = 0x02
        private const val SetCur = 0x01
        private const val Uac2Cur = 0x01
        private const val Uac2Range = 0x02
        private const val Uac1GetCur = 0x81
        private const val Uac1GetMin = 0x82
        private const val Uac1GetMax = 0x83
        private const val Uac1GetRes = 0x84

        /** the level the dac is brought down to before the first sound, unless it was already quieter */
        private const val StartDb = -40

        private fun read(transfer: UsbTransfer, unit: UsbAudioDescriptors.VolumeUnit, request: Int, channel: Int): Int? {
            val data = ByteArray(2)
            val got = transfer.transfer(0xa1, request, (VolumeControl shl 8) or channel, (unit.unitId shl 8) or unit.controlInterface, data)
            return if (got == 2) ((data[0].toInt() and 0xff) or (data[1].toInt() shl 8)) else null
        }

        /** reads the dac's range and level, then turns it down to at most -40 dB before anything plays; null when it has no usable volume */
        fun open(transfer: UsbTransfer, unit: UsbAudioDescriptors.VolumeUnit): UsbDacVolume? {
            if (unit.channels.isEmpty()) return null
            val ranges = mutableListOf<IntRange>()
            val steps = mutableListOf<Int>()
            val original = mutableListOf<Int>()
            for (channel in unit.channels) {
                val current = read(transfer, unit, if (unit.uac2) Uac2Cur else Uac1GetCur, channel) ?: return null
                original += current
                if (unit.uac2) {
                    val head = ByteArray(2)
                    val index = (unit.unitId shl 8) or unit.controlInterface
                    if (transfer.transfer(0xa1, Uac2Range, (VolumeControl shl 8) or channel, index, head) != 2) return null
                    val count = (head[0].toInt() and 0xff) or ((head[1].toInt() and 0xff) shl 8)
                    // A gap between ranges is not a supported gain.
                    if (count != 1) return null
                    val all = ByteArray(8)
                    if (transfer.transfer(0xa1, Uac2Range, (VolumeControl shl 8) or channel, index, all) != all.size) return null
                    fun s16(at: Int) = (all[at].toInt() and 0xff) or (all[at + 1].toInt() shl 8)
                    if (s16(0) != count) return null
                    ranges += s16(2)..s16(4)
                    steps += s16(6)
                } else {
                    val min = read(transfer, unit, Uac1GetMin, channel) ?: return null
                    val max = read(transfer, unit, Uac1GetMax, channel) ?: return null
                    ranges += min..max
                    steps += read(transfer, unit, Uac1GetRes, channel) ?: return null
                }
            }
            if (ranges.any { it != ranges.first() } || steps.any { it <= 0 || it != steps.first() }) return null
            val minDb = ranges.maxOf { it.first } / 256.0
            val maxDb = minOf(ranges.minOf { it.last }, 0) / 256.0
            // -32768 means minus infinity on usb; a dac whose knob can't reach -40 dB can't be started quietly
            if (minDb >= maxDb || minDb > StartDb) return null
            val volume = UsbDacVolume(unit, ranges, steps, original, minDb, maxDb)
            if (original.any { it !in ranges.first() }) return null
            volume.set(transfer, minOf(volume.originalDb, StartDb.toDouble(), maxDb))
            return volume
        }
    }
}
