// PlayerCoverLayout.kt

package com.mochyy.mochymusic.ui.player.customize

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.constants.PlayerCoverStyle
import com.mochyy.mochymusic.constants.PlayerHorizontalPadding

const val CoverRegionFraction = 0.63f

// how small and how big the cover's region can get when the controls under it are moved, held and dragged in the player editor or pushed up by a taller card
const val MinCoverRegionFraction = 0.42f
const val MaxCoverRegionFraction = 0.74f

private const val StageInsetDp = 24f

/** a boxed cover zoomed in still keeps this much room at each side */
private const val MinStageInsetDp = 12f

// a square card's sides stand over the ends of the title row and the seek bar
private val CardInsetDp = PlayerHorizontalPadding.value

// the full cover's player has its title and controls this much higher, so the card it can turn into has that much less room above them
internal const val FullCoverLiftDp = 64f

/** what a boxed cover keeps clear at each side, in dp */
internal val PlayerCoverStyle.stageInset: Float
    get() = if (this == PlayerCoverStyle.SQUARED) CardInsetDp else StageInsetDp

@Immutable
data class CoverArtBox(val x: Dp, val y: Dp, val width: Dp, val height: Dp)

/** [CoverArtBox] in plain numbers, in whatever unit it was worked out in. */
class CoverBoxF(val x: Float, val y: Float, val width: Float, val height: Float)

/** how tall the full cover is on a screen this tall, with the controls moved by [offset] */
internal fun coverRegion(height: Float, offset: Float): Float =
    (height * CoverRegionFraction + offset).coerceIn(height * MinCoverRegionFraction, height * MaxCoverRegionFraction)

// the cover's box with its region's bottom moved by the offset from where it usually is, every size in one unit with the unit being 1dp in it, the edge to edge cover is the region itself so it zooms the picture in and out, a boxed cover scales with the region from half its size up to a 12dp margin and always fits under the status bar, and at offset 0 this is exactly the player's usual cover
fun coverArtBoxF(
    boxed: Boolean,
    width: Float,
    height: Float,
    statusTop: Float,
    unit: Float,
    offset: Float = 0f,
    // room at each side, and how much higher than usual the controls under it stand, both in dp
    inset: Float = StageInsetDp,
    lift: Float = 0f,
): CoverBoxF {
    if (!boxed) return CoverBoxF(0f, 0f, width, coverRegion(height, offset))
    val region = coverRegion(height, offset) - lift * unit

    val top = statusTop + 16f * unit
    // never bigger than the room above the controls, or a squarish screen pushes the cover into them
    val maxSide = (region - top - 8f * unit).coerceAtLeast(0f)
    val usualSide = (width - inset * unit * 2f).coerceIn(0f, maxSide)
    var side = (usualSide * region / (height * CoverRegionFraction - lift * unit)).coerceIn(0f, maxSide)
    if (offset > 0f) side = side.coerceAtMost(minOf(maxSide, maxOf(usualSide, width - MinStageInsetDp * unit * 2f)))
    if (offset < 0f) side = side.coerceAtMost(maxSide.coerceAtLeast(usualSide * 0.5f))
    val y = ((region - side) / 2f).coerceAtLeast(top)
    return CoverBoxF((width - side) / 2f, y, side, side)
}

// the square card the full cover is for a song that doesn't move: as wide as the title row, and midway between the status bar and that higher title
internal fun coverCardF(width: Float, height: Float, statusTop: Float, unit: Float, offset: Float = 0f): CoverBoxF =
    coverArtBoxF(true, width, height, statusTop, unit, offset, inset = CardInsetDp, lift = FullCoverLiftDp)

internal fun coverCard(maxWidth: Dp, maxHeight: Dp, statusBarTop: Dp, offset: Dp = 0.dp): CoverArtBox =
    coverCardF(maxWidth.value, maxHeight.value, statusBarTop.value, 1f, offset.value).inDp()

private fun CoverBoxF.inDp() = CoverArtBox(x = x.dp, y = y.dp, width = width.dp, height = height.dp)

fun coverArtBox(
    style: PlayerCoverStyle,
    maxWidth: Dp,
    maxHeight: Dp,
    statusBarTop: Dp,
    offset: Dp = 0.dp,
): CoverArtBox =
    coverArtBoxF(style.usesBoxedStage, maxWidth.value, maxHeight.value, statusBarTop.value, 1f, offset.value, inset = style.stageInset).inDp()
