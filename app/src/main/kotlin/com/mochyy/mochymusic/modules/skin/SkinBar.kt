// a look module's own nav bar: its tabs, their pictures and words, what lights the picked one, its own shader and how it moves (docs/wiki, your own nav bar)

package com.mochyy.mochymusic.modules.skin

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.min

@Immutable
data class SkinBar(
    /** the tabs in order; empty keeps mochy's own four */
    val tabs: List<SkinBarTab>,
    val height: Dp,
    /** room between the bar and the screen's sides */
    val side: Dp,
    /** null keeps the bar a stadium */
    val corner: Dp?,
    /** mochy's frost, or the look's own glass, behind everything else */
    val glass: Boolean,
    /** colours over the glass, or instead of it */
    val fill: List<SkinColor>,
    val gradient: GradientKind,
    /** the module's own agsl drawn over the glass and the fill, under the tabs */
    val shader: SkinShaderSource?,
    val labels: BarLabels,
    val iconSize: Dp,
    /** the tabs' pictures and words while unlit, and while lit */
    val color: SkinColor?,
    val active: SkinColor?,
    val indicator: BarIndicator,
    /** a sideways drag along the bar picks the tab it's let go on */
    val drag: Boolean,
    /** keyframes a tab plays when it's pressed, when it lights up, and on a loop while it's lit */
    val press: SkinTimeline?,
    val select: SkinTimeline?,
    val idle: SkinTimeline?,
    val outline: Boolean,
    val shadow: Boolean,
    val size: SkinSize,
    /** optional scroll-reactive collapse & detached standalone pill configuration */
    val collapse: BarCollapseConfig? = null,
    /** when true, lets a glass shader's lifted selection lens bulge outside the bar's pill clip */
    val pillOverflow: Boolean = false,
    /** the page darkens towards the bottom of the screen behind the bar */
    val shade: Boolean = true,
    /** room between the bar's round ends and its first and last tab, null for mochy's own */
    val ends: Dp? = null,
    /** how much bigger the whole bar gets while a finger is on it, 0.04 is 4 percent; null keeps mochy's little press */
    val swell: Float? = null,
    /** when true, omits forcing a dedicated Settings tab in the bar (Settings stays reachable via header profile & Home long-press) */
    val settingsInHeader: Boolean = false,
    /** gone from the screen, with only [handle] left to reach the tabs by */
    val hidden: Boolean = false,
    val handle: BarHandle = BarHandle(),
    /** the room kept along the bottom of the screen for it, null for mochy's own */
    val room: Dp? = null,
    /** its own width, or as wide as its tabs at [tabWidth] each, instead of the screen's less its sides */
    val width: Dp? = null,
    val tabWidth: Dp? = null,
    val align: SkinAlign = SkinAlign.Center,
    /** stuck to the bottom of the screen and running under the gesture bar instead of floating over it */
    val edge: Boolean = false,
    /** tabs may stick out of the bar's shape */
    val overflow: Boolean = false,
    val image: BarImage? = null,
    val border: Dp = 0.dp,
    val borderColor: SkinColor? = null,
    val labelSize: Float = 10f,
    val labelWeight: FontWeight = FontWeight.SemiBold,
    /** how the whole bar moves, and how each of its tabs does */
    val motion: BarMotion? = null,
    val tabMotion: BarMotion? = null,
    val idleAfterMs: Int = 3000,
    /** the module's own blocks in place of the tabs, laid out in a row like its mini player's */
    val layout: SkinPlayer? = null,
    /** the widest the row grows on a big screen, kept in the middle with the same room at each side */
    val widest: Dp? = null,
    /** the words stand beside the pictures instead of under them */
    val labelsBeside: Boolean = false,
    /** a tab with a word shows just that, one without keeps its picture */
    val labelsOnly: Boolean = false,
    /** a column of places down the start side in this bar's stead, where the screen has the room for one */
    val sidebar: SkinSidebar? = null,
) {
    /** folding into orbs needs the plain floating bar across the screen */
    val folds: Boolean get() = collapse != null && !hidden && !edge && width == null && tabWidth == null && layout == null

    /** the gap at each side of the row in [room], its own or whatever keeps it to its widest */
    fun sideIn(room: Dp): Dp = widest?.let { ((room - it) / 2).coerceAtLeast(side) } ?: side

    /** how tall it's drawn at [factor]: a bar that names its own room may fill it, the rest fit the room mochy keeps */
    fun drawnHeight(factor: Float): Dp = min(height * factor, room ?: 64.dp)

    /** how far down its room it starts */
    fun topGap(factor: Float): Dp = if (edge) 0.dp else room?.let { ((it - drawnHeight(factor)) / 2).coerceAtLeast(0.dp) } ?: 8.dp
}

