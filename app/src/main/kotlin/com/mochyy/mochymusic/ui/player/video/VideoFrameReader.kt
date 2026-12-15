package com.mochyy.mochymusic.ui.player.video

import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.view.PixelCopy
import android.view.Surface
import android.view.TextureView
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

// reads a playing video's frame off the main thread so gpu readbacks never stall scrolling or animations
internal object VideoFrameReader {
    private val handler: Handler by lazy { Handler(HandlerThread("VideoFrames").apply { start() }.looper) }

    // copies the decoder's latest frame into the bitmap, scaled to fit; false with no frame yet or the surface gone
    suspend fun read(surface: Surface, into: Bitmap): Boolean = suspendCancellableCoroutine { done ->
        handler.post {
            if (!surface.isValid || into.isRecycled) {
                if (done.isActive) done.resume(false)
                return@post
            }
            val asked = runCatching {
                PixelCopy.request(
                    surface,
                    into,
                    { result -> if (done.isActive) done.resume(result == PixelCopy.SUCCESS) },
                    handler,
                )
            }.isSuccess
            if (!asked && done.isActive) done.resume(false)
        }
    }
}

// one video's sampler: only uses async off-thread PixelCopy and backs off instead of falling back to main-thread TextureView.getBitmap stalls
internal class VideoFrameSampler(size: Int) {
    val bitmap: Bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    private var lastSurface: Surface? = null
    private var misses = 0
    private var skipRemaining = 0

    suspend fun read(surface: Surface?, @Suppress("UNUSED_PARAMETER") view: TextureView? = null): Boolean {
        if (bitmap.isRecycled || surface == null || !surface.isValid) return false
        if (surface !== lastSurface) {
            lastSurface = surface
            misses = 0
            skipRemaining = 0
        }
        if (skipRemaining > 0) {
            skipRemaining--
            return false
        }
        if (VideoFrameReader.read(surface, bitmap)) {
            misses = 0
            return true
        }
        misses++
        // back off on drivers where PixelCopy cannot read the decoder surface instead of hammering the gpu or stalling the main thread
        if (misses >= BackoffAfter) {
            skipRemaining = (misses - BackoffAfter + 1).coerceAtMost(MaxSkipTicks)
        }
        return false
    }

    fun recycle() {
        if (!bitmap.isRecycled) bitmap.recycle()
    }

    private companion object {
        const val BackoffAfter = 3
        const val MaxSkipTicks = 12
    }
}
