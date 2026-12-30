// MochyNativeResolver.kt

package com.mochyy.mochymusic.linkresolver

import com.mochyy.mochymusic.module.catalog.SongItem
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Mochy's first-party resolver. It reads source metadata, searches destination catalogs, and accepts
 * a direct link only after ISRC or strict metadata validation. Search links remain last-resort results.
 */
data class NativeResolverCredentials(
    val tidalClientId: String? = null,
    val tidalClientSecret: String? = null,
)

class MochyNativeResolver(
    private val http: HttpTransport,
    private val environment: ResolverEnvironment = ResolverEnvironment(),
    private val credentials: NativeResolverCredentials = NativeResolverCredentials(),
) : LinkResolver {
    private val matchingAccuracy = environment.matchingAccuracy
    private val isrcFirstMatching = environment.isrcFirstMatching
    private val versionDetection = environment.versionDetection
    override val name: String = "Mochy Native"

    // one resolver serves one session, so what it learns about the source is kept for the other destinations
    private val enriched = HashMap<String, TrackMetadata?>()

    override suspend fun resolve(sourceUrl: String, target: StreamingPlatform): ResolvedLink =
        resolve(sourceUrl, target, null)

    override suspend fun resolve(sourceUrl: String, target: StreamingPlatform, hint: SourceHint?): ResolvedLink {
        if (!isSafeLink(sourceUrl) && !(sourceUrl.isEmpty() && hint != null)) {
            throw ResolveException(ResolveException.Kind.INVALID_RESPONSE, "Source must be an HTTPS link")
        }

        val source = enrichedSource(sourceUrl, hint)
            ?: throw ResolveException(ResolveException.Kind.NOT_FOUND, "Mochy Native could not read this track's metadata")

        val videoId = Regex("^https://(?:music\\.|www\\.|m\\.)?youtube\\.com/watch\\?(?:[^#]*&)?v=([A-Za-z0-9_-]{11})")
            .find(sourceUrl)?.groupValues?.get(1)
        if (videoId != null && (target == StreamingPlatform.YOUTUBE || target == StreamingPlatform.YOUTUBE_MUSIC)) {
            val host = if (target == StreamingPlatform.YOUTUBE) "www.youtube.com" else "music.youtube.com"
            return ResolvedLink(target, "https://$host/watch?v=$videoId", source.title, source.artist, true, "source_video", name)
        }

        val exact = when (target) {
            StreamingPlatform.SPOTIFY -> searchSpotify(source)
            StreamingPlatform.APPLE_MUSIC -> searchApple(source)
            StreamingPlatform.DEEZER -> searchDeezer(source)
            StreamingPlatform.TIDAL -> searchTidal(source)
            StreamingPlatform.SOUNDCLOUD -> searchSoundCloudMusicBrainz(source)
            StreamingPlatform.YOUTUBE_MUSIC -> searchYouTubeMusic(source)
            StreamingPlatform.YOUTUBE -> searchYouTube(source)
            // Pandora and Amazon Music only get a clearly labelled search destination.
            StreamingPlatform.PANDORA, StreamingPlatform.AMAZON_MUSIC -> null
        }
        if (exact != null) return exact

        val fallbackUrl = if (target == StreamingPlatform.SPOTIFY) {
            spotifySearchFallbackUrl(source)
        } else {
            searchUrl(target, source.title, source.artist)
        }
        return ResolvedLink(
            platform = target,
            url = fallbackUrl,
            title = source.title,
            artist = source.artist,
            exact = false,
            via = "search",
            resolver = name,
        )
    }

    /**
     * Title, artists and duration come from what Mochy already knows when it is given (the URL often has none of
     * them), the ISRC from the source's own catalog, or else from a Deezer recording that matches on metadata.
     */
    private suspend fun enrichedSource(sourceUrl: String, hint: SourceHint?): TrackMetadata? {
        val key = "$sourceUrl|${hint?.title}|${hint?.artists}|${hint?.durationMs}"
        synchronized(enriched) { if (enriched.containsKey(key)) return enriched[key] }
        val fromUrl = try {
            sourceMetadata(sourceUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (hint == null || hint.title.isBlank()) throw e
            null
        }
        val hintedArtists = hint?.artists.orEmpty().filter { it.isNotBlank() }.joinToString(", ")
        // Never attach an ISRC from the URL to unrelated player metadata. A URL can be stale or
        // point at a different recording; only reuse its ISRC after title and full artist credits agree.
        val urlMetadataMatchesHint = hint != null && hint.title.isNotBlank() &&
            hintedArtists.isNotBlank() && fromUrl != null &&
            sameTitle(hint.title, fromUrl.title) &&
            TrackMatching.artistsMatchStrict(hintedArtists, fromUrl.artist)
        val base = if (hint != null && hint.title.isNotBlank()) {
            TrackMetadata(
                title = hint.title,
                artist = hintedArtists.ifBlank { fromUrl?.artist.orEmpty() },
                durationMs = hint.durationMs?.takeIf { it > 0L } ?: fromUrl?.durationMs,
                isrc = fromUrl?.isrc?.takeIf { urlMetadataMatchesHint },
            )
        } else {
            fromUrl
        }
        val result = base?.let { if (it.isrc == null) it.copy(isrc = deezerIsrc(it)) else it }
        synchronized(enriched) { enriched[key] = result }
        return result
    }

    /** Deezer is keyless and lists the ISRC on a track page, so it can stand in for a source that doesn't expose one. */
    private suspend fun deezerIsrc(source: TrackMetadata): String? {
        if (source.artist.isBlank()) return null
        // a failed ISRC lookup only loses the ISRC; it must not fail the whole resolution
        val found = try {
            deezerSearch(source)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val verified = found.orEmpty().filter { candidate ->
            val title = candidate.string("title") ?: return@filter false
            sameTitle(source.title, title) || TrackMatching.titlesSimilar(source.title, title)
        }
        for (candidate in verified.take(3)) {
            val id = candidate.string("id") ?: continue
            val track = getJson("https://api.deezer.com/track/$id") ?: continue
            val title = track.string("title") ?: candidate.string("title") ?: continue
            val artist = deezerCredits(track) ?: deezerCredits(candidate) ?: continue
            val length = (track.long("duration") ?: candidate.long("duration"))?.times(1_000L)
            if (!isVerifiedMetadataMatch(source, title, artist, length)) continue
            val isrc = track.string("isrc")?.normalizeIsrc()
            if (isrc != null) return isrc
        }
        return null
    }

    private fun deezerCredits(track: JsonElement): String? =
        track.jsonObject.array("contributors")?.mapNotNull { it.string("name") }?.joinToString(", ")?.takeIf { it.isNotBlank() }
            ?: track.objectAt("artist")?.string("name")

    private suspend fun deezerTrack(found: JsonElement): JsonElement {
        val id = found.string("id") ?: return found
        return try {
            getJson("https://api.deezer.com/track/$id")?.takeIf { it.string("title") != null } ?: found
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            found
        }
    }

    private suspend fun deezerSearch(source: TrackMetadata): List<JsonElement>? {
        val primary = source.queryArtist
        val advanced = buildString {
            append("track:\"").append(source.title.replace("\"", "")).append('"')
            if (primary.isNotBlank()) append(" artist:\"").append(primary.replace("\"", "")).append('"')
        }
        val strict = getJson("https://api.deezer.com/search/track?q=${encode(advanced)}&limit=20")?.array("data")
        if (!strict.isNullOrEmpty()) return strict
        return getJson("https://api.deezer.com/search/track?q=${encode("$primary ${source.title}".trim())}&limit=20")?.array("data")
    }


    private suspend fun sourceMetadata(sourceUrl: String): TrackMetadata? {
        val uri = runCatching { URI(sourceUrl) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        val path = uri.path.orEmpty()

        if ((host == "deezer.com" || host.endsWith(".deezer.com")) && path.contains("/track/")) {
            val id = path.substringAfter("/track/").substringBefore('/')
                .takeIf { it.isNotBlank() && it.all(Char::isDigit) } ?: return null
            val track = getJson("https://api.deezer.com/track/$id") ?: return null
            return TrackMetadata(
                title = track.string("title") ?: return null,
                artist = track.objectAt("artist")?.string("name") ?: return null,
                durationMs = track.long("duration")?.times(1_000L),
                isrc = track.string("isrc")?.normalizeIsrc(),
            )
        }

        if (host == "music.apple.com" || host.endsWith(".music.apple.com")) {
            val id = queryValue(uri.rawQuery, "i")
                ?: Regex("/id(\\d+)").find(path)?.groupValues?.get(1)
                ?: path.substringAfterLast('/').takeIf { it.isNotBlank() && it.all(Char::isDigit) }
                ?: return null
            // iTunes Lookup is public and keyless. Do not require an Apple developer token
            // merely to read metadata from an Apple Music source URL.
            val track = getJson("https://itunes.apple.com/lookup?id=$id&entity=song&country=us")
                ?.array("results")?.firstOrNull { it.string("wrapperType") == "track" } ?: return null
            return TrackMetadata(
                title = track.string("trackName") ?: return null,
                artist = track.string("artistName") ?: return null,
                durationMs = track.long("trackTimeMillis"),
                isrc = track.string("isrc")?.normalizeIsrc(),
            )
        }

        // Spotify source metadata is intentionally resolved without Spotify OAuth. The public
        // oEmbed path below and the MusicBrainz relationship lookup used by searchSpotify() keep
        // cross-platform resolution available when the user has not connected a Spotify account.

        if ((host == "tidal.com" || host.endsWith(".tidal.com") || host == "listen.tidal.com") && path.contains("/track/")) {
            val id = path.substringAfter("/track/").substringBefore('/').takeIf { it.isNotBlank() } ?: return null
            val token = tidalToken()
            if (token != null) {
                val track = getJson("https://openapi.tidal.com/v2/tracks/$id?countryCode=US&include=artists", mapOf("Authorization" to "Bearer $token", "Accept" to "application/vnd.api+json"))
                val item = track?.array("data")?.firstOrNull() ?: track?.get("data")
                val attrs = item?.objectAt("attributes")
                if (attrs != null) return TrackMetadata(
                    title = attrs.string("title") ?: return null,
                    artist = track?.array("included")?.filter { it.string("type") == "artists" }?.joinToString(", ") { it.objectAt("attributes")?.string("name").orEmpty() }.orEmpty(),
                    durationMs = attrs.string("duration")?.let { runCatching { java.time.Duration.parse(it).toMillis() }.getOrNull() },
                    isrc = attrs.string("isrc")?.normalizeIsrc(),
                )
            }
        }

        if ((host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be")) {
        }

        if ((host == "pandora.com" || host.endsWith(".pandora.com")) && path.contains("/song/")) {
            val artistSlug = path.substringAfter("/artist/", "").substringBefore('/').takeIf { it.isNotBlank() }
            val titleSlug = path.substringAfter("/song/", "").substringBefore('/').takeIf { it.isNotBlank() }
            if (artistSlug != null && titleSlug != null) {
                return TrackMetadata(titleSlug.replace('-', ' '), artistSlug.replace('-', ' '), null)
            }
        }

        val oEmbedUrl = when {
            host == "open.spotify.com" || host.endsWith(".spotify.com") ->
                "https://open.spotify.com/oembed?url=${encode(sourceUrl)}"
            host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be" ->
                "https://www.youtube.com/oembed?format=json&url=${encode(sourceUrl)}"
            host == "soundcloud.com" || host.endsWith(".soundcloud.com") ->
                "https://soundcloud.com/oembed?format=json&url=${encode(sourceUrl)}"
            else -> null
        } ?: return null

        val metadata = getJson(oEmbedUrl) ?: return null
        val title = metadata.string("title") ?: return null
        var artist = metadata.string("author_name").orEmpty().removeSuffix(" - Topic").trim()
        if (artist.equals("Spotify", ignoreCase = true) || artist.equals("YouTube", ignoreCase = true)) {
            // The embed may identify the platform, not the performer. Keep a usable title-only
            // result rather than failing or treating the platform name as the artist.
            val split = title.split(" - ", limit = 2)
            return if (split.size == 2 && split[1].isNotBlank()) {
                TrackMetadata(split[0].trim(), split[1].trim(), null)
            } else {
                TrackMetadata(title, "", null)
            }
        }
        return TrackMetadata(title, artist, null)
    }

    private suspend fun searchApple(source: TrackMetadata): ResolvedLink? {
        fun bestVerified(items: List<JsonElement>): Candidate? = items.mapNotNull { item ->
            if (item.string("wrapperType") != "track") return@mapNotNull null
            val url = item.string("trackViewUrl")?.takeIf(::isSafeLink) ?: return@mapNotNull null
            val title = item.string("trackName") ?: return@mapNotNull null
            val artist = item.string("artistName") ?: return@mapNotNull null
            val duration = item.long("trackTimeMillis")
            val candidateIsrc = item.string("isrc")?.normalizeIsrc()
            if (!isVerifiedRecordingMatch(source, title, artist, duration, candidateIsrc)) return@mapNotNull null
            Candidate(url, title, artist, score(source, title, artist, duration), source.isrc != null && candidateIsrc == source.isrc)
        }.maxByOrNull { it.score }

        suspend fun byIsrc(): Candidate? = source.isrc?.let { isrc ->
            val results = getJson("https://itunes.apple.com/lookup?isrc=${encode(isrc)}&entity=song&country=us")
                ?.array("results").orEmpty()
            bestVerified(results)
        }
        suspend fun byMetadata(): Candidate? {
            val results = getJson(
                "https://itunes.apple.com/search?term=${encode("${source.title} ${source.queryArtist}")}&entity=song&limit=25&country=us"
            )?.array("results").orEmpty()
            return bestVerified(results)
        }
        val best = (if (isrcFirstMatching) byIsrc() ?: byMetadata() else byMetadata() ?: byIsrc())
            ?: return null

        return ResolvedLink(
            StreamingPlatform.APPLE_MUSIC, best.url, best.title, best.artist, true,
            if (best.isrcMatched) "isrc" else "mochy_native_catalog", name,
        )
    }

    private suspend fun searchDeezer(source: TrackMetadata): ResolvedLink? {
        val isrc = source.isrc
        suspend fun byIsrc(): JsonElement? = isrc?.let { code ->
            getJson("https://api.deezer.com/track/isrc:$code")
                ?.takeIf { it.string("isrc")?.normalizeIsrc() == code }
        }
        suspend fun byMetadata(): JsonElement? = deezerSearch(source).orEmpty().mapNotNull { found ->
            val listed = found.string("title") ?: return@mapNotNull null
            if (!sameTitle(source.title, listed) && !TrackMatching.titlesSimilar(source.title, listed)) return@mapNotNull null
            val candidate = deezerTrack(found)
            val title = candidate.string("title") ?: return@mapNotNull null
            val artist = deezerCredits(candidate) ?: return@mapNotNull null
            val candidateIsrc = candidate.string("isrc")?.normalizeIsrc()
            val duration = candidate.long("duration")?.times(1_000L)
            if (!isVerifiedRecordingMatch(source, title, artist, duration, candidateIsrc)) return@mapNotNull null
            candidate to score(source, title, artist, duration)
        }.maxByOrNull { it.second }?.first

        val item = (if (isrcFirstMatching) byIsrc() ?: byMetadata() else byMetadata() ?: byIsrc())
            ?: return null
        val url = item.string("link")?.takeIf(::isSafeLink) ?: return null
        val title = item.string("title") ?: return null
        val artist = deezerCredits(item) ?: return null
        val itemIsrc = item.string("isrc")?.normalizeIsrc()
        val durationMs = item.long("duration")?.times(1_000L)
        if (!isVerifiedRecordingMatch(source, title, artist, durationMs, itemIsrc)) return null
        val exact = true
        return ResolvedLink(StreamingPlatform.DEEZER, url, title, artist, exact, if (itemIsrc != null) "isrc" else "mochy_native_catalog", name)
    }

    private suspend fun searchSpotify(source: TrackMetadata): ResolvedLink? {
        // Spotify resolution is intentionally keyless. Never initiate or depend on user OAuth.
        return searchSpotifyMusicBrainzSafely(source)
    }

    private suspend fun searchSpotifyMusicBrainzSafely(source: TrackMetadata): ResolvedLink? = try {
        searchSpotifyMusicBrainz(source)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logSpotifyLookupFailure("Spotify MusicBrainz fallback failed", e)
        null
    }

    private fun logSpotifyLookupFailure(message: String, error: Exception) {
        environment.log("$message: ${error.message ?: error.javaClass.simpleName}", error)
    }

    private fun spotifySearchTitle(title: String): String {
        val withoutBracketedFeature = title.replace(
            Regex("""\s*[\(\[]\s*(?:feat(?:uring)?\.?|ft\.?)\s+[^)\]]*[\)\]]""", RegexOption.IGNORE_CASE),
            "",
        )
        return withoutBracketedFeature.replace(
            Regex("""\s+[-–—]\s+(?:feat(?:uring)?\.?|ft\.?)\s+.*$""", RegexOption.IGNORE_CASE),
            "",
        ).trim()
    }

    /**
     * MusicBrainz is the keyless native catalog bridge for Spotify. A relationship is accepted
     * only after recording metadata agrees with the source track.
     */
    private suspend fun searchSpotifyMusicBrainz(source: TrackMetadata): ResolvedLink? {
        val isrc = source.isrc
        val title = source.title.replace("\"", "\\\"")
        val artist = source.queryArtist.replace("\"", "\\\"")
        val query = "recording:\"$title\" AND artist:\"$artist\""
        suspend fun byMetadata(): ResolvedLink? =
            findSpotifyRelationship(musicBrainzRecordings(query), source)
        suspend fun byIsrc(): ResolvedLink? =
            isrc?.let { findSpotifyRelationship(musicBrainzRecordings("isrc:$it"), source) }
        return if (isrcFirstMatching) byIsrc() ?: byMetadata() else byMetadata() ?: byIsrc()
    }

    /**
     * MusicBrainz can expose a SoundCloud track URL as a recording relationship. This
     * keyless route is intentionally conservative: it only accepts a relationship after
     * the recording title, full artist credit, version and duration match the source.
     */
    private suspend fun searchSoundCloudMusicBrainz(source: TrackMetadata): ResolvedLink? {
        val isrc = source.isrc
        val title = source.title.replace("\"", "\\\"")
        val artist = source.queryArtist.replace("\"", "\\\"")
        val query = "recording:\"$title\" AND artist:\"$artist\""
        suspend fun byMetadata(): ResolvedLink? =
            findSoundCloudRelationship(musicBrainzRecordings(query), source)
        suspend fun byIsrc(): ResolvedLink? =
            isrc?.let { findSoundCloudRelationship(musicBrainzRecordings("isrc:$it"), source) }
        return if (isrcFirstMatching) byIsrc() ?: byMetadata() else byMetadata() ?: byIsrc()
    }

    private suspend fun findSoundCloudRelationship(
        recordings: List<JsonElement>,
        source: TrackMetadata,
    ): ResolvedLink? {
        for (recording in recordings.take(10)) {
            val id = recording.string("id") ?: continue
            val listedTitle = recording.string("title")
            val listedArtist = recordingArtistCredit(recording)
            if (listedTitle != null && listedArtist != null &&
                !isMusicBrainzMetadataMatch(source, listedTitle, listedArtist, recording.long("length"))
            ) continue
            val details = musicBrainzGetJson(
                "https://musicbrainz.org/ws/2/recording/" + encodePath(id) + "?inc=url-rels+artist-credits&fmt=json"
            ) ?: continue

            val title = details.string("title") ?: continue
            val artist = recordingArtistCredit(details) ?: continue
            val duration = details.long("length")
            if (!isMusicBrainzMetadataMatch(source, title, artist, duration)) continue

            val soundCloudUrl = details.array("relations").orEmpty().firstNotNullOfOrNull { relation ->
                val resource = relation.objectAt("url")?.string("resource")
                    ?: return@firstNotNullOfOrNull null
                resource.takeIf(::isSoundCloudTrackUrl)
            } ?: continue

            return ResolvedLink(
                platform = StreamingPlatform.SOUNDCLOUD,
                url = soundCloudUrl,
                title = title,
                artist = artist,
                exact = true,
                via = "musicbrainz_relationship",
                resolver = name,
            )
        }
        return null
    }

    private suspend fun musicBrainzRecordings(query: String): List<JsonElement> {
        val json = musicBrainzGetJson(
            "https://musicbrainz.org/ws/2/recording?query=${encode(query)}&fmt=json&limit=10"
        ) ?: return emptyList()
        return json.array("recordings").orEmpty()
    }

    private suspend fun findSpotifyRelationship(
        recordings: List<JsonElement>,
        source: TrackMetadata,
    ): ResolvedLink? {
        for (recording in recordings.take(10)) {
            val id = recording.string("id") ?: continue
            val listedTitle = recording.string("title")
            val listedArtist = recordingArtistCredit(recording)
            if (listedTitle != null && listedArtist != null &&
                !isMusicBrainzMetadataMatch(source, listedTitle, listedArtist, recording.long("length"))
            ) continue
            val details = musicBrainzGetJson(
                "https://musicbrainz.org/ws/2/recording/${encodePath(id)}?inc=url-rels+artist-credits&fmt=json"
            ) ?: continue

            val title = details.string("title") ?: continue
            val artist = recordingArtistCredit(details) ?: continue
            val duration = details.long("length")
            if (!isMusicBrainzMetadataMatch(source, title, artist, duration)) continue

            val spotifyUrl = details.array("relations").orEmpty().firstNotNullOfOrNull { relation ->
                val resource = relation.objectAt("url")?.string("resource")
                    ?: return@firstNotNullOfOrNull null
                resource.takeIf(::isSpotifyTrackUrl)
            } ?: continue

            return ResolvedLink(
                platform = StreamingPlatform.SPOTIFY,
                url = spotifyUrl,
                title = title,
                artist = artist,
                exact = true,
                via = "musicbrainz_relationship",
                resolver = name,
            )
        }
        return null
    }

    private fun recordingArtistCredit(recording: JsonElement): String? {
        val credits = recording.jsonObject.array("artist-credit").orEmpty()
        val artists = credits.mapNotNull { credit ->
            credit.objectAt("artist")?.string("name") ?: credit.string("name")
        }
        return artists.joinToString(", ").takeIf { it.isNotBlank() }
    }

    private fun isMusicBrainzMetadataMatch(
        source: TrackMetadata,
        title: String,
        artist: String,
        durationMs: Long?,
    ): Boolean {
        if (hasVersionConflict(source.title, title)) return false
        if (!sameTitle(source.title, title)) return false
        if (!TrackMatching.artistsMatchStrict(source.artist, artist)) return false
        val sourceDuration = source.durationMs ?: return true
        val recordingDuration = durationMs ?: return true
        return kotlin.math.abs(sourceDuration - recordingDuration) <= 8_000L
    }

    private fun isSpotifyTrackUrl(value: String): Boolean = runCatching {
        val uri = URI(value)
        uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals("open.spotify.com", ignoreCase = true) &&
            uri.path.orEmpty().matches(Regex("/track/[A-Za-z0-9]+/?"))
    }.getOrDefault(false)

    private fun isSoundCloudTrackUrl(value: String): Boolean = runCatching {
        val uri = URI(value)
        val host = uri.host.orEmpty().lowercase(Locale.ROOT)
        val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
        uri.scheme.equals("https", ignoreCase = true) &&
            (host == "soundcloud.com" || host == "www.soundcloud.com") &&
            segments.size == 2 &&
            segments.all { it.matches(Regex("[A-Za-z0-9_.-]+")) }
    }.getOrDefault(false)

    private fun spotifySearchFallbackUrl(source: TrackMetadata): String {
        val title = spotifySearchTitle(source.title)
        val query = listOf(title, source.artist).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { source.isrc?.let { "isrc:$it" }.orEmpty() }
        return "https://open.spotify.com/search/results/${encodePath(query)}"
    }

    private suspend fun searchTidal(source: TrackMetadata): ResolvedLink? {
        val token = tidalToken() ?: return null
        val headers = mapOf("Authorization" to "Bearer $token", "Accept" to "application/vnd.api+json")

        suspend fun byIsrc(): ResolvedLink? {
            val isrc = source.isrc ?: return null
            val json = getJson(
                "https://openapi.tidal.com/v2/tracks?filter%5Bisrc%5D=$isrc&countryCode=US&include=artists",
                headers,
            ) ?: return null
            val item = json.array("data").orEmpty().firstOrNull {
                it.objectAt("attributes")?.string("isrc")?.normalizeIsrc() == isrc
            } ?: return null
            return verifiedTidalTrack(item, json.array("included").orEmpty(), source, "isrc_verified")
        }

        suspend fun byMetadata(): ResolvedLink? {
            if (source.title.isBlank() || source.queryArtist.isBlank()) return null
            val query = encodePath("${source.queryArtist} ${source.title}")
            val json = getJson(
                "https://openapi.tidal.com/v2/searchResults/$query?countryCode=US&include=tracks,tracks.artists",
                headers,
            ) ?: return null
            val included = json.array("included").orEmpty()
            val searchData = json.objectAt("data") ?: return null
            val trackRefs = searchData.objectAt("relationships")
                ?.objectAt("tracks")?.array("data").orEmpty()
            val trackIds = trackRefs.mapNotNull { it.string("id") }.toSet()
            val candidates = included.filter { it.string("type") == "tracks" && it.string("id") in trackIds }
            return candidates.firstNotNullOfOrNull { item ->
                verifiedTidalTrack(item, included, source, "metadata_verified")
            }
        }

        return if (isrcFirstMatching) {
            byIsrc() ?: byMetadata()
        } else {
            byMetadata() ?: byIsrc()
        }
    }

    private fun verifiedTidalTrack(
        item: JsonElement,
        included: List<JsonElement>,
        source: TrackMetadata,
        via: String,
    ): ResolvedLink? {
        val attrs = item.objectAt("attributes") ?: return null
        val id = item.string("id") ?: return null
        val title = attrs.string("title") ?: return null
        val durationMs = attrs.string("duration")?.let {
            runCatching { java.time.Duration.parse(it).toMillis() }.getOrNull()
        }
        val candidateIsrc = attrs.string("isrc")?.normalizeIsrc()
        val artistRefs = item.objectAt("relationships")?.objectAt("artists")?.array("data").orEmpty()
        val artistIds = artistRefs.mapNotNull { it.string("id") }.toSet()
        val artist = included.filter {
            it.string("type") == "artists" && it.string("id") in artistIds
        }.mapNotNull { it.objectAt("attributes")?.string("name") }.joinToString(", ")
        if (artist.isBlank()) return null
        if (!isVerifiedRecordingMatch(source, title, artist, durationMs, candidateIsrc)) return null
        return ResolvedLink(
            StreamingPlatform.TIDAL,
            "https://tidal.com/browse/track/$id",
            title,
            artist,
            true,
            if (source.isrc != null && candidateIsrc == source.isrc) "isrc_verified" else via,
            name,
        )
    }


    private suspend fun searchYouTubeMusic(source: TrackMetadata): ResolvedLink? =
        searchCatalogYouTube(source, StreamingPlatform.YOUTUBE_MUSIC)

    /** Regular YouTube and YouTube Music share catalog verification; only their destination URL differs. */
    private suspend fun searchYouTube(source: TrackMetadata): ResolvedLink? =
        searchCatalogYouTube(source, StreamingPlatform.YOUTUBE)

    private suspend fun searchCatalogYouTube(source: TrackMetadata, target: StreamingPlatform): ResolvedLink? {
        if (source.artist.isBlank()) return null
        val candidates = environment.searchSongs("${source.title} ${source.queryArtist}") ?: return null
        val best = candidates.distinctBy { it.id }.mapNotNull { song ->
            if (!song.id.matches(Regex("[A-Za-z0-9_-]{11}"))) return@mapNotNull null
            val artist = song.artists.joinToString(", ") { it.name }.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val durationMs = song.duration?.times(1_000L)
            if (!isVerifiedMetadataMatch(source, song.title, artist, durationMs)) return@mapNotNull null
            Triple(song.id, song.title, artist)
        }.firstOrNull() ?: return null
        val url = if (target == StreamingPlatform.YOUTUBE_MUSIC) {
            "https://music.youtube.com/watch?v=${best.first}"
        } else {
            "https://www.youtube.com/watch?v=${best.first}"
        }
        return ResolvedLink(target, url, best.second, best.third, true, "metadata_verified", name)
    }

    private suspend fun musicBrainzGetJson(url: String): JsonObject? {
        companionMusicBrainzMutex.withLock {
            val now = System.nanoTime()
            val waitNanos = companionMusicBrainzNextRequestNanos - now
            if (waitNanos > 0L) {
                val waitMillis = (waitNanos + 999_999L) / 1_000_000L
                delay(waitMillis)
            }
            companionMusicBrainzNextRequestNanos =
                System.nanoTime() + MUSICBRAINZ_REQUEST_INTERVAL_NANOS
        }
        return getJson(url)
    }

    private suspend fun getJson(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): JsonObject? {
        val response = http.call(
            HttpRequest(
                method = "GET",
                url = url,
                headers = mapOf(
                    "Accept" to "application/json",
                    "User-Agent" to "MochyMusic/1.0 (native link resolver; https://github.com/realidkroo/Mochy-Music)"
                ) + headers,
            ),
        )

        if (response.code !in 200..299) {
            val where = runCatching { URI(url).let { it.host + it.path } }.getOrDefault("?")
            environment.log("Native lookup HTTP ${response.code} from $where", null)
            return null
        }

        return parseObject(response.body)
    }

    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    suspend fun tidalToken(): String? {
        val clientId = credentials.tidalClientId?.takeIf { it.isNotBlank() }
            ?: environment.savedCredentials().tidalClientId?.takeIf { it.isNotBlank() } ?: return null
        val clientSecret = credentials.tidalClientSecret?.takeIf { it.isNotBlank() }
            ?: environment.savedCredentials().tidalClientSecret?.takeIf { it.isNotBlank() } ?: return null
        val now = System.currentTimeMillis()
        environment.cachedTidalToken(now)?.let { return it }
        val basic = kotlin.io.encoding.Base64.encode("$clientId:$clientSecret".toByteArray())
        val response = http.call(HttpRequest(
            method = "POST",
            url = "https://auth.tidal.com/v1/oauth2/token",
            body = "grant_type=client_credentials",
            headers = mapOf("Authorization" to "Basic $basic", "Accept" to "application/json"),
            contentType = "application/x-www-form-urlencoded; charset=utf-8",
        ))
        if (response.code !in 200..299) {
            diagnostic("TIDAL client-credentials token request failed: HTTP ${response.code}")
            return null
        }
        val json = parseObject(response.body) ?: return null
        val token = json.string("access_token")?.takeIf { it.isNotBlank() } ?: return null
        val expiresIn = json.long("expires_in") ?: 3600L
        environment.saveTidalToken(token, now + expiresIn * 1000L)
        return token
    }

    private fun diagnostic(message: String) = environment.log(message, null)

    private fun String.normalizeIsrc(): String? = uppercase(Locale.ROOT)
        .filter(Char::isLetterOrDigit)
        .takeIf { it.matches(Regex("[A-Z]{2}[A-Z0-9]{3}[0-9]{7}")) }

    private fun isVerifiedRecordingMatch(
        source: TrackMetadata,
        candidateTitle: String,
        candidateArtist: String,
        candidateDurationMs: Long?,
        candidateIsrc: String?,
    ): Boolean {
        if (hasVersionConflict(source.title, candidateTitle)) return false
        if (source.isrc != null && candidateIsrc != null) {
            if (candidateIsrc != source.isrc) return false
            // ISRC is strong recording evidence, but never overrides an explicit version conflict.
            return true
        }
        return isVerifiedMetadataMatch(source, candidateTitle, candidateArtist, candidateDurationMs)
    }

    /** Shared exact-match policy for providers without a usable matching ISRC. */
    private fun isVerifiedMetadataMatch(
        source: TrackMetadata,
        candidateTitle: String,
        candidateArtist: String,
        candidateDurationMs: Long?,
    ): Boolean {
        if (hasVersionConflict(source.title, candidateTitle)) return false
        val sourceDuration = source.durationMs
        val targetDuration = candidateDurationMs
        if (sourceDuration == null || targetDuration == null) {
            return sameTitle(source.title, candidateTitle) && TrackMatching.artistsMatchStrict(source.artist, candidateArtist)
        }
        val tolerance = if (matchingAccuracy == MatchingAccuracy.STRICT) 3_000L else 8_000L
        if (kotlin.math.abs(sourceDuration - targetDuration) > tolerance) return false
        return if (matchingAccuracy == MatchingAccuracy.STRICT) {
            sameTitle(source.title, candidateTitle) && TrackMatching.artistsMatchStrict(source.artist, candidateArtist)
        } else {
            TrackMatching.titlesSimilar(source.title, candidateTitle) && TrackMatching.artistsMatch(source.artist, candidateArtist)
        }
    }

    private fun score(source: TrackMetadata, title: String, artist: String, durationMs: Long?): Double {
        if (hasVersionConflict(source.title, title)) return 0.0
        val titleScore = similarity(TrackMatching.canonicalTitle(source.title), TrackMatching.canonicalTitle(title))
        val artistScore = if (TrackMatching.artistsMatch(source.artist, artist)) 1.0 else similarity(normalize(source.artist), normalize(artist))
        val durationScore = if (source.durationMs != null && durationMs != null) {
            val difference = kotlin.math.abs(source.durationMs - durationMs)
            when {
                difference <= 3_000L -> 1.0
                difference <= 8_000L -> 0.9
                difference <= 15_000L -> 0.65
                else -> 0.0
            }
        } else {
            // Duration is optional in oEmbed; do not invent a duration match.
            0.75
        }
        return titleScore * 0.55 + artistScore * 0.35 + durationScore * 0.10
    }

    private fun hasVersionConflict(source: String, candidate: String): Boolean {
        if (!versionDetection) return false
        val markers = listOf(
            "live", "remix", "acoustic", "instrumental", "karaoke",
            "sped up", "slowed", "demo", "radio edit",
        )
        val left = normalize(source)
        val right = normalize(candidate)
        return markers.any { marker ->
            (" $marker " in " $left ") != (" $marker " in " $right ")
        }
    }

    private fun normalize(value: String): String = TrackMatching.normalize(value)

    private fun sameTitle(left: String, right: String): Boolean =
        TrackMatching.canonicalTitle(left) == TrackMatching.canonicalTitle(right)

    private fun similarity(left: String, right: String): Double {
        if (left.isBlank() || right.isBlank()) return 0.0
        if (left == right) return 1.0
        val a = left.split(' ').toSet()
        val b = right.split(' ').toSet()
        return (a intersect b).size.toDouble() / (a union b).size.toDouble()
    }

    private fun searchUrl(target: StreamingPlatform, title: String, artist: String): String {
        val query = encode(listOf(title, artist).filter { it.isNotBlank() }.joinToString(" "))
        return when (target) {
            // Spotify treats this path as a search query. URLEncoder's '+' is a form-body
            // encoding and can be interpreted literally in a URL path, so use %20 for spaces.
            StreamingPlatform.SPOTIFY -> "https://open.spotify.com/search/results/${encodePath("$title $artist")}"
            StreamingPlatform.APPLE_MUSIC -> "https://music.apple.com/us/search?term=$query"
            StreamingPlatform.YOUTUBE_MUSIC -> "https://music.youtube.com/search?q=$query"
            StreamingPlatform.YOUTUBE -> "https://www.youtube.com/results?search_query=$query"
            StreamingPlatform.SOUNDCLOUD -> "https://soundcloud.com/search/sounds?q=$query"
            StreamingPlatform.AMAZON_MUSIC -> "https://music.amazon.com/search/$query"
            StreamingPlatform.TIDAL -> "https://listen.tidal.com/search?q=$query"
            StreamingPlatform.DEEZER -> "https://www.deezer.com/search/$query"
            StreamingPlatform.PANDORA -> "https://www.pandora.com/search/${encodePath("$title $artist")}/all"
        }
    }

    private fun parseObject(body: String): JsonObject? =
        runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()

    private fun isSafeLink(value: String): Boolean = runCatching {
        val uri = URI(value)
        uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() && uri.userInfo == null
    }.getOrDefault(false)


    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
    private fun encodePath(value: String): String = encode(value).replace("+", "%20")

    private fun queryValue(query: String?, key: String): String? =
        query?.split('&')?.firstNotNullOfOrNull { part ->
            val pair = part.split('=', limit = 2)
            if (pair.size == 2 && URLDecoder.decode(pair[0], Charsets.UTF_8.name()) == key) {
                URLDecoder.decode(pair[1], Charsets.UTF_8.name())
            } else {
                null
            }
        }

    private data class TrackMetadata(val title: String, val artist: String, val durationMs: Long?, val isrc: String? = null) {
        /** The lead artist, which is what a catalog search wants; a credit like "A, B" finds fewer songs. */
        val queryArtist: String get() = TrackMatching.primaryArtistRaw(artist)
    }
    private data class Candidate(val url: String, val title: String, val artist: String, val score: Double, val isrcMatched: Boolean = false)

    private fun JsonElement.string(key: String): String? =
        runCatching { this.jsonObject[key]?.jsonPrimitive?.content }.getOrNull()?.takeIf { it.isNotBlank() && it != "null" }

    private fun JsonElement.long(key: String): Long? = string(key)?.toLongOrNull()
    private fun JsonElement.objectAt(key: String): JsonObject? = runCatching { this.jsonObject[key]?.jsonObject }.getOrNull()
    private fun JsonObject.array(key: String): JsonArray? = runCatching { this[key]?.jsonArray }.getOrNull()

    companion object {
        // MusicBrainz asks clients to keep requests at or below one per second.
        private const val MUSICBRAINZ_REQUEST_INTERVAL_NANOS = 1_100_000_000L
        private val companionMusicBrainzMutex = Mutex()
        private var companionMusicBrainzNextRequestNanos = 0L

        // catalogs round durations to whole seconds, so two honest listings can differ by a couple of seconds
        private const val DURATION_TOLERANCE_MS = 3_000L
    }
}
