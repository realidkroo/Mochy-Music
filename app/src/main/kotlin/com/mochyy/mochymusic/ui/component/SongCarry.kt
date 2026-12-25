// the physics of a carried pile of songs: every cover on its own springs, a held row that gives under the finger before its cover tears off, and the pile's last flight into a playlist or out of sight

package com.mochyy.mochymusic.ui.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.unit.IntSize
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.models.MediaMetadata
import kotlinx.coroutines.channels.Channel
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

// the carried covers' size in dp, the same box the old pile used
internal const val CarryCoverDp = 86f
// at most this many covers show in the pile, older ones sink out of sight under them
private const val PileMax = 4
private const val PileStiffness = 900f
private const val PileDamping = 0.72f
// how far above the finger the pile rides, so the finger never hides it
private const val LiftAboveDp = 84f
// a held row gives this far sideways and up or down before it won't go further
private const val PushGiveXDp = 40f
private const val PushGiveYDp = 20f
// the finger leaving the row by this much, or pulling this far, tears the cover off
private const val TearMarginDp = 10f
private const val TearDistanceDp = 64f
// a song tapped in while carrying is tossed up at this speed, so it arcs into the pile
private const val TossDp = 900f
// degrees the pile leans per dp/s the finger moves sideways, and the most it leans
private const val TiltPerDp = 0.012f
private const val TiltMax = 14f
private const val MaxSlice = 1f / 240f

// a damped spring on one number, stepped by hand so every piece of the pile moves on the same frame
internal class CarrySpring(stiffness: Float, dampingRatio: Float, start: Float, private val rest: Float) {
    private var stiffness = stiffness
    private var damping = dampingOf(stiffness, dampingRatio)
    var value = start
    var velocity = 0f
    var target = start

    fun tune(stiffness: Float, dampingRatio: Float) {
        this.stiffness = stiffness
        damping = dampingOf(stiffness, dampingRatio)
    }

    fun jump(to: Float) {
        value = to
        target = to
        velocity = 0f
    }

    // steps in thin slices so a slow frame can't throw a stiff spring off, and says whether it's still moving
    fun step(dt: Float): Boolean {
        if (value == target && velocity == 0f) return false
        var left = dt
        while (left > 0f) {
            val slice = min(left, MaxSlice)
            velocity += (-stiffness * (value - target) - damping * velocity) * slice
            value += velocity * slice
            left -= slice
        }
        // if it's close enough to the target and slow enough, snap it there and stop moving. if its still moving, salahin prabowo kontol, its prabowo fault. biji satu anjing, prabowo kontol
        if (abs(value - target) < rest && abs(velocity) < rest * 12f) {
            value = target
            velocity = 0f
            return false
        }
        return true
    }
}

private fun dampingOf(stiffness: Float, ratio: Float) = 2f * ratio * sqrt(stiffness)

// every song leans its own way in the pile, and the same way each time it's picked
internal fun leanOf(key: Any): Float = ((key.hashCode() ushr 3) % 17 - 8) * 1.2f

// and sits a little off the middle, in dp
internal fun shiftOf(key: Any): Offset {
    val hash = key.hashCode() * 31
    return Offset(((hash ushr 5) % 9 - 4) * 1.6f, ((hash ushr 9) % 9 - 4) * 1.2f)
}

// how far a held row gives under the finger: freely at first, stiffer the further it goes, never past the limit
private fun give(distance: Float, limit: Float) = limit * distance / (limit + abs(distance))

// one cover in the pile: where its centre is in the window, how it leans, how big and how see-through it is
internal class CarryCover(val id: Int, val key: Any, val url: String?, px: Float) {
    val x = CarrySpring(PileStiffness, PileDamping, 0f, 0.4f)
    val y = CarrySpring(PileStiffness, PileDamping, 0f, 0.4f)
    val rotation = CarrySpring(300f, 0.55f, 0f, 0.05f)
    val scale = CarrySpring(520f, 0.55f, 1f, 0.002f)
    val alpha = CarrySpring(380f, 1f, 0f, 0.004f)
    val lean = leanOf(key)
    val shift = shiftOf(key) * px
    // out of the pile: flying back to its row, sunk under newer covers, or let go; it's dropped once it has faded
    var leaving = false
    // tossed in from a row and still on its way, so it lands with a bump
    var flying = false
    // coil has its picture; until then it stays hidden so its gray backing never flashes over the row's own cover
    var loaded = url == null

