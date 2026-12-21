package com.mochyy.mochymusic.together

import com.mochyy.mochymusic.together.local.LocalRoom
import com.mochyy.mochymusic.together.local.LocalSocketClient
import com.mochyy.mochymusic.together.local.LocalSocketServer
import com.mochyy.mochymusic.together.local.WsFrames
import com.mochyy.mochymusic.together.local.WsWriter
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.OutputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class LocalSocketTest {

    // android refuses network writes on the main thread, where rooms send from
    @Test
    fun `messages never go out on the thread that sends them`() {
        val wroteOn = LinkedBlockingQueue<Thread>()
        val output = object : OutputStream() {
            override fun write(b: Int) { wroteOn += Thread.currentThread() }
            override fun write(b: ByteArray, off: Int, len: Int) { wroteOn += Thread.currentThread() }
        }
        WsWriter(output, masked = true).send(WsFrames.Text, "hi".toByteArray())
        assertNotEquals(Thread.currentThread(), wroteOn.poll(5, TimeUnit.SECONDS)!!)
    }

    @Test
    fun `a phone gets into its own room and hears it end`() {
        val room = LocalRoom("123456", "KEY", 4, false, now = System::currentTimeMillis, onEnd = {})
        val server = LocalSocketServer(room)
        val port = server.start()
        val inbox = LinkedBlockingQueue<JsonObject>()
        val opened = LinkedBlockingQueue<String>()
        val client = LocalSocketClient("127.0.0.1", port, "123456", onOpen = { opened += "open" }, onMessage = { inbox += it }, onDrop = { code, reason -> opened += "dropped $code $reason" })
        client.open()
        assertEquals("open", opened.poll(5, TimeUnit.SECONDS))
        client.send(buildJsonObject { put("t", "hello"); put("v", 1); put("name", "Roo"); put("hostKey", "KEY") })
        waitFor(inbox, "welcome")
        room.shutdown("ended")
        server.stop()
        assertEquals("ended", waitFor(inbox, "bye")["reason"]?.jsonPrimitive?.content)
        client.close()
    }

    private fun waitFor(inbox: LinkedBlockingQueue<JsonObject>, type: String): JsonObject {
        while (true) {
            val message = inbox.poll(5, TimeUnit.SECONDS) ?: throw AssertionError("no $type came")
            if (message["t"]?.jsonPrimitive?.content == type) return message
        }
    }
}
