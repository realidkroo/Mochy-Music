package com.mochyy.mochymusic.modules.skin

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class TmpRealModuleTest {
    @Test
    fun dump() {
        val dir = File(File("/private/tmp/claude-501/s/427598696047/scratchpad/module-path.txt").readText().trim())
        val m = Json.parseToJsonElement(File(dir, "manifest.json").readText()).jsonObject
        val out = StringBuilder()
        val skin = SkinParser.parse("local.test", "Test", m["player"], m["font"], m["pages"], dir, null, m["actions"], m["glass"], m["players"], m["bar"], m["mini"],
            sheet = m["sheet"], theme = m["theme"])!!
        val defaults = m["settings"]!!.jsonArray.associate { it.jsonObject["key"]!!.jsonPrimitive.content to it.jsonObject["default"]!!.jsonPrimitive.content }
        fun barWith(vararg v: Pair<String, String>) = SkinBarParser.bar(skin.barSource!!.boundTo(defaults + v)!!, true)
        out.appendLine("players ${skin.players.map { p -> p.id to p.variants.map { it.id } }}")
        skin.players.first().let { p -> out.appendLine("blocks ${p.blocks.size} header ${p.header.size} lyrics ${p.lyricsPage?.blocks?.size} queue ${p.queuePage?.blocks?.size}"); p.blocks.forEach { out.appendLine("   ${it.toString().take(220)}") }
            p.lyricsPage!!.blocks.forEach { out.appendLine("   L ${it.toString().take(160)}") } }
        skin.pages.forEach { pg -> out.appendLine("page ${pg.id} ${pg.blocks.map { it::class.simpleName }}") }
        out.appendLine("shaders ${skin.playerShaders}")
        out.appendLine("BAR default ${barWith()}")
        for (place in listOf("compact", "edge", "hidden")) out.appendLine("BAR $place ${barWith("barPlace" to place).let { "hidden=${it.hidden} edge=${it.edge} room=${it.room} tabW=${it.tabWidth} h=${it.height} labels=${it.labels} folds=${it.folds} side=${it.side}" }}")
        for (mat in listOf("glass", "dark", "tint", "clear")) out.appendLine("BAR $mat ${barWith("barMaterial" to mat).let { "glass=${it.glass} fill=${it.fill} border=${it.border} shadow=${it.shadow}" }}")
        for (s in listOf("fold", "hide", "shrink", "fade", "stay")) out.appendLine("BAR scroll $s ${barWith("barScroll" to s).let { "collapse=${it.collapse?.onScroll} merge=${it.collapse?.mergeWhenExpanded} motion=${it.motion?.poses} mini=${it.motion?.carryMini}" }}")
        for (s in listOf("float", "breathe", "dim")) out.appendLine("BAR idle $s ${barWith("barIdle" to s).let { "moves=${it.motion?.moves} poses=${it.motion?.poses} after=${it.idleAfterMs}" }}")
        for (s in listOf("pop", "jelly", "bounce", "none")) out.appendLine("BAR tap $s ${barWith("barTap" to s).tabMotion?.triggers?.map { it.event to it.timeline.durationMs }}")
        out.appendLine("BAR beat ${barWith("barBeat" to "true").motion?.moves}")
        val theme = skin.theme!!
        out.appendLine("THEME $theme".take(3000))
        fun bound(o: JsonObject, vararg v: Pair<String, String>) = o.boundTo(defaults + v)!!
        out.appendLine("CONTROLS ${SkinControlsParser.controls(bound(m["theme"]!!.jsonObject["controls"]!!.jsonObject))}")
        out.appendLine("CONTROLS square ${SkinControlsParser.controls(bound(m["theme"]!!.jsonObject["controls"]!!.jsonObject, "switchShape" to "square", "glassThumb" to "false"))!!.switch}")
        out.appendLine("SETTINGS ${SkinControlsParser.settings(bound(m["theme"]!!.jsonObject["settings"]!!.jsonObject))}")
        out.appendLine("POPUP ${SkinControlsParser.popup(bound(m["sheet"]!!.jsonObject["popup"]!!.jsonObject))}")
        File(dir, "images").list()!!.toSet().let { have ->
            val named = Regex("images/([a-z-]+\\.png)").findAll(m.toString()).map { it.groupValues[1] }.toSet()
            out.appendLine("missing images ${named - have}")
        }
        val keys = defaults.keys
        val used = Regex("\"key\":\"(\\w+)\"|\"keys\":\\[([^\\]]*)").findAll(m["pages"].toString()).flatMap { Regex("\\w+").findAll(it.value).map { w -> w.value } }.toSet()
        out.appendLine("settings not on the page ${keys - used}")
        File("/private/tmp/claude-501/s/427598696047/scratchpad/module-dump.txt").writeText(out.toString())
    }
}
