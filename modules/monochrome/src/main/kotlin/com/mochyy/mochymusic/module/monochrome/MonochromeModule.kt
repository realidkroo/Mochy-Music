package com.mochyy.mochymusic.module.monochrome

import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.CatalogTrack
import com.mochyy.mochymusic.module.DiagnosticStep
import com.mochyy.mochymusic.module.HttpRequest
import com.mochyy.mochymusic.module.HttpResponse
import com.mochyy.mochymusic.module.MatchedTrack
import com.mochyy.mochymusic.module.ModuleChoice
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleInfo
import com.mochyy.mochymusic.module.ModuleServer
import com.mochyy.mochymusic.module.NO_ACCOUNT_LABEL
import com.mochyy.mochymusic.module.ResolveResult
import com.mochyy.mochymusic.module.ServerListModule
import com.mochyy.mochymusic.module.ServerProblem
import com.mochyy.mochymusic.module.SignInSpec
import com.mochyy.mochymusic.module.SourceModule
import com.mochyy.mochymusic.module.SourceStream
import com.mochyy.mochymusic.module.StreamFormat
import com.mochyy.mochymusic.module.TrackMatcher
import com.mochyy.mochymusic.module.TrackQuery
import com.mochyy.mochymusic.module.WebCheck
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

// lossless flac from monochrome's conductor v2 api, and from any server people add off a monochrome site (docs/notes/modules.md)
class MonochromeModule : SourceModule, ServerListModule {

    override val info = ModuleInfo(
        id = Id,
        name = "Monochrome",
        version = "3.0",
        description = "Lossless FLAC for every song Monochrome has, no account needed, with every Audio Lab effect",
        sourceUrl = "https://github.com/monochrome-music/monochrome",
    )

    // the kinds of server monochrome sites play from: the conductor v2 api, the older track streamer, and the audio relay some forks run
    internal enum class Kind { Conductor, Streamer, Relay }

    internal data class Server(val url: String, val kind: Kind, val name: String)

    private sealed interface OpenOutcome {
        // where a song streams from, and the file's first bytes to check it by
        class Opened(val url: String, val head: ByteArray) : OpenOutcome
        data object NoSession : OpenOutcome
        data object NotAvailable : OpenOutcome
        data object NotFlac : OpenOutcome
        class RateLimited(val retryAfterS: Long) : OpenOutcome
        data object Failed : OpenOutcome
    }

    private lateinit var host: ModuleHost
    private val json = Json { ignoreUnknownKeys = true }
    private val matches = ConcurrentHashMap<String, CatalogTrack>()
    private val misses = ConcurrentHashMap<String, Long>()
    private val rateLimitedUntil = ConcurrentHashMap<String, Long>()

    // playback reports go off the critical path so reporting never holds up audio start; tests can run them inline
    internal var runReport: (() -> Unit) -> Unit = { block ->
        thread(name = "MonochromeReport", isDaemon = true, block = block)
    }

    // the servers people added, tried before the built-in one since they were added for a reason
    @Volatile
    private var added: List<Server> = emptyList()

    private val all: List<Server> get() = added + DefaultServer

    // every request says it's mochy, under mochy's own name and version; monochrome asked for that rather than a borrowed browser's
    private val headers: Map<String, String> get() = mapOf("Accept" to "application/json", "User-Agent" to host.userAgent)
    private val streamHeaders: Map<String, String> get() = mapOf("User-Agent" to host.userAgent)
    private val pageHeaders: Map<String, String> get() = streamHeaders
    // the relay only answers clients that say which version of its api they speak
    private val relayHeaders: Map<String, String> get() = headers + ("X-Relay-Client" to "relay/2")

    // what monochrome's api handed out after its quick check: the value calls carry as s (blank when it says none is needed) and when it runs out, in unix seconds
    private class Session(val value: String, val expiresAt: Long)

    @Volatile
    private var session: Session? = null
    private val checkLock = Any()
    private var checking: CompletableFuture<Session?>? = null
    // a check that didn't pass rests longer each time, so a phone nobody's looking at doesn't open a browser for every song
    private var failedChecks = 0
    private var lastFailedAt = 0L

    override fun attach(host: ModuleHost) {
        this.host = host
        added = readServers()
        session = readSession()
    }

    override val signIn: SignInSpec? = null

    override val choices: List<ModuleChoice> = emptyList()

    override val servers: List<ModuleServer>
        get() = all.map { ModuleServer(it.url, it.name, builtIn = it == DefaultServer) }

    // a failed server is only left alone for a while, since playback passes over a module that isn't signed in and nothing would check it again
    override fun accountState(): AccountState {
        val reasons = all.map { downReason(it) }
        val down = reasons.filterNotNull()
        return if (down.size == reasons.size) AccountState.Expired(down.first()) else AccountState.SignedIn(NO_ACCOUNT_LABEL)
    }

    override fun onSignInHeader(name: String, value: String, url: String): Boolean = false