/** the bar's tabs, and more places under them, in a column at the start of a big screen */
@Immutable
data class SkinSidebar(
    val width: Dp,
    /** the least window width it shows on, anything narrower keeps the bar */
    val from: Dp,
    val sections: List<SideSection>,
    val fill: List<SkinColor>,
    val gradient: GradientKind,
    /** the words, the pictures, the headings, and the ground behind the place that's open */
    val color: SkinColor?,
    val iconColor: SkinColor?,
    val quiet: SkinColor?,
    val marker: SkinColor?,
    val rowHeight: Dp,
    val corner: Dp?,
    val iconSize: Dp,
    val labelSize: Float,
    /** the picture on the button that folds it away, null for mochy's own */
    val icon: String? = null,
    /** the bar at the top of the screen it folds up into, null for a column that's always out */
    val folded: SkinBar? = null,
)

/** a few places under a heading that folds them away; [playlists] lists the ones someone has after them */
@Immutable
data class SideSection(val title: String?, val items: List<SkinBarTab>, val playlists: Boolean)

/** scroll-reactive compact bottom bar behavior: folds tabs into an active-tab circle + inline mini player + optional detached tab pill */
@Immutable
data class BarCollapseConfig(
    val onScroll: Boolean = true,
    val condition: SkinCondition? = null,
    val thresholdDp: Dp = 50.dp,
    /** optional tab target separated into its own circular glass button (e.g. search) */
    val standalone: BarTarget? = null,
    /** when true, the standalone tab merges into the main pill while expanded and splits out when collapsed */
    val mergeWhenExpanded: Boolean = true,
    /** when true, folds a compact inline mini-player into the center of the collapsed row */
    val mergeMini: Boolean = true,
    val collapsedHeight: Dp = 48.dp,
    val gap: Dp = 12.dp,
    /** the fold's own spring: lower is slower and softer */
    val stiffness: Float = 210f,
    /** under 1 it swings a little past the end and settles back */
    val damping: Float = 0.8f,
    /** how far the mini player trails behind the bar, 0 together to 1 well after */
    val follow: Float = 0.35f,
    /** how much the pieces stretch along the way while they're moving fast */
    val gel: Float = 0.5f,
)

/** one tab: one of mochy's pages or one of the module's own, its pictures (unlit and lit) and its words */
@Immutable
data class SkinBarTab(
    val target: BarTarget,
    val icon: String?,
    val iconOn: String?,
    val label: String?,
    /** this tab's own picture size, colours and ground, where it differs from the rest */
    val size: Dp? = null,
    val color: SkinColor? = null,
    val active: SkinColor? = null,
    val fill: SkinColor? = null,
    val corner: Dp? = null,
    /** how far it stands above the others */
    val raise: Dp = 0.dp,
    /** in place of the bar's tabMotion */
    val motion: BarMotion? = null,
)

@Immutable
sealed interface BarTarget {
    /** home, search, library or settings */
    data class Tab(val route: String) : BarTarget
    data class Page(val id: String) : BarTarget
    /** an allowlisted safe Mochy route (e.g. history, stats, mochy_settings, audio_lab, auto_playlist/liked) */
    data class Route(val route: String) : BarTarget
    /** does something to the music instead of opening a page */
    data class Action(val kind: ButtonKind) : BarTarget
    /** brings the column of places back out of the bar it folded up into, or folds it away */
    data object Sidebar : BarTarget
}

enum class BarLabels { Never, Selected, Always }

/** what marks the lit tab: mochy's pill, a dot or a line under it, a soft glow, or nothing when the shader draws it; a pill with a [stroke] is drawn as its outline */
@Immutable
data class BarIndicator(val kind: IndicatorKind, val color: SkinColor?, val corner: Dp?, val stroke: Dp? = null)

enum class IndicatorKind { Pill, Dot, Line, Glow, None }