    fun step(dt: Float): Boolean = x.step(dt) or y.step(dt) or rotation.step(dt) or scale.step(dt) or alpha.step(dt)

    fun place(to: Rect, coverPx: Float) {
        x.jump(to.center.x)
        y.jump(to.center.y)
        scale.jump(to.width / coverPx)
    }
}

internal class CarryScene(private val selection: SongSelection, private val px: Float) : SongSelection.Listener {
    private enum class Phase { Idle, Pushing, Carrying, Absorbing, LettingGo }

    // bumped every stepped frame; the overlay's layers read it, so they redraw without composing again
    var frame by mutableIntStateOf(0)
        private set
    var showing by mutableStateOf(false)
        private set
    val covers = mutableStateListOf<CarryCover>()
    // the lifted row's copy, shown while it's held and while it shrinks into the cover
    var ghostShown by mutableStateOf(false)
        private set
    var ghostSize by mutableStateOf(IntSize.Zero)
        private set
    val ghostX = CarrySpring(700f, 0.8f, 0f, 0.4f)
    val ghostY = CarrySpring(700f, 0.8f, 0f, 0.4f)
    val ghostScale = CarrySpring(420f, 0.6f, 1f, 0.002f)
    val ghostRotation = CarrySpring(420f, 0.7f, 0f, 0.05f)
    val ghostAlpha = CarrySpring(300f, 1f, 1f, 0.004f)
    val ghostLift = CarrySpring(300f, 1f, 0f, 0.004f)
    val badgeScale = CarrySpring(600f, 0.45f, 1f, 0.002f)
    // 0 to 1 as the count turns into a plus over a playlist
    val plus = CarrySpring(420f, 1f, 0f, 0.004f)
    // the cover on top of the pile, for the badge to sit on
    var top: CarryCover? = null
        private set
    // what the badge says: the songs already on the pile, kept while it flies off so it never reads 0, and whether it's going into a playlist
    var count by mutableIntStateOf(0)
        private set
    var adding by mutableStateOf(false)
        private set
    // the overlay's place in the window, everything here is in window pixels
    var origin = Offset.Zero
    var haptic: (HapticCue) -> Unit = {}
    var onLanded: (Playlist) -> Unit = {}

    private val coverPx = CarryCoverDp * px
    private val targetScale = CarrySpring(520f, 0.42f, 1f, 0.001f)
    private val wakeups = Channel<Unit>(Channel.CONFLATED)
    private var running = false
    private var phase = Phase.Idle
    private var nextId = 0
    private var row = Rect.Zero
    private var press = Offset.Zero
    private var anchor = Offset.Zero
    private var lastFinger = Offset.Unspecified
    private var fingerSpeed = 0f
    private var landing: SongSelection.Target? = null
    private var landingCentre = Offset.Zero
    private var bumped = false

    // steps the springs every frame while anything moves, then sleeps until the next touch wakes it
    suspend fun run() {
        while (true) {
            wakeups.receive()
            running = true
            var last = 0L
            while (true) {
                val moving = withFrameNanos { now ->
                    val dt = if (last == 0L) 1f / 120f else ((now - last) / 1_000_000_000f).coerceIn(0f, 1f / 30f)
                    last = now
                    step(dt, selection.finger)
                }
                if (!moving) break
            }
            running = false
        }
    }

    private fun wake() {
        if (!running) wakeups.trySend(Unit)
    }

