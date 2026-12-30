package com.mochyy.mochymusic.ui.screens.navidrome

import com.mochyy.mochymusic.module.navidrome.NavidromeModule
import com.mochyy.mochymusic.module.navidrome.NavidromeSong
import java.io.Serializable

internal enum class SongOrder(val label: String) {
    Original("Original order"), Starred("Date starred"), Title("Title"), Artist("Artist"),
    Album("Album"), Year("Release year"), Duration("Duration"), Plays("Play count"),
}

internal enum class Facet(val label: String) {
    Artist("Artist"), Album("Album"), Genre("Genre"), Year("Year"), Availability("Availability"),
    Format("Format"), Duration("Duration"), Plays("Play count"),
}

internal fun NavidromeSong.artistNames() = artists.ifEmpty { listOf(artist) }
internal fun NavidromeSong.genreNames() = genres.ifEmpty { listOfNotNull(genre) }

internal fun facetOptions(facet: Facet, songs: List<NavidromeSong>): List<String> {
    val values = when (facet) {
        Facet.Artist -> songs.flatMap { it.artistNames() }
        Facet.Album -> songs.mapNotNull { it.album }
        Facet.Genre -> songs.flatMap { it.genreNames() }
        Facet.Format -> songs.mapNotNull { it.suffix?.uppercase() }
        Facet.Year -> {
            val years = songs.mapNotNull { it.year }.distinct().sortedDescending()
            return years.map { "${it / 10 * 10}s" }.distinct() + years.map { it.toString() }
        }
        Facet.Availability -> return listOf("On device", "Local file", "Downloaded", "Streaming only")
        Facet.Duration -> return listOf("Under 3 min", "3–5 min", "Over 5 min")
        Facet.Plays -> return listOf("Never played", "Played", "10+ plays", "50+ plays")
    }
    return values.filter { it.isNotBlank() }.distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)
}

// Choices within a facet are alternatives. Different facets all have to match.
internal data class SongFilters(
    val choices: Map<Facet, Set<String>> = emptyMap(),
    val yearFrom: Int? = null,
    val yearTo: Int? = null,
    val secondsFrom: Int? = null,
    val secondsTo: Int? = null,
) : Serializable {
    fun toggle(facet: Facet, value: String): SongFilters {
        val current = choices[facet].orEmpty()
        val next = if (value in current) current - value else current + value
        return copy(choices = if (next.isEmpty()) choices - facet else choices + (facet to next))
    }

    fun accepts(song: NavidromeSong, local: Set<String>, downloaded: Set<String>): Boolean {
        if (yearFrom != null || yearTo != null) {
            if ((song.year ?: return false) !in (yearFrom ?: 0)..(yearTo ?: Int.MAX_VALUE)) return false
        }
        if (secondsFrom != null || secondsTo != null) {
            if (song.durationSec <= 0 || song.durationSec !in (secondsFrom ?: 0)..(secondsTo ?: Int.MAX_VALUE)) return false
        }
        return choices.all { (facet, values) ->
            when (facet) {
                Facet.Artist -> song.artistNames().any { it in values }
                Facet.Album -> song.album in values
                Facet.Genre -> song.genreNames().any { it in values }
                Facet.Year -> song.year?.let { it.toString() in values || "${it / 10 * 10}s" in values } == true
                Facet.Format -> song.suffix?.uppercase() in values
                Facet.Availability -> {
                    val id = NavidromeModule.songMediaId(song.id)
                    val saved = id in local || id in downloaded
                    ("On device" in values && saved) || ("Streaming only" in values && !saved) ||
                        ("Local file" in values && id in local) || ("Downloaded" in values && id in downloaded)
                }
                Facet.Duration -> when (song.durationSec) {
                    in 1..179 -> "Under 3 min" in values
                    in 180..300 -> "3–5 min" in values
                    else -> song.durationSec > 300 && "Over 5 min" in values
                }
                Facet.Plays -> ("Never played" in values && song.playCount == 0) ||
                    ("Played" in values && song.playCount > 0) || ("10+ plays" in values && song.playCount >= 10) ||
                    ("50+ plays" in values && song.playCount >= 50)
            }
        }
    }
}

internal fun browseSongs(
    songs: List<NavidromeSong>,
    query: String,
    filters: SongFilters,
    order: SongOrder,
    descending: Boolean,
    local: Set<String>,
    downloaded: Set<String>,
): List<NavidromeSong> {
    val q = query.trim()
    val matches = songs.filter { song ->
        filters.accepts(song, local, downloaded) && (q.isEmpty() || song.title.contains(q, true) ||
            song.artist.contains(q, true) || song.album?.contains(q, true) == true ||
            song.artists.any { it.contains(q, true) } || song.genreNames().any { it.contains(q, true) })
    }
    val byName = String.CASE_INSENSITIVE_ORDER
    val comparator: Comparator<NavidromeSong> = when (order) {
        SongOrder.Original -> return if (descending) matches.asReversed() else matches
        SongOrder.Title -> compareBy(byName) { it.title }
        SongOrder.Artist -> compareBy(byName) { it.artist }
        SongOrder.Album -> compareBy(byName) { it.album.orEmpty() }
        SongOrder.Year -> compareBy { it.year }
        SongOrder.Duration -> compareBy { it.durationSec }
        SongOrder.Plays -> compareBy { it.playCount }
        SongOrder.Starred -> compareBy { it.starredAt }
    }
    val primary = if (descending) comparator.reversed() else comparator
    return matches.sortedWith(primary.thenBy { it.discNumber }.thenBy { it.trackNumber }.thenBy(byName) { it.title })
}
