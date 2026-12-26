// the balls' physics: they fall, roll, stick when they're set down gently, sway when they're stacked and come down when the pile gets too tall, gets hit or loses the ground under it

package com.mochyy.mochymusic.ui.overlay

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

internal class StackBodies(private val tallest: Int = 7, seed: Int = 1) {
    val balls = ArrayList<StackBall>()

    /** the pills balls land on: the mini player first, then the nav bar under it */
    val shelves = arrayOf(StackShelf(), StackShelf())

    /** powder flying off at a spot: x, y, which way, how fast, how many */
    var onPowder: (x: Float, y: Float, vx: Float, vy: Float, count: Int) -> Unit = { _, _, _, _, _ -> }

    /** a ball stuck to the stack, the number it makes */
    var onStuck: (tall: Int) -> Unit = {}

    /** the stack came down */
    var onFell: () -> Unit = {}

    /** a ball melted back into the pile on the pill, 0 to 1 along it */
    var onMelted: (at: Float, size: Float) -> Unit = { _, _ -> }

    /** the bottom of the screen, anything well under it is gone */
    var floor = 900f
    var wide = 400f

    /** how many balls the stack has right now */
    val standing: Int get() = balls.maxOfOrNull { it.tall } ?: 0

    private val random = Random(seed)
    private var clock = 0f
    private var leftover = 0f
    private var heldX = 0f
    private var heldY = 0f

    /** every ball is part of the stack, nothing is falling, rolling or held */
    val settled: Boolean get() = balls.all { it.bond != null && !it.held }

    // ---- hands ----------------------------------------------------------------------------------

    fun ballAt(x: Float, y: Float, slack: Float): StackBall? =
        balls.filter { hypot(it.x - x, it.y - y) < it.r + slack }.minByOrNull { hypot(it.x - x, it.y - y) }

    /** a new ball in the hand; the oldest loose one makes room when there are too many */
    fun scoop(x: Float, y: Float, r: Float): StackBall {
        if (balls.size >= MostBalls) (balls.firstOrNull { it.bond == null && !it.held } ?: balls.first()).let(::drop)
        val ball = StackBall(x, y, r)
        balls += ball
        hold(ball, x, y)
        return ball
    }

    fun hold(ball: StackBall, x: Float, y: Float) {
        letGoOf(ball)
        ball.held = true
        ball.tumbled = false
        ball.lastPlace = -1
        heldX = x
        heldY = y
    }

    fun moveHeld(x: Float, y: Float) {
        heldX = x
        heldY = y
    }

    /** lets the held ball go with the finger's speed; set down slowly over a stack it lands on top instead of beside it */
    fun release(ball: StackBall, vx: Float, vy: Float) {
        if (!ball.held) return
        ball.held = false
        val speed = hypot(vx, vy)
        val brake = if (speed > FastestThrow) FastestThrow / speed else 1f
        ball.vx = vx * brake
        ball.vy = vy * brake
        ball.spin = ball.vx / ball.r * 0.4f
        if (speed > GentleRelease) return
        ball.vx *= 0.2f
        val head = balls.filter { it !== ball && it.bond != null && it.above == null }
            .filter { abs(it.x - ball.x) < (it.r + ball.r) * 1.15f && ball.y < it.y + it.r && it.y - ball.y < it.r + ball.r + SetDownReach }
            .minByOrNull { abs(it.x - ball.x) } ?: return
        ball.vx = 0f
        // what's left of how far off it was, so a careless one still makes the stack lean
        ball.x = head.x + (ball.x - head.x) * 0.3f
        ball.y = min(ball.y, head.y - (head.r + ball.r) * 0.99f)
        ball.vy = max(ball.vy, 0f)
    }

    // ---- what the app does to it ------------------------------------------------------------------

    /** the player opened or the pill was pulled away: everything lets go and gets thrown up and out */
    fun burst(push: Float) {
        if (balls.isEmpty()) return
        val hadTower = balls.any { it.bond != null }
        val middle = balls.map { it.x }.average().toFloat()
        balls.toList().forEach { ball ->
            letGoOf(ball)
            ball.held = false
            ball.tumbled = true
            val side = (ball.x - middle) / 20f + random.nextFloat() - 0.5f
            ball.vx += side * 260f
            ball.vy -= push * (0.5f + 0.5f * random.nextFloat())
            ball.spin += side * 7f
            onPowder(ball.x, ball.y, ball.vx * 0.4f, ball.vy * 0.4f, 5)
        }
        if (hadTower) onFell()
    }

