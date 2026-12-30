// reads "motion" and "tabMotion" out of a bar: loops, one-shots and held poses, by name from mochy's own set or as the module's keyframes

package com.mochyy.mochymusic.modules.skin

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal object SkinBarMotionParser {

    /** mochy's ready-made keyframes with the module's own over them, so "idle": "float" works on its own */
    fun library(element: JsonElement?): Map<String, SkinKeyframes> = Ready + SkinAnimationParser.library(element)

    // { "idle": "float", "loop": [...], "on": { "scrollDown": "squash" }, "states": { "@down": { "y": 90 } }, "transition": "spring" }
    fun motion(element: JsonElement?, library: Map<String, SkinKeyframes>): BarMotion? {
        val o = element as? JsonObject ?: return null
        val moves = parts(o["loop"]).mapNotNull { move(it, library, null) } +
            listOfNotNull(named(o["idle"])?.let { idle -> move(idle, library, IdleOnly.takeIf { idle["after"] != null }) })
        val triggers = (o["on"] as? JsonObject).orEmpty().entries.mapNotNull { (name, value) ->
            val event = event(name) ?: return@mapNotNull null
            named(value)?.let { SkinAnimationParser.timeline(it, library, SkinRepeat.Once, DefaultShotMs) }
                ?.let { BarTrigger(event, it.copy(clock = SkinClock.Time, repeat = if (it.repeat == SkinRepeat.Loop) SkinRepeat.Once else it.repeat)) }
        }
        val poses = states(o["states"])
        if (moves.isEmpty() && triggers.isEmpty() && poses.isEmpty()) return null
        val (x, y) = origin(o.string("origin"))
        return BarMotion(
            moves = moves.take(MaxMoves),
            triggers = triggers.take(MaxTriggers),
            poses = poses.take(MaxPoses),
            transition = SkinAnimationParser.transition(o["transition"]) ?: SkinAnimationParser.DefaultTransition,
            originX = x,
            originY = y,
            staggerMs = (o.float("stagger") ?: 0f).coerceIn(0f, 600f).toInt(),
            carryMini = when (val mini = o["mini"]) {
                is JsonPrimitive -> mini.contentOrNull?.let { if (it == "true") 1f else it.toFloatOrNull() } ?: 0f
                else -> 0f
            }.coerceIn(0f, 1f),
        )
    }

    /** how long nothing has to be touched before the bar counts as idle, from wherever the module wrote it */
    fun idleAfter(o: JsonObject): Int {
        val written = o.float("idleAfter")
            ?: listOf("motion", "tabMotion").firstNotNullOfOrNull { ((o[it] as? JsonObject)?.get("idle") as? JsonObject)?.float("after") }
        return (written ?: 3000f).coerceIn(0f, 120_000f).toInt()
    }

    private fun move(o: JsonObject, library: Map<String, SkinKeyframes>, always: BarCondition?): BarMove? {
        val drive = when (o.string("clock")?.lowercase()) {
            "scroll", "offset" -> BarDrive.Scroll
            "pull" -> BarDrive.Pull
            "speed", "velocity" -> BarDrive.Speed
            "fold" -> BarDrive.Fold
            else -> null
        }
        val timeline = SkinAnimationParser.timeline(o, library, SkinRepeat.Loop, DefaultLoopMs) ?: return null
        val over = o.float("over") ?: if (drive == BarDrive.Speed) 3000f else 160f
        return BarMove(timeline, drive, over.coerceIn(8f, 12_000f), always ?: o.string("when")?.let(::condition))
    }

    private fun states(element: JsonElement?): List<BarPose> {
        val pairs = when (element) {
            is JsonObject -> element.entries.mapNotNull { (key, o) -> (o as? JsonObject)?.let { key to it } }
            is JsonArray -> element.mapNotNull { (it as? JsonObject)?.let { o -> o.string("when")?.let { w -> w to o } } }
            else -> emptyList()
        }
        return pairs.mapNotNull { (raw, o) ->
            val held = condition(raw) ?: return@mapNotNull null
            SkinAnimationParser.pose(o).takeIf { it.isNotEmpty() }?.let { BarPose(held, it) }
        }
    }

    private fun condition(raw: String): BarCondition? =
        SkinAnimationParser.condition(raw)?.let { c -> BarFlag.of(c.key)?.let { BarCondition(it, c.value, c.negate) } }

    // "pop" on its own reads the same as { "keyframes": "pop" }, and "none" is nothing at all
    private fun named(element: JsonElement?): JsonObject? = when (element) {
        is JsonObject -> element
        is JsonPrimitive -> element.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "none" && it != "false" }?.let { JsonObject(mapOf("keyframes" to JsonPrimitive(it))) }
        else -> null
    }

    private fun parts(element: JsonElement?): List<JsonObject> = when (element) {
        is JsonArray -> element.mapNotNull(::named)
        else -> listOfNotNull(named(element))
    }

    private fun event(raw: String): BarEvent? = when (raw.trim().lowercase()) {
        "tab", "select" -> BarEvent.Tab
        "tap", "press" -> BarEvent.Tap
        "scrolldown", "down" -> BarEvent.Down
        "scrollup", "up" -> BarEvent.Up
        "top" -> BarEvent.Top
        "end", "bottom" -> BarEvent.End
        "idle", "rest" -> BarEvent.Idle
        "wake", "touch" -> BarEvent.Wake
        "fold", "collapse" -> BarEvent.Fold
        "unfold", "expand" -> BarEvent.Unfold
        "song", "track" -> BarEvent.Song
        "play" -> BarEvent.Play
        "pause" -> BarEvent.Pause
        "show", "open" -> BarEvent.Show
        else -> null
    }

    private fun origin(raw: String?): Pair<Float, Float> = when (raw?.trim()?.lowercase()) {
        "top" -> 0.5f to 0f
        "bottom" -> 0.5f to 1f
        "start", "left" -> 0f to 0.5f
        "end", "right" -> 1f to 0.5f
        else -> 0.5f to 0.5f
    }

    private val IdleOnly = BarCondition(BarFlag.Idle, null, false)
    private const val DefaultLoopMs = 2400
    private const val DefaultShotMs = 420
    private const val MaxMoves = 6
    private const val MaxTriggers = 14
    private const val MaxPoses = 12

    // the ready-made ones, written the way a module would write its own
    private val Ready: Map<String, SkinKeyframes> by lazy {
        SkinAnimationParser.library(
            Json.parseToJsonElement(
                """{
                "float": {"0%":{"y":0},"50%":{"y":-4},"100%":{"y":0}},
                "breathe": {"0%":{"scale":1},"50%":{"scale":1.025},"100%":{"scale":1}},
                "sway": {"0%":{"rotate":0},"25%":{"rotate":-1.6},"75%":{"rotate":1.6},"100%":{"rotate":0}},
                "pulse": {"0%":{"opacity":1},"50%":{"opacity":0.72},"100%":{"opacity":1}},
                "wobble": {"0%":{"rotate":0},"20%":{"rotate":-5},"45%":{"rotate":4},"70%":{"rotate":-2},"100%":{"rotate":0}},
                "bounce": {"0%":{"y":0},"35%":{"y":-9},"62%":{"y":0},"80%":{"y":-3},"100%":{"y":0}},
                "pop": {"0%":{"scale":1},"40%":{"scale":1.16},"100%":{"scale":1}},
                "press": {"0%":{"scale":1},"45%":{"scale":0.88},"100%":{"scale":1}},
                "squash": {"0%":{"scaleX":1,"scaleY":1},"35%":{"scaleX":1.05,"scaleY":0.9},"70%":{"scaleX":0.98,"scaleY":1.04},"100%":{"scaleX":1,"scaleY":1}},
                "stretch": {"0%":{"scaleX":1,"scaleY":1},"35%":{"scaleX":0.96,"scaleY":1.09},"70%":{"scaleX":1.02,"scaleY":0.97},"100%":{"scaleX":1,"scaleY":1}},
                "jelly": {"0%":{"scaleX":1,"scaleY":1},"25%":{"scaleX":1.14,"scaleY":0.86},"50%":{"scaleX":0.92,"scaleY":1.1},"75%":{"scaleX":1.04,"scaleY":0.97},"100%":{"scaleX":1,"scaleY":1}},
                "shake": {"0%":{"x":0},"20%":{"x":-5},"40%":{"x":5},"60%":{"x":-3},"80%":{"x":2},"100%":{"x":0}},
                "spin": {"0%":{"rotate":0},"100%":{"rotate":360}},
                "flip": {"0%":{"rotateY":0},"100%":{"rotateY":360}},
                "sink": {"0%":{"y":0},"100%":{"y":110}},
                "shrink": {"0%":{"scale":1},"100%":{"scale":0.86}},
                "fade": {"0%":{"opacity":1},"100%":{"opacity":0.35}},
                "rise": {"0%":{"y":60,"opacity":0},"100%":{"y":0,"opacity":1}}
                }""",
            ),
        )
    }
}
