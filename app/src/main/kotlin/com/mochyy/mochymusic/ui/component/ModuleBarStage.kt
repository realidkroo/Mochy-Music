// runs a module bar's motion: what the page, the music and the listener are doing, and the loops, one-shots and held poses that follow, added up while drawing

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.modules.skin.BarCondition
import com.mochyy.mochymusic.modules.skin.BarDrive
import com.mochyy.mochymusic.modules.skin.BarEvent
import com.mochyy.mochymusic.modules.skin.BarFlag
import com.mochyy.mochymusic.modules.skin.BarMotion
import com.mochyy.mochymusic.modules.skin.BarMove
import com.mochyy.mochymusic.modules.skin.BarTrigger
import com.mochyy.mochymusic.modules.skin.SkinBar
import com.mochyy.mochymusic.modules.skin.SkinClock
import com.mochyy.mochymusic.modules.skin.SkinRepeat
import com.mochyy.mochymusic.modules.skin.SkinTransition
import com.mochyy.mochymusic.ui.player.styles.PoseSum
import com.mochyy.mochymusic.ui.player.styles.SkinPulse
import com.mochyy.mochymusic.ui.player.styles.addTo
import com.mochyy.mochymusic.ui.player.styles.blockBlur
import com.mochyy.mochymusic.ui.player.styles.rememberSkinPulse
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableIntStateOf
import kotlin.math.abs

/** what every moving part of the bar can look at */
@Stable
internal class BarStage(val scroll: BarScrollState, val fold: () -> Float, val pulse: SkinPulse, private val density: Float) {
    var playing by mutableStateOf(false)
    var hasSong by mutableStateOf(false)
    var idle by mutableStateOf(false)
    /** the lit tab's name and the page on screen, as a module writes them after @tab= and @page= */
    var tab by mutableStateOf("")
    var page by mutableStateOf("")
    val events = MutableSharedFlow<BarEvent>(extraBufferCapacity = 16)

    /** every part moving right now, asked whether it's still in sight */
    val movers = mutableListOf<BarMover>()

    /** 1 while a bar that slipped away has been called back, which rests all of its motion for a while */
    val recalled = Animatable(0f)
    var calls by mutableIntStateOf(0)
        private set

    // whatever a look hides its bar for, a tap where it was has to bring it back, or a song playing could lock someone out of the settings
    fun recall() {
        if (recalled.value > 0f || movers.any { it.away() }) calls++
    }

    fun holds(condition: BarCondition, lit: Boolean): Boolean = condition.negate != when (condition.flag) {
        BarFlag.Top -> scroll.atTop
        BarFlag.End -> scroll.atEnd
        BarFlag.Down -> scroll.heading > 0 && !scroll.atTop
        BarFlag.Up -> scroll.heading < 0
        BarFlag.Moving -> scroll.moving
        BarFlag.Past -> scroll.offset > (condition.value?.toFloatOrNull() ?: 0f) * density
        BarFlag.Idle -> idle
        BarFlag.Folded -> fold() > 0.5f
        BarFlag.Playing -> playing
        BarFlag.Paused -> hasSong && !playing
        BarFlag.Song -> hasSong
        BarFlag.Tab -> condition.value.orEmpty().split('|').any { it.trim().equals(tab, ignoreCase = true) }
        BarFlag.Page -> condition.value.orEmpty().split('|').any { it.isNotBlank() && page.startsWith(it.trim(), ignoreCase = true) }
        BarFlag.Selected -> lit
    }

    /** 0 to 1 along [drive], there after [over] dp */
    fun along(drive: BarDrive, over: Float): Float = when (drive) {
        BarDrive.Scroll -> scroll.offset / (over * density)
        BarDrive.Pull -> scroll.pull / (over * density)
        BarDrive.Speed -> scroll.speed / (over * density)
        BarDrive.Fold -> fold()
    }.coerceIn(0f, 1f)

    fun send(event: BarEvent) {
        events.tryEmit(event)
    }
}