    override fun lifted(song: MediaMetadata, key: Any, row: Rect, at: Offset) {
        this.row = row
        press = at
        lastFinger = at
        fingerSpeed = 0f
        covers.clear()
        val thumb = thumbOf(row)
        covers.add(coverAt(song, key, thumb))
        adding = false
        recount()
        anchor = anchorFor(at)
        if (thumb.inflate(8f * px).contains(at)) {
            // held on the cover itself: it pops straight up into the finger
            phase = Phase.Carrying
            ghostShown = false
        } else {
            phase = Phase.Pushing
            ghostSize = IntSize(row.width.roundToInt(), row.height.roundToInt())
            ghostX.tune(700f, 0.8f)
            ghostY.tune(700f, 0.8f)
            ghostX.jump(row.left)
            ghostY.jump(row.top)
            ghostScale.jump(1f)
            ghostScale.target = 1.03f
            ghostRotation.jump(0f)
            ghostAlpha.jump(1f)
            ghostLift.jump(0f)
            ghostLift.target = 1f
            ghostShown = true
        }
        showing = true
        wake()
    }

    override fun picked(song: MediaMetadata, key: Any, row: Rect, added: Boolean) {
        if (phase == Phase.Pushing) tear()
        if (phase != Phase.Carrying) return
        val thumb = thumbOf(row)
        if (added) {
            covers.add(coverAt(song, key, thumb).apply {
                flying = true
                x.tune(380f, 0.78f)
                y.tune(380f, 0.78f)
                y.velocity = -TossDp * px
            })
        } else {
            covers.lastOrNull { it.key == key && !it.leaving }?.let { leave(it, thumb) }
        }
        recount()
        wake()
    }

    override fun hovered(target: SongSelection.Target?) {
        if (phase != Phase.Carrying) return
        adding = target != null
        if (target != null) {
            haptic(HapticCue.TICK)
            selection.reactingId = target.playlist.id
            targetScale.jump(1f)
            targetScale.target = 1.03f
        } else {
            targetScale.target = 1f
        }
        badgeScale.velocity += 6f
        wake()
    }

    override fun released(target: SongSelection.Target?) {
        val box = target?.node?.takeIf { it.isAttached }?.boundsInWindow()
        when {
            phase == Phase.Pushing -> settleBack()
            target != null && box != null && selection.count > 0 && phase == Phase.Carrying -> absorb(target, box)
            else -> letGo()
        }
        wake()
    }

    private fun coverAt(song: MediaMetadata, key: Any, thumb: Rect) =
        CarryCover(nextId++, key, song.thumbnailUrl, px).apply { place(thumb, coverPx) }

    // where a row's cover sits: the top square of a grid tile, or the 48dp thumbnail a list row starts with
    private fun thumbOf(row: Rect): Rect {
        if (row.width < row.height * 2f) {
            val side = min(row.width, row.height)
            return Rect(row.left, row.top, row.left + side, row.top + side)
        }
        val side = 48f * px
        val left = row.left + 16f * px
        val top = row.center.y - side / 2f
        return Rect(left, top, left + side, top + side)
    }

    private fun anchorFor(finger: Offset): Offset {
        val half = coverPx / 2f + 10f * px
        val width = selection.screenWidth.toFloat()
        val x = if (width > half * 2f) finger.x.coerceIn(half, width - half) else finger.x
        return Offset(x, (finger.y - LiftAboveDp * px).coerceAtLeast(half))
    }

    // the cover tears off the held row: the copy shrinks into it as it lifts off the copy's own thumbnail
    private fun tear() {
        phase = Phase.Carrying
        haptic(HapticCue.TICK)
        val moved = Offset(ghostX.value - row.left, ghostY.value - row.top)
        val thumb = thumbOf(row).translate(moved)
        covers.forEach { if (!it.leaving && !it.flying) it.place(thumb, coverPx) }
        ghostX.tune(260f, 0.9f)
        ghostY.tune(260f, 0.9f)
        ghostScale.tune(260f, 1f)
        ghostScale.target = 0.3f
        ghostRotation.target = 0f
        ghostAlpha.tune(200f, 1f)
        ghostAlpha.target = 0f
        ghostLift.target = 0f
    }

