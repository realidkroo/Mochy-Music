// how a look draws mochy's own controls and settings pages; every value is already worked out from the module's settings (docs/notes/look-controls.md)

package com.mochyy.mochymusic.modules.skin

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** the controls a look brings, any left out stay mochy's */
@Immutable
data class SkinControls(
    val switch: SkinSwitch? = null,
    val slider: SkinSlider? = null,
    val segments: SkinSegments? = null,
    val select: SkinSelect? = null,
    val chips: SkinChips? = null,
    val dialog: SkinDialog? = null,
)

/** the little on and off marks inside a switch's track */
enum class SwitchMark { None, Line, Dots }

@Immutable
data class SkinSwitch(
    val width: Dp,
    val height: Dp,
    val thumbWidth: Dp,
    val thumbHeight: Dp,
    val inset: Dp,
    /** null keeps the track or the thumb a full pill */
    val corner: Dp?,
    val thumbCorner: Dp?,
    val on: SkinColor,
    val off: SkinColor,
    val thumb: SkinColor,
    val thumbOn: SkinColor,
    val border: Dp,
    val borderColor: SkinColor?,
    val borderOn: SkinColor?,
    val shadow: Float,
    /** how much bigger the thumb gets halfway across, 1 keeps its size */
    val swell: Float,
    /** how see-through the thumb turns halfway across, like a drop of glass sliding over the track */
    val clear: Float,
    /** the held thumb is a drop of clear glass with the track squeezed inside, not only a see-through one */
    val lens: Boolean,
    val mark: SwitchMark,
    val stiffness: Float,
    val damping: Float,
)

@Immutable
data class SkinSlider(
    val track: Dp,
    /** the track's height while a finger is on it */
    val trackHeld: Dp,
    val corner: Dp?,
    val on: SkinColor,
    val off: SkinColor,
    /** zero draws no thumb at all */
    val thumbWidth: Dp,
    val thumbHeight: Dp,
    val thumbCorner: Dp?,
    val thumb: SkinColor,
    val shadow: Float,
    val swell: Float,
    val clear: Float,
)

@Immutable
data class SkinSegments(
    val height: Dp,
    val corner: Dp?,
    val inset: Dp,
    val fill: SkinColor,
    val pill: SkinColor,
    val ink: SkinColor,
    val inkOn: SkinColor,
    val size: Float,
    val weight: FontWeight,
    val weightOn: FontWeight,
    val border: Dp,
    val borderColor: SkinColor?,
    val shadow: Float,
    /** the picked part turns to clear glass under a finger and can be dragged to another */
    val lens: Boolean = false,
)

/** a pick-one field: a row with its value whose list opens as a popup, or mochy's list that unrolls */
@Immutable
data class SkinSelect(
    val popup: Boolean,
    val fill: SkinColor?,
    val ink: SkinColor?,
    val corner: Dp?,
)

@Immutable
data class SkinChips(
    val height: Dp,
    val corner: Dp?,
    val fill: SkinColor,
    val fillOn: SkinColor,
    val ink: SkinColor,
    val inkOn: SkinColor,
    val size: Float,
    val weight: FontWeight,
    val border: Dp,
    val borderColor: SkinColor?,
)

@Immutable
data class SkinDialog(
    val width: Dp,
    val corner: Dp,
    val padding: Dp,
    val fill: SkinColor?,
    val ink: SkinColor?,
    val startAligned: Boolean,
    val titleSize: Float,
    val textSize: Float,
    /** buttons side by side at the same width, each on its own fill */
    val evenButtons: Boolean,
    val buttonHeight: Dp,
    val buttonCorner: Dp?,
    val buttonFill: SkinColor?,
    val buttonInk: SkinColor?,
    /** the size it opens from, above 1 it settles down onto the screen */
    val openFrom: Float,
)

/** mochy's settings front page: whichever the user picked, or always one of the two */
enum class SettingsFront { Keep, List, Grid }

/** what a settings row's icon sits on: mochy's disc, nothing, a coloured tile, or no icon at all */
enum class SettingsIcon { Disc, Plain, Tile, None }

