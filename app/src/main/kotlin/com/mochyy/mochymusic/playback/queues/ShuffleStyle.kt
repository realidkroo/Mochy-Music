// the ways to shuffle, picked by holding a shuffle button, and the ordering behind them; no player in here so it can be tested

package com.mochyy.mochymusic.playback.queues

enum class ShuffleStyle {
    /** plain random, what a tap on shuffle does */
    NORMAL,

    /** random, with songs by the same artist kept apart */
    SPREAD,

    /** [SPREAD] plus songs that fit mixed in, from whoever fills up next */
    SMART,
}

/** keeps [songs] in their (already random) order except where two by the same artist would touch; [after] is the artist playing right before them */
fun <T> spreadArtists(songs: List<T>, after: String?, artistOf: (T) -> String?): List<T> {
    val artists = songs.map(artistOf)
    val left = artists.groupingBy { it }.eachCount().toMutableMap()
    // how many artists have exactly n songs left, so the biggest is known without counting again each step
    val withCount = IntArray(songs.size + 1)
    left.values.forEach { withCount[it]++ }
    var most = left.values.maxOrNull() ?: 0

    val used = BooleanArray(songs.size)
    val result = ArrayList<T>(songs.size)
    var firstUnused = 0
    var last = after
    while (result.size < songs.size) {
        while (used[firstUnused]) firstUnused++
        val remaining = songs.size - result.size
        // an artist with more than half of what's left has to go now, or their songs pile up at the end
        val crowded = if (most * 2 > remaining) left.entries.first { it.value == most }.key else null
        var pick = -1
        if (crowded != null && crowded != last) {
            pick = (firstUnused until songs.size).first { !used[it] && artists[it] == crowded }
        } else {
            for (i in firstUnused until songs.size) {
                // a song without an artist never clashes
                if (!used[i] && (artists[i] == null || artists[i] != last)) {
                    pick = i
                    break
                }
            }
            if (pick < 0) pick = firstUnused
        }
        used[pick] = true
        result += songs[pick]
        last = artists[pick]
        val count = left.getValue(last)
        withCount[count]--
        withCount[count - 1]++
        left[last] = count - 1
        while (most > 0 && withCount[most] == 0) most--
    }
    return result
}

/** what an upcoming song is, for [suggestionSlots] */
enum class UpcomingKind { Own, Manual, Suggested, Autoplay }

/** how many upcoming songs each new suggestion goes behind: one every [gap] of your own songs, after the last suggestion already in */
fun suggestionSlots(upcoming: List<UpcomingKind>, gap: Int): List<Int> {
    val slots = ArrayList<Int>()
    var own = 0
    for ((i, kind) in upcoming.withIndex()) {
        when (kind) {
            UpcomingKind.Autoplay -> break
            UpcomingKind.Manual -> Unit
            UpcomingKind.Suggested -> {
                slots.clear()
                own = 0
            }
            UpcomingKind.Own -> if (++own == gap) {
                slots += i + 1
                own = 0
            }
        }
    }
    return slots
}
