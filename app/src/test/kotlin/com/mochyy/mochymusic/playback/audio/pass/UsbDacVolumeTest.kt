package com.mochyy.mochymusic.playback.audio.pass

import androidx.media3.common.C
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbDacVolumeTest {
    private val stereo = UsbAudioDescriptors.VolumeUnit(1, 4, false, listOf(1, 2))

    private class Dac : UsbTransfer {
        val channels = intArrayOf(0, -57 * 256, -8 * 256)
        var reject = false
        var shortRead = false
        var linked = false
        var badRange = false
        var floor = -80

        override fun transfer(type: Int, request: Int, value: Int, index: Int, data: ByteArray): Int {
            val channel = value and 255
            val bytes = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            if (type == 0x21) {
                if (reject && channel == 2) return 1
                channels[channel] = bytes.short.toInt()
                if (linked && channel == 2) channels[1] = 0
            } else {
                val answer = when (request) {
                    0x81 -> if (shortRead) return -1 else channels[channel]
                    0x82 -> floor * 256
                    0x83 -> 6 * 256
                    0x84 -> if (badRange && channel == 2) 0 else 256
                    else -> error("unexpected control")
                }
                bytes.putShort(answer.toShort())
            }
            return data.size
        }
    }

    @Test fun routeChangesDoNotRestoreAnotherOutputsLouderLevel() {
        assertEquals(-40.0, usbStartDb(null, null, -3.0), 0.0)
        assertEquals(-63.0, usbStartDb(-10.0, -63.0, -3.0), 0.0)
        assertEquals(-58.0, usbStartDb(null, -58.0, -3.0), 0.0)
        assertEquals(0f, softwareGain(usbStartDb(-5.0, null, -80.0)), 0f)
        assertEquals(0f, softwareGain(usbStartDb(Double.NaN, null, -6.0)), 0f)
        assertEquals(0f, softwareGain(usbStartDb(1.0, null, -6.0)), 0f)
    }

    @Test fun balancesAtQuieterChannelAndRoundsDown() {
        val dac = Dac()
        val volume = checkNotNull(UsbDacVolume.open(dac, stereo))
        assertEquals(-57.0, volume.currentDb, 0.0)
        assertEquals(dac.channels[1], dac.channels[2])
        assertEquals(-31.0, volume.set(dac, -30.1), 0.0)
        assertEquals(0.0, volume.maxDb, 0.0)
        assertTrue(runCatching { volume.set(dac, Double.NaN) }.isFailure)
        assertEquals(-31 * 256, dac.channels[1])
    }

    @Test fun minimumIsMuteEvenIfTheDacCannotGoSilent() {
        val dac = Dac().apply { floor = -60 }
        val volume = checkNotNull(UsbDacVolume.open(dac, stereo))
        assertTrue(!volume.muted)
        volume.set(dac, volume.minDb)
        assertTrue(volume.muted)
        assertTrue(AudioPass.DacVolume(-60.0, 0.0, volume.currentDb).muted)
    }

    @Test fun missingOrInconsistentControlIsNeverTrusted() {
        assertNull(UsbDacVolume.open(Dac().apply { channels[2] = 15 * 256 }, stereo))
        assertNull(UsbDacVolume.open(Dac().apply { badRange = true }, stereo))
        assertNull(UsbDacVolume.open(Dac().apply { shortRead = true }, stereo))
        for (mode in 0..2) {
            val dac = Dac()
            val volume = checkNotNull(UsbDacVolume.open(dac, stereo))
            dac.reject = mode == 0
            dac.shortRead = mode == 1
            dac.linked = mode == 2
            assertTrue(runCatching { volume.set(dac, -20.0) }.isFailure)
            assertEquals(-57.0, volume.currentDb, 0.0)
        }
    }

    @Test fun invalidGainCannotPassThroughFullScaleInEitherPath() {
        for (gain in listOf(Float.NaN, Float.POSITIVE_INFINITY, 1.2f, -1f, 0f)) {
            val pcm = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(Int.MAX_VALUE)
            pcm.flip()
            val out = ByteBuffer.allocate(4)
            PassPcm.convert(pcm, C.ENCODING_PCM_16BIT, 2, 16, 16, out, false, gain = gain)
            assertEquals(0, out.getInt(0))
            out.clear()
            PassPcm.fromPlanes(arrayOf(floatArrayOf(1f), floatArrayOf(-1f)), 1, 2, 16, out, false, PassPcm.Tpdf(), gain)
            assertEquals(0, out.getInt(0))
        }
    }
}
