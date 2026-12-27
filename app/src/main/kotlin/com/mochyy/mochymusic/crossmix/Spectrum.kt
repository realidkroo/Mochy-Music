package com.mochyy.mochymusic.crossmix

import com.mochyy.mochymusic.lyrics.Fft
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** how loud each pitch is in one windowed stretch of sound; plain samples fold into half the transform, so it's twice as quick */
internal class Spectrum(private val frameSize: Int) {
    private val half = frameSize / 2
    private val fft = Fft(half)
    private val window = FloatArray(frameSize) { (0.5 - 0.5 * cos(2.0 * PI * it / (frameSize - 1))).toFloat() }
    private val turnCos = FloatArray(half + 1) { cos(2.0 * PI * it / frameSize).toFloat() }
    private val turnSin = FloatArray(half + 1) { sin(2.0 * PI * it / frameSize).toFloat() }
    private val real = FloatArray(half)
    private val imaginary = FloatArray(half)

    /** ring holds the last frameSize samples, the oldest at start; magnitudes gets frameSize / 2 + 1 values */
    fun read(ring: FloatArray, start: Int, magnitudes: FloatArray) {
        val mask = frameSize - 1
        for (i in 0 until half) {
            real[i] = ring[(start + 2 * i) and mask] * window[2 * i]
            imaginary[i] = ring[(start + 2 * i + 1) and mask] * window[2 * i + 1]
        }
        fft.transform(real, imaginary)
        // untangle the even and odd samples that shared the transform
        for (k in 0..half) {
            val a = k and (half - 1)
            val b = (half - k) and (half - 1)
            val evenReal = 0.5f * (real[a] + real[b])
            val evenImaginary = 0.5f * (imaginary[a] - imaginary[b])
            val oddReal = 0.5f * (imaginary[a] + imaginary[b])
            val oddImaginary = 0.5f * (real[b] - real[a])
            val x = evenReal + oddReal * turnCos[k] + oddImaginary * turnSin[k]
            val y = evenImaginary + oddImaginary * turnCos[k] - oddReal * turnSin[k]
            magnitudes[k] = sqrt(x * x + y * y)
        }
    }
}