    fun step(seconds: Float) {
        if (balls.isEmpty()) return
        leftover = min(leftover + seconds, 0.05f)
        while (leftover >= Tick) {
            leftover -= Tick
            clock += Tick
            tick()
        }
        balls.removeAll { it.y - it.r > floor + 60f || it.x < -220f || it.x > wide + 220f }
        count()
    }

    // ---- one small step ---------------------------------------------------------------------------

    private val contacts = ArrayList<Contact>()

    private class Contact(val ball: StackBall, val other: StackBall?, val nx: Float, val ny: Float, val gap: Float) {
        var push = 0f
        var grip = 0f
    }

    private fun tick() {
        val breeze = (sin(clock * 0.9f) + sin(clock * 2.3f + 1f)) * Breeze
        for (ball in balls) {
            if (ball.held) {
                followFinger(ball)
                continue
            }
            ball.vy += Gravity * Tick
            // the taller it stands the more air it catches, so a big one never looks quite still
            ball.vx += (breeze * (1f + ball.place.coerceAtLeast(0) * 0.5f) - ball.vx * AirDrag) * Tick
            ball.vy -= ball.vy * AirDrag * 0.4f * Tick
        }
        weakenTooTall()
        findContacts()
        for (ball in balls) ball.bond?.let { warm(ball, it) }
        repeat(Rounds) {
            for (ball in balls) ball.bond?.let { solve(ball, it) }
            for (contact in contacts) solve(contact)
        }
        for (ball in balls) {
            ball.x += ball.vx * Tick
            ball.y += ball.vy * Tick
            ball.angle += ball.spin * Tick
        }
        breakTired()
        afterContacts()
    }

    private fun followFinger(ball: StackBall) {
        ball.vx = ((heldX - ball.x) * FingerPull).coerceIn(-4_000f, 4_000f)
        ball.vy = ((heldY - ball.y) * FingerPull).coerceIn(-4_000f, 4_000f)
        ball.spin = ball.vx / ball.r * 0.25f
    }

    // one over the limit and the lowest joints turn to slush, it starts to lean and the rest is gravity's
    private fun weakenTooTall() {
        for (ball in balls) {
            val bond = ball.bond ?: continue
            if (ball.tall <= tallest) continue
            if (ball.place > 2) continue
            if (bond.strength == 1f) ball.spin += if (leaning() >= 0f) 0.5f else -0.5f
            bond.strength = max(0f, bond.strength - Tick * 1.6f)
        }
    }

    private fun leaning(): Float {
        val base = balls.firstOrNull { it.place == 0 } ?: return 1f
        val top = balls.maxByOrNull { it.place } ?: return 1f
        return top.x - base.x
    }

    private fun findContacts() {
        contacts.clear()
        for (i in balls.indices) {
            val a = balls[i]
            // a ball in the hand passes by quietly, only a real swipe knocks things over
            val sweeping = a.held && hypot(a.vx, a.vy) > SweepSpeed
            // the one stuck to the pill is held there already
            val onShelf = a.bond != null && a.bond?.below == null
            if (!a.held && !onShelf) for (shelf in shelves) if (shelf.solid) touch(a, shelf)?.let(contacts::add)
            for (j in i + 1 until balls.size) {
                val b = balls[j]
                if (a.bond?.below === b || b.bond?.below === a) continue
                if (a.held && !sweeping) continue
                if (b.held && hypot(b.vx, b.vy) <= SweepSpeed) continue
                val dx = a.x - b.x
                val dy = a.y - b.y
                val apart = hypot(dx, dy)
                val gap = apart - a.r - b.r
                if (gap > 0.5f || apart < 0.01f) continue
                contacts += Contact(a, b, dx / apart, dy / apart, gap)
            }
        }
    }

    // how far the ball is from a pill with round ends, and which way is out of it
    private fun touch(ball: StackBall, shelf: StackShelf): Contact? {
        val halfW = shelf.width / 2f
        val halfH = (shelf.bottom - shelf.top) / 2f
        if (halfW <= 0f || halfH <= 0f) return null
        val round = min(shelf.radius, min(halfW, halfH))
        val px = ball.x - (shelf.left + halfW)
        val py = ball.y - (shelf.top + halfH)
        val qx = abs(px) - (halfW - round)
        val qy = abs(py) - (halfH - round)
        val nx: Float
        val ny: Float
        val away: Float
        if (qx > 0f && qy > 0f) {
            val length = hypot(qx, qy).coerceAtLeast(0.001f)
            nx = qx / length * signOf(px)
            ny = qy / length * signOf(py)
            away = length - round
        } else if (qx > qy) {
            nx = signOf(px)
            ny = 0f
            away = qx - round
        } else {
            nx = 0f
            ny = signOf(py)
            away = qy - round
        }
        val gap = away - ball.r
        // something already deep inside fell in from under or behind, it just passes through
        if (gap > 0.5f || gap < -ball.r * 1.2f) return null
        return Contact(ball, null, nx, ny, gap)
    }

