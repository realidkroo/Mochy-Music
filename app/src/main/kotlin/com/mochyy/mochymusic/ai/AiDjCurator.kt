package com.mochyy.mochymusic.ai

import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.PlaylistEntity
import com.mochyy.mochymusic.db.entities.PlaylistSongMap
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.module.catalog.SearchFilter
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.playback.queues.ListQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.LocalDateTime
import java.util.Locale

/**
 * Turns an [EmotionAnalysis] into playable tracks by blending:
 * 1) the user's saved library (liked, recent, downloaded, and mood-matched songs), and
 * 2) online search via [CatalogBackend] when available.
 *
 * Also handles playing queues, adding to queue, and creating real local playlists.
 */
object AiDjCurator {

    suspend fun curateTracks(
        database: MusicDatabase,
        analysis: EmotionAnalysis,
        includeOnline: Boolean,
        excludeIds: Set<String> = emptySet(),
    ): List<AiTrack> = withContext(Dispatchers.IO) {
        val targetCount = analysis.requestedCount.coerceIn(4, 25)
        val libraryPicks = rankLibraryTracks(database, analysis, excludeIds, maxCount = targetCount)

        val canSearchOnline = includeOnline && CatalogBackend.isAvailable.value
        val onlineTarget = if (canSearchOnline) {
            if (libraryPicks.size >= targetCount) (targetCount / 2).coerceAtLeast(4) else targetCount
        } else {
            0
        }

        val onlinePicks = if (canSearchOnline && onlineTarget > 0) {
            searchOnlineTracks(analysis, excludeIds, maxCount = onlineTarget)
        } else {
            emptyList()
        }

        // Interleave online discoveries and saved library favorites for a balanced mix
        val merged = LinkedHashMap<String, AiTrack>()
        var li = 0
        var oi = 0
        val maxLibrary = if (onlinePicks.isEmpty()) targetCount else (targetCount - (onlinePicks.size.coerceAtMost((targetCount * 2) / 3))).coerceAtLeast(2)

        val trimmedLibrary = libraryPicks.take(maxLibrary)
        while (merged.size < targetCount && (li < trimmedLibrary.size || oi < onlinePicks.size)) {
            if (oi < onlinePicks.size) {
                val track = onlinePicks[oi++]
                if (track.id !in merged && track.id !in excludeIds) {
                    merged[track.id] = track
                }
            }
            if (merged.size < targetCount && li < trimmedLibrary.size) {
                val track = trimmedLibrary[li++]
                if (track.id !in merged && track.id !in excludeIds) {
                    merged[track.id] = track
                }
            }
        }

        // If online came up short, top up with remaining library matches
        for (track in libraryPicks) {
            if (merged.size >= targetCount) break
            if (track.id !in merged && track.id !in excludeIds) {
                merged[track.id] = track
            }
        }

        merged.values.toList()
    }

    private suspend fun rankLibraryTracks(
        database: MusicDatabase,
        analysis: EmotionAnalysis,
        excludeIds: Set<String>,
        maxCount: Int,
    ): List<AiTrack> {
        val allSongs = runCatching { database.songsByPlayTimeAsc().first() }.getOrDefault(emptyList())
        if (allSongs.isEmpty()) return emptyList()

        val likedIds = runCatching { database.likedSongsByCreateDateAsc().first().map { it.id }.toSet() }
            .getOrDefault(emptySet())
        val recentIds = runCatching { database.recentlyPlayedSongs(limit = 40).first().map { it.id }.toSet() }
            .getOrDefault(emptySet())

        val moodWords = buildList {
            addAll(analysis.primaryMood.libraryKeywords)
            analysis.secondaryMood?.let { addAll(it.libraryKeywords.take(8)) }
        }.map { it.lowercase(Locale.ROOT) }.distinct()

        val hintWords = (analysis.languageHints + analysis.genreHints + analysis.artistOrTopicHints)
            .map { it.lowercase(Locale.ROOT) }
            .distinct()

        data class Scored(val song: Song, val score: Float, val reason: String)

        val scored = allSongs.asSequence()
            .filter { it.id !in excludeIds }
            .map { song ->
                val title = song.song.title.lowercase(Locale.ROOT)
                val artistText = song.artists.joinToString(" ") { it.name }.lowercase(Locale.ROOT)
                val albumText = (song.album?.title ?: song.song.albumName).orEmpty().lowercase(Locale.ROOT)
                val blob = "$title $artistText $albumText"

                var score = 0f
                val reasons = mutableListOf<String>()

                val moodHits = moodWords.count { kw -> kw.length >= 3 && blob.contains(kw) }
                if (moodHits > 0) {
                    score += moodHits * 2.5f
                    reasons += "fits ${analysis.primaryMood.label.lowercase(Locale.ROOT)}"
                }

                val hintHits = hintWords.count { kw -> kw.length >= 2 && blob.contains(kw) }
                if (hintHits > 0) {
                    score += hintHits * 4.0f
                    reasons += "matches your request"
                }

                if (song.id in likedIds) {
                    score += 1.6f
                    if (reasons.isEmpty()) reasons += "liked favorite"
                }
                if (song.id in recentIds) {
                    score += 0.9f
                    if (reasons.isEmpty()) reasons += "recent listen"
                }
                if (song.song.totalPlayTime > 120_000L) {
                    score += 0.7f
                }
                if (song.song.dateDownload != null) {
                    score += 0.6f
                    if (reasons.isEmpty()) reasons += "saved offline"
                }

                // Small deterministic jitter so repeat asks feel fresh
                val jitter = ((song.id.hashCode() xor analysis.primaryMood.id.hashCode()) and 0xFF) / 512f
                score += jitter

                Scored(
                    song = song,
                    score = score,
                    reason = reasons.firstOrNull() ?: "from your library",
                )
            }
            .sortedByDescending { it.score }
            .take(maxCount)
            .toList()

        return scored.map { (song, _, reason) ->
            val metadata = song.toMediaMetadata()
            AiTrack(
                id = song.id,
                title = song.song.title,
                artist = song.artists.joinToString(", ") { it.name }.ifBlank { "Unknown Artist" },
                album = song.album?.title ?: song.song.albumName,
                thumbnailUrl = song.song.thumbnailUrl,
                durationSeconds = song.song.duration,
                source = AiTrackSource.LIBRARY,
                isLiked = song.id in likedIds,
                matchReason = reason,
                mediaMetadata = metadata,
            )
        }
    }

