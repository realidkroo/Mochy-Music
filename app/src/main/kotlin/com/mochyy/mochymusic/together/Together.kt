// listen 2gather: making and joining rooms, the room's state as it changes, the clock shared with its server and where you sit

package com.mochyy.mochymusic.together

import android.content.Context
import android.os.SystemClock
import com.mochyy.mochymusic.constants.UsernameKey
import com.mochyy.mochymusic.eq.audio.SeatSound
import com.mochyy.mochymusic.social.SharedTrack
import com.mochyy.mochymusic.social.Socials
import com.mochyy.mochymusic.utils.AppProxy
import com.mochyy.mochymusic.utils.dataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

@Singleton
class Together @Inject constructor(
    @ApplicationContext private val context: Context,
    private val socials: Socials,
    private val audioLab: com.mochyy.mochymusic.eq.AudioLabStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    internal val json = Json { ignoreUnknownKeys = true }
    internal val clock = RoomClock()
    private val playback = TogetherPlayback(this, scope)
    private val client by lazy {
        OkHttpClient.Builder()
            .dispatcher(AppProxy.dispatcher)
            .connectionPool(AppProxy.connectionPool)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            .pingInterval(25, TimeUnit.SECONDS)
            .build()
    }

    private val prefs = context.getSharedPreferences("together", Context.MODE_PRIVATE)
    // your own 3d sims settings while a room borrows them, kept on disk too so a crash can't leave them changed
    private var savedStage: com.mochyy.mochymusic.eq.stage.StageSettings? = null

    init {
        prefs.getString(StageBeforeRoomKey, null)?.let { saved ->
            runCatching { json.decodeFromString(com.mochyy.mochymusic.eq.stage.StageSettings.serializer(), saved) }.getOrNull()?.let { original -> audioLab.updateStage { original } }
            prefs.edit().remove(StageBeforeRoomKey).apply()
        }
    }

    private val _room = MutableStateFlow<RoomUi?>(null)
    val room: StateFlow<RoomUi?> = _room.asStateFlow()
    private val _problems = MutableSharedFlow<RoomProblem>(extraBufferCapacity = 4)
    val problems: SharedFlow<RoomProblem> = _problems

    private var socket: RoomLink? = null
    private val discovery by lazy { com.mochyy.mochymusic.together.local.LocalDiscovery(context) }
    // a guest's way to a room on the same wi-fi, found by its code
    private var localTarget: Pair<String, Int>? = null
    // the room this phone is hosting on the same wi-fi, with its server and announcement
    private var localHost: LocalHost? = null

    private class LocalHost(val room: com.mochyy.mochymusic.together.local.LocalRoom, val server: com.mochyy.mochymusic.together.local.LocalSocketServer, val stopAnnouncing: () -> Unit, val ticks: Job)
    private var socketUrl: String? = null
    private var hostKey: String? = null
    private var password: String? = null
    private var reconnects = 0
    private var pingJob: Job? = null
    private var reconnectJob: Job? = null

    /** Makes a room on [server] and joins it as the host; null when it worked. */
    suspend fun create(server: String, size: Int, roomBased: Boolean, roomPassword: String?): RoomProblem? {
        val official = server == TogetherServers.Official
        val body = buildJsonObject {
            put("size", size)
            put("roomBased", roomBased)
            if (roomPassword != null) put("password", roomPassword)
        }
        var reply = request("POST", "$server/l2g/rooms", body, official, roomPassword)
        // the server only trusts membership for an hour, so ask discord again and try once more
        if (reply is HttpReply.Refused && reply.code == "member_stale") {
            socials.connect()
            reply = request("POST", "$server/l2g/rooms", body, official, roomPassword)
        }
        val made = when (reply) {
            is HttpReply.Ok -> json.parseToJsonElement(reply.body).jsonObject
            is HttpReply.Refused -> return RoomProblem.Refused(reply.code)
            HttpReply.Offline -> return RoomProblem.Offline
        }
        enter(server, official, made.string("code")!!, made.string("socket")!!, made.string("hostKey"), roomPassword, size, roomBased)
        return null
    }

    /** Joins the room with [code] on [server]; null when it worked. */
    suspend fun join(server: String, code: String, roomPassword: String?): RoomProblem? {
        val official = server == TogetherServers.Official
        var reply = request("GET", "$server/l2g/rooms/$code", null, official, roomPassword)
        if (reply is HttpReply.Refused && reply.code == "member_stale") {
            socials.connect()
            reply = request("GET", "$server/l2g/rooms/$code", null, official, roomPassword)
        }
        val info = when (reply) {
            is HttpReply.Ok -> json.parseToJsonElement(reply.body).jsonObject
            is HttpReply.Refused -> return RoomProblem.Refused(reply.code)
            HttpReply.Offline -> return RoomProblem.Offline
        }
        val size = info["size"]?.jsonPrimitive?.intOrNull ?: 4
        val roomBased = info["roomBased"]?.jsonPrimitive?.contentOrNull == "true"
        enter(server, official, code, info.string("socket") ?: "${server.replace("http", "ws")}/l2g/rooms/$code/ws", null, roomPassword, size, roomBased)
        return null
    }

    /** Hosts a room on this phone for others on the same wi-fi; no server and no sign-in. */
    suspend fun createLocal(size: Int, roomBased: Boolean): RoomProblem? {
        close()
        val code = (0 until 6).joinToString("") { Random.nextInt(10).toString() }
        val key = (0 until 16).joinToString("") { "%02x".format(Random.nextInt(256)) }
        val room = com.mochyy.mochymusic.together.local.LocalRoom(code, key, size, roomBased, now = SystemClock::elapsedRealtime, onEnd = { scope.launch { stopHosting() } })
        val server = com.mochyy.mochymusic.together.local.LocalSocketServer(room)
        val port = withContext(Dispatchers.IO) { runCatching { server.start() }.getOrNull() } ?: return RoomProblem.Offline
        val ticks = scope.launch {
            while (isActive) {
                delay(500)
                room.tick()
            }
        }
        localHost = LocalHost(room, server, discovery.advertise(code, port), ticks)
        localTarget = "127.0.0.1" to port
        enter("local", false, code, "", key, null, size, roomBased, local = true)
        return null
    }

    /** Finds a room on the same wi-fi by its code and joins it. */
    suspend fun joinLocal(code: String): RoomProblem? {
        close()
        val found = discovery.find(code) ?: return RoomProblem.Refused("no_such_room")
        localTarget = found
        enter("local", false, code, "", null, null, 2, false, local = true)
        return null
    }

    /** The host ends the room for everyone; anyone else just leaves it. */
    fun leave() {
        val current = _room.value ?: return
        send(buildJsonObject { put("t", if (current.isHost) "end" else "leave") })
        close()
    }

    fun pickSeat(index: Int?) = send(buildJsonObject {
        put("t", "seat")
        if (index == null) put("index", kotlinx.serialization.json.JsonNull) else put("index", index)
    })

    fun suggest(track: SharedTrack) = send(buildJsonObject {
        put("t", "suggest")
        put("track", json.encodeToJsonElement(SharedTrack.serializer(), track))
    })

    fun kick(memberId: String) = send(buildJsonObject {
        put("t", "kick")
        put("memberId", memberId)
    })

    fun setUse3d(on: Boolean) {
        _room.value = _room.value?.copy(use3d = on)
        updateSeatSound()
    }

    internal fun send(message: JsonObject): Boolean = socket?.send(message) ?: false

    internal fun problem(problem: RoomProblem) {
        _problems.tryEmit(problem)
    }

    private fun enter(server: String, official: Boolean, code: String, socket: String, key: String?, roomPassword: String?, size: Int, roomBased: Boolean, local: Boolean = false) {
        if (!local) close()
        socketUrl = socket
        hostKey = key
        password = roomPassword
        reconnects = 0
        _room.value = RoomUi(server = server, local = local, official = official, code = code, size = size, roomBased = roomBased, isHost = key != null)
        connect()
    }

    private fun connect() {
        val target = localTarget
        val current = _room.value
        if (current?.local == true && target != null) {
            socket = com.mochyy.mochymusic.together.local.LocalSocketClient(
                target.first, target.second, current.code,
                onOpen = { scope.launch { sayHello() } },
                onMessage = { message -> scope.launch { receive(message) } },
                onDrop = { _, _ -> scope.launch { dropped() } },
            ).also { it.open() }
            return
        }
        val url = socketUrl ?: return
        val official = _room.value?.official == true
        val headers = socials.session?.takeIf { official }?.let { mapOf("Authorization" to "Bearer $it") }.orEmpty()
        socket = RoomSocket(
            client, url, headers,
            onOpen = { scope.launch { sayHello() } },
            onMessage = { message -> scope.launch { receive(message) } },
            onDrop = { _, _ -> scope.launch { dropped() } },
        ).also { it.open() }
    }

    private suspend fun sayHello() {
        val current = _room.value ?: return
        // other people's servers only ever get the name this phone goes by, never a login
        val name = context.dataStore.data.first()[UsernameKey]?.takeIf { it.isNotBlank() } ?: android.os.Build.MODEL
        send(buildJsonObject {
            put("t", "hello")
            put("v", TogetherServers.ProtocolVersion)
            put("name", name.take(32))
            password?.let { put("password", it) }
            hostKey?.let { put("hostKey", it) }
            current.memberId?.let { put("memberId", it) }
        })
    }

    private fun receive(message: JsonObject) {
        val current = _room.value ?: return
        when (message.string("t")) {
            "welcome" -> {
                val snapshot = json.decodeFromJsonElement(RoomSnapshot.serializer(), message["room"]!!)
                val you = message["you"]?.jsonObject
                _room.value = current.copy(
                    size = snapshot.size,
                    roomBased = snapshot.roomBased,
                    members = snapshot.members,
                    seats = snapshot.seats,
                    state = snapshot.state,
                    suggestions = snapshot.suggestions,
                    memberId = you?.string("memberId"),
                    isHost = you?.get("host")?.jsonPrimitive?.contentOrNull == "true",
                    connected = true,
                )
                reconnects = 0
                clock.reset()
                startPings()
                updateSeatSound()
                playback.attach()
                playback.onWelcome(snapshot.state)
            }
            "pong" -> clock.sample(message.long("t0") ?: return, message.long("ts") ?: return)
            "members" -> {
                _room.value = current.copy(members = decodeMembers(message["members"]), seats = decodeSeats(message["seats"]))
                updateSeatSound()
            }
            "settings" -> {
                _room.value = current.copy(
                    size = message["size"]?.jsonPrimitive?.intOrNull ?: current.size,
                    roomBased = message["roomBased"]?.jsonPrimitive?.contentOrNull == "true",
                    members = decodeMembers(message["members"]),
                    seats = decodeSeats(message["seats"]),
                )
                updateSeatSound()
            }
            "state" -> {
                val state = json.decodeFromJsonElement(RoomPlayState.serializer(), message["state"]!!)
                _room.value = current.copy(state = state)
                playback.onState(state)
            }
            "load" -> {
                val track = message["track"]?.let { json.decodeFromJsonElement(SharedTrack.serializer(), it) }
                val rev = message["rev"]?.jsonPrimitive?.intOrNull ?: return
                val position = message.long("positionMs") ?: 0
                _room.value = current.copy(state = current.state.copy(rev = rev, track = track, positionMs = position, playing = false, waiting = true))
                if (track != null) playback.onLoad(rev, track, position)
            }
            "start" -> {
                val at = message.long("atServerMs") ?: return
                val position = message.long("positionMs") ?: 0
                val rev = message["rev"]?.jsonPrimitive?.intOrNull ?: return
                _room.value = current.copy(state = current.state.copy(rev = rev, positionMs = position, at = at, playing = true, waiting = false))
                playback.onStart(rev, at, position)
            }
            "next" -> playback.onNext(message["track"]?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.let { json.decodeFromJsonElement(SharedTrack.serializer(), it) })
            "suggestions" -> {
                val items = message["items"]?.let { json.decodeFromJsonElement(ListSerializer(RoomSuggestion.serializer()), it) }.orEmpty()
                _room.value = current.copy(suggestions = items)
                if (current.isHost) playback.takeSuggestions(items)
            }
            "error" -> problem(RoomProblem.Refused(message.string("code") ?: "server"))
            "bye" -> ended(message.string("reason") ?: "ended")
        }
    }

    // a dropped connection comes back by itself, keeping your seat for the half minute the server holds it
    private fun dropped() {
        val current = _room.value ?: return
        _room.value = current.copy(connected = false)
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val waits = longArrayOf(1_000, 2_000, 5_000, 10_000, 20_000, 30_000)
            if (reconnects >= waits.size) return@launch ended("lost")
            delay(waits[reconnects++] + Random.nextLong(0, 500))
            connect()
        }
    }

    private fun ended(reason: String) {
        if (_room.value == null) return
        problem(RoomProblem.Ended(reason))
        close()
    }

    private fun close() {
        reconnectJob?.cancel()
        pingJob?.cancel()
        socket?.close()
        socket = null
        playback.detach()
        _room.value = null
        localTarget = null
        SeatSound.enabled = false
        restoreStage()
        stopHosting()
    }

    // the room this phone hosted is over: close its server and stop announcing it
    private fun stopHosting() {
        val host = localHost ?: return
        localHost = null
        host.ticks.cancel()
        if (!host.room.ended) host.room.shutdown("ended")
        host.stopAnnouncing()
        scope.launch(Dispatchers.IO) { host.server.stop() }
    }

    // eight quick pings to find the clock, then one every fifteen seconds to keep it
    private fun startPings() {
        pingJob?.cancel()
        pingJob = scope.launch {
            var sent = 0
            while (isActive) {
                send(buildJsonObject {
                    put("t", "ping")
                    put("t0", SystemClock.elapsedRealtime())
                })
                delay(if (++sent < 8) 150 else 15_000)
            }
        }
    }

    // your seat sets where the sound comes from: a simple pan, or audio fx's 3d sims with you sitting at the seat
    private fun updateSeatSound() {
        val current = _room.value
        val seat = current?.me?.seat
        val seated = current != null && current.roomBased && seat != null
        SeatSound.enabled = seated && current?.use3d == false
        if (current != null && seat != null) SeatSound.seat = seatPosition(seat, current.size)
        if (!seated || current?.use3d != true) return restoreStage()
        if (savedStage == null) {
            savedStage = audioLab.stage.value
            prefs.edit().putString(StageBeforeRoomKey, json.encodeToString(com.mochyy.mochymusic.eq.stage.StageSettings.serializer(), audioLab.stage.value)).apply()
        }
        val x = seatPosition(seat!!, current.size) * StageHalfWidth
        val stage = audioLab.stage.value
        if (!stage.enabled || stage.listener.x != x) audioLab.updateStage { it.copy(enabled = true, listener = it.listener.copy(x = x)) }
    }

    private fun restoreStage() {
        val original = savedStage ?: return
        savedStage = null
        audioLab.updateStage { original }
        prefs.edit().remove(StageBeforeRoomKey).apply()
    }

    private fun decodeMembers(element: JsonElement?): List<RoomMember> =
        element?.let { json.decodeFromJsonElement(ListSerializer(RoomMember.serializer()), it) }.orEmpty()

    private fun decodeSeats(element: JsonElement?): List<String?> =
        element?.let { json.decodeFromJsonElement(ListSerializer(String.serializer().nullable), it) }.orEmpty()

    private sealed interface HttpReply {
        data class Ok(val body: String) : HttpReply
        data class Refused(val status: Int, val code: String) : HttpReply
        data object Offline : HttpReply
    }

    private suspend fun request(method: String, url: String, body: JsonObject?, official: Boolean, roomPassword: String?): HttpReply = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url).method(method, body?.toString()?.toRequestBody("application/json".toMediaType()))
        if (official) socials.session?.let { builder.header("Authorization", "Bearer $it") }
        if (roomPassword != null) builder.header("X-Room-Password", roomPassword)
        runCatching {
            client.newCall(builder.build()).execute().use { response ->
                val text = response.body.string()
                if (response.isSuccessful) HttpReply.Ok(text)
                else HttpReply.Refused(response.code, runCatching { json.parseToJsonElement(text).jsonObject.string("error") }.getOrNull() ?: "server")
            }
        }.getOrElse { HttpReply.Offline }
    }

    companion object {
        private const val StageBeforeRoomKey = "stage_before_room"
        // how far from the middle the outermost seats sit in 3d sims' room
        private const val StageHalfWidth = 0.8f

        /** A seat's place from far left (-1) to far right (1). */
        fun seatPosition(seat: Int, size: Int): Float = if (size <= 1) 0f else seat.toFloat() / (size - 1) * 2f - 1f
    }
}

internal fun JsonObject.string(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
internal fun JsonObject.long(key: String): Long? = this[key]?.jsonPrimitive?.longOrNull
