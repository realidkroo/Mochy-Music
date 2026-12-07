package com.mochyy.mochymusic.tv.link

import android.content.Context
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import com.mochyy.mochymusic.tv.data.TvStore
import com.mochyy.mochymusic.tv.data.TvTrack
import com.mochyy.mochymusic.tv.playback.TvPlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs
import kotlin.math.roundToInt

data class TvPairingCode(
    val code: String,
    val deviceName: String,
    val address: String?,
    val port: Int,
)

data class TvLinkedPhone(
    val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val key: String,
    val pairedAt: Long,
)

enum class TvLinkPhase {
    UNLINKED,
    LOOKING,
    CONNECTED,
    AWAY,
}

data class TvLinkUiState(
    val phone: TvLinkedPhone? = null,
    val phase: TvLinkPhase = TvLinkPhase.UNLINKED,
    val controlAllowed: Boolean = true,
    val activeController: String? = null,
    val pairingCode: TvPairingCode? = null,
)

/**
 * Mochy Link Protocol v2 crypto & request authentication — wire-compatible with Mochy Music mobile app.
 */
internal object TvLinkAuth {
    const val Header = "X-Mochy-Auth"
    const val RefusedBy = "X-Mochy-Id"
    const val RefusedFor = "X-Mochy-Reason"
    const val RefusedAt = "X-Mochy-Time"
    const val OldKeyHeader = "X-Mochy-Key"

    private const val Scheme = "v2"
    private const val MacName = "HmacSHA256"
    private const val WindowMs = 10 * 60_000L
    private val LinkFields = setOf("d", "e", "s")
    private val random = SecureRandom()
    private val NoBody = ByteArray(0)

    fun header(
        id: String,
        key: String,
        skewMs: Long,
        method: String,
        path: String,
        query: Map<String, String>,
        body: ByteArray?,
    ): String {
        val time = System.currentTimeMillis() + skewMs
        val nonce = hex(ByteArray(12).also(random::nextBytes))
        val mac = sign(key, canonical(method, path, query, time, nonce, body ?: NoBody))
        return "$Scheme $id $time $nonce $mac"
    }

    fun parseQuery(encoded: String?): Map<String, String> =
        encoded.orEmpty().split('&').filter { it.isNotEmpty() }.mapNotNull { pair ->
            val key = runCatching { URLDecoder.decode(pair.substringBefore('='), "UTF-8") }.getOrNull() ?: return@mapNotNull null
            val value = runCatching { URLDecoder.decode(pair.substringAfter('=', ""), "UTF-8") }.getOrNull() ?: return@mapNotNull null
            key to value
        }.toMap()

    fun newKeyPair(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    @OptIn(ExperimentalEncodingApi::class)
    fun publicText(pair: KeyPair): String =
        Base64.encode(pair.public.encoded)

    @OptIn(ExperimentalEncodingApi::class)
    fun sharedKey(pair: KeyPair, otherPublicBase64: String, code: String, ids: List<String>): String? = runCatching {
        val decoded = Base64.decode(otherPublicBase64.trim())
        val other = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decoded))
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(pair.private)
        agreement.doPhase(other, true)
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("mochy-link-v2".toByteArray(Charsets.UTF_8))
        digest.update(agreement.generateSecret())
        digest.update(code.trim().toByteArray(Charsets.UTF_8))
        ids.sorted().forEach { digest.update(it.toByteArray(Charsets.UTF_8)) }
        hex(digest.digest())
    }.getOrNull()

    data class Verdict(val id: String?, val reason: String?)

    class Verifier {
        private val seen = object : LinkedHashMap<String, Long>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?) = size > 2048
        }

        @Synchronized
        fun check(
            method: String,
            path: String,
            query: Map<String, String>,
            authHeader: String?,
            body: ByteArray,
            keyOf: (String) -> String?,
        ): Verdict {
            val parts = authHeader?.split(' ') ?: return Verdict(null, "unsigned")
            if (parts.size != 5 || parts[0] != Scheme) return Verdict(null, "unsigned")
            val id = parts[1]
            val key = keyOf(id) ?: return Verdict(null, "unknown")
            val time = parts[2].toLongOrNull() ?: return Verdict(null, "unsigned")
            val nonce = parts[3]
            if (abs(System.currentTimeMillis() - time) > WindowMs) return Verdict(null, "clock")
            val expected = sign(key, canonical(method, path, query, time, nonce, body))
            if (!same(expected, parts[4])) return Verdict(null, "signature")
            if (seen.put("$id:$nonce", time) != null) return Verdict(null, "replay")
            return Verdict(id, null)
        }
    }

    internal fun canonical(
        method: String,
        path: String,
        query: Map<String, String>,
        time: Long,
        nonce: String,
        body: ByteArray,
    ): String {
        val fields = query.filterKeys { it !in LinkFields }.toSortedMap().entries.joinToString("&") { "${it.key}=${it.value}" }
        val bodyHash = hex(MessageDigest.getInstance("SHA-256").digest(body))
        return listOf(method.uppercase(), path, fields, time.toString(), nonce, bodyHash).joinToString("\n")
    }

    private fun sign(key: String, text: String): String {
        val mac = Mac.getInstance(MacName)
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), MacName))
        return hex(mac.doFinal(text.toByteArray(Charsets.UTF_8)))
    }

    internal fun same(expected: String, given: String): Boolean =
        MessageDigest.isEqual(expected.toByteArray(Charsets.UTF_8), given.toByteArray(Charsets.UTF_8))

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
}