    private suspend fun searchOnlineTracks(
        analysis: EmotionAnalysis,
        excludeIds: Set<String>,
        maxCount: Int,
    ): List<AiTrack> {
        val collected = LinkedHashMap<String, AiTrack>()
        val queries = analysis.searchQueries.ifEmpty { analysis.primaryMood.searchQueries }.take(3)

        for (query in queries) {
            if (collected.size >= maxCount) break
            runCatching {
                CatalogBackend.search(query, SearchFilter.FILTER_SONG)
            }.onSuccess { result ->
                result.onSuccess { searchResult ->
                    val songs = searchResult.items.filterIsInstance<SongItem>()
                    for (item in songs) {
                        if (collected.size >= maxCount) break
                        if (item.id in excludeIds || item.id in collected) continue
                        val metadata = item.toMediaMetadata()
                        collected[item.id] = AiTrack(
                            id = item.id,
                            title = item.title,
                            artist = item.artists.joinToString(", ") { it.name }.ifBlank { "Unknown Artist" },
                            album = item.album?.name,
                            thumbnailUrl = metadata.thumbnailUrl ?: item.thumbnail,
                            durationSeconds = item.duration ?: -1,
                            source = AiTrackSource.ONLINE,
                            matchReason = "${analysis.primaryMood.emoji} ${analysis.primaryMood.label}",
                            mediaMetadata = metadata,
                        )
                    }
                }
            }.onFailure { err ->
                Timber.tag("AiDjCurator").w(err, "Online mood search failed for query=%s", query)
            }
        }

        return collected.values.toList()
    }

    suspend fun createPlaylist(
        database: MusicDatabase,
        title: String,
        description: String,
        tracks: List<AiTrack>,
    ): AiPlaylistReceipt = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim().ifBlank { "AI Mood Mix" }
        val playlistId = PlaylistEntity.generatePlaylistId()
        val coverUrl = tracks.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl
        val uniqueTracks = tracks.distinctBy { it.id }

        database.query {
            uniqueTracks.forEach { track ->
                insert(track.mediaMetadata)
            }
            insert(
                PlaylistEntity(
                    id = playlistId,
                    name = cleanTitle,
                    bookmarkedAt = LocalDateTime.now(),
                    isEditable = true,
                    isLocal = true,
                    thumbnailUrl = coverUrl,
                    description = description.take(200),
                )
            )
            uniqueTracks.forEachIndexed { index, track ->
                insert(
                    PlaylistSongMap(
                        songId = track.id,
                        playlistId = playlistId,
                        position = index,
                    )
                )
            }
        }

        AiPlaylistReceipt(
            playlistId = playlistId,
            name = cleanTitle,
            trackCount = uniqueTracks.size,
        )
    }

    suspend fun playTracks(
        playerConnection: PlayerConnection?,
        tracks: List<AiTrack>,
        title: String,
        startIndex: Int = 0,
    ): Boolean = withContext(Dispatchers.Main) {
        val connection = playerConnection ?: return@withContext false
        if (tracks.isEmpty()) return@withContext false
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        connection.playQueue(
            ListQueue(
                title = title,
                items = tracks.map { it.mediaMetadata.toMediaItem() },
                startIndex = safeIndex,
            )
        )
        true
    }

    suspend fun queueTracks(
        playerConnection: PlayerConnection?,
        tracks: List<AiTrack>,
        playNext: Boolean = false,
    ): Boolean = withContext(Dispatchers.Main) {
        val connection = playerConnection ?: return@withContext false
        if (tracks.isEmpty()) return@withContext false
        val items = tracks.map { it.mediaMetadata.toMediaItem() }
        if (playNext) {
            connection.playNext(items)
        } else {
            connection.addToQueue(items)
        }
        true
    }
}