    private fun signOf(v: Float) = if (v < 0f) -1f else 1f

    private fun solve(c: Contact) {
        val a = c.ball
        val b = c.other
        val tx = -c.ny
        val ty = c.nx
        // speed of the two surfaces against each other, spin and all
        val sx = a.vx - (b?.vx ?: 0f)
        val sy = a.vy - (b?.vy ?: 0f)
        val inverse = a.inverseMass + (b?.inverseMass ?: 0f)
        if (inverse <= 0f) return
        val closing = sx * c.nx + sy * c.ny
        val bias = if (c.gap < -Slop) min(PushOut, (-c.gap - Slop) * 60f) else 0f
        val push = max(0f, c.push + (bias - closing) / inverse) - c.push
        c.push += push
        a.vx += c.nx * push * a.inverseMass
        a.vy += c.ny * push * a.inverseMass
        b?.let {
            it.vx -= c.nx * push * it.inverseMass
            it.vy -= c.ny * push * it.inverseMass
        }
        val slide = (a.vx - (b?.vx ?: 0f)) * tx + (a.vy - (b?.vy ?: 0f)) * ty - a.spin * a.r - (b?.let { it.spin * it.r } ?: 0f)
        val resist = inverse + a.r * a.r * a.inverseInertia + (b?.let { it.r * it.r * it.inverseInertia } ?: 0f)
        val most = c.push * Friction
        val grip = (c.grip - slide / resist).coerceIn(-most, most) - c.grip
        c.grip += grip
        a.vx += tx * grip * a.inverseMass
        a.vy += ty * grip * a.inverseMass
        a.spin -= a.r * grip * a.inverseInertia
        b?.let {
            it.vx -= tx * grip * it.inverseMass
            it.vy -= ty * grip * it.inverseMass
            it.spin -= it.r * grip * it.inverseInertia
        }
    }

    // ---- bonds --------------------------------------------------------------------------------------

    // a soft joint's three numbers for a spring that would swing at [hz], the usual game physics trick that stays calm however stiff it is
    private class Soft(hz: Float, damping: Float) {
        private val omega = 2f * PI.toFloat() * hz
        private val a1 = 2f * damping + Tick * omega
        private val a2 = Tick * omega * a1
        private val a3 = 1f / (1f + a2)
        val bias = omega / a1
        val mass = a2 * a3
        val memory = a3
    }

    private val joint = Soft(60f, 2f)
    private val bends = Array(11) { Soft(4f + 5.4f * it, 0.55f) }

    private class Arm(val x: Float, val y: Float)

    private fun turned(x: Float, y: Float, angle: Float) = Arm(x * cos(angle) - y * sin(angle), x * sin(angle) + y * cos(angle))

    private fun lowerArm(bond: StackBond): Arm = bond.below?.let { turned(bond.lowerX, bond.lowerY, it.angle) } ?: Arm(0f, 0f)

    private fun push(ball: StackBall, bond: StackBond, px: Float, py: Float, twist: Float) {
        val up = turned(bond.upperX, bond.upperY, ball.angle)
        ball.vx += px * ball.inverseMass
        ball.vy += py * ball.inverseMass
        ball.spin += (up.x * py - up.y * px + twist) * ball.inverseInertia
        val below = bond.below ?: return
        val low = lowerArm(bond)
        below.vx -= px * below.inverseMass
        below.vy -= py * below.inverseMass
        below.spin -= (low.x * py - low.y * px + twist) * below.inverseInertia
    }

    private fun warm(ball: StackBall, bond: StackBond) {
        bond.impulseX *= Memory
        bond.impulseY *= Memory
        bond.twist *= Memory
        push(ball, bond, bond.impulseX, bond.impulseY, bond.twist)
    }

    private fun bendOf(ball: StackBall, bond: StackBond) = ball.angle - (bond.below?.angle ?: 0f) - bond.restAngle

