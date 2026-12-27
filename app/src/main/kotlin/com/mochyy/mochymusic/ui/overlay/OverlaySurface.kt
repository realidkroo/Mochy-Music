// the see-through layer in front of the app an overlay moves on, drawn on its own thread so the app itself never redraws for them

package com.mochyy.mochymusic.ui.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import androidx.annotation.RequiresApi
import timber.log.Timber

@SuppressLint("ViewConstructor")
@RequiresApi(Build.VERSION_CODES.O)
internal class OverlaySurface(context: Context, private val stage: OverlayStage) : SurfaceView(context), SurfaceHolder.Callback {
    private val painter = OverlayPainter(stage)
    private val density = resources.displayMetrics.density
    // everything on it is small or soft, so a very dense screen gets a smaller picture stretched over it, half the pixels to fill
    private val sharpness = (MaxDensity / density).coerceAtMost(1f)

    // held while a frame is drawn, so the surface can't be taken away in the middle of one
    private val drawing = Any()
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    @Volatile private var ready = false
    @Volatile private var ticking = false

    init {
        setZOrderOnTop(true)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        holder.addCallback(this)
        isClickable = false
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    /** something wants to move again */
    fun wake() {
        val handler = handler ?: return
        handler.post { if (ready && !ticking) start() }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) holder.setFixedSize((w * sharpness).toInt(), (h * sharpness).toInt())
    }

    override fun surfaceCreated(holder: SurfaceHolder) = Unit

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        ready = true
        if (thread == null) {
            thread = HandlerThread("Overlay").also {
                it.start()
                handler = Handler(it.looper)
            }
        }
        wake()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        synchronized(drawing) { ready = false }
        thread?.quitSafely()
        thread = null
        handler = null
        ticking = false
    }

    // ---- the overlay's own thread --------------------------------------------------------------------

    private var last = 0L
    private val nextFrame = Choreographer.FrameCallback { now -> frame(now) }

    private fun start() {
        ticking = true
        last = 0L
        Choreographer.getInstance().postFrameCallback(nextFrame)
    }

    private fun frame(now: Long) {
        if (!ready) {
            ticking = false
            return
        }
        // sixty a second is plenty for this, a 120 hz screen skips every other one
        if (last != 0L && now - last < MinFrameNanos) {
            Choreographer.getInstance().postFrameCallback(nextFrame)
            return
        }
        val seconds = if (last == 0L) 0.016f else ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
        last = now
        val more = draw(seconds)
        if (more) Choreographer.getInstance().postFrameCallback(nextFrame) else ticking = false
    }

    /** one frame, true while there's more to come */
    private fun draw(seconds: Float): Boolean = synchronized(drawing) {
        val surface = holder.surface
        if (ready && surface.isValid) drawOn(surface, seconds) else false
    }

    private fun drawOn(surface: Surface, seconds: Float): Boolean {
        var resting = false
        try {
            val canvas = surface.lockHardwareCanvas()
            try {
                canvas.drawColor(0, PorterDuff.Mode.CLEAR)
                val scale = density * sharpness
                stage.locked {
                    step(seconds, canvas.width / scale, canvas.height / scale)
                    canvas.scale(sharpness, sharpness)
                    painter.draw(canvas)
                    resting = stage.resting
                }
            } finally {
                surface.unlockCanvasAndPost(canvas)
            }
        } catch (e: RuntimeException) {
            // the surface went away under us, a new one starts it again
            Timber.tag("Overlay").w(e, "Lost the overlay's surface")
            return false
        }
        return !resting
    }

    private companion object {
        const val MaxDensity = 2.25f
        const val MinFrameNanos = 14_000_000L
    }
}
