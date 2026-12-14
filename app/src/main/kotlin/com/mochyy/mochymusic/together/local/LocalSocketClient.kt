// a guest's line to a room on the same wi-fi; a plain socket, since mochy only lets okhttp speak unencrypted to itself

package com.mochyy.mochymusic.together.local

import com.mochyy.mochymusic.together.RoomLink
import com.mochyy.mochymusic.utils.LanHttpClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class LocalSocketClient(
    private val host: String,
    private val port: Int,
    private val code: String,
    private val onOpen: () -> Unit,
    private val onMessage: (JsonObject) -> Unit,
    private val onDrop: (code: Int, reason: String) -> Unit,
) : RoomLink {
    @Volatile private var socket: Socket? = null
    @Volatile private var output: OutputStream? = null
    private val dropped = AtomicBoolean(false)

    override fun open() {
        thread(name = "l2g-local", isDaemon = true) {
            try {
                val address = InetAddress.getByName(host)
                if (!LanHttpClient.isLocalOrLoopbackAddress(address)) return@thread drop(-1, "not_local")
                val s = Socket().apply {
                    connect(InetSocketAddress(address, port), 5_000)
                    soTimeout = 60_000
                }
                socket = s
                val input = BufferedInputStream(s.getInputStream())
                val out = s.getOutputStream()
                val key = WsFrames.newKey()
                out.write("GET /l2g/rooms/$code/ws HTTP/1.1\r\nHost: $host:$port\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\n\r\n".toByteArray())
                out.flush()
                val (status, headers) = WsFrames.readHead(input) ?: return@thread drop(-1, "no_answer")
                if (!status.contains(" 101 ") || headers["sec-websocket-accept"] != WsFrames.acceptFor(key)) return@thread drop(4004, "no_room")
                output = out
                onOpen()
                while (true) {
                    val frame = WsFrames.read(input)
                    when (frame.opcode) {
                        WsFrames.Text -> runCatching { Json.parseToJsonElement(frame.payload.toString(Charsets.UTF_8)).jsonObject }.getOrNull()?.let(onMessage)
                        WsFrames.Ping -> write(WsFrames.Pong, frame.payload)
                        WsFrames.Close -> return@thread drop(1000, "closed")
                    }
                }
            } catch (e: Exception) {
                drop(-1, e.message ?: "failure")
            }
        }
    }

    override fun send(message: JsonObject): Boolean = write(WsFrames.Text, message.toString().toByteArray())

    override fun close() {
        dropped.set(true)
        write(WsFrames.Close, byteArrayOf(0x03, 0xE8.toByte()))
        runCatching { socket?.close() }
        socket = null
        output = null
    }

    @Synchronized
    private fun write(opcode: Int, payload: ByteArray): Boolean {
        val out = output ?: return false
        return runCatching { WsFrames.write(out, opcode, payload, masked = true) }.isSuccess
    }

    private fun drop(code: Int, reason: String) {
        runCatching { socket?.close() }
        if (dropped.compareAndSet(false, true)) onDrop(code, reason)
    }
}
