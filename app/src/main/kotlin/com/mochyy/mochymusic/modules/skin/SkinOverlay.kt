// what a look lets move over the app: rain, snow, leaves or its own pictures, and if it wants them, piles that gather and a stack made by hand (docs/notes/overlays.md)

package com.mochyy.mochymusic.modules.skin

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class SkinOverlay(
    /** the pictures, picked at random; none draws the kind's own [shape] */
    val art: List<String>,
    val shape: OverlayShape,
    val colors: List<Color>,
    val motion: OverlayMotion,
    /** how much of it there is, 0 to 1, or the setting that says so */
    val amount: Float,
    val amountKey: String?,
    /** how many pieces all of it is */
    val count: Int,
    /** bursts into drops where it lands instead of falling past */
    val splash: Boolean,
    /** gathers where it lands, null leaves nothing behind */
    val pile: OverlayPile?,
    /** what can be built out of a pile, null leaves the piles alone */
    val stack: SkinStack?,
    /** whether it goes on in front of the open player */
    val overPlayer: SkinCondition?,
    /** the setting that picks the kind, with every kind it can pick already read */
    val kindKey: String? = null,
    val byKind: Map<String, SkinOverlay> = emptyMap(),
) {
    /** covers and bars matter to it, everything else just goes past them */
    val lands: Boolean get() = splash || pile != null

    /** the drops of a splash and the dust that flies when a pile gets hit */
    val dust: Color get() = pile?.top ?: colors.firstOrNull() ?: Color.White

    /** the one the person picked, null when they picked off */
    fun chosen(values: Map<String, String>): SkinOverlay? {
        val picked = kindKey?.let { values[it]?.trim()?.lowercase() } ?: return this
        return if (picked == "off") null else byKind[picked] ?: this
    }
}

/** how the pieces move, in dp and seconds, for the ones right in front; far ones are smaller and slower */
@Immutable
data class OverlayMotion(
    val size: Float,
    val speed: Float,
    val way: OverlayWay = OverlayWay.Down,
    /** side to side, each piece on its own */
    val sway: Float = 0f,
    /** all of them the same way, in gusts; minus is to the left */
    val wind: Float = 0f,
    /** degrees a second */
    val spin: Float = 0f,
    /** how often a second it turns over, like paper in the air */
    val flutter: Float = 0f,
    /** 0 to 1, how far it goes out and comes back */
    val twinkle: Float = 0f,
    /** points where it's going instead of turning */
    val aims: Boolean = false,
    /** how see-through the furthest ones are */
    val faintest: Float = 0.34f,
    /** how big the furthest ones still are, 1 is as big as the near ones */
    val smallest: Float = 0.5f,
)

enum class OverlayWay { Down, Up, Around }

/** what a piece looks like when a module brings no pictures */
enum class OverlayShape { Dot, Streak, Leaf, Petal, Paper, Bubble, Glow }

/** the top and the underside of what gathers on covers and bars */
@Immutable
data class OverlayPile(val top: Color, val under: Color)

/** a stack of balls and what it wears */
@Immutable
data class SkinStack(
    val ball: String?,
    /** how many balls stand before it comes down */
    val tallest: Int,
    val parts: List<StackPart>,
    val condition: SkinCondition?,
)

enum class StackSpot { Top, Second, Bottom }

/** a picture worn by one of the balls, sizes and offsets counted in that ball's radius from its middle */
@Immutable
data class StackPart(
    val art: String,
    val on: StackSpot,
    val width: Float,
    val x: Float,
    val y: Float,
    /** shows once this many balls stand */
    val from: Int,
    val behind: Boolean,
)
