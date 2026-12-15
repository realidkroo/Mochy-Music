// one room's websocket: json in and out, and a single call when it drops for any reason

package com.mochyy.mochymusic.together

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.atomic.AtomicBoolean

/** A room connection: a server's over okhttp, or a phone's on the same wi-fi over a plain socket. */
interface RoomLink {
    fun open()
    fun send(message: JsonObject): Boolean
    fun close()
}

class RoomSocket(
    private val client: OkHttpClient,
    private val url: String,
    private val headers: Map<String, String>,
    private val onOpen: () -> Unit,
    private val onMessage: (JsonObject) -> Unit,
    private val onDrop: (code: Int, reason: String) -> Unit,
) : RoomLink {
    private var socket: WebSocket? = null
    private val dropped = AtomicBoolean(false)

    override fun open() {
        val request = Request.Builder().url(url).apply { headers.forEach { (key, value) -> header(key, value) } }.build()
        socket = client.newWebSocket(request, Listener())
    }

    override fun send(message: JsonObject): Boolean = socket?.send(message.toString()) ?: false

    /** Closes on purpose; no drop is reported for it. */
    override fun close() {
        dropped.set(true)
        socket?.close(1000, "left")
        socket = null
    }

    private fun drop(code: Int, reason: String) {
        if (dropped.compareAndSet(false, true)) onDrop(code, reason)
    }

    private inner class Listener : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) = onOpen()

        override fun onMessage(webSocket: WebSocket, text: String) {
            runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()?.let(onMessage)
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(code, reason)
            drop(code, reason)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = drop(code, reason)

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            val code = response?.code ?: -1
            val reason = if (code == 403) {
                runCatching {
                    response?.body?.string()?.let { Json.parseToJsonElement(it).jsonObject["error"]?.jsonPrimitive?.contentOrNull }
                }.getOrNull() ?: "forbidden"
            } else {
                t.message ?: "failure"
            }
            drop(code, reason)
        }
    }
}