    private fun solve(ball: StackBall, bond: StackBond) {
        val below = bond.below
        val bend = bends[(bond.strength * 10f).toInt()]
        val turning = ball.inverseInertia + (below?.inverseInertia ?: 0f)
        if (turning > 0f) {
            val twist = -(ball.spin - (below?.spin ?: 0f) + bend.bias * bendOf(ball, bond)) * bend.mass / turning - bend.memory * bond.twist
            bond.twist += twist
            push(ball, bond, 0f, 0f, twist)
        }
        val up = turned(bond.upperX, bond.upperY, ball.angle)
        val low = lowerArm(bond)
        val groundX = below?.x ?: (shelves[0].left + bond.lowerX)
        val groundY = below?.y ?: shelves[0].top
        val offX = ball.x + up.x - groundX - low.x
        val offY = ball.y + up.y - groundY - low.y
        val speedX = ball.vx - ball.spin * up.y - ((below?.vx ?: 0f) - (below?.spin ?: 0f) * low.y)
        val speedY = ball.vy + ball.spin * up.x - ((below?.vy ?: 0f) + (below?.spin ?: 0f) * low.x)
        val wantX = -(speedX + joint.bias * offX) * joint.mass
        val wantY = -(speedY + joint.bias * offY) * joint.mass
        val mA = ball.inverseMass
        val iA = ball.inverseInertia
        val mB = below?.inverseMass ?: 0f
        val iB = below?.inverseInertia ?: 0f
        val k11 = mA + mB + up.y * up.y * iA + low.y * low.y * iB
        val k12 = -up.x * up.y * iA - low.x * low.y * iB
        val k22 = mA + mB + up.x * up.x * iA + low.x * low.x * iB
        val det = k11 * k22 - k12 * k12
        if (det <= 0f) return
        val px = (k22 * wantX - k12 * wantY) / det - joint.memory * bond.impulseX
        val py = (k11 * wantY - k12 * wantX) / det - joint.memory * bond.impulseY
        bond.impulseX += px
        bond.impulseY += py
        push(ball, bond, px, py, 0f)
    }

    private fun breakTired() {
        for (ball in balls.toList()) {
            val bond = ball.bond ?: continue
            if (abs(bendOf(ball, bond)) > MostBend) snap(ball)
        }
    }

    // the joint under this ball goes, and what was standing on it comes down with it
    private fun snap(ball: StackBall) {
        var next: StackBall? = ball
        while (next != null) {
            val up = next.above
            next.bond?.below?.above = null
            rememberPlace(next)
            next.bond = null
            next.above = null
            next.tumbled = true
            next.loose = 0f
            onPowder(next.x, next.y + next.r, next.vx * 0.3f, -40f, 4)
            next = up
        }
        onFell()
    }

    private fun rememberPlace(ball: StackBall) {
        if (ball.bond == null || ball.place < 0) return
        ball.lastPlace = ball.place
        ball.lastTall = ball.tall
    }

    private fun letGoOf(ball: StackBall) {
        ball.above?.let(::snap)
        rememberPlace(ball)
        ball.bond?.below?.above = null
        ball.bond = null
        ball.above = null
        ball.loose = 0f
    }

    private fun drop(ball: StackBall) {
        letGoOf(ball)
        balls -= ball
    }

    // ---- sticking, splatting and melting --------------------------------------------------------------

    private fun afterContacts() {
        for (c in contacts) {
            val a = c.ball
            val b = c.other
            // the push in one tick over the mass is how much speed the hit took away
            val hitA = c.push * a.inverseMass
            val hitB = b?.let { c.push * it.inverseMass } ?: 0f
            val hardest = max(hitA, hitB)
            if (hardest > CrackSpeed) {
                onPowder(a.x - c.nx * a.r, a.y - c.ny * a.r, c.nx * 60f, -80f, 3)
                if (a.bond != null && hitA > CrackSpeed) snap(a)
                if (b?.bond != null && hitB > CrackSpeed) snap(b)
            }
            if (hardest > SplatSpeed) {
                val flying = if (b == null || hypot(a.vx, a.vy) + hitA > hypot(b.vx, b.vy) + hitB) a else b
                if (flying.bond == null && !flying.held) {
                    splat(flying)
                    continue
                }
            }
            if (b == null) stickToShelf(a, c) else {
                if (c.ny < -StickTo) stick(a, b, c) else if (c.ny > StickTo) stick(b, a, Contact(b, a, -c.nx, -c.ny, c.gap))
            }
        }
        for (ball in balls.toList()) {
            if (ball.bond != null || ball.held) continue
            ball.loose += Tick
            // whatever is left lying around after a fall melts back into the pile instead of piling up on the player
            if (ball.loose > MeltAfter && hypot(ball.vx, ball.vy) < 40f) {
                val was = ball.r
                ball.r -= Tick * 9f
                if (ball.r < 2f) {
                    val shelf = shelves[0]
                    if (shelf.width > 0f) onMelted(((ball.x - shelf.left) / shelf.width).coerceIn(0f, 1f), was)
                }
            }
        }
        balls.removeAll { it.r < 2f }
    }