private data class SimpleHttpRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val headers: Map<String, String>,
    val body: ByteArray,
    val remoteHost: String,
) {
    fun header(name: String): String? = headers[name.lowercase()]
    fun bodyText(): String = body.toString(Charsets.UTF_8)
}

private data class SimpleHttpResponse(
    val status: Int,
    val body: String,
    val headers: Map<String, String> = emptyMap(),
) {
    companion object {
        fun json(body: String) = SimpleHttpResponse(200, body)
        fun status(code: Int, message: String = "") =
            SimpleHttpResponse(code, if (message.isBlank()) "{}" else JSONObject().put("error", message).toString())

        fun refused(myId: String, reason: String) = SimpleHttpResponse(
            status = 401,
            body = JSONObject().put("error", reason).toString(),
            headers = mapOf(
                TvLinkAuth.RefusedBy to myId,
                TvLinkAuth.RefusedFor to reason,
                TvLinkAuth.RefusedAt to System.currentTimeMillis().toString(),
            ),
        )
    }
}

private class SimpleHttpServer(
    private val name: String,
    private val handler: (SimpleHttpRequest) -> SimpleHttpResponse,
) {
    private var socket: ServerSocket? = null
    private var thread: Thread? = null

    val isRunning: Boolean get() = socket?.isClosed == false
    val port: Int get() = socket?.localPort ?: -1

    @Synchronized
    fun start(preferredPort: Int): Int {
        if (isRunning) return port
        val srv = runCatching { ServerSocket(preferredPort).apply { reuseAddress = true } }
            .getOrElse { ServerSocket(0).apply { reuseAddress = true } }
        socket = srv
        thread = Thread({
            while (!srv.isClosed) {
                val client = try {
                    srv.accept()
                } catch (_: IOException) {
                    break
                }
                Thread({ handleClient(client) }, "$name-req").start()
            }
        }, "$name-accept").apply { isDaemon = true; start() }
        return srv.localPort
    }

    @Synchronized
    fun stop() {
        runCatching { socket?.close() }
        socket = null
        thread = null
    }

    private fun handleClient(client: Socket) {
        client.use { sock ->
            sock.soTimeout = 8_000
            val input = BufferedInputStream(sock.getInputStream())
            val headerBytes = ByteArrayOutputStream()
            var prev = 0
            var matched = 0
            while (headerBytes.size() < 16_384) {
                val b = try {
                    input.read()
                } catch (_: SocketTimeoutException) {
                    return
                }
                if (b == -1) return
                headerBytes.write(b)
                matched = when {
                    matched == 0 && b == '\r'.code -> 1
                    matched == 1 && b == '\n'.code -> 2
                    matched == 2 && b == '\r'.code -> 3
                    matched == 3 && b == '\n'.code -> 4
                    else -> if (b == '\r'.code) 1 else 0
                }
                if (matched == 4) break
                prev = b
            }
            if (matched != 4 && prev == 0) return

            val headerText = headerBytes.toString(Charsets.UTF_8.name())
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull()?.split(' ') ?: return
            if (requestLine.size < 2) return
            val method = requestLine[0].uppercase()
            val rawTarget = requestLine[1]
            val rawPath = rawTarget.substringBefore('?')
            val rawQuery = rawTarget.substringAfter('?', "")
            val path = runCatching { URLDecoder.decode(rawPath, "UTF-8") }.getOrDefault(rawPath)
            val query = TvLinkAuth.parseQuery(rawQuery)

            val headers = LinkedHashMap<String, String>()
            for (i in 1 until lines.size) {
                val line = lines[i]
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
                }
            }
            val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 512_000) ?: 0
            val body = ByteArray(contentLength)
            var read = 0
            while (read < contentLength) {
                val n = input.read(body, read, contentLength - read)
                if (n <= 0) break
                read += n
            }

            val remoteHost = sock.inetAddress?.hostAddress.orEmpty()
            val resp = runCatching {
                handler(SimpleHttpRequest(method, path, query, headers, body, remoteHost))
            }.getOrElse {
                Log.w(TAG, "$name handler error", it)
                SimpleHttpResponse.status(500, "internal error")
            }

            val respBytes = resp.body.toByteArray(Charsets.UTF_8)
            val statusText = when (resp.status) {
                200 -> "OK"
                400 -> "Bad Request"
                401 -> "Unauthorized"
                403 -> "Forbidden"
                404 -> "Not Found"
                409 -> "Conflict"
                426 -> "Upgrade Required"
                else -> "Error"
            }
            val sb = StringBuilder()
            sb.append("HTTP/1.1 ${resp.status} $statusText\r\n")
            sb.append("Content-Type: application/json; charset=utf-8\r\n")
            sb.append("Content-Length: ${respBytes.size}\r\n")
            sb.append("Connection: close\r\n")
            resp.headers.forEach { (k, v) -> sb.append("$k: $v\r\n") }
            sb.append("\r\n")
            val out = sock.getOutputStream()
            out.write(sb.toString().toByteArray(Charsets.UTF_8))
            out.write(respBytes)
            out.flush()
        }
    }

    private companion object {
        const val TAG = "TvMochyLink"
    }
}

