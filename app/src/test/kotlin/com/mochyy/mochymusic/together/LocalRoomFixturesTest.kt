package com.mochyy.mochymusic.together

import com.mochyy.mochymusic.together.local.LocalConn
import com.mochyy.mochymusic.together.local.LocalRoom
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/** plays mochy-server's protocol fixtures against the room a phone hosts on the same wi-fi, so the two behave the same */
class LocalRoomFixturesTest {

    private class Client : LocalConn {
        val inbox = mutableListOf<JsonObject>()
        var closed: Int? = null
        override fun send(message: JsonObject) {
            inbox += Json.parseToJsonElement(message.toString()).jsonObject
        }
        override fun close(code: Int, reason: String) {
            closed = code
        }
    }

    // local rooms have no passwords and no discord, so the fixtures about those are the server's alone
    private val skipped = setOf("05-full-and-password.json", "09-official-members.json")

    @Test
    fun `every shared fixture plays the same on the local room`() {
        val dir = File(javaClass.classLoader!!.getResource("l2g-fixtures")!!.toURI())
        val files = dir.listFiles { f -> f.name.endsWith(".json") }!!.sortedBy { it.name }.filter { it.name !in skipped }
        assertTrue("found the fixtures", files.size >= 8)
        for (file in files) play(file.name, Json.parseToJsonElement(file.readText()).jsonObject)
    }

    @Test
    fun `host can transfer control to a guest and loses host commands`() {
        var now = 1_000_000L
        val room = LocalRoom(code = "123456", hostKey = "HOSTKEY", size = 3, roomBased = true, now = { now }, onEnd = {})
        val host = Client()
        val guest = Client()
        room.open(host)
        room.open(guest)
        room.receive(host, """{"t":"hello","v":1,"hostKey":"HOSTKEY","name":"Roo","handle":"roo.dev"}""")
        room.receive(guest, """{"t":"hello","v":1,"name":"Ann","handle":"ann"}""")
        val guestId = guest.inbox.first { it["t"]?.jsonPrimitive?.content == "welcome" }["you"]!!.jsonObject["memberId"]!!.jsonPrimitive.content
        host.inbox.clear()
        guest.inbox.clear()

        room.receive(host, """{"t":"transfer","memberId":"$guestId"}""")
        val rotated = guest.inbox.first { it["t"]?.jsonPrimitive?.content == "host" }
        assertTrue(rotated["hostKey"]!!.jsonPrimitive.content.length == 32)
        val updated = host.inbox.first { it["t"]?.jsonPrimitive?.content == "members" }["members"]!!.jsonArray
        assertEquals(true, updated.first { it.jsonObject["id"]!!.jsonPrimitive.content == guestId }.jsonObject["host"]!!.jsonPrimitive.booleanOrNull)
        assertEquals("ann", updated.first { it.jsonObject["id"]!!.jsonPrimitive.content == guestId }.jsonObject["handle"]!!.jsonPrimitive.content)

        host.inbox.clear()
        room.receive(host, """{"t":"end"}""")
        assertEquals("not_host", host.inbox.first()["code"]!!.jsonPrimitive.content)
        room.receive(guest, """{"t":"end"}""")
        assertTrue(room.ended)
    }

    private fun play(name: String, fixture: JsonObject) {
        var now = 1_000_000L
        val vars = HashMap<String, JsonElement>()
        val setup = fixture["room"]!!.jsonObject
        val room = LocalRoom(
            code = "123456",
            hostKey = "HOSTKEY",
            size = setup["size"]!!.jsonPrimitive.content.toInt(),
            roomBased = setup["roomBased"]!!.jsonPrimitive.booleanOrNull == true,
            now = { now },
            onEnd = {},
        )
        val clients = HashMap<String, Client>()
        fixture["steps"]!!.jsonArray.forEachIndexed { index, raw ->
            val step = raw.jsonObject
            val where = "$name step ${index + 1}: $step"
            when {
                "open" in step -> Client().also { clients[step.s("open")] = it; room.open(it) }
                "send" in step -> room.receive(clients.getValue(step.s("send")), fill(step["msg"]!!, vars).toString())
                "expect" in step -> {
                    val inbox = clients.getValue(step.s("expect")).inbox
                    val at = inbox.indexOfFirst { actual ->
                        val scratch = HashMap(vars)
                        matches(step["msg"]!!, actual, scratch, now).also { if (it) vars.putAll(scratch) }
                    }
                    if (at < 0) fail("$where\nunread: $inbox")
                    repeat(at + 1) { inbox.removeAt(0) }
                }
                "none" in step -> assertTrue(where, clients.getValue(step.s("none")).inbox.none { it["t"]?.jsonPrimitive?.content == step.s("t") })
                "close" in step -> room.closed(clients.getValue(step.s("close")))
                "closed" in step -> assertEquals(where, step["code"]!!.jsonPrimitive.content.toInt(), clients.getValue(step.s("closed")).closed)
                "advance" in step -> {
                    now += step["advance"]!!.jsonPrimitive.content.toLong()
                    repeat(20) {
                        val due = room.nextDeadline()
                        if (due != null && due <= now) room.tick()
                    }
                }
                else -> fail("$where: unknown step")
            }
        }
    }

    private fun JsonObject.s(key: String) = this[key]!!.jsonPrimitive.content

    private fun fill(value: JsonElement, vars: Map<String, JsonElement>): JsonElement = when (value) {
        is JsonPrimitive -> if (value.isString && value.content.startsWith("$") && value.content.drop(1) in vars) vars.getValue(value.content.drop(1)) else value
        is JsonArray -> JsonArray(value.map { fill(it, vars) })
        is JsonObject -> JsonObject(value.mapValues { fill(it.value, vars) })
        else -> value
    }

    private fun matches(expected: JsonElement, actual: JsonElement?, vars: MutableMap<String, JsonElement>, now: Long): Boolean {
        if (expected is JsonPrimitive && expected.isString && expected.content.startsWith("$")) {
            val word = expected.content
            if (word == "\$any") return actual != null
            if (word.startsWith("\$save:")) {
                if (actual == null) return false
                vars[word.removePrefix("\$save:")] = actual
                return true
            }
            Regex("^\\\$now(?:\\+(\\d+))?$").find(word)?.let { m ->
                return (actual as? JsonPrimitive)?.longOrNull == now + (m.groupValues[1].toLongOrNull() ?: 0)
            }
            vars[word.drop(1)]?.let { return it == actual }
        }
        return when (expected) {
            is JsonObject -> actual is JsonObject && expected.all { (k, v) -> matches(v, actual[k] ?: JsonNull.takeIf { v is JsonNull }, vars, now) }
            is JsonArray -> actual is JsonArray && actual.size == expected.size && expected.indices.all { matches(expected[it], actual[it], vars, now) }
            is JsonNull -> actual == null || actual is JsonNull
            is JsonPrimitive -> actual is JsonPrimitive && sameValue(expected, actual)
        }
    }

    // numbers compare by value, since kotlin writes 0 where javascript might write 0.0
    private fun sameValue(a: JsonPrimitive, b: JsonPrimitive): Boolean =
        if (!a.isString && !b.isString && a.doubleOrNull != null && b.doubleOrNull != null) a.doubleOrNull == b.doubleOrNull else a.contentOrNull == b.contentOrNull && a.isString == b.isString
}