    override suspend fun verifyAccount(): AccountState {
        val reachable = all.count { reachable(it) }
        return when {
            reachable == 0 -> accountState()
            all.size == 1 -> AccountState.SignedIn("$NO_ACCOUNT_LABEL · server reachable")
            else -> AccountState.SignedIn("$NO_ACCOUNT_LABEL · $reachable of ${all.size} servers reachable")
        }
    }

    override fun signOut() {
        matches.clear()
        misses.clear()
        forgetSession()
    }

    override suspend fun resolve(track: TrackQuery, picks: Map<String, String>): ResolveResult =
        diagnose(track, picks, Quiet)

    override suspend fun diagnose(track: TrackQuery, picks: Map<String, String>, report: (DiagnosticStep) -> Unit): ResolveResult {
        // a server that just failed waits its turn, unless every one of them did
        val usable = all.filter { downReason(it) == null }.ifEmpty { all }
        var result: ResolveResult = ResolveResult.NotFound("Not on Monochrome")
        for (server in usable) {
            result = resolveOn(server, track, report)
            if (result is ResolveResult.Found) return result
        }
        return result
    }

    fun searchCatalog(query: String): List<CatalogTrack> {
        val cleanQuery = cleanTitle(query)
        for (server in all.filter { downReason(it) == null && rateLimitRemainingS(it.url) == 0L }.take(2)) {
            var response = host.httpOrNull(searchRequest(server, cleanQuery, 25, liveSession()?.value?.takeIf { needsSession(server) })) ?: continue
            if (response.code == 401 && server.kind == Kind.Conductor && needsSession(server)) {
                val session = sessionFor(Quiet) ?: continue
                response = host.httpOrNull(searchRequest(server, cleanQuery, 25, session)) ?: continue
            }
            if (response.code == 429) recordRateLimit(server.url, response)
            if (response.ok) return tracksIn(server.kind, response.text).take(25).distinctBy { it.id }
        }
        throw java.io.IOException("Catalog unavailable")
    }

    fun catalogStream(row: CatalogTrack, track: TrackQuery): SourceStream? {
        for (server in all.filter { downReason(it) == null && rateLimitRemainingS(it.url) == 0L }) {
            val stream = openRow(server, row, track, Quiet)
            if (stream is ResolveResult.Found) return stream.stream
        }
        return null
    }

    private fun resolveOn(server: Server, track: TrackQuery, report: (DiagnosticStep) -> Unit): ResolveResult {
        val waitLeftS = rateLimitRemainingS(server.url)
        if (waitLeftS > 0L) {
            val reason = "${server.name} is busy, retry in ${waitLeftS}s"
            report(DiagnosticStep("Find the song", false, reason))
            return ResolveResult.Unavailable(reason)
        }

        val key = "${server.url}|${track.title}|${track.artists.joinToString(",")}"
        val missedAt = misses[key]
        if (missedAt != null && System.currentTimeMillis() - missedAt < MissMemoryMs) {
            report(DiagnosticStep("Find the song", false, "Not on ${server.name}"))
            return ResolveResult.NotFound("Not on Monochrome")
        }

        report(DiagnosticStep("Find the song", null, "Searching ${server.name}…"))
        val found = matches[key] ?: run {
            val query = "${track.artists.firstOrNull().orEmpty()} ${cleanTitle(track.title)}".trim()
            var response = runCatching { host.http(searchRequest(server, query, SearchLimit)) }.getOrElse {
                val reason = "${server.name} didn't answer"
                report(DiagnosticStep("Find the song", false, reason))
                markDown(server.url, reason)
                return ResolveResult.Unavailable(reason)
            }
            if (response.code == 401 && server.kind == Kind.Conductor && needsSession(server)) {
                val held = sessionFor(report)
                if (held != null) {
                    response = host.httpOrNull(searchRequest(server, query, SearchLimit, held)) ?: response
                    if (response.code == 401) {
                        forgetSession()
                        val fresh = sessionFor(report)
                        if (fresh != null) {
                            response = host.httpOrNull(searchRequest(server, query, SearchLimit, fresh)) ?: response
                        }
                    }
                }
            }
            if (response.code == 429) {
                val waitS = recordRateLimit(server.url, response)
                val reason = "${server.name} is busy, retry in ${waitS}s"
                report(DiagnosticStep("Find the song", false, reason))
                return ResolveResult.Unavailable(reason)
            }
            if (!response.ok) {
                report(DiagnosticStep("Find the song", false, "${server.name} answered ${response.code}"))
                return ResolveResult.Unavailable("${server.name} answered ${response.code}")
            }
            clearDown(server.url)
            val best = bestMatch(track, tracksIn(server.kind, response.text))
            if (best == null) {
                misses[key] = System.currentTimeMillis()
                report(DiagnosticStep("Find the song", false, "No matching recording of “${track.title}”"))
                return ResolveResult.NotFound("No matching recording on Monochrome")
            }
            matches[key] = best
            best
        }
        return openRow(server, found, track, report)
    }