    // let go before it tore off: the copy springs back into its row and fades there, nothing is kept
    private fun settleBack() {
        phase = Phase.LettingGo
        adding = false
        ghostX.tune(500f, 0.75f)
        ghostY.tune(500f, 0.75f)
        ghostX.target = row.left
        ghostY.target = row.top
        ghostScale.target = 1f
        ghostRotation.target = 0f
        ghostLift.target = 0f
        ghostAlpha.tune(110f, 1f)
        ghostAlpha.target = 0f
        covers.clear()
        selection.clear()
    }

    // dropped on a playlist: the pile flies into it, shrinking and fading as it gets there
    private fun absorb(target: SongSelection.Target, box: Rect) {
        phase = Phase.Absorbing
        selection.settling = true
        landing = target
        landingCentre = box.center
        bumped = false
        selection.reactingId = target.playlist.id
        targetScale.target = 1f
        covers.forEach { cover ->
            cover.leaving = true
            cover.x.tune(240f, 0.92f)
            cover.y.tune(240f, 0.92f)
            cover.x.target = landingCentre.x
            cover.y.target = landingCentre.y
            cover.scale.tune(200f, 1f)
            cover.scale.target = 0.16f
            cover.rotation.target = cover.lean * 0.3f
            cover.alpha.tune(300f, 1f)
        }
    }

    // let go anywhere else: the pile drops away and fades, and the picks are forgotten
    private fun letGo() {
        phase = Phase.LettingGo
        adding = false
        covers.forEach { cover ->
            cover.leaving = true
            cover.x.tune(90f, 1f)
            cover.y.tune(90f, 1f)
            cover.x.target = cover.x.value
            cover.y.target = cover.y.value + 70f * px
            cover.y.velocity += 420f * px
            cover.scale.tune(180f, 1f)
            cover.scale.target = 0.82f
            cover.alpha.tune(160f, 1f)
            cover.alpha.target = 0f
        }
        if (ghostShown) ghostAlpha.target = 0f
        selection.reactingId = null
        selection.clear()
    }

    private fun leave(cover: CarryCover, to: Rect) {
        cover.leaving = true
        cover.flying = false
        cover.x.tune(260f, 0.9f)
        cover.y.tune(260f, 0.9f)
        cover.x.target = to.center.x
        cover.y.target = to.center.y
        cover.scale.target = to.width / coverPx
        cover.alpha.tune(120f, 1f)
        cover.alpha.target = 0f
    }

    private fun step(dt: Float, finger: Offset): Boolean {
        track(finger, dt)
        when (phase) {
            Phase.Pushing -> push(finger)
            Phase.Carrying -> if (finger.isSpecified) anchor = anchorFor(finger)
            Phase.Absorbing -> arrive()
            else -> Unit
        }
        if (phase == Phase.Carrying) arrangePile()
        var moving = phase == Phase.Pushing || phase == Phase.Carrying
        moving = stepGhost(dt) or moving
        for (cover in covers) moving = cover.step(dt) or moving
        if (covers.any { it.gone() }) covers.removeAll { it.gone() }
        // once the whole pile is on its way out, the badge rides the last cover down
        top = covers.lastOrNull { !it.leaving } ?: covers.lastOrNull().takeIf { phase == Phase.Absorbing || phase == Phase.LettingGo }
        plus.target = if (adding) 1f else 0f
        moving = badgeScale.step(dt) or plus.step(dt) or moving
        moving = stepTarget(dt) or moving
        if (phase == Phase.Absorbing && covers.isEmpty()) land()
        if (phase == Phase.LettingGo && covers.isEmpty() && !ghostShown) phase = Phase.Idle
        if (phase == Phase.Idle) showing = false
        frame++
        return moving
    }

    // a song tossed in only counts once it lands on the pile
    private fun recount() {
        count = selection.count - covers.count { it.flying && !it.leaving }
    }

    private fun CarryCover.gone() = leaving && alpha.target == 0f && alpha.value <= 0.004f

    // the finger's sideways speed, smoothed, so the pile leans into the way it's carried
    private fun track(finger: Offset, dt: Float) {
        if (finger.isSpecified && lastFinger.isSpecified && dt > 0f) {
            fingerSpeed += ((finger.x - lastFinger.x) / dt - fingerSpeed) * 0.25f
        } else {
            fingerSpeed *= 0.8f
        }
        lastFinger = finger
    }

