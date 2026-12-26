// how a module's nav bar moves: what sets an animation off, what carries it along, and the poses it holds while the page, the music or the listener is doing something (docs/notes/bar-motion.md)

package com.mochyy.mochymusic.modules.skin

import androidx.compose.runtime.Immutable

/** what carries an animation along besides time and the music: how far down the page is, how far it went since it last turned back, how fast it's going, how far the bar has folded */
enum class BarDrive { Scroll, Pull, Speed, Fold }

/** the moments that can set a one-shot animation off */
enum class BarEvent { Tab, Tap, Down, Up, Top, End, Idle, Wake, Fold, Unfold, Song, Play, Pause, Show }

/** what a pose can wait for; the ones with a value are written "@past=200", "@tab=home", "@page=album" */
enum class BarFlag(val key: String) {
    Top("@top"), End("@end"), Down("@down"), Up("@up"), Moving("@moving"), Past("@past"), Idle("@idle"), Folded("@folded"),
    Playing("@playing"), Paused("@paused"), Song("@song"), Tab("@tab"), Page("@page"), Selected("@selected");

    companion object {
        fun of(key: String): BarFlag? = entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
    }
}

@Immutable
data class BarCondition(val flag: BarFlag, val value: String?, val negate: Boolean)

/** keyframes that keep running: on [timeline]'s own clock, or along a [drive] that gets to the end after [over] dp (dp a second for the speed) */
@Immutable
data class BarMove(val timeline: SkinTimeline, val drive: BarDrive?, val over: Float, val condition: BarCondition?)

@Immutable
data class BarTrigger(val event: BarEvent, val timeline: SkinTimeline)

/** a pose held while its condition does, eased in and out over the motion's transition */
@Immutable
data class BarPose(val condition: BarCondition, val values: Map<PoseProp, Float>)

/** everything one part of the bar does: the whole bar, every tab, or a single tab */
@Immutable
data class BarMotion(
    val moves: List<BarMove>,
    val triggers: List<BarTrigger>,
    val poses: List<BarPose>,
    val transition: SkinTransition,
    /** the point it scales and turns round, 0..1 across and down */
    val originX: Float,
    val originY: Float,
    /** each tab starts this much after the one before it */
    val staggerMs: Int,
    /** how much of the bar's own up and down the mini player goes along with, 0..1 */
    val carryMini: Float,
) {
    val conditions: List<BarCondition> get() = moves.mapNotNull { it.condition } + poses.map { it.condition }
}

/** the little line left at the bottom when a look takes the bar away: a tap or a swipe up on it brings the tabs */
@Immutable
data class BarHandle(val width: Float = 112f, val height: Float = 5f, val color: SkinColor? = null)

enum class BarImageFit { Cover, Stretch, Tile }

/** a picture laid over the bar's glass and colours */
@Immutable
data class BarImage(val path: String, val fit: BarImageFit, val opacity: Float)