    private fun openRow(server: Server, found: CatalogTrack, track: TrackQuery, report: (DiagnosticStep) -> Unit): ResolveResult {
        report(DiagnosticStep("Find the song", true, "${found.title} · ${found.artist}"))

        // the head of the file: it should open as flac, and its streaminfo says how fine it is
        report(DiagnosticStep("Stream", null, "Opening the stream…"))
        val opened = when (val outcome = open(server, found.id, report)) {
            is OpenOutcome.Opened -> outcome
            OpenOutcome.NoSession -> {
                val reason = "Monochrome's quick check hasn't passed yet"
                report(DiagnosticStep("Stream", false, reason))
                return ResolveResult.Unavailable(reason)
            }
            OpenOutcome.NotAvailable -> {
                report(DiagnosticStep("Stream", false, "No lossless stream on ${server.name}"))
                return ResolveResult.NotFound("No lossless stream on Monochrome")
            }
            OpenOutcome.NotFlac -> {
                report(DiagnosticStep("Stream", false, "Not a FLAC file"))
                return ResolveResult.Unavailable("Monochrome's stream isn't FLAC")
            }
            is OpenOutcome.RateLimited -> {
                val reason = "${server.name} is busy, retry in ${outcome.retryAfterS}s"
                report(DiagnosticStep("Stream", false, reason))
                return ResolveResult.Unavailable(reason)
            }
            OpenOutcome.Failed -> {
                val reason = "${server.name} gave no stream"
                report(DiagnosticStep("Stream", false, reason))
                return ResolveResult.Unavailable(reason)
            }
        }
        val info = flacInfo(opened.head)
        if (info == null) {
            report(DiagnosticStep("Stream", false, "Not a FLAC file"))
            return ResolveResult.Unavailable("Monochrome's stream isn't FLAC")
        }
        report(DiagnosticStep("Stream", true, info.label))

        return ResolveResult.Found(
            SourceStream(
                url = opened.url,
                format = StreamFormat.Progressive,
                headers = streamHeaders,
                sourceLabel = "Monochrome",
                qualityLabel = info.shortLabel,
                codec = "FLAC",
                sampleRateHz = info.sampleRate,
                matched = MatchedTrack(
                    id = found.id,
                    title = found.title,
                    artist = found.artist,
                    album = found.album,
                    durationMs = found.durationMs,
                    confidence = TrackMatcher.score(cleanedQuery(track), cleanedTrack(found)),
                ),
            )
        )
    }

    // ---- title cleanup --------------------------------------------------------------------------

    // drops bracketed text and trailing feat./ft./featuring credits, keeping the original if nothing would be left
    internal fun cleanTitle(title: String): String {
        var text = title
        do {
            val before = text
            text = BracketedText.replace(text, " ")
        } while (text != before)
        return text
            .replace(CollaborationTail, "")
            .replace(ExtraSpaces, " ")
            .trim(' ', '-', '–', '|')
            .ifBlank { title.trim() }
    }

    private fun cleanedQuery(track: TrackQuery): TrackQuery = track.copy(title = cleanTitle(track.title))

    private fun cleanedTrack(track: CatalogTrack): CatalogTrack = CatalogTrack(
        id = track.id,
        title = cleanTitle(track.title),
        artist = track.artist,
        album = track.album,
        durationMs = track.durationMs,
        isrc = track.isrc,
    )

    // remix, live and the like are different recordings, so they're read before the brackets are dropped
    private fun versionTags(title: String): Set<String> {
        val extras = VersionSegment.findAll(title).joinToString(" ") { it.value }
        return VersionMarkers.filterValues { it.containsMatchIn(extras) }.keys
    }

    // compares cleaned titles and hands back the server's original row
    private fun bestMatch(track: TrackQuery, candidates: List<CatalogTrack>): CatalogTrack? {
        val wanted = versionTags(track.title)
        val sameVersion = candidates.filter { versionTags(it.title) == wanted }
        val best = TrackMatcher.ranked(cleanedQuery(track), sameVersion.map { cleanedTrack(it) }).firstOrNull()
            ?: return null
        return sameVersion.firstOrNull { it.id == best.track.id }
    }

    private fun open(server: Server, id: String, report: (DiagnosticStep) -> Unit): OpenOutcome = when (server.kind) {
        Kind.Conductor -> openConductor(server, id, report)
        Kind.Streamer -> openStreamer(server, id, report)
        // the relay finds the file on the first ask and hands back a link of its own, which plays without the relay's header
        Kind.Relay -> {
            val response = host.httpOrNull(HttpRequest("${server.url}/s/${enc(id)}?q=flac", headers = relayHeaders + HeadRange))?.takeIf { it.ok }
            val link = response?.header("X-Relay-Stream")?.takeIf { it.startsWith("${originOf(server.url)}/") }
            if (response != null && link != null) OpenOutcome.Opened(link, response.body) else OpenOutcome.Failed
        }
    }