    private fun push(finger: Offset) {
        if (!finger.isSpecified) return
        val pulled = finger - press
        val sideways = give(pulled.x, PushGiveXDp * px)
        ghostX.target = row.left + sideways
        ghostY.target = row.top + give(pulled.y, PushGiveYDp * px)
        ghostRotation.target = sideways / (PushGiveXDp * px) * 2.2f
        anchor = anchorFor(finger)
        if (!row.inflate(TearMarginDp * px).contains(finger) || pulled.getDistance() > TearDistanceDp * px) tear()
    }

    // newest on top, each lower cover a little softer on its springs so the pile trails the finger like a real stack
    private fun arrangePile() {
        val tilt = (fingerSpeed / px * TiltPerDp).coerceIn(-TiltMax, TiltMax)
        val pileScale = if (selection.hovering != null) 0.9f else 1f
        var depth = 0
        for (i in covers.indices.reversed()) {
            val cover = covers[i]
            if (cover.leaving) continue
            if (depth >= PileMax) {
                cover.leaving = true
                cover.alpha.tune(200f, 1f)
                cover.alpha.target = 0f
                continue
            }
            if (cover.flying && Offset(cover.x.value - anchor.x, cover.y.value - anchor.y).getDistance() < 10f * px) {
                cover.flying = false
                landBump()
            }
            if (!cover.flying) {
                val stiffness = PileStiffness / (1f + depth * 0.45f)
                cover.x.tune(stiffness, PileDamping)
                cover.y.tune(stiffness, PileDamping)
            }
            val spread = if (depth == 0) 0.35f else 1f
            cover.x.target = anchor.x + cover.shift.x * spread + depth * 2f * px
            cover.y.target = anchor.y + cover.shift.y * spread + depth * 3f * px
            cover.rotation.target = cover.lean * (if (depth == 0) 0.4f else 1f) + tilt * (1f - depth * 0.2f)
            cover.scale.target = pileScale * (1f - depth * 0.035f)
            cover.alpha.target = if (cover.loaded) 1f else 0f
            depth++
        }
    }

    // a tossed song landing on the pile: the whole pile gives a little and the count pops
    private fun landBump() {
        haptic(HapticCue.TICK)
        recount()
        badgeScale.velocity += 7f
        covers.forEach { if (!it.leaving) it.scale.velocity += 0.8f }
    }

    // each cover fades as it reaches the playlist, and the playlist squashes once when the first one gets there
    private fun arrive() {
        for (cover in covers) {
            val distance = Offset(cover.x.value - landingCentre.x, cover.y.value - landingCentre.y).getDistance()
            if (distance < 36f * px) cover.alpha.target = 0f
            if (!bumped && distance < 14f * px) {
                bumped = true
                haptic(HapticCue.CONFIRM)
                targetScale.velocity -= 1.6f
            }
        }
    }

    private fun stepGhost(dt: Float): Boolean {
        if (!ghostShown) return false
        if (phase == Phase.Carrying) {
            ghostX.target = anchor.x - ghostSize.width / 2f
            ghostY.target = anchor.y - ghostSize.height / 2f
        }
        val moving = ghostX.step(dt) or ghostY.step(dt) or ghostScale.step(dt) or ghostRotation.step(dt) or
            ghostAlpha.step(dt) or ghostLift.step(dt)
        if (phase != Phase.Pushing && ghostAlpha.target == 0f && ghostAlpha.value <= 0.004f) ghostShown = false
        return moving
    }

    // the playlist under the pile leans in a touch, and squashes and springs back when the pile lands in it
    private fun stepTarget(dt: Float): Boolean {
        if (selection.reactingId == null) return false
        val moving = targetScale.step(dt)
        selection.targetScale = targetScale.value
        if (!moving && phase != Phase.Absorbing && selection.hovering == null) selection.reactingId = null
        return moving
    }

    private fun land() {
        phase = Phase.Idle
        val playlist = landing?.playlist
        landing = null
        if (playlist != null && selection.count > 0) onLanded(playlist) else selection.clear()
    }
}
