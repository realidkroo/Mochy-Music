// lets any value in a manifest block follow the module's settings: "$key|fallback", a "when" on any part, and "cases" laid over it

package com.mochyy.mochymusic.modules.skin

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** this block with what it keeps under [part] laid over it, for the same thing on another kind of screen; null when it says nothing there */
internal fun JsonObject.laidOver(part: String): JsonObject? = when (val own = this[part]) {
    is JsonObject -> merge(JsonObject(this - part), own)
    // "wide": true is the very same thing there too
    is JsonPrimitive -> JsonObject(this - part).takeIf { own.content == "true" }
    else -> null
}

/** this block as the module's settings have it now, or null when its own "when" doesn't hold */
internal fun JsonObject.boundTo(values: Map<String, String>): JsonObject? = bind(this, values, 0)

private fun bind(block: JsonObject, values: Map<String, String>, depth: Int): JsonObject? {
    if (depth > MaxDepth || !block.holds(values)) return null
    // every case that holds is laid over the block in order, so a later one wins
    val merged = (block["cases"] as? JsonArray).orEmpty().take(MaxCases)
        .mapNotNull { it as? JsonObject }
        // a case is picked by the settings alone; one waiting on the app's own state can't be answered here
        .filter { !it.waitsLive() && it.holds(values) }
        .fold(block) { base, case -> merge(base, JsonObject(case - "when")) }
    return JsonObject(
        buildMap {
            merged.forEach { (name, value) ->
                if (name == "when" && merged.waitsLive()) put(name, value)
                else if (name != "when" && name != "cases") bindValue(value, values, depth)?.let { put(name, it) }
            }
        }
    )
}

private fun bindValue(value: JsonElement, values: Map<String, String>, depth: Int): JsonElement? = when (value) {
    is JsonObject -> bind(value, values, depth + 1)
    is JsonArray -> JsonArray(value.mapNotNull { bindValue(it, values, depth + 1) })
    is JsonPrimitive -> if (value.isString && value.content.startsWith("$")) fromSetting(value.content, values) else value
}

// a setting left empty falls back to what's after the bar, and to mochy's own default when there's nothing there
private fun fromSetting(raw: String, values: Map<String, String>): JsonElement? {
    val key = raw.drop(1).substringBefore('|').trim()
    val fallback = raw.substringAfter('|', "").trim()
    return (values[key]?.trim()?.takeIf { it.isNotEmpty() } ?: fallback.takeIf { it.isNotEmpty() })?.let(::JsonPrimitive)
}

private fun JsonObject.holds(values: Map<String, String>): Boolean =
    waitsLive() || string("when")?.let(SkinAnimationParser::condition)?.holdsFor(values) != false

// "@playing", "@down": the app's own state, which no setting can answer, so it stays for whoever draws the block
private fun JsonObject.waitsLive(): Boolean = string("when")?.let(SkinAnimationParser::condition)?.key?.startsWith("@") == true

// objects merge part by part, so a case can change one colour of a switch and leave the rest
private fun merge(base: JsonObject, over: JsonObject): JsonObject = JsonObject(
    buildMap {
        putAll(base)
        over.forEach { (name, value) ->
            val under = base[name]
            put(name, if (under is JsonObject && value is JsonObject) merge(under, value) else value)
        }
    }
)

private const val MaxDepth = 6
private const val MaxCases = 32
