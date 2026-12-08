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
    val artistId: String? = null,
    val albumId: String? = null,
    val isVideo: Boolean = false,
)

@Serializable
data class TvSavedArtist(
    val id: String,
    val name: String,
    val thumbnailUrl: String? = null,
)

@Serializable
data class TvSavedCollection(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val thumbnailUrl: String? = null,
    val isAlbum: Boolean = true,
)

fun SongItem.toTvTrack(): TvTrack = TvTrack(
    id = id,
    title = title,
    artist = artists.joinToString(", ") { it.name }.ifBlank { "Unknown Artist" },
    thumbnailUrl = thumbnail.ifBlank { null },
    durationSec = duration ?: 0,
    albumTitle = album?.name,
    artistId = artists.firstOrNull { !it.id.isNullOrBlank() }?.id,
    albumId = album?.id,
    isVideo = isVideoSong,
)

enum class TvAudioQuality(val label: String, val maxBitrate: Int) {
    LOW("Low (64–96 kbps)", 96_000),
    MEDIUM("Medium (128–160 kbps)", 160_000),
    HIGH("High (Best)", Int.MAX_VALUE),
}

enum class TvEqPreset(
    val label: String,
    val description: String,
    val bandOffsetsDb: List<Float>, // 5-band target offsets: 60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz
    val bassBoostStrength: Int, // 0..1000
) {
    FLAT("Flat (Studio)", "Pure unmodified audio output", listOf(0f, 0f, 0f, 0f, 0f), 0),
    BASS_BOOST("Deep Bass", "Warm sub-bass punch for TV soundbars", listOf(5.0f, 3.0f, 0.0f, 1.0f, 2.0f), 450),
    TV_VOCAL("TV Vocal Clarity", "Crisp vocals & dialogue for built-in TV speakers", listOf(-1.5f, 0.5f, 3.5f, 3.0f, 1.0f), 100),
    CINEMA("Living Room Cinema", "Wide dynamic V-curve for living room listening", listOf(4.0f, 1.5f, -1.0f, 2.5f, 4.0f), 320),
    ACOUSTIC("Acoustic & Warm", "Natural midrange with gentle air", listOf(2.0f, 1.5f, 1.0f, 2.0f, 2.5f), 150),
    LATE_NIGHT("Late Night", "Softened lows for quiet night listening", listOf(-4.0f, -1.5f, 2.0f, 2.0f, 0.5f), 0),
}

enum class TvLyricSource(val label: String) {
    YOULY_PLUS("YouLy Plus"),
    LRCLIB("LRCLIB"),
    YOUTUBE_MUSIC("YouTube Music"),
}

data class TvSettings(
    val lowPowerMode: Boolean = false,
    val audioQuality: TvAudioQuality = TvAudioQuality.HIGH,
    val diskCacheMb: Int = 128,
    val keepScreenOn: Boolean = true,
    val oledBurnInShift: Boolean = true,
    val eqPreset: TvEqPreset = TvEqPreset.FLAT,
    val spatialAudio: Boolean = false,
    val loudnessBoost: Boolean = false,
    val onboardingComplete: Boolean = false,
    val motionEnabled: Boolean = true,
    val crossfadeSec: Int = 5,
    val preferMonochrome: Boolean = true,
)

data class LyricWord(
    val timeMs: Long,
    val endTimeMs: Long,
    val text: String,
)

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val isBackground: Boolean = false,
    val agent: String? = null,
)

object LrcParser {
    private val lineRegex = Regex("""\[(\d{1,3}):(\d{2})(?:\.(\d{1,3}))?\](.*)""")
    private val wordRegex = Regex("""<(\d{1,3}):(\d{2})(?:\.(\d{1,3}))?>([^<]*)""")
    private val bgPrefixRegex = Regex("""^\{bg\}\s*""")
    private val agentPrefixRegex = Regex("""^\{agent:([^}]+)\}\s*""")

    private fun toMs(minStr: String, secStr: String, fracStr: String): Long {
        val min = minStr.toLongOrNull() ?: 0L
        val sec = secStr.toLongOrNull() ?: 0L
        val fracMs = when (fracStr.length) {
            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
            3 -> fracStr.toLongOrNull() ?: 0L
            else -> 0L
        }
        return min * 60_000L + sec * 1_000L + fracMs
    }

    fun parse(raw: String): List<LyricLine> {
        val synced = raw.lineSequence()
            .mapNotNull { line ->
                val match = lineRegex.find(line.trim()) ?: return@mapNotNull null
                val lineTimeMs = toMs(match.groupValues[1], match.groupValues[2], match.groupValues[3])
                var body = match.groupValues[4].trim()
                if (body.isEmpty()) return@mapNotNull null

                var isBg = false
                var agent: String? = null
                if (bgPrefixRegex.containsMatchIn(body)) {
                    isBg = true
                    body = bgPrefixRegex.replaceFirst(body, "")
                } else {
                    agentPrefixRegex.find(body)?.let { m ->
                        agent = m.groupValues[1]
                        body = body.removePrefix(m.value)
                    }
                }

                val wordMatches = wordRegex.findAll(body).toList()
                if (wordMatches.isNotEmpty()) {
                    val rawWords = wordMatches.map { wm ->
                        toMs(wm.groupValues[1], wm.groupValues[2], wm.groupValues[3]) to wm.groupValues[4]
                    }.filter { it.second.isNotEmpty() }

                    val words = rawWords.mapIndexed { idx, (startMs, txt) ->
                        val nextStart = rawWords.getOrNull(idx + 1)?.first ?: (startMs + 420L)
                        LyricWord(
                            timeMs = startMs,
                            endTimeMs = nextStart.coerceAtLeast(startMs + 120L),
                            text = txt,
                        )
                    }
                    val plain = words.joinToString("") { it.text }.trim()
                    if (plain.isEmpty()) null
                    else LyricLine(
                        timeMs = lineTimeMs,
                        text = plain,
                        words = words,
                        isBackground = isBg,
                        agent = agent,
                    )
                } else {
                    val clean = body.trim()
                    if (clean.isEmpty()) null
                    else LyricLine(
                        timeMs = lineTimeMs,
                        text = clean,
                        isBackground = isBg,
                        agent = agent,
                    )
                }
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