    // conductor v2: ask /v2/play for a short-lived audio link, probe its first bytes as flac, report the outcome, and fail over with failed={rid} up to 3 times
    private fun openConductor(server: Server, id: String, report: (DiagnosticStep) -> Unit): OpenOutcome {
        val gated = needsSession(server)
        var held = if (gated) sessionFor(report) ?: return OpenOutcome.NoSession else null
        var renewed = false
        var failedRid: String? = null
        var sawNonFlac = false
        var attempt = 0
        while (attempt < MaxPlayAttempts) {
            val query = buildString {
                append("q=lossless")
                if (!failedRid.isNullOrEmpty()) append("&failed=").append(enc(failedRid))
            }
            val playUrl = withSession("${server.url}/v2/play/${enc(id)}?$query", held)
            val playResponse = host.httpOrNull(HttpRequest(playUrl, headers = headers)) ?: return OpenOutcome.Failed
            if (playResponse.code == 401 && gated && !renewed) {
                renewed = true
                forgetSession()
                held = sessionFor(report) ?: return OpenOutcome.NoSession
                continue
            }
            if (playResponse.code == 429) {
                return OpenOutcome.RateLimited(recordRateLimit(server.url, playResponse))
            }
            if (playResponse.code == 404) return OpenOutcome.NotAvailable
            if (!playResponse.ok) return OpenOutcome.Failed

            val root = runCatching { json.parseToJsonElement(playResponse.text) as? JsonObject }.getOrNull() ?: return OpenOutcome.Failed
            val rawAudioUrl = root.string("url")?.takeIf { it.isNotBlank() } ?: return OpenOutcome.Failed
            val audioUrl = resolveUrl(server.url, rawAudioUrl) ?: return OpenOutcome.Failed
            val rid = root.string("rid")?.takeIf { it.isNotBlank() }

            val startedAt = System.currentTimeMillis()
            val audio = host.httpOrNull(HttpRequest(audioUrl, headers = streamHeaders + HeadRange))
            val elapsedMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)

            if (audio?.code == 429) {
                val waitS = recordRateLimit(server.url, audio)
                if (rid != null) reportPlay(server, rid, ok = false, ms = elapsedMs, lossless = false)
                return OpenOutcome.RateLimited(waitS)
            }

            if (audio?.ok == true) {
                if (flacInfo(audio.body) != null) {
                    if (rid != null) reportPlay(server, rid, ok = true, ms = elapsedMs, lossless = true)
                    return OpenOutcome.Opened(audioUrl, audio.body)
                }
                sawNonFlac = true
            }

            if (rid != null) reportPlay(server, rid, ok = false, ms = elapsedMs, lossless = false)
            if (rid == null) break
            failedRid = rid
            attempt++
        }
        return if (sawNonFlac) OpenOutcome.NotFlac else OpenOutcome.Failed
    }

    private fun reportPlay(server: Server, rid: String, ok: Boolean, ms: Long, lossless: Boolean) {
        val url = "${server.url}/v2/report/${enc(rid)}"
        val payload = buildJsonObject {
            put("ok", ok)
            put("ms", ms)
            put("lossless", lossless)
        }.toString().encodeToByteArray()
        runReport {
            host.httpOrNull(
                HttpRequest(
                    url = url,
                    method = "POST",
                    headers = streamHeaders,
                    body = payload,
                    contentType = "text/plain",
                )
            )
        }
    }

    // legacy monochrome track streamer for older custom servers people added
    private fun openStreamer(server: Server, id: String, report: (DiagnosticStep) -> Unit): OpenOutcome {
        val base = "${server.url}/track/${enc(id)}"
        val gated = needsSession(server)
        var held = if (gated) sessionFor(report) ?: return OpenOutcome.NoSession else null
        repeat(2) { attempt ->
            val url = withSession(base, held)
            val response = host.httpOrNull(HttpRequest(url, headers = streamHeaders + HeadRange))
            if (response?.ok == true) return OpenOutcome.Opened(url, response.body)
            if (response?.code == 429) return OpenOutcome.RateLimited(recordRateLimit(server.url, response))
            if (!gated || response?.code != 401 || attempt == 1) return OpenOutcome.Failed
            forgetSession()
            held = sessionFor(report) ?: return OpenOutcome.NoSession
        }
        return OpenOutcome.Failed
    }

    private fun searchRequest(server: Server, query: String, limit: Int, sessionValue: String? = null): HttpRequest = when (server.kind) {
        Kind.Conductor -> HttpRequest(withSession("${server.url}/catalog/search/tracks?q=${enc(query)}&limit=$limit", sessionValue), headers = headers)
        Kind.Streamer -> HttpRequest(withSession("${server.url}/search/tracks?q=${enc(query)}&limit=$limit", sessionValue), headers = headers)
        Kind.Relay -> HttpRequest("${server.url}/search?q=${enc(query)}&n=$limit", headers = relayHeaders)
    }

    private fun tracksIn(kind: Kind, text: String): List<CatalogTrack> = when (kind) {
        Kind.Conductor, Kind.Streamer -> tracksIn(text)
        Kind.Relay -> relayTracksIn(text)
    }

    internal fun tracksIn(text: String): List<CatalogTrack> {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return emptyList()
        val tracks = root["tracks"] as? JsonArray ?: return emptyList()
        return tracks.mapNotNull { element ->
            val t = element as? JsonObject ?: return@mapNotNull null
            if ((t["playable"] as? JsonPrimitive)?.booleanOrNull == false) return@mapNotNull null
            val id = t.string("trackId") ?: t.string("id") ?: return@mapNotNull null
            val artists = (t["artistNames"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
                ?.takeIf { it.isNotEmpty() }
                ?: (t["artists"] as? JsonArray)
                    ?.mapNotNull { el ->
                        (el as? JsonObject)?.let { it.string("displayName") ?: it.string("name") }?.takeIf(String::isNotBlank)
                    }
                    .orEmpty()
            // conductor and the streamer give milliseconds; older answers gave seconds
            val duration = (t["duration"] as? JsonPrimitive)?.longOrNull?.let { if (it > 10_000) it else it * 1000 }
            CatalogTrack(
                id = id,
                title = t.string("title") ?: return@mapNotNull null,
                artist = artists.joinToString(", "),
                album = t.string("albumTitle") ?: t.string("releaseTitle"),
                durationMs = duration,
                isrc = t.string("isrc"),
            )
        }
    }

    // the relay's search: every artist on one line joined by a bare &, and seconds
    internal fun relayTracksIn(text: String): List<CatalogTrack> {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return emptyList()
        val rows = root["data"] as? JsonArray ?: return emptyList()
        return rows.mapNotNull { element ->
            val t = element as? JsonObject ?: return@mapNotNull null
            CatalogTrack(
                id = t.string("id") ?: return@mapNotNull null,
                title = t.string("title") ?: return@mapNotNull null,
                artist = t.string("artist").orEmpty().split(RelayArtistJoin).joinToString(", ") { it.trim() },
                album = t.string("album")?.takeIf { it.isNotBlank() },
                durationMs = (t["duration"] as? JsonPrimitive)?.longOrNull?.let { if (it > 10_000) it else it * 1000 },
                isrc = t.string("isrc"),
            )
        }
    }

    // ---- rate limits ----------------------------------------------------------------------------

    private fun recordRateLimit(serverUrl: String, response: HttpResponse): Long {
        val waitS = retryAfterSeconds(response)
        val until = System.currentTimeMillis() + waitS * 1000L
        rateLimitedUntil.merge(serverUrl, until, ::maxOf)
        return waitS
    }

    private fun retryAfterSeconds(response: HttpResponse): Long {
        val header = response.header("Retry-After")?.trim()?.toLongOrNull()
        val body = if (header == null) {
            runCatching { json.parseToJsonElement(response.text) as? JsonObject }
                .getOrNull()
                ?.let { (it["retryAfter"] as? JsonPrimitive)?.longOrNull }
        } else null
        return (header ?: body ?: DefaultRetryAfterS).coerceIn(1L, MaxRetryAfterS)
    }

    private fun rateLimitRemainingS(serverUrl: String): Long {
        val until = rateLimitedUntil[serverUrl] ?: return 0L
        val leftMs = until - System.currentTimeMillis()
        if (leftMs <= 0L) {
            rateLimitedUntil.remove(serverUrl, until)
            return 0L
        }
        return (leftMs + 999L) / 1000L
    }

    // ---- monochrome's quick check ---------------------------------------------------------------

    // a session with time left plays straight away and one near its end is renewed alongside, with none the song waits a few seconds for the check
    private fun sessionFor(report: (DiagnosticStep) -> Unit): String? {
        val testing = report !== Quiet
        val held = liveSession()
        if (held != null && held.expiresAt - RenewAheadS > nowSeconds()) return held.value
        val running = startCheck(force = testing)
        if (held != null) return held.value
        if (running == null) return null
        report(DiagnosticStep("Quick check", null, "Running Monochrome's quick check…"))
        // the check gets what's left of mochy's wait for the song once the search and the stream's first bytes have had theirs
        val wait = if (testing) TestCheckWaitMs else (host.waitMs - CheckMarginMs).coerceAtLeast(CheckWaitMs)
        val fresh = runCatching { running.get(wait, TimeUnit.MILLISECONDS) }.getOrNull()
        report(DiagnosticStep("Quick check", fresh != null, if (fresh != null) "Passed" else "Not passed yet, Mochy shows it at the top when it needs a tap"))
        return fresh?.value
    }

    // one check for every song that asks at once, and none while a failed one rests unless someone's testing the module
    private fun startCheck(force: Boolean): CompletableFuture<Session?>? = synchronized(checkLock) {
        checking?.let { return it }
        val rest = CheckRestMs[failedChecks.coerceAtMost(CheckRestMs.lastIndex)]
        if (!force && System.currentTimeMillis() - lastFailedAt < rest) return null
        val future = CompletableFuture<Session?>()
        checking = future
        thread(name = "MonochromeCheck", isDaemon = true) {
            val fresh = runCatching { newSession() }.getOrNull()
            synchronized(checkLock) {
                checking = null
                if (fresh != null) {
                    failedChecks = 0
                } else {
                    failedChecks++
                    lastFailedAt = System.currentTimeMillis()
                }
            }
            future.complete(fresh)
        }
        future
    }

    // cloudflare's check runs on monochrome's own page in mochy's browser, and its token is traded for a session at monochrome's conductor api
    private fun newSession(): Session? {
        val token = host.webCheck(WebCheck(CheckUrl, TurnstileField, "Monochrome")) ?: return null
        val body = buildJsonObject { put("token", token) }.toString().encodeToByteArray()
        val response = host.httpOrNull(HttpRequest(SessionUrl, method = "POST", headers = headers, body = body, contentType = "application/json"))
        if (response?.code == 429) {
            recordRateLimit(DefaultServer.url, response)
            host.log("Monochrome asked to slow down on session check")
            return null
        }
        if (response?.ok != true) {
            host.log("Monochrome turned the quick check down (${response?.code ?: "offline"})")
            return null
        }
        val root = runCatching { json.parseToJsonElement(response.text) as? JsonObject }.getOrNull() ?: return null
        val value = root.string("session").orEmpty()
        val now = nowSeconds()
        // like monochrome's own site, no session back means none is needed for a while, and one without an end gets the same while
        val expiresAt = (root["expires"] as? JsonPrimitive)?.longOrNull?.takeIf { value.isNotEmpty() && it > now } ?: (now + NoSessionS)
        val fresh = Session(value, expiresAt)
        session = fresh
        host.storage.set(SessionKey, value)
        host.storage.set(SessionExpiresKey, expiresAt.toString())
        return fresh
    }

    private fun liveSession(): Session? = session?.takeIf { it.expiresAt > nowSeconds() }

    private fun readSession(): Session? {
        val value = host.storage.get(SessionKey) ?: return null
        val expiresAt = host.storage.get(SessionExpiresKey)?.toLongOrNull() ?: return null
        return Session(value, expiresAt)
    }

    private fun forgetSession() {
        session = null
        host.storage.set(SessionKey, null)
        host.storage.set(SessionExpiresKey, null)
    }

    // only monochrome's own servers ask for it, ones people add from other sites don't
    private fun needsSession(server: Server): Boolean = hostOf(server.url) in SessionHosts

    private fun withSession(url: String, value: String?): String =
        if (value.isNullOrEmpty()) url else "$url${if ('?' in url) '&' else '?'}s=${enc(value)}"

    private fun resolveUrl(base: String, target: String): String? =
        runCatching { URI("$base/").resolve(target).toString() }.getOrNull()

    private fun nowSeconds(): Long = System.currentTimeMillis() / 1000

    // ---- servers people add ---------------------------------------------------------------------

    override suspend fun addServer(link: String): ServerProblem? {
        val (base, origin) = linkParts(link) ?: return ServerProblem.NotALink
        // a server's own link answers a search, a site's doesn't, so then its page and scripts get read for the server it plays from
        val direct = listOf(base, origin).distinct().firstNotNullOfOrNull { identify(it) }
        val found = direct ?: run {
            val page = host.httpOrNull(HttpRequest(origin, headers = pageHeaders)) ?: return ServerProblem.Unreachable
            if (!page.ok) return ServerProblem.NotAServer
            serverInSite(origin, page.text)?.copy(name = hostOf(origin))
        } ?: return ServerProblem.NotAServer
        if (all.any { it.url == found.url }) return ServerProblem.AlreadyAdded
        added = added + found
        saveServers()
        clearDown(found.url)
        return null
    }

    override fun removeServer(url: String) {
        added = added.filterNot { it.url == url }
        saveServers()
        clearDown(url)
        rateLimitedUntil.remove(url)
        matches.keys.removeIf { it.startsWith("$url|") }
        misses.keys.removeIf { it.startsWith("$url|") }
    }

    // which kind of server answers a search at this link, if any does
    private fun identify(base: String): Server? = Kind.entries.firstNotNullOfOrNull { kind ->
        val server = Server(base, kind, hostOf(base))
        host.httpOrNull(searchRequest(server, "test", 1))?.takeIf { it.ok && answersSearch(kind, it.text) }?.let { server }
    }

    // a real search answer of that kind, not a web page or some other api that happens to say 200
    private fun answersSearch(kind: Kind, text: String): Boolean {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return false
        return when (kind) {
            Kind.Conductor, Kind.Streamer -> root["tracks"] is JsonArray
            Kind.Relay -> root["data"] is JsonArray
        }
    }

    // a monochrome site names its server in its page links or scripts, so each server-looking link in them gets tried
    private fun serverInSite(origin: String, html: String): Server? {
        val pageLinks = ServerLink.findAll(html).map { it.value }
        val scriptRefs = ScriptSrc.findAll(html).map { it.groupValues[1] } +
            ModulePreloadHref.findAll(html).map { it.groupValues[1].ifEmpty { it.groupValues[2] } }
        val scriptLinks = scriptRefs
            .mapNotNull { runCatching { URI("$origin/").resolve(it).toString() }.getOrNull() }
            .filter { it.startsWith("$origin/") }
            .distinct()
            .take(MaxScripts)
            .mapNotNull { script -> host.httpOrNull(HttpRequest(script, headers = pageHeaders))?.takeIf { it.ok }?.text }
            .flatMap { script -> ServerLink.findAll(script).map { it.value } }
        return (pageLinks + scriptLinks)
            .filter { link -> hostOf(link).let { it.startsWith("conductor.") || it.startsWith("tracks.") || "relay" in it } }
            .distinct()
            .take(MaxCandidates)
            .firstNotNullOfOrNull { identify(it) }
    }

    // a pasted link as its own base and its site's origin, spaces and a missing https:// forgiven
    private fun linkParts(link: String): Pair<String, String>? {
        val text = link.trim().replace(" ", "%20").let { if ("://" in it) it else "https://$it" }
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        if (uri.scheme !in setOf("https", "http") || uri.host.isNullOrBlank()) return null
        val origin = "${uri.scheme}://${uri.rawAuthority}"
        return (origin + uri.rawPath.orEmpty()).trimEnd('/') to origin
    }

    private fun readServers(): List<Server> = runCatching {
        val saved = json.parseToJsonElement(host.storage.get(ServersKey) ?: return emptyList()) as JsonArray
        saved.mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            val kind = Kind.entries.firstOrNull { it.name == o.string("kind") } ?: return@mapNotNull null
            Server(o.string("url") ?: return@mapNotNull null, kind, o.string("name").orEmpty())
        }
    }.getOrDefault(emptyList())

    private fun saveServers() {
        val list = buildJsonArray {
            added.forEach { server ->
                addJsonObject {
                    put("url", server.url)
                    put("kind", server.kind.name)
                    put("name", server.name)
                }
            }
        }
        host.storage.set(ServersKey, list.toString())
    }

    // ---- servers that didn't answer -------------------------------------------------------------

    // one small search, and the server's mark set or cleared by how it went
    private fun reachable(server: Server): Boolean {
        val response = host.httpOrNull(searchRequest(server, "test", 1))
        if (response?.ok == true) {
            clearDown(server.url)
            return true
        }
        if (response?.code == 429) {
            recordRateLimit(server.url, response)
            return true
        }
        markDown(server.url, "${server.name} didn't answer (${response?.code ?: "offline"})")
        return false
    }

    // kept in storage so a restart remembers, and set by a song's lookup too, so a dead server costs one song a timeout, not every song
    private fun markDown(url: String, reason: String) {
        host.storage.set("$DownKey$url", reason)
        host.storage.set("$DownAtKey$url", System.currentTimeMillis().toString())
    }

    private fun clearDown(url: String) = host.storage.set("$DownKey$url", null)

    // why the server is being left alone right now, null once its time is up
    private fun downReason(server: Server): String? {
        val reason = host.storage.get("$DownKey${server.url}") ?: return null
        val markedAt = host.storage.get("$DownAtKey${server.url}")?.toLongOrNull() ?: 0L
        return reason.takeIf { System.currentTimeMillis() - markedAt < UnreachableRetryMs }
    }

    /** what a FLAC file's STREAMINFO says: its bit depth and sample rate */
    internal class FlacInfo(val bitsPerSample: Int, val sampleRate: Int) {
        val hiRes: Boolean get() = bitsPerSample > 16 || sampleRate > 48_000
        private val rate: String get() = if (sampleRate % 1000 == 0) "${sampleRate / 1000}" else String.format("%.1f", sampleRate / 1000.0)
        val shortLabel: String get() = if (hiRes) "Hi-Res FLAC" else "FLAC"
        val label: String get() = "$shortLabel · $bitsPerSample-bit / $rate kHz"
    }

    // the flac marker then the streaminfo block, 4 bytes of header then after the block and frame sizes 20 bits of sample rate, 3 of channels minus 1 and 5 of bits per sample minus 1
    internal fun flacInfo(bytes: ByteArray): FlacInfo? {
        if (bytes.size < 4 || bytes.copyOfRange(0, 4).decodeToString() != "fLaC") return null
        if (bytes.size < 4 + 4 + 18) return FlacInfo(16, 44_100)
        val b = bytes.copyOfRange(8, 26).map { it.toInt() and 0xff }
        val sampleRate = (b[10] shl 12) or (b[11] shl 4) or (b[12] shr 4)
        val bits = (((b[12] and 0x01) shl 4) or (b[13] shr 4)) + 1
        return if (sampleRate in 8_000..768_000 && bits in 8..32) FlacInfo(bits, sampleRate) else FlacInfo(16, 44_100)
    }

    private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

    private fun ModuleHost.httpOrNull(request: HttpRequest): HttpResponse? = runCatching { http(request) }.getOrNull()

    private fun enc(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    private fun hostOf(url: String): String = runCatching { URI(url).host }.getOrNull().orEmpty()

    private fun originOf(url: String): String = URI(url).let { "${it.scheme}://${it.rawAuthority}" }

    companion object {
        const val Id = "monochrome"
        // playback's resolve, told apart from someone testing the module, who's there to tap the check and waits for it
        private val Quiet: (DiagnosticStep) -> Unit = {}
        private const val CheckUrl = "https://monochrome.st/challenge"
        private const val TurnstileField = "cf-turnstile-response"
        private const val SessionUrl = "https://conductor.monochrome.st/session"
        private const val SessionKey = "session"
        private const val SessionExpiresKey = "session_expires"
        // the hosts monochrome's own site adds the session to
        private val SessionHosts = setOf(
            "conductor.monochrome.st",
            "apiv2.monochrome.st",
            "apiv2n2.monochrome.st",
            "search-api.monochrome.st",
            "tracks.monochrome.st",
            "senl.monochrome.st",
        )
        // renewed this long before it runs out, the same as monochrome's site, so a song never starts on one about to end
        private const val RenewAheadS = 30L * 60
        private const val NoSessionS = 40L * 60
        // a song waits at least this long for a first check, more when Audio Quality's provider wait is longer, the test page as long as someone needs to tap
        private const val CheckWaitMs = 8_000L
        private const val CheckMarginMs = 4_000L
        private const val TestCheckWaitMs = 60_000L
        // how long a check that didn't pass rests before the next, by how many in a row didn't
        private val CheckRestMs = longArrayOf(0L, 60_000L, 5 * 60_000L, 15 * 60_000L)
        private val DefaultServer = Server("https://conductor.monochrome.st", Kind.Conductor, "conductor.monochrome.st")
        private const val ServersKey = "servers"
        private const val DownKey = "unreachable@"
        private const val DownAtKey = "unreachable_at@"
        private const val SearchLimit = 25
        private const val MaxPlayAttempts = 3
        private const val DefaultRetryAfterS = 5L
        private const val MaxRetryAfterS = 300L
        private const val MissMemoryMs = 30L * 60 * 1000
        // how long a server that didn't answer is left alone before it's tried again
        private const val UnreachableRetryMs = 10L * 60 * 1000
        // a site has a handful of scripts of its own, and only a handful of its links look like servers
        private const val MaxScripts = 8
        private const val MaxCandidates = 8
        // monochrome's donation page, the message telling them the gift came through mochy, and its own site
        const val DonateUrl = "https://conductor.monochrome.st/donate/?message=From%20Mochy"
        const val SiteUrl = "https://monochrome.st"
        private val HeadRange = "Range" to "bytes=0-41"
        // a bare & between artists, so a name like Simon & Garfunkel keeps its spaced one
        private val RelayArtistJoin = Regex("""(?<! )&(?! )""")
        private val ScriptSrc = Regex("""<script[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val ModulePreloadHref = Regex(
            """<link[^>]+rel=["']modulepreload["'][^>]+href=["']([^"']+)["']|<link[^>]+href=["']([^"']+)["'][^>]+rel=["']modulepreload["']""",
            RegexOption.IGNORE_CASE,
        )
        private val ServerLink = Regex("""https://[a-z0-9-]+(?:\.[a-z0-9-]+)+""")
        private val BracketedText = Regex("""\([^()]*\)|\[[^\[\]]*\]|（[^（）]*）|【[^【】]*】""")
        private val CollaborationTail = Regex("""(?<![\d\s])\s+(?:feat\.|ft\.|featuring\s)\s*\S.*$""", RegexOption.IGNORE_CASE)
        private val ExtraSpaces = Regex("""\s+""")
        private val VersionSegment = Regex("""\([^()]*\)|\[[^\[\]]*\]|\s[-–]\s.*$""")
        private val VersionMarkers = mapOf(
            "remix" to Regex("""\b(?:remix|rmx)\b""", RegexOption.IGNORE_CASE),
            "live" to Regex("""\b(?:live|en vivo|en directo|ao vivo)\b""", RegexOption.IGNORE_CASE),
            "acoustic" to Regex("""\b(?:acoustic|ac[uú]stic[oa])\b""", RegexOption.IGNORE_CASE),
            "instrumental" to Regex("""\b(?:instrumental|karaoke)\b""", RegexOption.IGNORE_CASE),
            "speed" to Regex("""\b(?:sped up|slowed|nightcore)\b""", RegexOption.IGNORE_CASE),
        )
    }
}