@Composable
internal fun rememberBarStage(bar: SkinBar, scroll: BarScrollState?, fold: () -> Float, tab: String, page: String, obscured: () -> Boolean, watchesPage: Boolean): BarStage {
    val motions = remember(bar) { listOfNotNull(bar.motion, bar.tabMotion) + bar.tabs.mapNotNull { it.motion } }
    val needs = remember(motions, watchesPage) { BarNeeds(motions, watchesPage) }
    val pulse = rememberSkinPulse(needs.music, preview = false, visible = { !obscured() })
    val density = LocalDensity.current.density
    val page0 = scroll ?: remember { BarScrollState() }
    val stage = remember(page0, fold, pulse, density) { BarStage(page0, fold, pulse, density) }
    SideEffect {
        stage.tab = tab
        stage.page = page
    }
    DisposableEffect(page0, needs) {
        page0.watched = needs.page || needs.idle
        onDispose { page0.watched = false }
    }
    DisposableEffect(page0, stage) {
        page0.recall = stage::recall
        onDispose { page0.recall = null }
    }
    LaunchedEffect(stage) {
        snapshotFlow { stage.calls }.drop(1).collectLatest {
            stage.recalled.animateTo(1f, tween(RecallMs))
            delay(RecallHoldMs)
            stage.recalled.animateTo(0f, tween(RecallMs))
        }
    }
    if (needs.speed) LaunchedEffect(page0) { page0.followSpeed() }
    if (needs.idle) {
        LaunchedEffect(stage, bar.idleAfterMs) {
            snapshotFlow { page0.touches }.collectLatest {
                if (stage.idle) {
                    stage.idle = false
                    stage.send(BarEvent.Wake)
                }
                delay(bar.idleAfterMs.toLong())
                stage.idle = true
                stage.send(BarEvent.Idle)
            }
        }
    }
    if (needs.events) {
        LaunchedEffect(stage) {
            fun edge(event: BarEvent, now: () -> Boolean) = launch { snapshotFlow(now).distinctUntilChanged().drop(1).collect { if (it) stage.send(event) } }
            edge(BarEvent.Down) { page0.heading > 0 }
            edge(BarEvent.Up) { page0.heading < 0 }
            edge(BarEvent.Top) { page0.atTop }
            edge(BarEvent.End) { page0.atEnd }
            edge(BarEvent.Fold) { fold() > 0.5f }
            edge(BarEvent.Unfold) { fold() < 0.5f }
        }
    }
    val connection = LocalPlayerConnection.current
    if (needs.player) {
        LaunchedEffect(connection, stage) {
            connection ?: return@LaunchedEffect
            launch {
                connection.isPlaying.collect { now ->
                    val before = stage.playing
                    stage.playing = now
                    if (before != now) stage.send(if (now) BarEvent.Play else BarEvent.Pause)
                }
            }
            launch {
                var first = true
                connection.mediaMetadata.map { it?.id }.distinctUntilChanged().collect { id ->
                    stage.hasSong = id != null
                    if (!first && id != null) stage.send(BarEvent.Song)
                    first = false
                }
            }
        }
    }
    return stage
}

// which of the stage's jobs this bar has any use for
private class BarNeeds(motions: List<BarMotion>, watchesPage: Boolean) {
    private val flags = motions.flatMap { it.conditions }.map { it.flag }.toSet()
    private val drives = motions.flatMap { it.moves }.mapNotNull { it.drive }.toSet()
    private val heard = motions.flatMap { it.triggers }.map { it.event }.toSet()
    val idle = BarFlag.Idle in flags || BarEvent.Idle in heard || BarEvent.Wake in heard
    val speed = watchesPage || BarDrive.Speed in drives || BarFlag.Moving in flags
    val events = heard.any { it in ScrollEvents }
    val page = speed || events || drives.any { it != BarDrive.Fold } || flags.any { it in PageFlags }
    val player = heard.any { it in PlayerEvents } || flags.any { it in PlayerFlags }
    val music = motions.flatMap { it.moves }.any { it.drive == null && it.timeline.clock in MusicClocks }
}

