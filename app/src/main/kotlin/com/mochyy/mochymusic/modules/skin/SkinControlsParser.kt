// reads a theme's "controls" and "settings" and a sheet's "popup", every value kept in range so no look can make a control too small to use

package com.mochyy.mochymusic.modules.skin

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal object SkinControlsParser {

    fun controls(o: JsonObject): SkinControls? = SkinControls(
        switch = (o["switch"] as? JsonObject)?.let(::switch),
        slider = (o["slider"] as? JsonObject)?.let(::slider),
        segments = (o["segments"] as? JsonObject)?.let(::segments),
        select = select(o["select"]),
        chips = (o["chips"] as? JsonObject)?.let(::chips),
        dialog = (o["dialog"] as? JsonObject)?.let(::dialog),
    ).takeIf { it != SkinControls() }

    private fun switch(o: JsonObject): SkinSwitch {
        val width = o.dp("width", 52f, 36f, 84f)
        val height = o.dp("height", 32f, 20f, 44f)
        val inset = o.dp("inset", 2f, 0f, 10f)
        // the thumb always leaves room to travel, or on and off would look the same
        val thumbHeight = o.dp("thumbHeight", height.value - inset.value * 2f, 8f, height.value + 8f)
        val thumbWidth = o.dp("thumbWidth", thumbHeight.value, 8f, width.value - inset.value * 2f - MinTravel)
        val thumb = o.color("thumb") ?: White
        return SkinSwitch(
            width = width,
            height = height,
            thumbWidth = thumbWidth,
            thumbHeight = thumbHeight,
            inset = inset,
            corner = o.corner("corner"),
            thumbCorner = o.corner("thumbCorner"),
            on = o.color("on") ?: SkinColor.Accent,
            off = o.color("off") ?: Grey,
            thumb = thumb,
            thumbOn = o.color("thumbOn") ?: thumb,
            border = o.dp("border", 0f, 0f, 4f),
            borderColor = o.color("borderColor"),
            borderOn = o.color("borderOn"),
            shadow = o.part("shadow", 0f),
            swell = o.number("swell", 1f, 1f, 1.7f),
            clear = o.part("clear", 0f),
            lens = o.bool("lens") ?: false,
            mark = when (o.string("mark")?.lowercase()) {
                "line", "lines" -> SwitchMark.Line
                "dot", "dots" -> SwitchMark.Dots
                else -> SwitchMark.None
            },
            stiffness = o.number("stiffness", 420f, 60f, 3_000f),
            damping = o.number("damping", 0.78f, 0.3f, 1f),
        )
    }

    private fun slider(o: JsonObject): SkinSlider {
        val track = o.dp("track", 6f, 2f, 40f)
        return SkinSlider(
            track = track,
            trackHeld = o.dp("trackHeld", track.value, 2f, 44f),
            corner = o.corner("corner"),
            on = o.color("on") ?: SkinColor.Accent,
            off = o.color("off") ?: Grey,
            thumbWidth = o.dp("thumbWidth", 0f, 0f, 56f),
            thumbHeight = o.dp("thumbHeight", 24f, 4f, 40f),
            thumbCorner = o.corner("thumbCorner"),
            thumb = o.color("thumb") ?: White,
            shadow = o.part("shadow", 0f),
            swell = o.number("swell", 1f, 1f, 1.6f),
            clear = o.part("clear", 0f),
        )
    }

    private fun segments(o: JsonObject) = SkinSegments(
        height = o.dp("height", 36f, 28f, 60f),
        corner = o.corner("corner"),
        inset = o.dp("inset", 2f, 0f, 8f),
        fill = o.color("fill") ?: Grey,
        pill = o.color("pill") ?: White,
        ink = o.color("ink") ?: White,
        inkOn = o.color("inkOn") ?: Black,
        size = o.number("size", 14f, 10f, 20f),
        weight = skinWeight(o.string("weight")) ?: FontWeight.Medium,
        weightOn = skinWeight(o.string("weightOn")) ?: FontWeight.SemiBold,
        border = o.dp("border", 0f, 0f, 4f),
        borderColor = o.color("borderColor"),
        shadow = o.part("shadow", 0f),
        lens = o.bool("lens") ?: false,
    )

    // "popup", or { "style": "popup", "fill": ... }
    private fun select(element: JsonElement?): SkinSelect? = when (element) {
        is JsonPrimitive -> SkinSelect(popup = element.contentOrNull?.trim()?.lowercase() == "popup", null, null, null)
        is JsonObject -> SkinSelect(
            popup = element.string("style")?.lowercase() != "unroll",
            fill = element.color("fill"),
            ink = element.color("ink"),
            corner = element.corner("corner"),
        )
        else -> null
    }

    private fun chips(o: JsonObject) = SkinChips(
        height = o.dp("height", 36f, 26f, 52f),
        corner = o.corner("corner"),
        fill = o.color("fill") ?: Grey,
        fillOn = o.color("fillOn") ?: White,
        ink = o.color("ink") ?: White,
        inkOn = o.color("inkOn") ?: Black,
        size = o.number("size", 14f, 10f, 20f),
        weight = skinWeight(o.string("weight")) ?: FontWeight.SemiBold,
        border = o.dp("border", 0f, 0f, 4f),
        borderColor = o.color("borderColor"),
    )

    private fun dialog(o: JsonObject) = SkinDialog(
        width = o.dp("width", 300f, 240f, 420f),
        corner = o.dp("corner", 28f, 0f, 48f),
        padding = o.dp("padding", 22f, 12f, 36f),
        fill = o.color("fill"),
        ink = o.color("ink"),
        startAligned = o.string("align")?.lowercase() != "center",
        titleSize = o.number("titleSize", 18f, 13f, 28f),
        textSize = o.number("textSize", 15f, 11f, 20f),
        evenButtons = o.string("buttons")?.lowercase() == "even",
        buttonHeight = o.dp("buttonHeight", 46f, 40f, 60f),
        buttonCorner = o.corner("buttonCorner"),
        buttonFill = o.color("buttonFill"),
        buttonInk = o.color("buttonInk"),
        openFrom = o.number("openFrom", 1f, 0.6f, 1.3f),
    )

    // ---- settings pages ------------------------------------------------------------------------

    fun settings(o: JsonObject): SkinSettings {
        val header = o.block("header")
        val title = o.block("title")
        val value = o.block("value")
        val icon = o.block("icon")
        val chevron = o["chevron"]
        return SkinSettings(
            front = when (o.string("front")?.lowercase()) {
                "list" -> SettingsFront.List
                "grid" -> SettingsFront.Grid
                else -> SettingsFront.Keep
            },
            card = o.color("card"),
            corner = o.dp("corner", 24f, 0f, 44f),
            gap = o.dp("gap", 22f, 4f, 48f),
            border = o.dp("border", 0f, 0f, 4f),
            borderColor = o.color("borderColor"),
            rowHeight = o.dp("rowHeight", 52f, 44f, 80f),
            rowPadding = o.dp("rowPadding", 16f, 6f, 28f),
            divider = o.color("divider"),
            dividerInset = o.float("dividerInset")?.coerceIn(0f, 96f)?.dp,
            headerUpper = header.bool("upper") ?: false,
            headerSize = header.number("size", 13f, 10f, 24f),
            headerWeight = skinWeight(header.string("weight")) ?: FontWeight.Medium,
            headerInk = header.color("ink") ?: SkinColor.InkSoft,
            headerInset = header.dp("inset", 16f, 0f, 32f),
            titleSize = title.number("size", 16f, 12f, 21f),
            titleWeight = skinWeight(title.string("weight")) ?: FontWeight.Normal,
            titleInk = title.color("ink"),
            valueSize = value.number("size", 15f, 10f, 20f),
            valueInk = value.color("ink") ?: SkinColor.InkSoft,
            valueAtEnd = value.string("place")?.lowercase() != "under",
            icon = when (icon.string("style")?.lowercase()) {
                "plain" -> SettingsIcon.Plain
                "tile" -> SettingsIcon.Tile
                "none", "hidden" -> SettingsIcon.None
                else -> SettingsIcon.Disc
            },
            iconSize = icon.dp("size", 20f, 12f, 30f),
            iconInk = icon.color("ink") ?: White,
            tile = icon.dp("tile", 30f, 22f, 44f),
            tileCorner = icon.dp("corner", 8f, 0f, 22f),
            tileColors = (icon["colors"] as? JsonArray).orEmpty().mapNotNull { skinColor((it as? JsonPrimitive)?.contentOrNull) }.take(MaxTileColors),
            chevron = (chevron as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: true,
            chevronInk = (chevron as? JsonObject)?.color("ink") ?: SkinColor.InkSoft,
            flatSubs = o.string("subOptions")?.lowercase() == "flat",
            bar = (o["bar"] as? JsonObject)?.let(::settingsBar),
        )
    }

    private fun settingsBar(o: JsonObject): SkinSettingsBar {
        val button = o.block("button")
        return SkinSettingsBar(
            centred = o.string("title")?.lowercase() == "center",
            titleSize = o.number("size", 17f, 12f, 26f),
            largeSize = o.number("large", 32f, 18f, 42f),
            button = button.dp("size", 40f, 36f, 52f),
            buttonFill = button.color("fill") ?: Grey,
            buttonInk = button.color("ink") ?: White,
            buttonBorder = button.color("border"),
        )
    }

    // ---- popups --------------------------------------------------------------------------------

    fun popup(o: JsonObject): SkinPopup? = SkinPopup(
        menus = show(o.string("menus"), PopupShow.Popup),
        pages = show(o.string("pages"), PopupShow.Sheet),
        width = o.dp("width", 270f, 200f, 380f),
        pageWidth = o.dp("pageWidth", 344f, 260f, 460f),
        maxHeight = o.number("maxHeight", 0.7f, 0.35f, 0.92f),
        corner = o.dp("corner", 28f, 0f, 44f),
        margin = o.dp("margin", 14f, 4f, 40f),
        cover = o.bool("cover") ?: true,
        gap = o.dp("gap", 8f, 0f, 28f),
        dim = o.number("dim", 0.24f, 0f, 0.85f),
        glass = o.number("glass", 0f, 0f, 60f),
        fill = o.color("fill"),
        rim = o.color("rim"),
        shadow = o.dp("shadow", 20f, 0f, 48f),
        grow = when (o.string("grow")?.lowercase()) {
            "scale" -> PopupGrow.Scale
            "fade" -> PopupGrow.Fade
            else -> PopupGrow.Source
        },
        stiffness = o.number("stiffness", 380f, 60f, 3_000f),
        damping = o.number("damping", 0.78f, 0.4f, 1f),
        rows = popupRows(o.block("rows")),
        liquid = o.number("liquid", 0f, 0f, 1f),
        held = (o["held"] as? JsonObject)?.let(::heldCard),
    ).takeIf { it.menus == PopupShow.Popup || it.pages == PopupShow.Popup }

    private fun heldCard(o: JsonObject) = SkinHeldCard(
        fill = o.color("fill") ?: SkinColor.Fixed(androidx.compose.ui.graphics.Color(0xFF1C1C1E)),
        corner = o.dp("corner", 28f, 0f, 44f),
        gap = o.dp("gap", 12f, 0f, 28f),
        padding = o.dp("padding", 16f, 6f, 28f),
        cover = o.dp("cover", 88f, 40f, 140f),
        coverCorner = o.dp("coverCorner", 12f, 0f, 40f),
        dim = o.number("dim", 0.5f, 0f, 0.85f),
    )

    private fun popupRows(o: JsonObject) = SkinPopupRows(
        height = o.dp("height", 44f, 34f, 64f),
        padding = o.dp("padding", 14f, 6f, 26f),
        corner = o.dp("corner", 12f, 0f, 28f),
        iconAtEnd = o.string("icon")?.lowercase() == "end",
        iconSize = o.dp("iconSize", 20f, 12f, 28f),
        gap = o.dp("gap", 12f, 4f, 24f),
        size = o.number("size", 16f, 12f, 20f),
        weight = skinWeight(o.string("weight")) ?: FontWeight.Normal,
        ink = o.color("ink"),
        press = o.color("press") ?: SkinColor.Chip,
        line = o.color("line"),
        lineRoom = o.dp("lineRoom", 11f, 4f, 28f),
        tileHeight = o.dp("tileHeight", 64f, 40f, 96f),
        tiles = when (o.string("tiles")?.lowercase()) {
            "rows" -> PopupTiles.Rows
            "cards" -> PopupTiles.Cards
            else -> PopupTiles.Tiles
        },
        header = when (o.string("header")?.lowercase()) {
            "hidden", "none" -> PopupHeader.Hidden
            "full" -> PopupHeader.Full
            else -> PopupHeader.Compact
        },
        slide = o.bool("slide") ?: false,
    )

    private fun show(raw: String?, default: PopupShow): PopupShow = when (raw?.lowercase()) {
        "popup" -> PopupShow.Popup
        "sheet" -> PopupShow.Sheet
        else -> default
    }

    // ---- reading one value ---------------------------------------------------------------------

    private fun JsonObject.number(name: String, default: Float, min: Float, max: Float): Float =
        (float(name) ?: default).coerceIn(min, max.coerceAtLeast(min))

    private fun JsonObject.part(name: String, default: Float): Float = number(name, default, 0f, 1f)

    private fun JsonObject.dp(name: String, default: Float, min: Float, max: Float): Dp = number(name, default, min, max).dp

    private fun JsonObject.corner(name: String): Dp? = float(name)?.coerceIn(0f, 60f)?.dp

    private fun JsonObject.color(name: String): SkinColor? = skinColor(string(name))

    private fun JsonObject.block(name: String): JsonObject = this[name] as? JsonObject ?: NoValues

    private val NoValues = JsonObject(emptyMap())
    private val White = SkinColor.Fixed(Color.White)
    private val Black = SkinColor.Fixed(Color.Black)
    private val Grey = SkinColor.Fixed(Color(0x5C787880))
    private const val MinTravel = 8f
    private const val MaxTileColors = 16
}
