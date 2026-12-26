// picking things up off a pile: a hold on it rolls a ball out of it, a drag on a ball takes it, letting go sets it down or throws it; taps and scrolls go straight to the app

package com.mochyy.mochymusic.ui.overlay

import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.VelocityTracker
import com.mochyy.mochymusic.ui.component.HapticCue
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sqrt

internal object StackHands {
    /** off while a sheet, the player or anything else is in front */
    var free = false

    /** what of the window can be reached: under the top bar and over the pills */
    val reach = Rect()
    var haptics: (HapticCue) -> Unit = {}
    var wake: () -> Unit = {}

    private enum class Mode { Idle, OverBall, OverPile, Holding }

    private val handler = Handler(Looper.getMainLooper())
    private var mode = Mode.Idle
    private var stage: OverlayStage? = null
    private var ball: StackBall? = null
    private var pointer = -1
    private var downX = 0f
    private var downY = 0f
    private var x = 0f
    private var y = 0f
    private var offsetX = 0f
    private var offsetY = 0f
    private var speed: VelocityTracker? = null
    private var pileX = 0f
    private var pileY = 0f
    private var cover: OverlayEdgeNode? = null
    private var rolled = 0f
    private var send: ((MotionEvent) -> Boolean)? = null

    /** true when a pile or a ball took this touch, so the app never sees it */
    fun dispatch(event: MotionEvent, send: (MotionEvent) -> Boolean): Boolean {
        this.send = send
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> down(event)
            MotionEvent.ACTION_MOVE -> move(event)
            MotionEvent.ACTION_POINTER_DOWN -> if (mode != Mode.Holding) stop()
            MotionEvent.ACTION_POINTER_UP -> if (mode == Mode.Holding && event.getPointerId(event.actionIndex) == pointer) letGo(thrown = true)
            MotionEvent.ACTION_UP -> if (mode == Mode.Holding) {
                speed?.addMovement(event)
                letGo(thrown = true)
                swallowed = false
                return true
            } else stop()
            MotionEvent.ACTION_CANCEL -> if (mode == Mode.Holding) letGo(thrown = false) else stop()
        }
        val took = mode == Mode.Holding || swallowed
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) swallowed = false
        return took
    }

    // a ball let go by its own finger while another is still down: the rest of that touch isn't the app's either
    private var swallowed = false

    private fun down(event: MotionEvent) {
        stop()
        swallowed = false
        val stage = Overlay.stage?.takeIf { it.hands && free } ?: return
        val px = stage.density
        x = event.x
        y = event.y
        downX = x
        downY = y
        pointer = event.getPointerId(0)
        val found = stage.locked { bodies.ballAt(x / px, y / px, slack = 7f) }
        val onPill = found == null && stage.locked { onPillPile(x / px, y / px) }
        val onCover = if (found == null && !onPill && reach.contains(x.toInt(), y.toInt())) stage.coverAt(x, y, reach) else null
        if (found == null && !onPill && onCover == null) return
        this.stage = stage
        ball = found
        cover = onCover
        mode = if (found != null) Mode.OverBall else Mode.OverPile
        speed = VelocityTracker.obtain().also { it.addMovement(event) }
        handler.postDelayed(takeUp, HoldMillis)
    }

    private fun move(event: MotionEvent) {
        if (mode == Mode.Idle) return
        val index = event.findPointerIndex(pointer)
        if (index < 0) return
        x = event.getX(index)
        y = event.getY(index)
        speed?.addMovement(event)
        val stage = stage ?: return
        val px = stage.density
        val moved = hypot(x - downX, y - downY) / px
        when (mode) {
            Mode.OverBall -> if (moved > TakesBallAfter) {
                handler.removeCallbacks(takeUp)
                takeUp.run()
            }
            // a finger that's already on its way is scrolling, not picking anything up
            Mode.OverPile -> if (moved > StillWithin) stop()
            Mode.Holding -> follow(stage)
            Mode.Idle -> Unit
        }
    }

    private fun follow(stage: OverlayStage) {
        val px = stage.density
        stage.locked { bodies.moveHeld((x + offsetX) / px, (y + offsetY) / px) }
        wake()
    }

    private val takeUp = Runnable {
        val stage = stage ?: return@Runnable
        val px = stage.density
        if (!free || Overlay.stage !== stage) return@Runnable stop()
        val existing = ball
        if (mode == Mode.OverBall && existing != null) {
            val still = stage.locked {
                (existing in bodies.balls).also { if (it) bodies.hold(existing, x / px, y / px) }
            }
            if (!still) return@Runnable stop()
        } else {
            pileX = x
            pileY = y
            rolled = 0f
            ball = stage.locked { bodies.scoop(x / px, (y - Lift * px) / px, FirstRadius) }
            handler.postDelayed(roll, RollMillis)
        }
        // lifted off the finger, or the thumb hides the ball it's holding
        offsetX = 0f
        offsetY = -Lift * px
        mode = Mode.Holding
        takeTouch()
        follow(stage)
        haptics(HapticCue.LONG_PRESS)
    }

    // the longer it's held in the pile the bigger it rolls, until the pile there runs out or it's as big as this place in the stack wants
    private val roll: Runnable = object : Runnable {
        override fun run() {
            val stage = stage ?: return
            val ball = ball ?: return
            if (mode != Mode.Holding) return
            val px = stage.density
            if (hypot(x - pileX, y - pileY) / px > RollReach) return
            val most = stage.locked { StackBodies.sizeFor(bodies.standing) }
            if (ball.r >= most) return
            val cap = cover
            val taken = if (cap != null) {
                val pile = cap.pile ?: return
                pile.scoop(((x - cap.left) / px / pile.width).coerceIn(0f, 1f), ball.r * 0.9f, 0.16f).also { cap.redraw() }
            } else {
                stage.locked { pillPile?.scoop(((x / px - bodies.shelves[0].left) / (pillPile?.width ?: 1f)).coerceIn(0f, 1f), ball.r * 0.9f, 0.16f) ?: 0f }
            }
            rolled += taken
            stage.locked {
                val area = PI.toFloat() * ball.r * ball.r + taken * Packing + 14f
                ball.r = sqrt(area / PI.toFloat()).coerceAtMost(most)
                sky.puff(pileX / px, pileY / px, 0f, -30f, 1)
            }
            handler.postDelayed(this, RollMillis)
        }
    }

    // the app gets a cancel, so the long press or the scroll it was waiting for never comes
    private fun takeTouch() {
        val now = SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, x, y, 0)
        send?.invoke(cancel)
        cancel.recycle()
    }

    private fun letGo(thrown: Boolean) {
        val stage = stage
        val ball = ball
        if (stage != null && ball != null) {
            val px = stage.density
            speed?.computeCurrentVelocity(1_000)
            val vx = if (thrown) (speed?.getXVelocity(pointer) ?: 0f) / px else 0f
            val vy = if (thrown) (speed?.getYVelocity(pointer) ?: 0f) / px else 0f
            stage.locked { bodies.release(ball, vx, vy) }
            mode = Mode.Idle
            wake()
        }
        swallowed = true
        stop()
    }

    private fun stop() {
        handler.removeCallbacks(takeUp)
        handler.removeCallbacks(roll)
        if (mode == Mode.Holding) ball?.let { held -> stage?.locked { bodies.release(held, 0f, 0f) } }
        mode = Mode.Idle
        ball = null
        cover = null
        stage = null
        speed?.recycle()
        speed = null
    }

    /** a sheet came up or the player opened under a held ball, so it's dropped where it is */
    fun drop() {
        if (mode == Mode.Holding) letGo(thrown = false) else stop()
    }

    private const val HoldMillis = 210L
    private const val RollMillis = 34L
    private const val TakesBallAfter = 4f
    private const val StillWithin = 7f
    private const val Lift = 18f
    private const val FirstRadius = 3.5f
    private const val RollReach = 30f
    private const val Packing = 1.5f
}