@Immutable
data class SkinSettings(
    val front: SettingsFront,
    val card: SkinColor?,
    val corner: Dp,
    val gap: Dp,
    val border: Dp,
    val borderColor: SkinColor?,
    val rowHeight: Dp,
    val rowPadding: Dp,
    val divider: SkinColor?,
    /** null lines the divider up with the row's title */
    val dividerInset: Dp?,
    val headerUpper: Boolean,
    val headerSize: Float,
    val headerWeight: FontWeight,
    val headerInk: SkinColor,
    val headerInset: Dp,
    val titleSize: Float,
    val titleWeight: FontWeight,
    val titleInk: SkinColor?,
    val valueSize: Float,
    val valueInk: SkinColor,
    /** a row's live value at its end, beside the arrow, instead of under its title */
    val valueAtEnd: Boolean,
    val icon: SettingsIcon,
    val iconSize: Dp,
    val iconInk: SkinColor,
    val tile: Dp,
    val tileCorner: Dp,
    val tileColors: List<SkinColor>,
    val chevron: Boolean,
    val chevronInk: SkinColor,
    /** sub-options as plain rows of the card instead of a pill round them and their parent */
    val flatSubs: Boolean,
    val bar: SkinSettingsBar?,
)

/** the bar at the top of a settings page: its back button and how the title shrinks into it */
@Immutable
data class SkinSettingsBar(
    val centred: Boolean,
    val titleSize: Float,
    val largeSize: Float,
    val button: Dp,
    val buttonFill: SkinColor,
    val buttonInk: SkinColor,
    val buttonBorder: SkinColor?,
)

/** how a sheet shows: from the bottom as always, or as a panel growing out of what was tapped */
enum class PopupShow { Sheet, Popup }

/** which way a popup comes in: out of the tap as one shape, a plain grow, or just a fade */
enum class PopupGrow { Source, Scale, Fade }

/** a look's popups, the ones menus and sheets turn into */
@Immutable
data class SkinPopup(
    val menus: PopupShow,
    val pages: PopupShow,
    val width: Dp,
    val pageWidth: Dp,
    /** the tallest a popup gets, as a part of the screen */
    val maxHeight: Float,
    val corner: Dp,
    val margin: Dp,
    /** false leaves the tapped thing in view and opens beside it, [gap] away */
    val cover: Boolean,
    val gap: Dp,
    val dim: Float,
    /** blur of what's behind the panel, zero for a solid one */
    val glass: Float,
    val fill: SkinColor?,
    val rim: SkinColor?,
    val shadow: Dp,
    val grow: PopupGrow,
    val stiffness: Float,
    val damping: Float,
    val rows: SkinPopupRows,
    /** how much the panel gives when it's dragged, zero for one that stays put */
    val liquid: Float = 0f,
    val held: SkinHeldCard? = null,
)

/** the card over the menu of something that was held down: its cover big, its name beside it */
@Immutable
data class SkinHeldCard(
    val fill: SkinColor,
    val corner: Dp,
    val gap: Dp,
    val padding: Dp,
    val cover: Dp,
    val coverCorner: Dp,
    val dim: Float,
)

/** what a menu's big cards turn into inside a popup */
enum class PopupTiles { Tiles, Rows, Cards }

/** the song on top of a menu: whole, a smaller one, or left out */
enum class PopupHeader { Full, Compact, Hidden }

@Immutable
data class SkinPopupRows(
    val height: Dp,
    val padding: Dp,
    val corner: Dp,
    val iconAtEnd: Boolean,
    val iconSize: Dp,
    val gap: Dp,
    val size: Float,
    val weight: FontWeight,
    val ink: SkinColor?,
    val press: SkinColor,
    val line: SkinColor?,
    /** the room between two groups, its line in the middle */
    val lineRoom: Dp,
    val tiles: PopupTiles,
    val header: PopupHeader,
    /** a finger can slide over the rows with a light under it, and the panel stays put meanwhile */
    val slide: Boolean = false,
    /** how tall a headline tile is, its icon and its room go along with it */
    val tileHeight: Dp = 64.dp,
) {
    /** rows round enough to be pills make pills of the tiles too, however tall those are */
    val round: Dp get() = if (corner >= height / 2) 200.dp else corner
}
