package com.mochyy.mochymusic.tv.data

import com.music.innertube.models.SongItem
import kotlinx.serialization.Serializable

@Serializable
data class TvTrack(
    val id: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
    val durationSec: Int = 0,
    val albumTitle: String? = null,
)

fun SongItem.toTvTrack(): TvTrack = TvTrack(
    id = id,
    title = title,
    artist = artists.joinToString(", ") { it.name }.ifBlank { "Unknown Artist" },
    thumbnailUrl = thumbnail.ifBlank { null },
    durationSec = duration ?: 0,
    albumTitle = album?.name,
)

enum class TvAudioQuality(val label: String, val maxBitrate: Int) {
    LOW("Low (64–96 kbps)", 96_000),
    MEDIUM("Medium (128–160 kbps)", 160_000),
    HIGH("High (Best)", Int.MAX_VALUE),
}

data class TvSettings(
    val lowPowerMode: Boolean = false,
    val audioQuality: TvAudioQuality = TvAudioQuality.MEDIUM,
    val diskCacheMb: Int = 128,
    val keepScreenOn: Boolean = true,
    val oledBurnInShift: Boolean = true,
)

data class LyricLine(
    val timeMs: Long,
    val text: String,
)

object LrcParser {
    private val lineRegex = Regex("""\[(\d{2}):(\d{2})(?:\.(\d{2,3}))?]\s*(.*)""")

    fun parse(raw: String): List<LyricLine> {
        val synced = raw.lineSequence()
            .mapNotNull { line ->
                val match = lineRegex.find(line.trim()) ?: return@mapNotNull null
                val min = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
                val sec = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
                val fracStr = match.groupValues[3]
                val fracMs = when (fracStr.length) {
                    2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                    3 -> fracStr.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val text = match.groupValues[4].trim()
                if (text.isEmpty()) null else LyricLine(min * 60_000L + sec * 1_000L + fracMs, text)
            }
            .sortedBy { it.timeMs }
            .toList()

        if (synced.isNotEmpty()) return synced

        return raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapIndexed { idx, line -> LyricLine(timeMs = idx * -1L - 1L, text = line) }
            .toList()
    }
}
