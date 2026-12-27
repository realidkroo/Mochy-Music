// reads a manifest's "opening", kept short and in range so nobody waits long for the app

package com.mochyy.mochymusic.modules.skin

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal object SkinOpeningParser {

    fun opening(element: JsonElement?, fromZip: Boolean): SkinOpening? {
        val o = (element as? JsonObject)?.takeIf { fromZip } ?: return null
        val layers = (o["layers"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::layer) }.take(MaxLayers)
        if (layers.isEmpty()) return null
        val plays = o.string("plays")
        return SkinOpening(
            seconds = (o.float("seconds") ?: 2.4f).coerceIn(0.6f, 5f),
            sky = SkinOverlayParser.words(o["sky"]).mapNotNull(::parseHexColor).take(4),
            layers = layers,
            plays = plays?.lowercase()?.takeIf { it in Plays } ?: "always",
            playsKey = SkinOverlayParser.settingKeyOf(plays),
        )
    }

    private fun layer(o: JsonObject): OpeningLayer? {
        val art = o.string("art") ?: return null
        val keys = (o["keys"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.take(MaxKeys)
        if (keys.isEmpty()) return null
        // a key only says what changed, everything else carries over from the one before
        var last = OpeningKey(0f, 0.5f, 0.5f, 1f, 0f, 1f, OpeningEase.Out)
        val read = keys.map { k ->
            OpeningKey(
                at = (k.float("at") ?: last.at).coerceIn(last.at, 1f),
                x = (k.float("x") ?: last.x).coerceIn(-3f, 4f),
                y = (k.float("y") ?: last.y).coerceIn(-3f, 4f),
                scale = (k.float("scale") ?: last.scale).coerceIn(0f, 6f),
                turn = (k.float("turn") ?: last.turn).coerceIn(-720f, 720f),
                alpha = (k.float("alpha") ?: last.alpha).coerceIn(0f, 1f),
                ease = ease(k.string("ease")) ?: last.ease,
            ).also { last = it }
        }
        return OpeningLayer(
            art = art,
            front = o.bool("front") ?: false,
            onMark = o.string("on")?.lowercase() == "mark",
            width = (o.float("width") ?: 1f).coerceIn(0.02f, 3f),
            widest = (o.float("widest") ?: 1_400f).coerceIn(40f, 1_400f),
            anchorY = (o.float("anchorY") ?: 0.5f).coerceIn(0f, 1f),
            keys = read,
        )
    }

    private fun ease(raw: String?) = when (raw?.lowercase()) {
        "linear" -> OpeningEase.Linear
        "in" -> OpeningEase.In
        "out" -> OpeningEase.Out
        "inout" -> OpeningEase.InOut
        "bounce" -> OpeningEase.Bounce
        "spring" -> OpeningEase.Spring
        else -> null
    }

    private val Plays = setOf("always", "daily", "off")
    private const val MaxLayers = 14
    private const val MaxKeys = 8
}