private val ScrollEvents = setOf(BarEvent.Down, BarEvent.Up, BarEvent.Top, BarEvent.End, BarEvent.Fold, BarEvent.Unfold)
private val PlayerEvents = setOf(BarEvent.Song, BarEvent.Play, BarEvent.Pause)
private val PageFlags = setOf(BarFlag.Top, BarFlag.End, BarFlag.Down, BarFlag.Up, BarFlag.Past)
private val PlayerFlags = setOf(BarFlag.Playing, BarFlag.Paused, BarFlag.Song)
private val MusicClocks = setOf(SkinClock.Level, SkinClock.Bass, SkinClock.Mid, SkinClock.Treble)

// one of the bar's one-shots and how far into it it is
@Stable
private class BarRun(val trigger: BarTrigger) {
    val elapsed = Animatable(0f)
    val totalMs = trigger.timeline.run { delayMs + durationMs * (if (repeat == SkinRepeat.PingPong) 2f else 1f) }

    suspend fun play() {
        elapsed.snapTo(0f)
        elapsed.animateTo(totalMs, tween(totalMs.toInt().coerceAtLeast(1), easing = LinearEasing))
    }
}

/** one part's motion, ready to be added up in its layer */
@Stable
internal class BarMover(
    val motion: BarMotion,
    private val stage: BarStage,
    private val moveWeights: List<Animatable<Float, AnimationVector1D>>,
    private val poseWeights: List<Animatable<Float, AnimationVector1D>>,
    private val time: () -> Float,
    private val lateMs: Int,
) {
    private val runs = motion.triggers.map(::BarRun)
    private val pose = PoseSum()

    suspend fun play(event: BarEvent) = coroutineScope {
        runs.forEach { run -> if (run.trigger.event == event) launch { delay(lateMs.toLong()); run.play() } }
    }

    private fun work(): PoseSum {
        pose.reset()
        motion.moves.forEachIndexed { i, move ->
            val weight = moveWeights[i].value
            if (weight > 0.001f) move.timeline.frames.addTo(pose, at(move), move.timeline.easing, weight)
        }
        motion.poses.forEachIndexed { i, held ->
            val weight = poseWeights[i].value
            if (weight != 0f) held.values.forEach { (prop, value) -> pose.add(prop, value, weight) }
        }
        for (run in runs) {
            val elapsed = run.elapsed.value
            if (elapsed > 0f && elapsed < run.totalMs) run.trigger.timeline.let { it.frames.addTo(pose, it.position(elapsed), it.easing) }
        }
        pose.easeToRest(stage.recalled.value)
        return pose
    }

    /** out of sight, faded, shrunk or slid off its place */
    fun away(): Boolean = work().run { alpha < 0.05f || abs(y) > SlidOffDp || abs(x) > SlidAsideDp || abs(scaleX) < 0.1f || abs(scaleY) < 0.1f }

    private fun at(move: BarMove): Float = move.drive?.let { stage.along(it, move.over) } ?: when (move.timeline.clock) {
        SkinClock.Level -> stage.pulse.level
        SkinClock.Bass -> stage.pulse.bass
        SkinClock.Mid -> stage.pulse.mid
        SkinClock.Treble -> stage.pulse.treble
        else -> move.timeline.position(time() * 1000f - lateMs)
    }

    /** how far down it stands now, in dp */
    fun down(): Float = work().y

    /** nothing of it can be seen, so nothing of it should be tapped either */
    fun gone(): Boolean = work().alpha < 0.05f

    fun applyTo(scope: GraphicsLayerScope) = with(scope) {
        val now = work()
        translationX = now.x.dp.toPx()
        translationY = now.y.dp.toPx()
        scaleX = now.scaleX
        scaleY = now.scaleY
        rotationZ = now.rotate
        rotationX = now.rotateX
        rotationY = now.rotateY
        if (now.rotateX != 0f || now.rotateY != 0f) cameraDistance = 14f * density
        alpha = now.alpha.coerceIn(0f, 1f)
        transformOrigin = TransformOrigin(motion.originX, motion.originY)
        renderEffect = if (alpha > 0.01f) blockBlur(now.blur.dp.toPx()) else null
    }
}