    private fun splat(ball: StackBall) {
        onPowder(ball.x, ball.y, ball.vx * 0.25f, ball.vy * 0.25f - 90f, 16)
        drop(ball)
    }

    private fun stickToShelf(ball: StackBall, c: Contact) {
        if (ball.bond != null || ball.held || ball.tumbled || c.ny > -0.9f) return
        val shelf = shelves[0]
        // only the mini player's top holds a stack, on the nav bar it would sit on the tabs
        if (abs(ball.y + ball.r - shelf.top) > ball.r) return
        ball.bond = StackBond(null, ball.x - shelf.left, 0f, 0f, ball.r * Pressed, ball.angle).also {
            // its own angle is where up is from now on
            ball.upright = ball.angle
        }.turnedBack(ball)
        settle(ball)
    }

    private fun stick(top: StackBall, below: StackBall, c: Contact) {
        if (top.bond != null || top.held || top.tumbled || below.bond == null || below.above != null) return
        val low = turned(c.nx * below.r * Pressed, c.ny * below.r * Pressed, -below.angle)
        val up = turned(-c.nx * top.r * Pressed, -c.ny * top.r * Pressed, -top.angle)
        top.bond = StackBond(below, low.x, low.y, up.x, up.y, top.angle - below.angle)
        top.upright = top.angle
        below.above = top
        settle(top)
    }

    // the arm is kept in the ball's own turn, or a ball that rolled first would be held by its side
    private fun StackBond.turnedBack(ball: StackBall): StackBond {
        val arm = turned(upperX, upperY, -ball.angle)
        return StackBond(below, lowerX, lowerY, arm.x, arm.y, restAngle)
    }

    private fun settle(ball: StackBall) {
        ball.vx *= 0.2f
        ball.vy *= 0.2f
        ball.spin = 0f
        onPowder(ball.x, ball.y + ball.r * 0.9f, 0f, -30f, 3)
        count()
        onStuck(ball.tall)
    }

    // who stands where, so the head gets the face and the hat
    private fun count() {
        for (ball in balls) {
            ball.place = -1
            ball.tall = 0
        }
        for (base in balls) {
            if (base.bond == null || base.bond?.below != null) continue
            var tall = 0
            var next: StackBall? = base
            while (next != null) {
                next.place = tall++
                next = next.above
            }
            next = base
            while (next != null) {
                next.tall = tall
                next = next.above
            }
        }
    }

    companion object {
        const val Tick = 1f / 240f

        // big at the bottom, small at the top; three make about 50 dp and seven about 90, any taller and it's all stack and no home
        private val Sizes = floatArrayOf(11f, 9f, 7.5f, 6.5f, 5.8f, 5.2f, 4.8f, 4.8f)

        /** how big a ball should get to go on top of [standing] others */
        fun sizeFor(standing: Int): Float = Sizes[min(standing, Sizes.lastIndex)]

        private const val Rounds = 8
        private const val Gravity = 2_300f
        private const val AirDrag = 0.25f
        private const val Breeze = 9f
        private const val Friction = 0.7f
        private const val Slop = 0.3f
        private const val PushOut = 220f
        private const val Memory = 0.97f
        private const val FingerPull = 42f
        private const val FastestThrow = 2_600f
        private const val GentleRelease = 380f
        private const val SetDownReach = 70f
        private const val SweepSpeed = 700f
        private const val CrackSpeed = 330f
        private const val SplatSpeed = 1_050f
        // how much of itself the ball keeps when it's pressed on, the rest squashes in
        private const val Pressed = 0.9f
        // within about fifty degrees of straight up counts as on top
        private const val StickTo = 0.64f
        private const val MostBend = 0.3f
        private const val MeltAfter = 2.6f
        private const val MostBalls = 16
    }
}
