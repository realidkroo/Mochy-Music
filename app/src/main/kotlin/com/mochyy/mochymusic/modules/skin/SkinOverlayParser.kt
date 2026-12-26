// reads a manifest's "overlay", every number kept in range so a typo can't bury the app

package com.mochyy.mochymusic.modules.skin

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal object SkinOverlayParser {

    fun overlay(element: JsonElement?, fromZip: Boolean): SkinOverlay? {
        val o = (element as? JsonObject)?.takeIf { fromZip } ?: return null
        val kindKey = settingKeyOf(o.string("kind")) ?: return read(o, OverlayKind.of(o.string("kind")))
        // the kind follows a setting, so all of them are read now and picking one costs nothing later
        val byKind = OverlayKind.entries.associate { it.wire to read(o, it) }
        return byKind.getValue(OverlayKind.Plain.wire).copy(kindKey = kindKey, byKind = byKind)
    }

    private fun read(o: JsonObject, kind: OverlayKind): SkinOverlay {
        val motion = motion(o, kind.motion)
        val pile = if (o["pile"] == null) OverlayPile(Color.White, PileUnder).takeIf { kind.piles } else pile(o["pile"])
        return SkinOverlay(
            art = words(o["art"]).take(MaxArt),
            shape = kind.shape,
            colors = (words(o["colors"]) + listOfNotNull(o.string("color"))).mapNotNull(::parseHexColor).take(MaxColors).ifEmpty { kind.colors },
            motion = motion,
            amount = (o.float("amount") ?: 0.6f).coerceIn(0f, 1f),
            amountKey = settingKeyOf(o.string("amount")),
            // big pieces come in smaller numbers, or a typo could cover the whole app
            count = (o.float("count")?.toInt() ?: kind.count).coerceIn(1, minOf(MaxCount, (MostCovered / (motion.size * motion.size)).toInt())),
            splash = pile == null && (o.bool("splash") ?: kind.splash),
            pile = pile,
            // the balls are rolled out of a pile, without one there's nothing to pick up
            stack = (o["stack"] as? JsonObject)?.takeIf { pile != null }?.let(::stack),
            overPlayer = o.string("overPlayer")?.let(SkinAnimationParser::condition),
        )
    }

    private fun motion(o: JsonObject, from: OverlayMotion) = from.copy(
        size = (o.float("size") ?: from.size).coerceIn(2f, 120f),
        speed = (o.float("speed") ?: from.speed).coerceIn(0f, 1_600f),
        way = when (o.string("direction")?.lowercase()) {
            "down" -> OverlayWay.Down
            "up" -> OverlayWay.Up
            "around" -> OverlayWay.Around
            else -> from.way
        },
        sway = (o.float("sway") ?: from.sway).coerceIn(0f, 200f),
        wind = (o.float("wind") ?: from.wind).coerceIn(-800f, 800f),
        spin = (o.float("spin") ?: from.spin).coerceIn(0f, 720f),
        flutter = (o.float("flutter") ?: from.flutter).coerceIn(0f, 4f),
        twinkle = (o.float("twinkle") ?: from.twinkle).coerceIn(0f, 1f),
        aims = o.bool("aims") ?: from.aims,
    )

    // true is enough for the usual white, an object brings its own colours
    private fun pile(element: JsonElement?): OverlayPile? = when (element) {
        is JsonObject -> OverlayPile(
            top = parseHexColor(element.string("top")) ?: Color.White,
            under = parseHexColor(element.string("under")) ?: PileUnder,
        )
        is JsonPrimitive -> if (element.contentOrNull == "true") OverlayPile(Color.White, PileUnder) else null
        else -> null
    }

    private fun stack(o: JsonObject) = SkinStack(
        ball = o.string("ball"),
        tallest = (o.float("tallest") ?: 7f).toInt().coerceIn(2, 7),
        parts = (o["parts"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::part) }.take(MaxParts),
        condition = o.string("when")?.let(SkinAnimationParser::condition),
    )

    private fun part(o: JsonObject): StackPart? {
        val art = o.string("art") ?: return null
        val on = when (o.string("on")?.lowercase()) {
            "top", null -> StackSpot.Top
            "second" -> StackSpot.Second
            "bottom" -> StackSpot.Bottom
            else -> return null
        }
        return StackPart(
            art = art,
            on = on,
            width = (o.float("width") ?: 2f).coerceIn(0.2f, 6f),
            x = (o.float("x") ?: 0f).coerceIn(-4f, 4f),
            y = (o.float("y") ?: 0f).coerceIn(-4f, 4f),
            from = (o.float("from") ?: 2f).toInt().coerceIn(1, 7),
            behind = o.bool("behind") ?: false,
        )
    }

    internal fun words(element: JsonElement?): List<String> =
        (element as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }

    // "$key" reads the module's own setting instead of a fixed value
    internal fun settingKeyOf(raw: String?): String? = raw?.trim()?.takeIf { it.startsWith("$") }?.drop(1)?.takeIf { it.isNotBlank() }?.take(60)

    private val PileUnder = Color(0xFFC4D8F2)
    private const val MaxArt = 8
    private const val MaxColors = 8
    private const val MaxParts = 8
    private const val MaxCount = 160
    // in square dp if every piece were at its biggest, about half a phone's screen
    private const val MostCovered = 180_000f
}
