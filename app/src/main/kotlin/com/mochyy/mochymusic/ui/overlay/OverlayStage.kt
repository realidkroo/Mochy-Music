// everything about the overlay that's on right now: its pieces, the balls, the pile on the mini player and every cover that's collecting some (docs/notes/overlays.md)

package com.mochyy.mochymusic.ui.overlay

import android.graphics.Rect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mochyy.mochymusic.modules.skin.SkinOverlay
import kotlin.math.abs
import kotlin.random.Random

/** where the app finds the overlay that's on, null while no look brings one, so everything below costs nothing then */
internal object Overlay {
    var stage: OverlayStage? by mutableStateOf(null)
}

// the surface's thread moves things in step(), the main thread puts edges and fingers in; both go through [lock], covers belong to the main thread alone
internal class OverlayStage(
    val overlay: SkinOverlay,
    val art: OverlayArt,
    val density: Float,
    val amount: Float,
    /** a pile can be picked up and stacked */
    val hands: Boolean,
) {
    private val lock = Any()
    private val random = Random(System.nanoTime())

    val sky = OverlaySky(count = (overlay.count * (0.2f + 0.8f * amount)).toInt().coerceAtLeast(1), overlay.motion)
    val bodies = StackBodies(tallest = overlay.stack?.tallest ?: 7, seed = random.nextInt())

    /** what lies on the mini player, drawn with the balls so they sit in it; stays flat when nothing gathers */
    var pillPile: Pile? = null
        private set

    /** how long it has been gathering, 0 to 1: a cover that scrolls in now starts with about this much on it */
    var level = StartLevel
        private set

    /** how much of the pieces shows, eased towards what the app asks for */
    @Volatile var wantedAlpha = 0f
    var alpha = 0f
        private set

    /** a sheet or the launch is in front: the stack and the pile step back too, and hold still until it's gone */
    @Volatile var hidden = true
    var bodiesAlpha = 0f
        private set

    /** the pile fades in on a pill that just came back, instead of being there all at once */
    var pillAlpha = 0f
        private set

    /** the hat and the face pop on, each part's own clock */
    val partAges = FloatArray(art.parts.size)
    private var dressedFor = 0

    /** a ball stuck or the stack came down, called from the surface's thread */
    var onStuck: () -> Unit = {}
    var onFell: () -> Unit = {}

    /** what lands stays, instead of splashing off */
    val gathers = overlay.pile != null

    private val hits = ArrayList<Hit>()
    private var coverEdges: List<LandingEdge> = emptyList()
    private var edges: List<LandingEdge> = emptyList()

    private class Hit(val pile: Pile, val at: Float, val much: Float)

    init {
        sky.onLand = { edge, at, much ->
            val x = edge.left + at * edge.pile.width
            if (gathers) {
                if (edge.pile === pillPile) edge.pile.land(at, much * PerPiece) else hits += Hit(edge.pile, at, much)
                sky.puff(x, edge.top - edge.pile.heightAt(at), 0f, -14f, 1)
            } else {
                sky.splash(x, edge.top + edge.pile.edgeAt(at * edge.pile.width))
            }
        }
        bodies.onPowder = sky::puff
        bodies.onStuck = { onStuck() }
        bodies.onFell = { onFell() }
        bodies.onMelted = { at, size -> pillPile?.land(at, size * 0.25f) }
    }

    /** nothing on the surface moves, so its thread can stop until something does */
    val resting: Boolean
        get() = wantedAlpha <= 0f && alpha <= 0f && (hidden && bodiesAlpha <= 0f || !hidden && bodiesAlpha >= 1f && pillAlpha == pillWanted && bodies.settled && !sky.powderFlying)

    private val pillWanted: Float get() = if (bodies.shelves[0].solid) 1f else 0f

    fun <T> locked(block: OverlayStage.() -> T): T = synchronized(lock) { block() }

    // ---- the surface's thread -------------------------------------------------------------------

    fun step(seconds: Float, width: Float, height: Float) {
        sky.resize(width, height)
        bodies.floor = height
        bodies.wide = width
        alpha = eased(alpha, wantedAlpha, seconds)
        bodiesAlpha = eased(bodiesAlpha, if (hidden) 0f else 1f, seconds * 1.6f)
        pillAlpha = eased(pillAlpha, pillWanted, seconds)
        // nothing lands while it's hidden, or covers would fill up behind a sheet with nothing coming down on them
        sky.step(seconds, if (alpha > 0.5f) edges else emptyList())
        if (!hidden) bodies.step(seconds)
        val pile = pillPile
        if (pile != null && gathers && alpha > 0.5f && bodies.shelves[0].solid && random.nextFloat() < seconds * PillPiecesPerSecond * amount) {
            pile.land(random.nextFloat(), 0.8f)
        }
        val standing = bodies.standing
        if (standing != dressedFor) {
            // a new head means the hat and the face hop up to it
            dressedFor = standing
            partAges.fill(0f)
        }
        for (i in partAges.indices) partAges[i] += seconds
    }

    private fun eased(now: Float, to: Float, seconds: Float): Float {
        val next = now + (to - now) * (seconds * 5f).coerceAtMost(1f)
        return if (abs(to - next) < 0.01f) to else next
    }

    // ---- where the bars are, told by the main thread ----------------------------------------------

    /** the mini player's pill in dp, [solid] while it's there to stand on */
    fun placePill(left: Float, top: Float, right: Float, bottom: Float, solid: Boolean) = locked {
        val shelf = bodies.shelves[0]
        val was = shelf.solid
        shelf.left = left
        shelf.top = top
        shelf.right = right
        shelf.bottom = bottom
        shelf.radius = (bottom - top) / 2f
        shelf.solid = solid
        val width = right - left
        if (overlay.lands && width > MinEdge && abs((pillPile?.width ?: 0f) - width) > 1f) {
            pillPile = Pile(width, PillDepth, seed = 5, corner = shelf.radius).apply { if (gathers) settle(level * 0.8f) }
        }
        bodies.shelves[1].solid = solid && navThere
        if (was && !solid) shakeOffPill()
        gatherEdges()
    }

    private var navThere = false

    /** finds the tab bar where it's really drawn, a look can make it narrow, put it to one side or slide it away; true when it moved */
    fun followTabBar(screen: Rect): Boolean {
        val bar = caps.firstOrNull { it.isTabBar && it.locate(screen) }
        return locked {
            val shelf = bodies.shelves[1]
            val moved = navThere != (bar != null) || bar != null && (abs(shelf.left - bar.left / density) > 0.5f || abs(shelf.top - bar.top / density) > 0.5f || abs(shelf.right - bar.right / density) > 0.5f)
            navThere = bar != null
            if (bar != null) {
                shelf.left = bar.left / density
                shelf.top = bar.top / density
                shelf.right = bar.right / density
                shelf.bottom = bar.bottom / density
                shelf.radius = (shelf.bottom - shelf.top) / 2f
            }
            shelf.solid = navThere && bodies.shelves[0].solid
            moved
        }
    }

    // the player opened or the pill went away: whatever stood or lay on it flies off
    private fun shakeOffPill() {
        val shelf = bodies.shelves[0]
        bodies.burst(OpeningPush)
        val pile = pillPile ?: return
        for (i in pile.heights.indices step 2) {
            val deep = pile.heights[i]
            if (deep > 1f) sky.puff(shelf.left + i * pile.step, shelf.top - deep, 0f, -150f, 1 + (deep / 4f).toInt())
        }
        pile.shed(1f)
        pillAlpha = 0f
    }

    private fun gatherEdges() {
        val pile = pillPile
        val shelf = bodies.shelves[0]
        edges = if (pile != null && shelf.solid) coverEdges + LandingEdge(shelf.left, shelf.top, pile) else coverEdges
    }

    // ---- covers, main thread only -----------------------------------------------------------------

    private val caps = ArrayList<OverlayEdgeNode>()
    private var turn = 0

    fun add(cap: OverlayEdgeNode) {
        caps += cap
    }

    fun remove(cap: OverlayEdgeNode) {
        caps -= cap
    }

    /** a few times a second: lets what fell settle on the covers in view, a couple of them at a time so the app is hardly redrawn */
    fun settleCovers(seconds: Float, playerOpen: Boolean, screen: Rect) {
        level = (level + seconds / FullAfterSeconds * amount).coerceAtMost(1f)
        val landed = locked { ArrayList(hits).also { hits.clear() } }
        val shown = caps.filter { it.inPlayer == playerOpen && it.locate(screen) }
        val fed = HashSet<Pile>()
        landed.forEach { hit ->
            hit.pile.land(hit.at, hit.much * PerPiece)
            fed += hit.pile
        }
        val hungry = if (gathers) shown.filter { (it.pile?.fullness ?: 1f) < 0.94f } else emptyList()
        repeat(minOf(CoversPerTurn, hungry.size)) {
            val cap = hungry[turn++ % hungry.size]
            val pile = cap.pile ?: return@repeat
            repeat(3) { pile.land(random.nextFloat(), 0.45f * (0.5f + amount)) }
            fed += pile
        }
        shown.forEach { if (it.pile in fed) it.redraw() }
        val next = shown.mapNotNull { cap -> cap.pile?.let { LandingEdge(cap.left / density, cap.top / density, it) } }
        locked {
            coverEdges = next
            gatherEdges()
        }
    }

    /** the cover whose pile is under a finger, [x] and [y] in px */
    fun coverAt(x: Float, y: Float, screen: Rect): OverlayEdgeNode? = caps.lastOrNull { cap ->
        val pile = cap.pile
        !cap.inPlayer && pile != null && cap.locate(screen) && run {
            val along = (x - cap.left) / density
            if (along < 0f || along > pile.width) return@run false
            val deep = pile.heightAt(along / pile.width)
            val from = (y - cap.top) / density - pile.edgeAt(along)
            deep > 2f && from > -deep - GrabAbove && from < GrabBelow
        }
    }

    /** whether the pill's own pile is under the finger, in dp */
    fun onPillPile(x: Float, y: Float): Boolean {
        val shelf = bodies.shelves[0]
        val pile = pillPile ?: return false
        if (!shelf.solid || x < shelf.left || x > shelf.right) return false
        val deep = pile.heightAt((x - shelf.left) / pile.width)
        val from = y - shelf.top - pile.edgeAt(x - shelf.left)
        return deep > 1.5f && from > -deep - GrabAbove && from < GrabBelow * 0.6f
    }

    companion object {
        const val MinEdge = 60f
        const val PillDepth = 8f
        private const val StartLevel = 0.38f
        private const val FullAfterSeconds = 110f
        private const val PerPiece = 0.13f
        private const val PillPiecesPerSecond = 3.2f
        private const val CoversPerTurn = 3
        private const val OpeningPush = 620f
        private const val GrabAbove = 5f
        private const val GrabBelow = 7f
    }
}
