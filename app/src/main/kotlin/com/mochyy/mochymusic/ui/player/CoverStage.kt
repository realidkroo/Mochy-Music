// whether the full cover is a square card or fills the screen's top right now, a song whose cover moves zooms out to full once its clip is up and one without stays a square, and a swipe between the two slides from one shape into the other

package com.mochyy.mochymusic.ui.player

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.floor

// one unhurried zoom with no bounce, a cover bigger than the screen has nowhere to overshoot to
private const val ZoomStiffness = 95f

// a clip that was found but still isn't up after this long isn't coming, the cover goes back to a square
private const val ClipPatienceMs = 6_000L

// the layers only the full cover has are drawn this faintly first, so building them isn't part of the zoom
private const val Preparing = 0.0001f
private const val PrepareFrames = 2

// below this the cover is still clearly a card, its melt and frost only come in as it reaches the edges
private const val EdgeFrom = 0.4f

private const val KnownSongs = 200

@Stable
class CoverStage internal constructor(startFull: Boolean) {
    /** how full the playing song's cover is: 0 a square card, 1 edge to edge */
    private var own by mutableFloatStateOf(if (startFull) 1f else 0f)
    private var speed = 0f
    private var song by mutableStateOf<String?>(null)
    private var alwaysFull by mutableStateOf(startFull)
    private var preparing by mutableStateOf(false)

    // the song just left and how full its cover was, for as long as it's still sliding away
    private var left by mutableStateOf<Pair<String, Float>?>(null)

    // songs already asked about: true has an animated cover, false has none
    private val moving = mutableStateMapOf<String, Boolean>()

    internal fun moves(mediaId: String): Boolean = moving[mediaId] == true

    internal fun isKnown(mediaId: String): Boolean = mediaId in moving

    internal fun found(mediaId: String, moves: Boolean) {
        if (moving[mediaId] == moves) return
        if (moving.size >= KnownSongs) moving.clear()
        moving[mediaId] = moves
    }

    // a neighbour with an animated cover keeps the shape there is, so two of them in a row never shrink in between
    private fun of(mediaId: String): Float = when {
        mediaId == song -> own
        mediaId == left?.first -> left?.second ?: 0f
        alwaysFull || moves(mediaId) -> own
        else -> 0f
    }

    /** how full the cover is with the row where it is now; read while placing or drawing only */
    fun fullness(row: SongCarousel?): Float {
        // full for every song, so there's no row to look at
        if (alwaysFull && own >= 1f && left == null) return 1f
        val slots = row?.slots
        if (slots.isNullOrEmpty()) return own
        val lower = floor(row.position).toInt()
        val along = row.position - lower
        var here = Float.NaN
        var next = Float.NaN
        for (i in slots.indices) {
            val slot = slots[i]
            if (slot.step == lower) here = of(slot.mediaId) else if (slot.step == lower + 1) next = of(slot.mediaId)
        }
        return when {
            here.isNaN() && next.isNaN() -> own
            next.isNaN() || along < 0.0005f && !here.isNaN() -> here
            here.isNaN() -> next
            else -> here + (next - here) * along
        }
    }

    /** the share of the full cover's melt, frost and mirror that shows at [fullness] */
    fun edges(fullness: Float): Float {
        val t = ((fullness - EdgeFrom) / (1f - EdgeFrom)).coerceIn(0f, 1f)
        return if (t <= 0f && preparing) Preparing else t * t * (3f - 2f * t)
    }

    /** the same for the soft bottom, its frost and its mirror: they're there well before the rest, or the card's bottom edge still showed halfway */
    fun foot(fullness: Float): Float = (edges(fullness) * 2f).coerceAtMost(1f)

    /** another song plays: its cover starts in the shape the row already shows it in */
    internal fun play(mediaId: String, full: Boolean) {
        alwaysFull = full
        if (song == mediaId) return
        val start = of(mediaId)
        left = song?.let { it to own }
        song = mediaId
        own = start
        speed = 0f
    }

    /** the song before the last change, while its card may still be on its way out */
    internal val leaving: String? get() = left?.first

    internal fun leftIsGone() {
        left = null
    }

    /** nobody draws the full cover any more, so the next time it's back in the shape it starts from */
    internal fun rest() {
        left = null
        song = null
        own = if (alwaysFull) 1f else 0f
        speed = 0f
    }

    internal suspend fun zoomTo(target: Float) {
        if (own == target) return
        try {
            if (target > own) {
                preparing = true
                repeat(PrepareFrames) { withFrameNanos { } }
            }
            animate(own, target, speed, spring(dampingRatio = 1f, stiffness = ZoomStiffness, visibilityThreshold = 0.0005f)) { value, velocity ->
                own = value.coerceIn(0f, 1f)
                speed = velocity
            }
            own = target
            speed = 0f
        } finally {
            preparing = false
        }
    }
}

// keeps the stage in step with the playing song: full while its clip or video is up, a square otherwise
@Composable
internal fun CoverStageDriver(
    stage: CoverStage,
    carousel: SongCarousel?,
    mediaId: String,
    alwaysFull: Boolean,
    // its clip or video has faded in over the still picture
    live: Boolean,
    // the song has a clip or video on its way
    expected: Boolean,
    open: () -> Boolean,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOpen by rememberUpdatedState(open)
    val awaited = expected || stage.moves(mediaId)
    LaunchedEffect(stage, mediaId, alwaysFull, live, awaited) {
        stage.play(mediaId, alwaysFull)
        when {
            alwaysFull -> stage.zoomTo(1f)
            live -> {
                stage.found(mediaId, true)
                stage.zoomTo(1f)
            }
            !awaited -> stage.zoomTo(0f)
            // only waited for while the player is open and on screen, a clip isn't loaded any other time
            else -> lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                snapshotFlow { currentOpen() }.collectLatest { isOpen ->
                    if (!isOpen) return@collectLatest
                    delay(ClipPatienceMs)
                    stage.zoomTo(0f)
                }
            }
        }
    }
    // the song before keeps its shape until its card is out of sight
    LaunchedEffect(stage, carousel, mediaId) {
        snapshotFlow { stage.leaving?.let { gone -> abs(carousel?.offsetOfSong(gone) ?: 1f) >= 1f } ?: false }.first { it }
        stage.leftIsGone()
    }
    // a neighbour whose animated cover was already found arrives full
    LaunchedEffect(stage, carousel) {
        if (carousel == null) return@LaunchedEffect
        snapshotFlow { carousel.slots.map { it.mediaId } }.collect { ids ->
            for (id in ids) if (CanvasArtworkPlaybackCache.get(id)?.preferredAnimationUrl != null && !stage.isKnown(id)) stage.found(id, true)
        }
    }
    DisposableEffect(stage) { onDispose { stage.rest() } }
}