/** [own] is false for a tab, which plays "tab" and "tap" when it's the one lit or pressed, not whenever any of them is */
@Composable
internal fun rememberBarMover(motion: BarMotion?, stage: BarStage, obscured: () -> Boolean, lit: Boolean = false, own: Boolean = true, place: Int = 0): BarMover? {
    motion ?: return null
    val litNow by rememberUpdatedState(lit)
    val covered by rememberUpdatedState(obscured)
    val lateMs = motion.staggerMs * place
    val time = remember { mutableFloatStateOf(0f) }
    val moveWeights = remember(motion, stage) { motion.moves.map { Animatable(if (it.condition?.let { c -> stage.holds(c, lit) } != false) 1f else 0f) } }
    val poseWeights = remember(motion, stage) { motion.poses.map { Animatable(if (stage.holds(it.condition, lit)) 1f else 0f) } }
    val mover = remember(motion, stage, lateMs) { BarMover(motion, stage, moveWeights, poseWeights, { time.floatValue }, lateMs) }
    DisposableEffect(mover) {
        stage.movers += mover
        onDispose { stage.movers -= mover }
    }
    LaunchedEffect(mover) {
        launch { mover.play(BarEvent.Show) }
        launch { stage.events.collect { event -> if (own || (event != BarEvent.Tab && event != BarEvent.Tap)) launch { mover.play(event) } } }
        motion.moves.forEachIndexed { i, move ->
            val condition = move.condition ?: return@forEachIndexed
            launch { follow(moveWeights[i], motion.transition, 0) { stage.holds(condition, litNow) } }
        }
        motion.poses.forEachIndexed { i, held -> launch { follow(poseWeights[i], motion.transition, lateMs) { stage.holds(held.condition, litNow) } } }
    }
    val timed = remember(motion) { motion.moves.indices.filter { motion.moves[it].drive == null && motion.moves[it].timeline.clock == SkinClock.Time } }
    if (timed.isNotEmpty()) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(mover, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                // nothing to redraw while the player covers the bar or none of its loops are on
                snapshotFlow { !covered() && timed.any { moveWeights[it].value > 0f } }.distinctUntilChanged().collectLatest { going ->
                    if (!going) return@collectLatest
                    var last = 0L
                    while (true) withFrameNanos { now ->
                        if (last != 0L) time.floatValue += (now - last) / 1e9f
                        last = now
                    }
                }
            }
        }
    }
    return mover
}

// back toward the pose that changes nothing, all the way at 1
private fun PoseSum.easeToRest(by: Float) {
    if (by <= 0f) return
    val left = 1f - by.coerceAtMost(1f)
    x *= left
    y *= left
    rotate *= left
    rotateX *= left
    rotateY *= left
    blur *= left
    scaleX = 1f + (scaleX - 1f) * left
    scaleY = 1f + (scaleY - 1f) * left
    alpha = 1f + (alpha - 1f) * left
}

private suspend fun follow(weight: Animatable<Float, AnimationVector1D>, transition: SkinTransition, lateMs: Int, holds: () -> Boolean) {
    snapshotFlow(holds).distinctUntilChanged().collectLatest { on ->
        val target = if (on) 1f else 0f
        if (weight.value == target) return@collectLatest
        delay(lateMs.toLong())
        when {
            transition.durationMs == 0 -> weight.snapTo(target)
            transition.spring -> weight.animateTo(target, spring(dampingRatio = 0.72f, stiffness = 320f))
            else -> weight.animateTo(target, tween(transition.durationMs, easing = transition.easing))
        }
    }
}

/** the part moves in a layer of its own, and stops taking taps once it has faded away */
internal fun Modifier.barMotion(mover: BarMover?, guardsTaps: Boolean = false): Modifier {
    mover ?: return this
    val moved = graphicsLayer { mover.applyTo(this) }
    if (!guardsTaps) return moved
    return moved.pointerInput(mover) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (mover.gone()) event.changes.forEach { it.consume() }
            }
        }
    }
}

private const val RecallMs = 260
private const val RecallHoldMs = 5000L
private const val SlidOffDp = 48f
private const val SlidAsideDp = 200f