/**
 * Native Mochy Link v2 manager for standalone `:tv`:
 * - Advertises `_mochytv._tcp.` on port 47802 while pairing with 6-digit code + ECDH `secp256r1` key agreement.
 * - Hosts signed TV Control server on port 47803 (`/now`, `/play`, `/next`, `/queue`, `/jump`, `/remove`, `/control`).
 * - Maintains heartbeat to paired Mochy Phone (`_mochylink._tcp.` port 47801) with automatic mDNS IP discovery.
 */
class TvMochyLinkManager(
    private val context: Context,
    private val store: TvStore,
    private val playback: TvPlaybackController,
    private val scope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val random = SecureRandom()
    private val verifier = TvLinkAuth.Verifier()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val pairServer = SimpleHttpServer("TvPair", ::handlePairRequest)
    private val controlServer = SimpleHttpServer("TvControl", ::handleControlRequest)

    private var pairAdvertListener: NsdManager.RegistrationListener? = null
    private var heartbeatJob: Job? = null
    @Volatile private var wrongTries = 0
    @Volatile private var clockSkewMs = 0L

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<TvLinkUiState> = _state.asStateFlow()

    private val _openPlayerEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val openPlayerEvents: SharedFlow<Unit> = _openPlayerEvents.asSharedFlow()

    private val _pairedEvents = MutableSharedFlow<TvLinkedPhone>(extraBufferCapacity = 1)
    val pairedEvents: SharedFlow<TvLinkedPhone> = _pairedEvents.asSharedFlow()

    private val clearControllerRunnable = Runnable {
        _state.value = _state.value.copy(activeController = null)
    }

    val deviceId: String
        get() {
            prefs.getString(KEY_DEVICE_ID, null)?.let { return it }
            val fresh = UUID.randomUUID().toString()
            prefs.edit().putString(KEY_DEVICE_ID, fresh).apply()
            return fresh
        }

    val deviceName: String
        get() {
            val named = runCatching { Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
            return named?.takeIf { it.isNotBlank() } ?: Build.MODEL.orEmpty().ifBlank { "Android TV" }
        }

    fun startIfLinked() {
        val phone = _state.value.phone ?: return
        if (!controlServer.isRunning) {
            controlServer.start(TV_CONTROL_PORT)
        }
        startHeartbeat(phone)
    }

    fun stopBackground() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    fun setControlAllowed(allowed: Boolean) {
        prefs.edit().putBoolean(KEY_CONTROL_ALLOWED, allowed).apply()
        _state.value = _state.value.copy(
            controlAllowed = allowed,
            activeController = if (allowed) _state.value.activeController else null,
        )
    }

    fun openPairing() {
        if (pairServer.isRunning) return
        val boundPort = pairServer.start(PAIR_PORT)
        generatePairingCode(boundPort)
        registerPairAdvert(boundPort)
    }

    fun closePairing() {
        unregisterPairAdvert()
        pairServer.stop()
        _state.value = _state.value.copy(pairingCode = null)
    }

    fun checkPhoneNow() {
        val phone = _state.value.phone ?: return
        scope.launch(Dispatchers.IO) {
            pingOrDiscoverPhone(phone)
        }
    }

    fun unlinkPhone() {
        val phone = _state.value.phone ?: return
        stopBackground()
        controlServer.stop()
        clearSavedPhone()
        _state.value = _state.value.copy(
            phone = null,
            phase = TvLinkPhase.UNLINKED,
            activeController = null,
        )
        scope.launch(Dispatchers.IO) {
            runCatching {
                val url = "${baseUrl(phone.host, phone.port)}/unlink"
                postSigned(url, phone, "{}")
            }
        }
    }

    private fun generatePairingCode(boundPort: Int) {
        wrongTries = 0
        val code = (random.nextInt(900_000) + 100_000).toString()
        _state.value = _state.value.copy(
            pairingCode = TvPairingCode(
                code = code,
                deviceName = deviceName,
                address = localIpv4Address(),
                port = boundPort,
            ),
        )
    }

    private fun registerPairAdvert(port: Int) {
        unregisterPairAdvert()
        val info = NsdServiceInfo().apply {
            serviceName = "Mochy $deviceName".take(60)
            serviceType = PAIR_SERVICE_TYPE
            setPort(port)
            setAttribute("id", deviceId)
            setAttribute("n", deviceName)
            setAttribute("k", "tv")
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                Log.w(TAG, "Pair NSD registration failed ($errorCode)")
            }
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        if (runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }.isSuccess) {
            pairAdvertListener = listener
        }
    }

    private fun unregisterPairAdvert() {
        pairAdvertListener?.let { listener ->
            runCatching { nsd.unregisterService(listener) }
        }
        pairAdvertListener = null
    }

    private fun handlePairRequest(req: SimpleHttpRequest): SimpleHttpResponse {
        return when {
            req.path == "/pair/hello" -> SimpleHttpResponse.json(
                JSONObject()
                    .put("id", deviceId)
                    .put("name", deviceName)
                    .put("kind", "tv")
                    .put("protocol", PROTOCOL_VERSION)
                    .toString(),
            )
            req.path == "/pair" && req.method == "POST" -> handlePairPost(req)
            else -> SimpleHttpResponse.status(404)
        }
    }

    private fun handlePairPost(req: SimpleHttpRequest): SimpleHttpResponse {
        val body = runCatching { JSONObject(req.bodyText()) }.getOrNull() ?: return SimpleHttpResponse.status(400)
        val expected = _state.value.pairingCode?.code ?: return SimpleHttpResponse.status(409, "not pairing")
        if (!TvLinkAuth.same(expected, body.optString("code").trim())) {
            wrongTries++
            if (wrongTries >= 5) generatePairingCode(pairServer.port)
            return SimpleHttpResponse.status(403, "wrong code")
        }
        val phoneId = body.optString("phoneId").ifBlank { return SimpleHttpResponse.status(400) }
        val otherPub = body.optString("pub").ifBlank { return SimpleHttpResponse.status(426, "update mochy on the phone") }
        val keyPair = TvLinkAuth.newKeyPair()
        val key = TvLinkAuth.sharedKey(keyPair, otherPub, expected, listOf(phoneId, deviceId))
            ?: return SimpleHttpResponse.status(400)

        val phone = TvLinkedPhone(
            id = phoneId,
            name = body.optString("phoneName").ifBlank { "Mochy Phone" },
            host = req.remoteHost,
            port = body.optInt("port", PHONE_PORT),
            key = key,
            pairedAt = System.currentTimeMillis(),
        )
        savePhone(phone)
        _state.value = _state.value.copy(
            phone = phone,
            phase = TvLinkPhase.CONNECTED,
        )
        _pairedEvents.tryEmit(phone)
        mainHandler.post {
            closePairing()
            startIfLinked()
        }
        return SimpleHttpResponse.json(
            JSONObject()
                .put("tvId", deviceId)
                .put("tvName", deviceName)
                .put("kind", "tv")
                .put("profileId", "tv_default")
                .put("pub", TvLinkAuth.publicText(keyPair))
                .toString(),
        )
    }

    private fun handleControlRequest(req: SimpleHttpRequest): SimpleHttpResponse {
        val phone = _state.value.phone ?: return SimpleHttpResponse.status(409, "no phone linked")
        if (req.header(TvLinkAuth.OldKeyHeader) != null) return SimpleHttpResponse.status(426, "update mochy on the phone")
        val verdict = verifier.check(
            method = req.method,
            path = req.path,
            query = req.query,
            authHeader = req.header(TvLinkAuth.Header),
            body = req.body,
            keyOf = { id -> phone.key.takeIf { id == phone.id } },
        )
        if (verdict.id == null) {
            return SimpleHttpResponse.refused(deviceId, verdict.reason ?: "unknown")
        }
        if (!_state.value.controlAllowed) {
            return SimpleHttpResponse.status(403, "control is off on the tv")
        }

        noteController(phone.name)
        val body = if (req.method == "POST") runCatching { JSONObject(req.bodyText()) }.getOrNull() ?: JSONObject() else JSONObject()

        return when (req.path) {
            "/now" -> SimpleHttpResponse.json(buildNowJson().toString())
            "/play" -> {
                val tracks = parseTracks(body.optJSONArray("songs"))
                if (tracks.isEmpty()) return SimpleHttpResponse.status(400)
                val startIndex = body.optInt("index", 0).coerceIn(0, tracks.lastIndex)
                mainHandler.post {
                    playback.playTracks(tracks, startIndex, fetchRadioIfSingle = tracks.size == 1)
                    _openPlayerEvents.tryEmit(Unit)
                }
                SimpleHttpResponse.json("{}")
            }
            "/next" -> {
                val tracks = parseTracks(body.optJSONArray("songs"))
                mainHandler.post { tracks.asReversed().forEach { playback.playNextInQueue(it) } }
                SimpleHttpResponse.json("{}")
            }
            "/queue" -> {
                val tracks = parseTracks(body.optJSONArray("songs"))
                mainHandler.post { tracks.forEach { playback.addToQueue(it) } }
                SimpleHttpResponse.json("{}")
            }
            "/jump" -> {
                val idx = body.optInt("index", -1)
                mainHandler.post { playback.playQueueIndex(idx) }
                SimpleHttpResponse.json("{}")
            }
            "/remove" -> {
                val idx = body.optInt("index", -1)
                mainHandler.post { playback.removeQueueIndex(idx) }
                SimpleHttpResponse.json("{}")
            }
            "/control" -> handleControlAction(body)
            "/settings", "/style" -> SimpleHttpResponse.json(JSONObject().put("settings", JSONObject()).toString())
            else -> SimpleHttpResponse.status(404)
        }
    }

    private fun handleControlAction(body: JSONObject): SimpleHttpResponse {
        val action = body.optString("action")
        val position = body.optLong("position", -1L)
        when (action) {
            "toggle" -> playback.togglePlayPause()
            "play" -> if (!playback.state.value.playWhenReady) playback.togglePlayPause()
            "pause" -> playback.pause()
            "next" -> playback.skipNext()
            "previous" -> playback.skipPrevious()
            "seek" -> if (position >= 0L) playback.seekTo(position)
            "shuffle" -> {
                val wanted = if (body.has("value")) body.optBoolean("value") else !playback.state.value.shuffleEnabled
                if (wanted != playback.state.value.shuffleEnabled) playback.toggleShuffle()
            }
            "repeat" -> {
                val mode = body.optInt("value", -1)
                val wantOne = mode == 1
                if (mode >= 0 && wantOne != playback.state.value.repeatOne) playback.toggleRepeatOne()
            }
            "like" -> {
                val track = playback.state.value.currentTrack
                if (track != null) {
                    scope.launch {
                        val likedNow = store.likedTracks.first().any { it.id == track.id }
                        val wanted = if (body.has("value")) body.optBoolean("value") else !likedNow
                        if (wanted != likedNow) store.toggleLike(track)
                    }
                }
            }
            "volume" -> {
                val fraction = body.optDouble("value", -1.0)
                if (fraction in 0.0..1.0) {
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    audioManager.setStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        (fraction * maxVol).roundToInt().coerceIn(0, maxVol),
                        AudioManager.FLAG_SHOW_UI,
                    )
                }
            }
            "volume_up" -> audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            "volume_down" -> audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            "sleep_timer" -> {
                val payload = body.optJSONObject("value")
                when {
                    payload == null -> Unit
                    payload.optBoolean("clear") -> playback.setSleepTimer(null)
                    payload.optLong("seconds", 0L) > 0L -> playback.setSleepTimer((payload.optLong("seconds") / 60L).toInt().coerceAtLeast(1))
                }
            }
            "open" -> _openPlayerEvents.tryEmit(Unit)
            "sync" -> checkPhoneNow()
        }
        return SimpleHttpResponse.json("{}")
    }

    private fun buildNowJson(): JSONObject {
        val pb = playback.state.value
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val volFrac = (curVol.toDouble() / maxVol.toDouble()).coerceIn(0.0, 1.0)

        val upNext = JSONArray()
        if (pb.queue.isNotEmpty() && pb.currentIndex >= 0) {
            for (i in (pb.currentIndex + 1) until minOf(pb.queue.size, pb.currentIndex + 26)) {
                upNext.put(JSONObject().put("index", i).put("song", trackToJson(pb.queue[i])))
            }
        }

        val liked = pb.currentTrack?.let { cur ->
            runCatching { kotlinx.coroutines.runBlocking { store.likedTracks.first().any { it.id == cur.id } } }.getOrDefault(false)
        } == true

        return JSONObject()
            .put("playing", pb.isPlaying)
            .put("shuffle", pb.shuffleEnabled)
            .put("repeat", if (pb.repeatOne) 1 else 0)
            .put("position", pb.positionMs.coerceAtLeast(0L))
            .put("duration", pb.durationMs.coerceAtLeast(0L))
            .put("index", pb.currentIndex.coerceAtLeast(0))
            .put("volume", volFrac)
            .put("liked", liked)
            .put("upNext", upNext)
            .apply { pb.currentTrack?.let { put("song", trackToJson(it)) } }
    }

    private fun trackToJson(track: TvTrack): JSONObject = JSONObject()
        .put("id", track.id)
        .put("title", track.title)
        .put("duration", track.durationSec)
        .put("thumbnailUrl", track.thumbnailUrl)
        .put("explicit", false)
        .put(
            "artists",
            JSONArray().put(JSONObject().put("id", track.artistId).put("name", track.artist)),
        )
        .apply {
            if (!track.albumTitle.isNullOrBlank()) {
                put("album", JSONObject().put("id", track.albumId).put("title", track.albumTitle))
            }
        }

    private fun parseTracks(array: JSONArray?): List<TvTrack> {
        if (array == null) return emptyList()
        val out = ArrayList<TvTrack>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id").ifBlank { continue }
            val artistsArr = obj.optJSONArray("artists")
            val artistNames = mutableListOf<String>()
            var firstArtistId: String? = null
            if (artistsArr != null) {
                for (j in 0 until artistsArr.length()) {
                    val a = artistsArr.optJSONObject(j) ?: continue
                    val n = a.optString("name").trim()
                    if (n.isNotEmpty()) artistNames.add(n)
                    if (firstArtistId == null) {
                        firstArtistId = a.optString("id").takeIf { it.isNotBlank() && it != "null" }
                    }
                }
            }
            val albumObj = obj.optJSONObject("album")
            out.add(
                TvTrack(
                    id = id,
                    title = obj.optString("title").ifBlank { "Unknown" },
                    artist = artistNames.joinToString(", ").ifBlank { "Unknown Artist" },
                    thumbnailUrl = obj.optString("thumbnailUrl").takeIf { it.isNotBlank() && it != "null" },
                    durationSec = obj.optInt("duration", 0).coerceAtLeast(0),
                    albumTitle = albumObj?.optString("title")?.takeIf { it.isNotBlank() && it != "null" },
                    artistId = firstArtistId,
                    albumId = albumObj?.optString("id")?.takeIf { it.isNotBlank() && it != "null" },
                ),
            )
        }
        return out
    }

    private fun noteController(name: String) {
        mainHandler.removeCallbacks(clearControllerRunnable)
        if (_state.value.activeController != name) {
            _state.value = _state.value.copy(activeController = name)
        }
        mainHandler.postDelayed(clearControllerRunnable, CONTROLLER_QUIET_MS)
    }

    private fun startHeartbeat(phone: TvLinkedPhone) {
        if (heartbeatJob?.isActive == true) return
        heartbeatJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val activePhone = _state.value.phone ?: break
                pingOrDiscoverPhone(activePhone)
                delay(HEARTBEAT_MS)
            }
        }
    }

    private suspend fun pingOrDiscoverPhone(phone: TvLinkedPhone) {
        if (_state.value.phase == TvLinkPhase.UNLINKED) {
            _state.value = _state.value.copy(phase = TvLinkPhase.LOOKING)
        }
        if (sendHello(phone)) {
            _state.value = _state.value.copy(phase = TvLinkPhase.CONNECTED)
            return
        }
        val moved = discoverPhoneById(phone.id)
        if (moved != null) {
            val updated = phone.copy(host = moved.first, port = moved.second)
            savePhone(updated)
            _state.value = _state.value.copy(phone = updated)
            if (sendHello(updated)) {
                _state.value = _state.value.copy(phase = TvLinkPhase.CONNECTED)
                return
            }
        }
        if (_state.value.phone != null) {
            _state.value = _state.value.copy(phase = TvLinkPhase.AWAY)
        }
    }

    private fun sendHello(phone: TvLinkedPhone): Boolean {
        val tvPort = if (controlServer.isRunning) controlServer.port else -1
        val path = "/hello"
        val query = mapOf("tvPort" to tvPort.toString())
        val url = "${baseUrl(phone.host, phone.port)}$path?tvPort=$tvPort"
        val auth = TvLinkAuth.header(deviceId, phone.key, clockSkewMs, "GET", path, query, null)
        return runCatching {
            val req = Request.Builder().url(url).header(TvLinkAuth.Header, auth).get().build()
            httpClient.newCall(req).execute().use { resp ->
                when (resp.code) {
                    200 -> true
                    401 -> {
                        val by = resp.header(TvLinkAuth.RefusedBy)
                        val reason = resp.header(TvLinkAuth.RefusedFor)
                        if (by == phone.id && reason == "clock") {
                            resp.header(TvLinkAuth.RefusedAt)?.toLongOrNull()?.let { thereMs ->
                                clockSkewMs = thereMs - System.currentTimeMillis()
                            }
                            return@use false
                        }
                        if (by == null || (by == phone.id && reason == "unknown")) {
                            clearSavedPhone()
                            controlServer.stop()
                            _state.value = _state.value.copy(
                                phone = null,
                                phase = TvLinkPhase.UNLINKED,
                                activeController = null,
                            )
                            stopBackground()
                        }
                        false
                    }
                    else -> false
                }
            }
        }.getOrDefault(false)
    }

    private fun postSigned(url: String, phone: TvLinkedPhone, jsonBody: String) {
        val bytes = jsonBody.toByteArray(Charsets.UTF_8)
        val path = url.substringAfter("://").substringAfter('/', "").substringBefore('?').let { "/$it" }
        val auth = TvLinkAuth.header(deviceId, phone.key, clockSkewMs, "POST", path, emptyMap(), bytes)
        val req = Request.Builder()
            .url(url)
            .header(TvLinkAuth.Header, auth)
            .post(bytes.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        httpClient.newCall(req).execute().close()
    }

    private suspend fun discoverPhoneById(targetId: String): Pair<String, Int>? = withTimeoutOrNull(4_500L) {
        val deferred = kotlinx.coroutines.CompletableDeferred<Pair<String, Int>?>()
        val resolving = AtomicBoolean(false)
        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit
            override fun onServiceFound(service: NsdServiceInfo) {
                if (deferred.isCompleted || !resolving.compareAndSet(false, true)) return
                @Suppress("DEPRECATION")
                nsd.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                        resolving.set(false)
                    }
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        val id = info.attributes["id"]?.toString(Charsets.UTF_8)
                        @Suppress("DEPRECATION")
                        val host = info.host?.hostAddress
                        if (id == targetId && !host.isNullOrBlank()) {
                            deferred.complete(host to info.port)
                        }
                        resolving.set(false)
                    }
                })
            }
            override fun onServiceLost(service: NsdServiceInfo) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { deferred.complete(null) }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        val started = runCatching { nsd.discoverServices(PHONE_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener) }.isSuccess
        if (!started) return@withTimeoutOrNull null
        try {
            deferred.await()
        } finally {
            runCatching { nsd.stopServiceDiscovery(discoveryListener) }
        }
    }

    private fun localIpv4Address(): String? = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val props = cm.getLinkProperties(cm.activeNetwork) ?: return null
        props.linkAddresses.map { it.address }.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
    }.getOrNull()

    private fun baseUrl(host: String, port: Int): String =
        "http://${if (host.contains(':')) "[$host]" else host}:$port"

    private fun loadInitialState(): TvLinkUiState {
        val allowed = prefs.getBoolean(KEY_CONTROL_ALLOWED, true)
        val id = prefs.getString(KEY_PHONE_ID, null)
        val key = prefs.getString(KEY_PHONE_KEY, null)
        val host = prefs.getString(KEY_PHONE_HOST, null)
        val phone = if (!id.isNullOrBlank() && !key.isNullOrBlank() && !host.isNullOrBlank()) {
            TvLinkedPhone(
                id = id,
                name = prefs.getString(KEY_PHONE_NAME, "Mochy Phone") ?: "Mochy Phone",
                host = host,
                port = prefs.getInt(KEY_PHONE_PORT, PHONE_PORT),
                key = key,
                pairedAt = prefs.getLong(KEY_PHONE_PAIRED_AT, 0L),
            )
        } else null
        return TvLinkUiState(
            phone = phone,
            phase = if (phone != null) TvLinkPhase.LOOKING else TvLinkPhase.UNLINKED,
            controlAllowed = allowed,
        )
    }

    private fun savePhone(phone: TvLinkedPhone) {
        prefs.edit()
            .putString(KEY_PHONE_ID, phone.id)
            .putString(KEY_PHONE_NAME, phone.name)
            .putString(KEY_PHONE_HOST, phone.host)
            .putInt(KEY_PHONE_PORT, phone.port)
            .putString(KEY_PHONE_KEY, phone.key)
            .putLong(KEY_PHONE_PAIRED_AT, phone.pairedAt)
            .apply()
    }

    private fun clearSavedPhone() {
        prefs.edit()
            .remove(KEY_PHONE_ID)
            .remove(KEY_PHONE_NAME)
            .remove(KEY_PHONE_HOST)
            .remove(KEY_PHONE_PORT)
            .remove(KEY_PHONE_KEY)
            .remove(KEY_PHONE_PAIRED_AT)
            .apply()
    }

    companion object {
        private const val TAG = "TvMochyLink"
        private const val PREFS_NAME = "mochy_tv_link"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_CONTROL_ALLOWED = "control_allowed"
        private const val KEY_PHONE_ID = "phone_id"
        private const val KEY_PHONE_NAME = "phone_name"
        private const val KEY_PHONE_HOST = "phone_host"
        private const val KEY_PHONE_PORT = "phone_port"
        private const val KEY_PHONE_KEY = "phone_key"
        private const val KEY_PHONE_PAIRED_AT = "phone_paired_at"

        const val PHONE_SERVICE_TYPE = "_mochylink._tcp."
        const val PAIR_SERVICE_TYPE = "_mochytv._tcp."
        const val PHONE_PORT = 47_801
        const val PAIR_PORT = 47_802
        const val TV_CONTROL_PORT = 47_803
        const val PROTOCOL_VERSION = 2
        private const val HEARTBEAT_MS = 12_000L
        private const val CONTROLLER_QUIET_MS = 12_000L
    }
}
